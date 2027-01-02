package id.mushafku.data

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import id.mushafku.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

data class IncomingPushMessage(
    val type: String,
    val title: String,
    val body: String,
    val repo: String = "",
    val tag: String = "",
    val prerelease: Boolean = false,
)

object PushManager {
    private const val TOPIC_APP_STABLE = "mushafku_app_stable"
    private const val TOPIC_APP_CI = "mushafku_app_ci"
    private val syncMutex = Mutex()

    private val _statusChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val statusChanged: SharedFlow<Unit> = _statusChanged.asSharedFlow()

    private fun notifyStatusChanged() {
        _statusChanged.tryEmit(Unit)
    }

    fun isGmsAvailable(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    fun isFirebaseConfigured(context: Context): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)

    fun isFcmActive(context: Context): Boolean {
        val store = AppServices.store(context)
        val canUseFcm = isGmsAvailable(context) && isFirebaseConfigured(context)
        val enabled = store.setupCompleted && store.autoCheckUpdate
        return enabled && canUseFcm && store.fcmTopicsSynced && store.subscribedFcmTopics.isNotEmpty()
    }

    fun fcmAppTopics(channel: UpdateChannel): Set<String> = when (channel) {
        UpdateChannel.STABLE -> setOf(TOPIC_APP_STABLE)
        UpdateChannel.CI -> setOf(TOPIC_APP_STABLE, TOPIC_APP_CI)
    }

    private suspend fun updateFcmTopicSubscription(topic: String, subscribe: Boolean): Boolean =
        suspendCancellableCoroutine { cont ->
            runCatching {
                val fm = FirebaseMessaging.getInstance()
                val task = if (subscribe) fm.subscribeToTopic(topic) else fm.unsubscribeFromTopic(topic)
                task.addOnCompleteListener { done ->
                    if (cont.isActive) cont.resume(done.isSuccessful)
                }
            }.onFailure {
                if (cont.isActive) cont.resume(false)
            }
        }

    private suspend fun clearFcmTopics(context: Context, store: UserStore): Boolean {
        val existing = store.subscribedFcmTopics
        if (existing.isEmpty()) {
            store.fcmTopicsSynced = false
            return true
        }
        if (!isGmsAvailable(context) || !isFirebaseConfigured(context)) {
            store.subscribedFcmTopics = emptySet()
            store.fcmTopicsSynced = false
            return true
        }
        val remaining = existing.filterNot { topic -> updateFcmTopicSubscription(topic, subscribe = false) }.toSet()
        store.subscribedFcmTopics = remaining
        store.fcmTopicsSynced = false
        return remaining.isEmpty()
    }

    suspend fun syncRegistration(context: Context): Boolean = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val appContext = context.applicationContext
            val store = AppServices.store(appContext)
            val enabled = store.setupCompleted && store.autoCheckUpdate
            val canUseFcm = isGmsAvailable(appContext) && isFirebaseConfigured(appContext)
            if (!enabled || !canUseFcm) {
                val cleared = clearFcmTopics(appContext, store)
                notifyStatusChanged()
                return@withLock cleared
            }

            val desired = fcmAppTopics(store.updateChannel)
            val failedSub = desired.filterNot { topic -> updateFcmTopicSubscription(topic, subscribe = true) }
            if (failedSub.isNotEmpty()) {
                store.fcmTopicsSynced = false
                notifyStatusChanged()
                return@withLock false
            }
            val stale = store.subscribedFcmTopics - desired
            val failedUnsub = stale.filterNot { topic -> updateFcmTopicSubscription(topic, subscribe = false) }.toSet()
            store.subscribedFcmTopics = desired + failedUnsub
            store.fcmTopicsSynced = failedUnsub.isEmpty()
            notifyStatusChanged()
            failedUnsub.isEmpty()
        }
    }

    fun parsePushPayloadMap(data: Map<String, String>): IncomingPushMessage? {
        val type = data["type"].orEmpty().trim().lowercase()
        val tag = data["tag"].orEmpty().trim()
        val title = data["title"].orEmpty().trim()
        val body = data["body"].orEmpty().trim()
        if (type.isEmpty() || (tag.isEmpty() && title.isEmpty() && body.isEmpty())) return null
        val prerelease = data["prerelease"].orEmpty().trim().equals("true", ignoreCase = true) ||
            (ParsedVersion.parse(tag)?.isCi == true)
        return IncomingPushMessage(
            type = type,
            title = title,
            body = body,
            repo = data["repo"].orEmpty().trim(),
            tag = tag,
            prerelease = prerelease,
        )
    }

    fun shouldDeliverPush(
        type: String,
        setupCompleted: Boolean,
        autoCheckUpdate: Boolean,
        channel: UpdateChannel,
        currentVersion: String,
        tag: String,
        isPrerelease: Boolean,
        notifiedTag: String?,
        dismissedTag: String?,
        repo: String = AppUpdater.REPO,
    ): Boolean {
        if (type != "app_update" || !setupCompleted || !autoCheckUpdate) return false
        if (repo.isNotBlank() && !repo.equals(AppUpdater.REPO, ignoreCase = true)) return false
        val current = ParsedVersion.parse(currentVersion) ?: return false
        val target = ParsedVersion.parse(tag) ?: return false
        val effectivePre = isPrerelease || target.isCi
        if (channel == UpdateChannel.STABLE && effectivePre) return false
        if (target <= current) return false
        return UpdateCheckReceiver.shouldPostNotification(
            updateTag = tag,
            notifiedTag = notifiedTag,
            dismissedTag = dismissedTag,
        )
    }

    fun handleIncomingPushMap(context: Context, data: Map<String, String>) {
        val msg = parsePushPayloadMap(data) ?: return
        val appContext = context.applicationContext
        val store = AppServices.store(appContext)
        if (!shouldDeliverPush(
                type = msg.type,
                setupCompleted = store.setupCompleted,
                autoCheckUpdate = store.autoCheckUpdate,
                channel = store.updateChannel,
                currentVersion = BuildConfig.VERSION_NAME,
                tag = msg.tag,
                isPrerelease = msg.prerelease,
                notifiedTag = store.notifiedUpdateTag,
                dismissedTag = store.dismissedUpdateTag,
                repo = msg.repo,
            )
        ) {
            return
        }
        val posted = UpdateCheckReceiver.postUpdateNotification(
            context = appContext,
            tagName = msg.tag,
            isPrerelease = msg.prerelease,
            title = msg.title,
            body = msg.body,
        )
        if (posted) {
            store.notifiedUpdateTag = msg.tag
        }
    }
}
