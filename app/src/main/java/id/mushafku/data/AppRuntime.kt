package id.mushafku.data

import android.content.Context
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.MuazinInfo
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.prayer.PrayerWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Application-scoped holder so active downloads, update dialogs, and background reschedules
 * survive Activity recreation on rotation or theme switches.
 */
class AppRuntime(
    context: Context,
    private val store: UserStore,
    private val downloader: AudioDownloader,
) {
    private val appContext = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _audioRevision = MutableStateFlow(0)
    val audioRevision: StateFlow<Int> = _audioRevision.asStateFlow()

    private val _muazinRev = MutableStateFlow(0)
    val muazinRev: StateFlow<Int> = _muazinRev.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    private val _muazinProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val muazinProgress: StateFlow<Map<String, Float>> = _muazinProgress.asStateFlow()

    private val _batchAyahStatus = MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
    val batchAyahStatus: StateFlow<Map<String, Pair<Int, Int>>> = _batchAyahStatus.asStateFlow()

    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdate: StateFlow<Boolean> = _checkingUpdate.asStateFlow()

    private val _updateStatus = MutableStateFlow<String?>(null)
    val updateStatus: StateFlow<String?> = _updateStatus.asStateFlow()

    private val _updateIsError = MutableStateFlow(false)
    val updateIsError: StateFlow<Boolean> = _updateIsError.asStateFlow()

    private val _latestFoundUpdate = MutableStateFlow<AvailableUpdate?>(null)
    val latestFoundUpdate: StateFlow<AvailableUpdate?> = _latestFoundUpdate.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AvailableUpdate?>(null)
    val availableUpdate: StateFlow<AvailableUpdate?> = _availableUpdate.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow<Float?>(null)
    val updateDownloadProgress: StateFlow<Float?> = _updateDownloadProgress.asStateFlow()

    private val _updateError = MutableStateFlow<String?>(null)
    val updateError: StateFlow<String?> = _updateError.asStateFlow()

    private val _selectedRegularMuazinId = MutableStateFlow(store.selectedRegularMuazinId)
    val selectedRegularMuazinId: StateFlow<String> = _selectedRegularMuazinId.asStateFlow()

    private val _readyUpdateApk = MutableStateFlow<java.io.File?>(null)
    val readyUpdateApk: StateFlow<java.io.File?> = _readyUpdateApk.asStateFlow()

    private val _fcmActive = MutableStateFlow(PushManager.isFcmActive(appContext))
    val fcmActive: StateFlow<Boolean> = _fcmActive.asStateFlow()

    private val audioJobs = mutableMapOf<String, Job>()
    private val muazinJobs = mutableMapOf<String, Job>()
    private val batchJobs = mutableMapOf<String, Job>()
    private val deletingPrefixes = mutableMapOf<String, Int>()
    private var pushSyncJob: Job? = null
    private var pushSyncPending: Boolean = false

    init {
        scope.launch {
            PushManager.statusChanged.collect {
                _fcmActive.value = PushManager.isFcmActive(appContext)
            }
        }
    }

    private fun isDeleting(key: String): Boolean =
        deletingPrefixes.keys.any { key.startsWith(it) }

    private suspend fun withDeletingPrefix(prefix: String, block: suspend () -> Unit) {
        deletingPrefixes[prefix] = (deletingPrefixes[prefix] ?: 0) + 1
        try {
            block()
        } finally {
            val left = (deletingPrefixes[prefix] ?: 1) - 1
            if (left <= 0) deletingPrefixes.remove(prefix) else deletingPrefixes[prefix] = left
        }
    }
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    @Volatile
    private var lastUpdateFailMillis: Long = 0L
    @Volatile
    private var hasAutoCheckedThisProcess: Boolean = false

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun setSelectedRegularMuazinId(id: String) {
        _selectedRegularMuazinId.value = id
        store.selectedRegularMuazinId = id
    }

    fun rescheduleAndRefreshWidget(reschedule: Boolean, updateWidget: Boolean) {
        scope.launch(Dispatchers.IO) {
            if (reschedule) PrayerScheduler.rescheduleAll(appContext)
            if (updateWidget) PrayerWidgetProvider.updateAll(appContext)
        }
    }

    fun startAudioDownload(
        key: String,
        successMessage: String?,
        failurePrefix: String,
        download: suspend ((Float) -> Unit) -> Result<*>,
    ) {
        if (audioJobs.containsKey(key) || isDeleting(key)) return
        _downloadProgress.update { it + (key to 0f) }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val result = download { p ->
                    scope.launch {
                        if (audioJobs[key] === currentJob) {
                            _downloadProgress.update { it + (key to p) }
                        }
                    }
                }
                if (audioJobs[key] === currentJob) {
                    result.onSuccess {
                        _audioRevision.update { it + 1 }
                        if (successMessage != null) emitMessage(successMessage)
                    }.onFailure { err ->
                        emitMessage("$failurePrefix: ${err.message ?: "kesalahan jaringan"}")
                    }
                }
            } finally {
                if (audioJobs[key] === currentJob) {
                    audioJobs.remove(key)
                    _downloadProgress.update { it - key }
                }
            }
        }
        audioJobs[key] = job
        job.start()
    }

    fun cancelAudioDownload(key: String) {
        val job = audioJobs.remove(key) ?: return
        job.cancel()
        _downloadProgress.update { it - key }
        emitMessage("Unduhan dibatalkan.")
    }

    private suspend fun cancelAudioJobsMatching(predicate: (String) -> Boolean) {
        val toCancel = audioJobs.entries.filter { predicate(it.key) }
        toCancel.forEach { (key, job) ->
            audioJobs.remove(key)
            _downloadProgress.update { it - key }
            job.cancel()
        }
        toCancel.forEach { it.value.join() }
    }

    fun deleteSurahAudio(qariId: String, surah: SurahSummary) {
        val key = "$qariId:${surah.nomor}"
        scope.launch {
            cancelAudioJobsMatching { it == key }
            val deleted = downloader.deleteSurah(qariId, surah.nomor)
            _audioRevision.update { it + 1 }
            emitMessage(
                if (deleted) "Audio full ${surah.namaLatin} dihapus."
                else "Gagal menghapus audio full ${surah.namaLatin}.",
            )
        }
    }

    fun deleteAyahAudio(qariId: String, surah: SurahSummary, ayat: Int) {
        val key = "$qariId:${surah.nomor}:$ayat"
        scope.launch {
            cancelAudioJobsMatching { it == key }
            val deleted = downloader.deleteAyah(qariId, surah.nomor, ayat)
            _audioRevision.update { it + 1 }
            emitMessage(
                if (deleted) "Audio ayat $ayat dihapus."
                else "Gagal menghapus audio ayat $ayat.",
            )
        }
    }

    fun deleteAllAyahsAudio(qariId: String, surah: SurahSummary) {
        val key = "$qariId:${surah.nomor}"
        val prefix = "$key:"
        scope.launch {
            withDeletingPrefix(prefix) {
                batchJobs.remove(key)?.let {
                    _batchAyahStatus.update { map -> map - key }
                    it.cancel()
                    it.join()
                }
                cancelAudioJobsMatching { it.startsWith(prefix) }
                val deleted = downloader.deleteSurahAyahs(qariId, surah.nomor)
                _audioRevision.update { it + 1 }
                emitMessage(
                    if (deleted) "Audio per ayat ${surah.namaLatin} dihapus."
                    else "Gagal menghapus audio per ayat ${surah.namaLatin}.",
                )
            }
        }
    }

    fun deleteQariAudio(qariId: String) {
        val prefix = "$qariId:"
        scope.launch {
            withDeletingPrefix(prefix) {
                val matchingBatches = batchJobs.entries.filter { it.key.startsWith(prefix) }
                matchingBatches.forEach { (key, job) ->
                    batchJobs.remove(key)
                    _batchAyahStatus.update { it - key }
                    job.cancel()
                }
                matchingBatches.forEach { it.value.join() }
                cancelAudioJobsMatching { it.startsWith(prefix) }
                val deleted = downloader.deleteQari(qariId)
                _audioRevision.update { it + 1 }
                val name = QariCatalog.byId(qariId).name
                emitMessage(if (deleted) "Audio $name dihapus." else "Gagal menghapus audio $name.")
            }
        }
    }

    fun toggleBatchAyahs(surah: SurahSummary, qariId: String) {
        val key = "$qariId:${surah.nomor}"
        val active = batchJobs.remove(key)
        if (active != null) {
            active.cancel()
            _batchAyahStatus.update { it - key }
            emitMessage("Unduhan per ayat dibatalkan.")
            return
        }
        if (isDeleting("$key:")) return
        val fullUrl = surah.audioFull[qariId] ?: run {
            emitMessage("Tautan audio surat tidak tersedia.")
            return
        }
        val total = surah.jumlahAyat
        _batchAyahStatus.update { it + (key to (0 to total)) }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            var done = 0
            var failed = 0
            var consecutiveFailed = 0
            var abortedOffline = false
            try {
                val offlineAyahs = withContext(Dispatchers.IO) {
                    downloader.downloadedAyahNumbers(qariId, surah.nomor)
                }.toMutableSet()
                done = offlineAyahs.size
                if (batchJobs[key] === currentJob) {
                    _batchAyahStatus.update { it + (key to (done to total)) }
                }
                for (ayat in 1..total) {
                    if (ayat in offlineAyahs) continue
                    val url = QariCatalog.ayahAudioUrl(fullUrl, surah.nomor, ayat) ?: continue
                    val res = downloader.downloadAyah(qariId, surah.nomor, ayat, url) {}
                    if (res.isSuccess) {
                        offlineAyahs.add(ayat)
                        done++
                        consecutiveFailed = 0
                        if (done % 10 == 0) _audioRevision.update { it + 1 }
                        if (batchJobs[key] === currentJob) {
                            _batchAyahStatus.update { it + (key to (done to total)) }
                        }
                    } else {
                        failed++
                        consecutiveFailed++
                        if (consecutiveFailed >= 3) {
                            abortedOffline = true
                            break
                        }
                    }
                }
                emitMessage(
                    when {
                        abortedOffline -> "Berhenti setelah 3 kali gagal berturut-turut. Periksa koneksi."
                        failed == 0 -> "Semua ayat ${surah.namaLatin} siap offline."
                        else -> "$done/$total ayat terunduh, $failed gagal."
                    },
                )
            } finally {
                _audioRevision.update { it + 1 }
                if (batchJobs[key] === currentJob) {
                    batchJobs.remove(key)
                    _batchAyahStatus.update { it - key }
                }
            }
        }
        batchJobs[key] = job
        job.start()
    }

    fun downloadMuazin(muazin: MuazinInfo) {
        val url = muazin.downloadUrl ?: return
        if (muazinJobs.containsKey(muazin.id)) return
        _muazinProgress.update { it + (muazin.id to 0f) }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val target = MuazinCatalog.localFile(appContext, muazin.id)
                val res = downloader.downloadToTarget(target, url) { p ->
                    scope.launch {
                        if (muazinJobs[muazin.id] === currentJob) {
                            _muazinProgress.update { it + (muazin.id to p) }
                        }
                    }
                }
                if (muazinJobs[muazin.id] === currentJob) {
                    res.onSuccess {
                        _muazinRev.update { it + 1 }
                        setSelectedRegularMuazinId(muazin.id)
                        emitMessage("${muazin.name} siap digunakan.")
                    }.onFailure { err ->
                        emitMessage("Unduhan gagal: ${err.message ?: "kesalahan jaringan"}")
                    }
                }
            } finally {
                if (muazinJobs[muazin.id] === currentJob) {
                    muazinJobs.remove(muazin.id)
                    _muazinProgress.update { it - muazin.id }
                }
            }
        }
        muazinJobs[muazin.id] = job
        job.start()
    }

    fun cancelMuazinDownload(muazin: MuazinInfo) {
        val job = muazinJobs.remove(muazin.id) ?: return
        _muazinProgress.update { it - muazin.id }
        job.cancel()
        // writeAtomically already cleans up sibling .part inside withTargetLock on cancellation.
        emitMessage("Unduhan ${muazin.name} dibatalkan.")
    }

    fun deleteMuazin(muazin: MuazinInfo) {
        scope.launch {
            muazinJobs.remove(muazin.id)?.let {
                _muazinProgress.update { map -> map - muazin.id }
                it.cancel()
                it.join()
            }
            if (_selectedRegularMuazinId.value == muazin.id) {
                setSelectedRegularMuazinId(MuazinCatalog.DEFAULT_REGULAR_ID)
            }
            val deleted = withContext(Dispatchers.IO) {
                val target = MuazinCatalog.localFile(appContext, muazin.id)
                AudioDownloader.withTargetLock(target) {
                    MuazinCatalog.deleteDownloaded(appContext, muazin.id)
                }
            }
            _muazinRev.update { it + 1 }
            emitMessage(
                if (deleted) "Rekaman ${muazin.name} dihapus."
                else "Gagal menghapus rekaman ${muazin.name}.",
            )
        }
    }

    fun syncPushRegistration() {
        if (pushSyncJob?.isActive == true) {
            pushSyncPending = true
            return
        }
        pushSyncJob = scope.launch {
            try {
                do {
                    pushSyncPending = false
                    PushManager.syncRegistration(appContext)
                    _fcmActive.value = PushManager.isFcmActive(appContext)
                } while (pushSyncPending)
            } finally {
                _fcmActive.value = PushManager.isFcmActive(appContext)
            }
        }
    }

    fun changeUpdateChannel(ch: UpdateChannel) {
        updateCheckJob?.cancel()
        updateCheckJob = null
        lastUpdateFailMillis = 0L
        _checkingUpdate.value = false
        store.updateChannel = ch
        store.dismissedUpdateTag = null
        store.notifiedUpdateTag = null
        store.lastUpdateCheckMillis = 0L
        UpdateCheckReceiver.cancelNotification(appContext)
        _latestFoundUpdate.value = null
        _updateStatus.value = null
        _updateIsError.value = false
        syncPushRegistration()
    }

    fun maybeAutoCheckUpdate(currentVersionName: String, channel: UpdateChannel, enabled: Boolean) {
        if (!enabled) return
        val coldStart = !hasAutoCheckedThisProcess
        val shouldRun = AppUpdater.shouldAutoCheck(
            lastSuccessMillis = store.lastUpdateCheckMillis,
            lastFailMillis = lastUpdateFailMillis,
            nowMillis = System.currentTimeMillis(),
            enabled = true,
            coldStart = coldStart,
        )
        if (coldStart) hasAutoCheckedThisProcess = true
        if (shouldRun) {
            checkForUpdates(currentVersionName, channel, manual = false)
        }
    }

    fun checkForUpdates(currentVersionName: String, channel: UpdateChannel, manual: Boolean) {
        if (_checkingUpdate.value) return
        _checkingUpdate.value = true
        _updateIsError.value = false
        if (manual) _updateStatus.value = "Memeriksa update (${channel.label})..."
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val result = AppUpdater.checkForUpdates(currentVersionName, channel)
                if (updateCheckJob !== currentJob || channel != store.updateChannel) return@launch
                when (result) {
                    is UpdateCheckResult.UpdateFound -> {
                        store.lastUpdateCheckMillis = System.currentTimeMillis()
                        lastUpdateFailMillis = 0L
                        _latestFoundUpdate.value = result.update
                        _updateStatus.value = "Tersedia ${result.update.tagName}"
                        _updateIsError.value = false
                        if (manual || store.dismissedUpdateTag != result.update.tagName) {
                            UpdateCheckReceiver.cancelNotification(appContext)
                            _updateError.value = null
                            _availableUpdate.value = result.update
                        }
                    }
                    UpdateCheckResult.UpToDate -> {
                        store.lastUpdateCheckMillis = System.currentTimeMillis()
                        lastUpdateFailMillis = 0L
                        store.notifiedUpdateTag = null
                        UpdateCheckReceiver.cancelNotification(appContext)
                        _latestFoundUpdate.value = null
                        _updateStatus.value = "Sudah versi terbaru (${channel.label})"
                        _updateIsError.value = false
                        if (manual) emitMessage("Versi Anda sudah terbaru.")
                    }
                    is UpdateCheckResult.Failed -> {
                        // Record failure timestamp to avoid hammering GitHub API on every ON_RESUME while offline.
                        lastUpdateFailMillis = System.currentTimeMillis()
                        _updateStatus.value = result.message
                        _updateIsError.value = true
                        if (manual) emitMessage(result.message)
                    }
                }
            } finally {
                if (updateCheckJob === currentJob) {
                    _checkingUpdate.value = false
                    updateCheckJob = null
                }
            }
        }
        updateCheckJob = job
        job.start()
    }

    fun showPendingUpdateDialog() {
        UpdateCheckReceiver.cancelNotification(appContext)
        _latestFoundUpdate.value?.let {
            _updateError.value = null
            _availableUpdate.value = it
        }
    }

    fun dismissUpdateDialog() {
        if (_updateDownloadProgress.value != null) return
        _availableUpdate.value?.let { store.dismissedUpdateTag = it.tagName }
        UpdateCheckReceiver.cancelNotification(appContext)
        _availableUpdate.value = null
    }

    fun consumeReadyUpdateApk() {
        _readyUpdateApk.value = null
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _updateDownloadProgress.value = null
        emitMessage("Unduhan update dibatalkan.")
    }

    fun downloadUpdate(update: AvailableUpdate) {
        if (_updateDownloadProgress.value != null) return
        _updateError.value = null
        _updateDownloadProgress.value = 0f
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val res = AppUpdater.downloadAndVerifyApk(appContext, update) { p ->
                    scope.launch {
                        if (updateDownloadJob === currentJob && _updateDownloadProgress.value != null) {
                            _updateDownloadProgress.value = p
                        }
                    }
                }
                if (updateDownloadJob === currentJob) {
                    _updateDownloadProgress.value = null
                    res.onSuccess { apkFile ->
                        _readyUpdateApk.value = apkFile
                        _availableUpdate.value = null
                    }.onFailure { err ->
                        _updateError.value = err.message ?: "Gagal mengunduh update"
                    }
                }
            } finally {
                if (updateDownloadJob === currentJob) {
                    updateDownloadJob = null
                }
            }
        }
        updateDownloadJob = job
        job.start()
    }
}
