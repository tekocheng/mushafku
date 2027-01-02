package id.mushafku.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import id.mushafku.BuildConfig
import id.mushafku.R
import id.mushafku.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Periodic background update checker backed by AlarmManager.setInexactRepeating
 * so no WorkManager dependency is needed and checks survive reboots/upgrades.
 */
class UpdateCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val action = intent?.action ?: return
        val store = AppServices.store(appContext)
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    store.notifiedUpdateTag = null
                    cancelNotification(appContext)
                }
                schedule(appContext, store.setupCompleted && store.autoCheckUpdate)
            }
            ACTION_CHECK_UPDATE -> {
                if (!store.setupCompleted || !store.autoCheckUpdate) return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val result = withTimeoutOrNull(CHECK_TIMEOUT_MS) {
                            AppUpdater.checkForUpdates(BuildConfig.VERSION_NAME, store.updateChannel)
                        } ?: return@launch
                        when (result) {
                            is UpdateCheckResult.UpdateFound -> {
                                store.lastUpdateCheckMillis = System.currentTimeMillis()
                                if (shouldPostNotification(
                                        updateTag = result.update.tagName,
                                        notifiedTag = store.notifiedUpdateTag,
                                        dismissedTag = store.dismissedUpdateTag,
                                    )
                                ) {
                                    if (postUpdateNotification(appContext, result.update)) {
                                        store.notifiedUpdateTag = result.update.tagName
                                    }
                                }
                            }
                            UpdateCheckResult.UpToDate -> {
                                store.lastUpdateCheckMillis = System.currentTimeMillis()
                                store.notifiedUpdateTag = null
                                cancelNotification(appContext)
                            }
                            is UpdateCheckResult.Failed -> Unit
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_CHECK_UPDATE = "id.mushafku.action.CHECK_UPDATE"
        const val CHANNEL_ID = "app_updates"
        const val NOTIF_ID = 4301
        const val EXTRA_OPEN_UPDATE = "open_update"
        private const val REQUEST_CODE_ALARM = 4300
        private const val REQUEST_CODE_OPEN = 4302
        const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
        private const val CHECK_TIMEOUT_MS = 8_000L

        internal fun shouldPostNotification(
            updateTag: String,
            notifiedTag: String?,
            dismissedTag: String?,
        ): Boolean = updateTag != notifiedTag && updateTag != dismissedTag

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_updates),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_updates_desc)
            }
            nm.createNotificationChannel(channel)
        }

        fun schedule(context: Context, enabled: Boolean) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(context, UpdateCheckReceiver::class.java).apply {
                action = ACTION_CHECK_UPDATE
            }
            val pi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (!enabled) {
                am.cancel(pi)
                cancelNotification(context)
                return
            }
            am.setInexactRepeating(
                AlarmManager.RTC,
                System.currentTimeMillis() + CHECK_INTERVAL_MS,
                CHECK_INTERVAL_MS,
                pi,
            )
        }

        fun cancelNotification(context: Context) {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
        }

        internal fun postUpdateNotification(context: Context, update: AvailableUpdate): Boolean =
            postUpdateNotification(
                context = context,
                tagName = update.tagName,
                isPrerelease = update.isPrerelease,
            )

        internal fun postUpdateNotification(
            context: Context,
            tagName: String,
            isPrerelease: Boolean,
            title: String? = null,
            body: String? = null,
        ): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATE, true)
            }
            val pi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val channelLabel = if (isPrerelease) "CI" else "Stabil"
            val resolvedTitle = title?.trim().orEmpty().ifBlank { "Update Mushafku $tagName" }
            val resolvedBody = body?.trim().orEmpty().ifBlank {
                "Jalur $channelLabel tersedia. Ketuk untuk mengunduh dan memasang."
            }
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_mushafku_mark)
                .setContentTitle(resolvedTitle)
                .setContentText(resolvedBody)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .build()
            return runCatching { nm.notify(NOTIF_ID, notif) }.isSuccess
        }
    }
}
