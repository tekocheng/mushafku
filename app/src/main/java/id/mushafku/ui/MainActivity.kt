package id.mushafku.ui

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import id.mushafku.BuildConfig
import id.mushafku.audio.QuranPlaybackService
import id.mushafku.data.AppServices
import id.mushafku.data.AppUpdater
import id.mushafku.data.AudioDownloader
import id.mushafku.data.AudioPlaybackMode
import id.mushafku.data.AvailableUpdate
import id.mushafku.data.CityPreset
import id.mushafku.data.DailyQuote
import id.mushafku.data.QariCatalog
import id.mushafku.data.QuranRepository
import id.mushafku.data.SavedLocation
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.data.UpdateCheckResult
import id.mushafku.data.UserStore
import id.mushafku.prayer.AdzanService
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.MuazinInfo
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.prayer.PrayerWidgetProvider
import id.mushafku.ui.theme.MushafkuTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.coroutineContext

data class PlaybackState(
    val mediaId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Keep navigation bar transparent behind the floating pill bar (same approach as KernelSU-Next).
            window.isNavigationBarContrastEnforced = false
        }
        AdzanService.ensureChannel(this)
        setContent {
            val context = LocalContext.current
            val store = remember(context) { AppServices.store(context) }
            val repo = remember(context) { AppServices.repo(context) }
            val downloader = remember(context) { AppServices.downloader(context) }

            var themeMode by remember { mutableStateOf(store.themeMode) }
            var dynamicColor by remember { mutableStateOf(store.dynamicColorEnabled) }
            val animationsEnabled = remember(context) {
                runCatching {
                    Settings.Global.getFloat(
                        context.contentResolver,
                        Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    ) > 0f
                }.getOrDefault(true)
            }
            var showIntro by rememberSaveable { mutableStateOf(animationsEnabled) }

            MushafkuTheme(mode = themeMode, dynamicColor = dynamicColor) {
                val appScale by animateFloatAsState(
                    targetValue = if (showIntro) 0.985f else 1f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    label = "openingAppScale",
                )
                // Compose MushafkuApp immediately underneath so local JSON and MediaController load during the intro.
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = appScale
                                scaleY = appScale
                            },
                    ) {
                        MushafkuApp(
                            store = store,
                            repo = repo,
                            downloader = downloader,
                            themeMode = themeMode,
                            dynamicColorEnabled = dynamicColor,
                            isIntroVisible = showIntro,
                            onThemeChange = {
                                themeMode = it
                                store.themeMode = it
                            },
                            onDynamicColorChange = {
                                dynamicColor = it
                                store.dynamicColorEnabled = it
                            },
                        )
                    }
                    AnimatedVisibility(
                        visible = showIntro,
                        exit = fadeOut(tween(220)),
                    ) {
                        OpeningSplash(onFinished = { showIntro = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun MushafkuApp(
    store: UserStore,
    repo: QuranRepository,
    downloader: AudioDownloader,
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    isIntroVisible: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val bookmarksListState = rememberLazyListState()

    var activeTabName by rememberSaveable { mutableStateOf(AppTab.QURAN.name) }
    val activeTab = AppTab.entries.firstOrNull { it.name == activeTabName } ?: AppTab.QURAN
    var tabTapSeq by remember { mutableIntStateOf(0) }
    var openSurahNum by rememberSaveable { mutableIntStateOf(0) }
    var openSurahAyat by rememberSaveable { mutableIntStateOf(0) }
    val openSurah: Pair<Int, Int?>? = if (openSurahNum > 0) openSurahNum to openSurahAyat.takeIf { it > 0 } else null
    var openSettingsSectionName by rememberSaveable { mutableStateOf<String?>(null) }
    val openSettingsSection = openSettingsSectionName?.let { name ->
        SettingsSection.entries.firstOrNull { it.name == name }
    }
    var surahIndex by remember { mutableStateOf<List<SurahSummary>>(emptyList()) }
    var cities by remember { mutableStateOf<List<CityPreset>>(emptyList()) }
    var dailyQuotes by remember { mutableStateOf<List<DailyQuote>>(emptyList()) }
    var indexError by remember { mutableStateOf<String?>(null) }

    var selectedQariId by remember { mutableStateOf(store.selectedQariId) }
    var selectedRegularMuazinId by remember { mutableStateOf(store.selectedRegularMuazinId) }
    var selectedFajrMuazinId by remember { mutableStateOf(store.selectedFajrMuazinId) }
    var bookmarks by remember { mutableStateOf(store.getBookmarks()) }
    var lastRead by remember { mutableStateOf(store.lastRead) }
    var savedLocation by remember { mutableStateOf(store.savedLocation) }
    var alarmModes by remember { mutableStateOf(store.getAlarmModes()) }
    var prayerOffsetMinutes by remember { mutableIntStateOf(store.prayerOffsetMinutes) }
    var imsakReminderEnabled by remember { mutableStateOf(store.imsakReminderEnabled) }
    var audioRevision by remember { mutableIntStateOf(0) }
    var muazinRev by remember { mutableIntStateOf(0) }
    val downloadProgress = remember { mutableStateMapOf<String, Float>() }
    val audioJobs = remember { mutableMapOf<String, Job>() }
    val muazinProgress = remember { mutableStateMapOf<String, Float>() }
    val muazinJobs = remember { mutableMapOf<String, Job>() }
    val batchAyahStatus = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    val batchJobs = remember { mutableMapOf<String, Job>() }

    var updateChannel by remember { mutableStateOf(store.updateChannel) }
    var autoCheckUpdate by remember { mutableStateOf(store.autoCheckUpdate) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var updateIsError by remember { mutableStateOf(false) }
    var latestFoundUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
    var availableUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
    var updateDownloadProgress by remember { mutableStateOf<Float?>(null) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
    var updateCheckJob by remember { mutableStateOf<Job?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }
    var gpsJob by remember { mutableStateOf<Job?>(null) }
    var setupCompleted by remember { mutableStateOf(store.setupCompleted) }
    var fontSizePreset by remember { mutableStateOf(store.fontSizePreset) }
    var showLatin by remember { mutableStateOf(store.showLatin) }
    var showTranslation by remember { mutableStateOf(store.showTranslation) }
    var keepScreenOnReading by remember { mutableStateOf(store.keepScreenOnReading) }
    var fullReadMode by remember { mutableStateOf(store.fullReadMode) }
    var audioPlaybackMode by remember { mutableStateOf(store.audioPlaybackMode) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var playback by remember { mutableStateOf(PlaybackState()) }
    val latestOpenSurahNum by rememberUpdatedState(openSurahNum)
    val latestUpdateChannel by rememberUpdatedState(updateChannel)

    fun syncRepeatMode(
        mc: MediaController,
        mode: AudioPlaybackMode = audioPlaybackMode,
        itemCount: Int = mc.mediaItemCount,
    ) {
        mc.repeatMode = resolveRepeatMode(mode, itemCount)
    }

    LaunchedEffect(controller, audioPlaybackMode) {
        controller?.let { syncRepeatMode(it, audioPlaybackMode) }
    }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, QuranPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var attachedListener: Player.Listener? = null
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    val listener = object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            playback = playback.copy(isPlaying = isPlaying)
                        }

                        override fun onPlaybackStateChanged(state: Int) {
                            playback = playback.copy(
                                isBuffering = state == Player.STATE_BUFFERING,
                                mediaId = mc.currentMediaItem?.mediaId,
                            )
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            val prevSurah = playback.mediaId?.split(":")?.getOrNull(1)?.toIntOrNull()
                            val nextParts = mediaItem?.mediaId?.split(":")
                            val nextSurah = nextParts?.getOrNull(1)?.toIntOrNull()
                            playback = playback.copy(mediaId = mediaItem?.mediaId)
                            if (prevSurah != null && nextSurah != null && prevSurah != nextSurah && latestOpenSurahNum == prevSurah) {
                                openSurahNum = nextSurah
                                openSurahAyat = nextParts.getOrNull(2)?.toIntOrNull() ?: 0
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            val failedItem = mc.currentMediaItem
                            val parts = failedItem?.mediaId?.split(":")
                            val failedUri = failedItem?.localConfiguration?.uri?.toString().orEmpty()
                            val qari = parts?.getOrNull(0)
                            val surahNum = parts?.getOrNull(1)?.toIntOrNull()
                            val willFallback = parts?.size == 3 && qari != null && surahNum != null && !failedUri.startsWith("file:")
                            if (willFallback) {
                                scope.launch {
                                    val hasFull = withContext(Dispatchers.IO) { downloader.isDownloaded(qari, surahNum) }
                                    if (hasFull) {
                                        snackbar.currentSnackbarData?.dismiss()
                                        snackbar.showSnackbar("Memutar audio full offline (tanpa highlight per ayat).")
                                    } else {
                                        playback = playback.copy(isPlaying = false, isBuffering = false)
                                        snackbar.currentSnackbarData?.dismiss()
                                        snackbar.showSnackbar("Gagal memutar audio. Periksa koneksi atau unduh untuk offline.")
                                    }
                                }
                            } else {
                                playback = playback.copy(isPlaying = false, isBuffering = false)
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar("Gagal memutar audio. Periksa koneksi atau unduh untuk offline.")
                                }
                            }
                        }
                    }
                    mc.addListener(listener)
                    attachedListener = listener
                    controller = mc
                    playback = PlaybackState(
                        mediaId = mc.currentMediaItem?.mediaId,
                        isPlaying = mc.isPlaying,
                        isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                    )
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            controller?.let { mc -> attachedListener?.let(mc::removeListener) }
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    LaunchedEffect(Unit) {
        val validMuazin = withContext(Dispatchers.IO) {
            val stored = selectedRegularMuazinId
            if (MuazinCatalog.isAvailableOffline(context, MuazinCatalog.regularById(stored))) {
                stored
            } else {
                // Reset restored preference when its downloaded MP3 was excluded from backup.
                store.selectedRegularMuazinId = MuazinCatalog.DEFAULT_REGULAR_ID
                MuazinCatalog.DEFAULT_REGULAR_ID
            }
        }
        selectedRegularMuazinId = validMuazin
        runCatching {
            surahIndex = repo.getIndex()
            cities = repo.getCities()
            dailyQuotes = repo.getDailyQuotes()
        }.onFailure {
            indexError = "Gagal memuat data Al-Qur'an lokal: ${it.message}"
        }
    }

    fun showMessage(msg: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    fun closeReader() {
        openSurahNum = 0
        openSurahAyat = 0
    }

    fun selectQari(id: String) {
        selectedQariId = id
        store.selectedQariId = id
    }

    fun rescheduleIfActive() {
        if (imsakReminderEnabled || alarmModes.values.any { it != PrayerAlertMode.OFF }) {
            PrayerScheduler.rescheduleAll(context)
        }
    }

    fun changeUpdateChannel(ch: UpdateChannel) {
        updateCheckJob?.cancel()
        updateCheckJob = null
        checkingUpdate = false
        updateChannel = ch
        store.updateChannel = ch
        store.dismissedUpdateTag = null
        store.lastUpdateCheckMillis = 0L
        latestFoundUpdate = null
        updateStatus = null
        updateIsError = false
    }

    fun runUpdateCheck(manual: Boolean, channel: UpdateChannel = updateChannel) {
        if (checkingUpdate) return
        checkingUpdate = true
        updateIsError = false
        updateStatus = if (manual) "Memeriksa update (${channel.label})..." else updateStatus
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val result = AppUpdater.checkForUpdates(BuildConfig.VERSION_NAME, channel)
                if (updateCheckJob !== currentJob || channel != latestUpdateChannel) return@launch
                when (result) {
                    is UpdateCheckResult.UpdateFound -> {
                        store.lastUpdateCheckMillis = System.currentTimeMillis()
                        latestFoundUpdate = result.update
                        updateStatus = "Tersedia ${result.update.tagName}"
                        updateIsError = false
                        if (manual || store.dismissedUpdateTag != result.update.tagName) {
                            updateError = null
                            availableUpdate = result.update
                        }
                    }
                    UpdateCheckResult.UpToDate -> {
                        store.lastUpdateCheckMillis = System.currentTimeMillis()
                        latestFoundUpdate = null
                        updateStatus = "Sudah versi terbaru (${channel.label})"
                        updateIsError = false
                        if (manual) showMessage("Versi Anda sudah terbaru.")
                    }
                    is UpdateCheckResult.Failed -> {
                        // Do not stamp lastUpdateCheckMillis on failure so auto-check retries once back online.
                        updateStatus = result.message
                        updateIsError = true
                        if (manual) showMessage(result.message)
                    }
                }
            } finally {
                if (updateCheckJob === currentJob) {
                    checkingUpdate = false
                    updateCheckJob = null
                }
            }
        }
        updateCheckJob = job
        job.start()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, setupCompleted, autoCheckUpdate, updateChannel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && setupCompleted &&
                AppUpdater.shouldAutoCheck(store.lastUpdateCheckMillis, System.currentTimeMillis(), autoCheckUpdate)
            ) {
                runUpdateCheck(manual = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requireController(): MediaController? =
        controller ?: run {
            showMessage("Pemutar audio sedang dimuat. Coba lagi sebentar.")
            null
        }

    fun togglePlayPause(mc: MediaController) {
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun clearPlayback() {
        playJob?.cancel()
        playJob = null
        controller?.let {
            it.stop()
            it.clearMediaItems()
        }
        playback = PlaybackState()
    }

    fun hasQueuedItemMatching(predicate: (String) -> Boolean): Boolean {
        val mc = controller ?: return false
        val activeId = mc.currentMediaItem?.mediaId
        if (activeId != null && predicate(activeId)) return true
        for (i in 0 until mc.mediaItemCount) {
            if (predicate(mc.getMediaItemAt(i).mediaId)) return true
        }
        return false
    }

    fun playMediaItem(
        mediaId: String,
        localFile: File,
        fallbackUrl: () -> String?,
        title: String,
        qariId: String,
        missingMessage: String,
        toggleIfSame: Boolean = true,
    ) {
        val mc = requireController() ?: return
        if (mc.currentMediaItem?.mediaId == mediaId) {
            if (toggleIfSame) togglePlayPause(mc) else mc.play()
            return
        }
        val uri = if (localFile.isFile && localFile.length() > 0L) {
            localFile.toURI().toString()
        } else {
            fallbackUrl() ?: run {
                showMessage(missingMessage)
                return
            }
        }
        val item = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(QariCatalog.byId(qariId).name)
                    .build(),
            )
            .build()
        mc.setMediaItem(item)
        syncRepeatMode(mc, itemCount = 1)
        mc.prepare()
        mc.play()
    }

    fun playOrToggle(surah: SurahSummary, qariId: String, toggleIfSame: Boolean = true) = playMediaItem(
        mediaId = "$qariId:${surah.nomor}",
        localFile = downloader.localFile(qariId, surah.nomor),
        fallbackUrl = { surah.audioFull[qariId] },
        title = surah.namaLatin,
        qariId = qariId,
        missingMessage = "Audio qari tidak tersedia untuk surat ini.",
        toggleIfSame = toggleIfSame,
    )

    fun buildAyahMediaItem(
        surah: SurahSummary,
        ayatNumber: Int,
        qariId: String,
        offlineAyahs: Set<Int>?,
    ): MediaItem? {
        val localFile = downloader.localAyahFile(qariId, surah.nomor, ayatNumber)
        val hasLocal = if (offlineAyahs != null) {
            ayatNumber in offlineAyahs
        } else {
            localFile.isFile && localFile.length() > 0L
        }
        val uri = if (hasLocal) {
            localFile.toURI().toString()
        } else {
            surah.audioFull[qariId]?.let { QariCatalog.ayahAudioUrl(it, surah.nomor, ayatNumber) }
                ?: return null
        }
        return MediaItem.Builder()
            .setMediaId("$qariId:${surah.nomor}:$ayatNumber")
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("${surah.namaLatin} · Ayat $ayatNumber")
                    .setArtist(QariCatalog.byId(qariId).name)
                    .build(),
            )
            .build()
    }

    fun playSurahPlaylist(
        surah: SurahSummary,
        qariId: String,
        startAyat: Int = 1,
        toggleIfSameSurah: Boolean = true,
    ) {
        val mc = requireController() ?: return
        val activeId = mc.currentMediaItem?.mediaId
        if (toggleIfSameSurah && activeId != null &&
            (activeId == "$qariId:${surah.nomor}" || activeId.startsWith("$qariId:${surah.nomor}:"))
        ) {
            togglePlayPause(mc)
            return
        }
        playJob?.cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            val (items, hasFullLocal, offlineAyahCount) = withContext(Dispatchers.IO) {
                val offlineAyahs = downloader.downloadedAyahNumbers(qariId, surah.nomor)
                val fullLocal = downloader.localFile(qariId, surah.nomor)
                val hasFull = fullLocal.isFile && fullLocal.length() > 0L
                val built = (1..surah.jumlahAyat).mapNotNull { ayat ->
                    buildAyahMediaItem(surah, ayat, qariId, offlineAyahs)
                }
                Triple(built, hasFull, offlineAyahs.size)
            }
            if (playJob !== currentJob) return@launch
            val currentMc = controller ?: return@launch
            // Prefer downloaded full MP3 when starting from ayat 1 without a complete offline per-ayah set.
            if (hasFullLocal && offlineAyahCount < surah.jumlahAyat && startAyat == 1) {
                playOrToggle(surah, qariId, toggleIfSame = toggleIfSameSurah)
                return@launch
            }
            if (items.size < surah.jumlahAyat) {
                if (hasFullLocal) {
                    playOrToggle(surah, qariId, toggleIfSame = toggleIfSameSurah)
                    return@launch
                }
                if (items.isEmpty()) {
                    showMessage("Audio ayat tidak tersedia untuk qari ini.")
                    return@launch
                }
            }
            val targetId = "$qariId:${surah.nomor}:$startAyat"
            val startIndex = resolvePlaylistStartIndex(items.map { it.mediaId }, targetId)
            currentMc.setMediaItems(items, startIndex, 0L)
            syncRepeatMode(currentMc, itemCount = items.size)
            currentMc.prepare()
            currentMc.play()
        }
        playJob = job
        job.start()
    }

    fun playOrToggleAyah(surah: SurahSummary, ayatNumber: Int, qariId: String) {
        val mc = requireController() ?: return
        val targetId = "$qariId:${surah.nomor}:$ayatNumber"
        if (mc.currentMediaItem?.mediaId == targetId) {
            togglePlayPause(mc)
            return
        }
        if (audioPlaybackMode == AudioPlaybackMode.AUTO_NEXT || audioPlaybackMode == AudioPlaybackMode.REPEAT_SURAH) {
            playSurahPlaylist(surah, qariId, startAyat = ayatNumber, toggleIfSameSurah = false)
            return
        }
        playJob?.cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            val item = withContext(Dispatchers.IO) {
                buildAyahMediaItem(surah, ayatNumber, qariId, offlineAyahs = null)
            } ?: run {
                if (playJob === currentJob) showMessage("Audio ayat tidak tersedia untuk qari ini.")
                return@launch
            }
            if (playJob !== currentJob) return@launch
            val currentMc = controller ?: return@launch
            currentMc.setMediaItem(item)
            syncRepeatMode(currentMc, itemCount = 1)
            currentMc.prepare()
            currentMc.play()
        }
        playJob = job
        job.start()
    }

    fun startAudioDownload(
        key: String,
        successMessage: String?,
        failurePrefix: String,
        download: suspend ((Float) -> Unit) -> Result<*>,
    ) {
        if (audioJobs.containsKey(key)) return
        downloadProgress[key] = 0f
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val result = download { p ->
                    mainHandler.post {
                        if (audioJobs[key] === currentJob) downloadProgress[key] = p
                    }
                }
                if (audioJobs[key] === currentJob) {
                    result.onSuccess {
                        audioRevision++
                        if (successMessage != null) showMessage(successMessage)
                    }.onFailure { err ->
                        showMessage("$failurePrefix: ${err.message ?: "kesalahan jaringan"}")
                    }
                }
            } finally {
                if (audioJobs[key] === currentJob) {
                    audioJobs.remove(key)
                    downloadProgress.remove(key)
                }
            }
        }
        audioJobs[key] = job
        job.start()
    }

    fun cancelAudioDownload(key: String) {
        val job = audioJobs.remove(key) ?: return
        job.cancel()
        downloadProgress.remove(key)
        showMessage("Unduhan dibatalkan.")
    }

    suspend fun cancelJobsMatching(predicate: (String) -> Boolean) {
        val toCancel = audioJobs.entries.filter { predicate(it.key) }
        toCancel.forEach { (key, job) ->
            audioJobs.remove(key)
            downloadProgress.remove(key)
            job.cancel()
        }
        toCancel.forEach { it.value.join() }
    }

    fun deleteSurahAudio(qariId: String, surah: SurahSummary) {
        val key = "$qariId:${surah.nomor}"
        if (hasQueuedItemMatching { it == key }) clearPlayback()
        scope.launch {
            cancelJobsMatching { it == key }
            val deleted = downloader.deleteSurah(qariId, surah.nomor)
            audioRevision++
            showMessage(
                if (deleted) "Audio full ${surah.namaLatin} dihapus."
                else "Gagal menghapus audio full ${surah.namaLatin}.",
            )
        }
    }

    fun deleteAyahAudio(qariId: String, surah: SurahSummary, ayat: Int) {
        val key = "$qariId:${surah.nomor}:$ayat"
        if (hasQueuedItemMatching { it == key }) clearPlayback()
        scope.launch {
            cancelJobsMatching { it == key }
            val deleted = downloader.deleteAyah(qariId, surah.nomor, ayat)
            audioRevision++
            showMessage(
                if (deleted) "Audio ayat $ayat dihapus."
                else "Gagal menghapus audio ayat $ayat.",
            )
        }
    }

    fun deleteAllAyahsAudio(qariId: String, surah: SurahSummary) {
        val prefix = "$qariId:${surah.nomor}:"
        if (hasQueuedItemMatching { it.startsWith(prefix) }) clearPlayback()
        scope.launch {
            batchJobs.remove("$qariId:${surah.nomor}")?.let {
                batchAyahStatus.remove("$qariId:${surah.nomor}")
                it.cancel()
                it.join()
            }
            cancelJobsMatching { it.startsWith(prefix) }
            val deleted = downloader.deleteSurahAyahs(qariId, surah.nomor)
            audioRevision++
            showMessage(
                if (deleted) "Audio per ayat ${surah.namaLatin} dihapus."
                else "Gagal menghapus audio per ayat ${surah.namaLatin}.",
            )
        }
    }

    fun deleteQariAudio(qariId: String) {
        val prefix = "$qariId:"
        if (hasQueuedItemMatching { it.startsWith(prefix) }) clearPlayback()
        scope.launch {
            val matchingBatches = batchJobs.entries.filter { it.key.startsWith(prefix) }
            matchingBatches.forEach { (key, job) ->
                batchJobs.remove(key)
                batchAyahStatus.remove(key)
                job.cancel()
            }
            matchingBatches.forEach { it.value.join() }
            cancelJobsMatching { it.startsWith(prefix) }
            val deleted = downloader.deleteQari(qariId)
            audioRevision++
            val name = QariCatalog.byId(qariId).name
            showMessage(if (deleted) "Audio $name dihapus." else "Gagal menghapus audio $name.")
        }
    }

    fun downloadAyah(surah: SurahSummary, ayatNumber: Int, qariId: String) {
        val url = surah.audioFull[qariId]?.let { QariCatalog.ayahAudioUrl(it, surah.nomor, ayatNumber) } ?: run {
            showMessage("Tautan audio ayat tidak tersedia.")
            return
        }
        startAudioDownload(
            key = "$qariId:${surah.nomor}:$ayatNumber",
            successMessage = null,
            failurePrefix = "Unduhan ayat $ayatNumber gagal",
        ) { onProgress -> downloader.downloadAyah(qariId, surah.nomor, ayatNumber, url, onProgress) }
    }

    fun toggleBatchAyahs(surah: SurahSummary, qariId: String) {
        val key = "$qariId:${surah.nomor}"
        val active = batchJobs.remove(key)
        if (active != null) {
            active.cancel()
            batchAyahStatus.remove(key)
            showMessage("Unduhan per ayat dibatalkan.")
            return
        }
        val fullUrl = surah.audioFull[qariId] ?: run {
            showMessage("Tautan audio surat tidak tersedia.")
            return
        }
        val total = surah.jumlahAyat
        batchAyahStatus[key] = 0 to total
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
                if (batchJobs[key] === currentJob) batchAyahStatus[key] = done to total
                for (ayat in 1..total) {
                    if (ayat in offlineAyahs) continue
                    val url = QariCatalog.ayahAudioUrl(fullUrl, surah.nomor, ayat) ?: continue
                    val res = downloader.downloadAyah(qariId, surah.nomor, ayat, url) {}
                    if (res.isSuccess) {
                        offlineAyahs.add(ayat)
                        done++
                        consecutiveFailed = 0
                        if (done % 10 == 0) audioRevision++
                        if (batchJobs[key] === currentJob) batchAyahStatus[key] = done to total
                    } else {
                        failed++
                        consecutiveFailed++
                        if (consecutiveFailed >= 3) {
                            abortedOffline = true
                            break
                        }
                    }
                }
                showMessage(
                    when {
                        abortedOffline -> "Berhenti setelah 3 kali gagal berturut-turut. Periksa koneksi."
                        failed == 0 -> "Semua ayat ${surah.namaLatin} siap offline."
                        else -> "$done/$total ayat terunduh, $failed gagal."
                    },
                )
            } finally {
                audioRevision++
                if (batchJobs[key] === currentJob) {
                    batchJobs.remove(key)
                    batchAyahStatus.remove(key)
                }
            }
        }
        batchJobs[key] = job
        job.start()
    }

    fun downloadSurah(surah: SurahSummary, qariId: String) {
        val url = surah.audioFull[qariId] ?: run {
            showMessage("Tautan audio surat tidak tersedia.")
            return
        }
        startAudioDownload(
            key = "$qariId:${surah.nomor}",
            successMessage = "${surah.namaLatin} siap diputar offline.",
            failurePrefix = "Unduhan gagal",
        ) { onProgress -> downloader.download(qariId, surah.nomor, url, onProgress) }
    }

    fun downloadMuazin(muazin: MuazinInfo) {
        val url = muazin.downloadUrl ?: return
        if (muazinJobs.containsKey(muazin.id)) return
        muazinProgress[muazin.id] = 0f
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val target = MuazinCatalog.localFile(context, muazin.id)
                val res = downloader.downloadToTarget(target, url) { p ->
                    mainHandler.post {
                        if (muazinJobs[muazin.id] === currentJob) muazinProgress[muazin.id] = p
                    }
                }
                if (muazinJobs[muazin.id] === currentJob) {
                    res.onSuccess {
                        muazinRev++
                        selectedRegularMuazinId = muazin.id
                        store.selectedRegularMuazinId = muazin.id
                        showMessage("${muazin.name} siap digunakan.")
                    }.onFailure { err ->
                        showMessage("Unduhan gagal: ${err.message ?: "kesalahan jaringan"}")
                    }
                }
            } finally {
                if (muazinJobs[muazin.id] === currentJob) {
                    muazinJobs.remove(muazin.id)
                    muazinProgress.remove(muazin.id)
                }
            }
        }
        muazinJobs[muazin.id] = job
        job.start()
    }

    fun cancelMuazinDownload(muazin: MuazinInfo) {
        val job = muazinJobs.remove(muazin.id) ?: return
        muazinProgress.remove(muazin.id)
        scope.launch {
            job.cancel()
            job.join()
            withContext(Dispatchers.IO) { MuazinCatalog.deleteDownloaded(context, muazin.id) }
            showMessage("Unduhan ${muazin.name} dibatalkan.")
        }
    }

    fun deleteMuazin(muazin: MuazinInfo) {
        scope.launch {
            muazinJobs.remove(muazin.id)?.let {
                muazinProgress.remove(muazin.id)
                it.cancel()
                it.join()
            }
            if (selectedRegularMuazinId == muazin.id) {
                selectedRegularMuazinId = MuazinCatalog.DEFAULT_REGULAR_ID
                store.selectedRegularMuazinId = MuazinCatalog.DEFAULT_REGULAR_ID
            }
            val deleted = withContext(Dispatchers.IO) { MuazinCatalog.deleteDownloaded(context, muazin.id) }
            muazinRev++
            showMessage(
                if (deleted) "Rekaman ${muazin.name} dihapus."
                else "Gagal menghapus rekaman ${muazin.name}.",
            )
        }
    }

    fun updateLocation(newLoc: SavedLocation) {
        savedLocation = newLoc
        store.savedLocation = newLoc
        rescheduleIfActive()
        PrayerWidgetProvider.updateAll(context)
    }

    fun selectCity(city: CityPreset) {
        updateLocation(
            SavedLocation(
                label = "${city.name}, ${city.province}",
                lat = city.lat,
                lon = city.lon,
                tz = city.tz,
                isGps = false,
            ),
        )
    }

    fun fetchGpsLocation(onDone: (Boolean) -> Unit) {
        if (gpsJob?.isActive == true) {
            onDone(false)
            return
        }
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            onDone(false)
            return
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext[Job]
            try {
                val loc = resolveSingleLocation(context)
                if (loc != null) {
                    val label = String.format(Locale.ROOT, "GPS (%.3f, %.3f)", loc.latitude, loc.longitude)
                    updateLocation(
                        SavedLocation(
                            label = label,
                            lat = loc.latitude,
                            lon = loc.longitude,
                            tz = ZoneId.systemDefault().id,
                            isGps = true,
                        ),
                    )
                    showMessage("Lokasi diperbarui lewat GPS.")
                    onDone(true)
                } else {
                    showMessage("Lokasi GPS tidak tersedia. Pilih kota manual.")
                    onDone(false)
                }
            } finally {
                if (gpsJob === currentJob) gpsJob = null
            }
        }
        gpsJob = job
        job.start()
    }

    val currentSurahTarget = openSurah
    val showFloatingBar = setupCompleted && currentSurahTarget == null && openSettingsSection == null
    val screenKey = when {
        !setupCompleted -> "wizard"
        currentSurahTarget != null -> "reader:${currentSurahTarget.first}:${currentSurahTarget.second ?: 0}"
        else -> "main"
    }
    val isMainScreen = screenKey == "main"
    val pagerState = rememberPagerState(initialPage = activeTab.ordinal) { AppTab.entries.size }
    val haptics = LocalHapticFeedback.current
    var wasMainScreen by remember { mutableStateOf(isMainScreen) }
    var programmaticScrollCount by remember { mutableIntStateOf(0) }
    var previewTab by remember { mutableStateOf<AppTab?>(null) }

    LaunchedEffect(pagerState) {
        snapshotFlow {
            // Follow currentPage live during user swipes without mutating activeTab or firing haptics mid-gesture.
            if (pagerState.isScrollInProgress && programmaticScrollCount == 0) {
                pagerState.currentPage
            } else {
                null
            }
        }
            .distinctUntilChanged()
            .collect { page ->
                previewTab = page?.let { AppTab.entries.getOrNull(it) }
            }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow {
            if (!pagerState.isScrollInProgress && programmaticScrollCount == 0) {
                pagerState.settledPage
            } else {
                null
            }
        }
            .distinctUntilChanged()
            .collect { settled ->
                val target = settled?.let { AppTab.entries.getOrNull(it) } ?: return@collect
                if (target.name != activeTabName) {
                    openSettingsSectionName = null
                    activeTabName = target.name
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
    }

    LaunchedEffect(activeTab, isMainScreen, tabTapSeq) {
        val explicitTap = tabTapSeq > 0
        if (isMainScreen && pagerState.currentPage != activeTab.ordinal &&
            (explicitTap || !pagerState.isScrollInProgress || programmaticScrollCount > 0 || !wasMainScreen)
        ) {
            programmaticScrollCount++
            try {
                // Snap immediately when returning from reader (e.g. opened from Simpan) so exit animation cannot strand pager.
                if (!wasMainScreen) {
                    pagerState.scrollToPage(activeTab.ordinal)
                } else {
                    pagerState.animateScrollToPage(activeTab.ordinal)
                }
            } finally {
                programmaticScrollCount--
            }
        }
        wasMainScreen = isMainScreen
    }

    BackHandler(enabled = setupCompleted && (currentSurahTarget != null || openSettingsSection != null || activeTab != AppTab.QURAN)) {
        when {
            openSurah != null -> closeReader()
            openSettingsSection != null -> openSettingsSectionName = null
            activeTab != AppTab.QURAN -> activeTabName = AppTab.QURAN.name
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.padding(bottom = if (showFloatingBar) floatingBarBottomSpace() else 0.dp),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = padding.calculateTopPadding(),
                    bottom = if (showFloatingBar) 0.dp else padding.calculateBottomPadding(),
                ),
        ) {
            AnimatedContent(
                targetState = screenKey,
                transitionSpec = {
                    val toReader = targetState.startsWith("reader:")
                    val fromReader = initialState.startsWith("reader:")
                    when {
                        toReader -> (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(240)) { -it / 5 } + fadeOut(tween(180)))
                        fromReader -> (slideInHorizontally(tween(260)) { -it / 5 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(180)))
                        else -> fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                    }
                },
                label = "rootScreenTransition",
            ) { key ->
                when {
                    key == "wizard" -> SetupWizardScreen(
                        themeMode = themeMode,
                        dynamicColorEnabled = dynamicColorEnabled,
                        updateChannel = updateChannel,
                        location = savedLocation,
                        cities = cities,
                        alarmModes = alarmModes,
                        alFatihah = surahIndex.firstOrNull { it.nomor == 1 },
                        selectedQariId = selectedQariId,
                        selectedRegularMuazinId = selectedRegularMuazinId,
                        selectedFajrMuazinId = selectedFajrMuazinId,
                        downloader = downloader,
                        audioRevision = audioRevision,
                        playback = playback,
                        downloadProgress = downloadProgress["$selectedQariId:1"],
                        onThemeChange = onThemeChange,
                        onDynamicColorChange = onDynamicColorChange,
                        onUpdateChannelChange = ::changeUpdateChannel,
                        onSelectCity = ::selectCity,
                        onRequestGps = { onDone -> fetchGpsLocation(onDone) },
                        onSetAllAlarms = { enabled ->
                            val updated = store.setAllAlarmModes(
                                if (enabled) PrayerAlertMode.ADZAN else PrayerAlertMode.OFF,
                            )
                            alarmModes = updated
                            PrayerScheduler.rescheduleAll(context)
                        },
                        onSelectQari = ::selectQari,
                        onPlayTestQuran = { s -> playOrToggle(s, selectedQariId) },
                        onDownloadTestQuran = { s -> downloadSurah(s, selectedQariId) },
                        onCancelTestQuranDownload = { s -> cancelAudioDownload("$selectedQariId:${s.nomor}") },
                        onFinish = {
                            store.setupCompleted = true
                            setupCompleted = true
                            rescheduleIfActive()
                        },
                        onMessage = ::showMessage,
                    )

                    key.startsWith("reader:") -> {
                        val parts = key.split(":")
                        val surahNum = parts.getOrNull(1)?.toIntOrNull() ?: 1
                        val initAyat = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it > 0 }
                        val summary = surahIndex.firstOrNull { it.nomor == surahNum }
                        SurahReaderScreen(
                            surahNumber = surahNum,
                            initialAyat = initAyat,
                            summary = summary,
                            repo = repo,
                            downloader = downloader,
                            audioRevision = audioRevision,
                            selectedQariId = selectedQariId,
                            fontSize = fontSizePreset,
                            showLatin = showLatin,
                            showTranslation = showTranslation,
                            keepScreenOn = keepScreenOnReading,
                            fullReadMode = fullReadMode,
                            audioPlaybackMode = audioPlaybackMode,
                            lastRead = lastRead,
                            bookmarks = bookmarks,
                            playback = playback,
                            downloadProgress = downloadProgress["$selectedQariId:$surahNum"],
                            ayahDownloadProgress = downloadProgress,
                            batchAyahStatus = batchAyahStatus["$selectedQariId:$surahNum"],
                            onBack = ::closeReader,
                            onSelectQari = ::selectQari,
                            onToggleFullReadMode = {
                                val next = !fullReadMode
                                fullReadMode = next
                                store.fullReadMode = next
                            },
                            onCycleAudioPlaybackMode = {
                                val modes = AudioPlaybackMode.entries
                                val next = modes[(audioPlaybackMode.ordinal + 1) % modes.size]
                                audioPlaybackMode = next
                                store.audioPlaybackMode = next
                                showMessage("Mode putar: ${next.label}")
                            },
                            onPlayToggle = { s -> playSurahPlaylist(s, selectedQariId, startAyat = 1) },
                            onPlayFromAyat = { s, a ->
                                playSurahPlaylist(s, selectedQariId, startAyat = a, toggleIfSameSurah = false)
                            },
                            onDownload = { s -> downloadSurah(s, selectedQariId) },
                            onCancelDownload = { s -> cancelAudioDownload("$selectedQariId:${s.nomor}") },
                            onDeleteAudio = { s -> deleteSurahAudio(selectedQariId, s) },
                            onPlayAyahToggle = { s, a -> playOrToggleAyah(s, a, selectedQariId) },
                            onDownloadAyah = { s, a -> downloadAyah(s, a, selectedQariId) },
                            onCancelAyahDownload = { s, a -> cancelAudioDownload("$selectedQariId:${s.nomor}:$a") },
                            onDeleteAyah = { s, a -> deleteAyahAudio(selectedQariId, s, a) },
                            onToggleBatchAyahs = { s -> toggleBatchAyahs(s, selectedQariId) },
                            onDeleteAllAyahs = { s -> deleteAllAyahsAudio(selectedQariId, s) },
                            onToggleBookmark = { entry ->
                                val existed = bookmarks.any { it.surah == entry.surah && it.ayat == entry.ayat }
                                bookmarks = store.toggleBookmark(entry)
                                showMessage(if (existed) "Bookmark dihapus." else "Ayat disimpan ke bookmark.")
                            },
                            onMarkLastRead = { surah, ayat ->
                                lastRead = surah to ayat
                                store.lastRead = surah to ayat
                            },
                            onMessage = ::showMessage,
                        )
                    }

                    else -> HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = openSettingsSection == null,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        when (AppTab.entries[page]) {
                            AppTab.QURAN -> SurahListScreen(
                                surahs = surahIndex,
                                dailyQuotes = dailyQuotes,
                                error = indexError,
                                lastRead = lastRead,
                                repo = repo,
                                downloader = downloader,
                                selectedQariId = selectedQariId,
                                audioRevision = audioRevision,
                                onOpenSurah = { num, ayat ->
                                    openSurahNum = num
                                    openSurahAyat = ayat ?: 0
                                },
                            )

                            AppTab.PRAYER -> PrayerScreen(
                                location = savedLocation,
                                cities = cities,
                                alarmModes = alarmModes,
                                offsetMinutes = prayerOffsetMinutes,
                                imsakReminderEnabled = imsakReminderEnabled,
                                usingCustomRegularMuazin = selectedRegularMuazinId != MuazinCatalog.DEFAULT_REGULAR_ID,
                                isActive = pagerState.settledPage == AppTab.PRAYER.ordinal &&
                                    currentSurahTarget == null &&
                                    openSettingsSection == null,
                                onSelectCity = ::selectCity,
                                onRequestGps = { onDone -> fetchGpsLocation(onDone) },
                                onSetAlarmMode = { slot, mode ->
                                    alarmModes = store.setAlarmMode(slot, mode)
                                    PrayerScheduler.rescheduleAll(context)
                                },
                                onOffsetMinutesChange = { offset ->
                                    val clamped = offset.coerceIn(
                                        id.mushafku.prayer.PrayerCalculator.MIN_OFFSET_MIN,
                                        id.mushafku.prayer.PrayerCalculator.MAX_OFFSET_MIN,
                                    )
                                    prayerOffsetMinutes = clamped
                                    store.prayerOffsetMinutes = clamped
                                    PrayerScheduler.rescheduleAll(context)
                                    PrayerWidgetProvider.updateAll(context)
                                },
                                onImsakReminderChange = { enabled ->
                                    imsakReminderEnabled = enabled
                                    store.imsakReminderEnabled = enabled
                                    PrayerScheduler.rescheduleAll(context)
                                    showMessage(if (enabled) "Pengingat Imsak aktif." else "Pengingat Imsak dimatikan.")
                                },
                                onMessage = ::showMessage,
                            )

                            AppTab.QIBLA -> QiblaScreen(
                                location = savedLocation,
                                isActive = pagerState.settledPage == AppTab.QIBLA.ordinal &&
                                    currentSurahTarget == null &&
                                    openSettingsSection == null,
                            )

                            AppTab.SAVED -> BookmarksScreen(
                                bookmarks = bookmarks,
                                downloader = downloader,
                                selectedQariId = selectedQariId,
                                audioRevision = audioRevision,
                                onOpenBookmark = { bm ->
                                    activeTabName = AppTab.QURAN.name
                                    openSurahNum = bm.surah
                                    openSurahAyat = bm.ayat
                                },
                                onRemoveBookmark = { bm ->
                                    bookmarks = store.removeBookmark(bm.surah, bm.ayat)
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        val res = snackbar.showSnackbar(
                                            message = "Bookmark ${bm.surahName} ayat ${bm.ayat} dihapus.",
                                            actionLabel = "Urungkan",
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            bookmarks = store.addBookmark(bm)
                                        }
                                    }
                                },
                                onDeleteQariAudio = { qariId -> deleteQariAudio(qariId) },
                                onBrowseSurahs = {
                                    tabTapSeq++
                                    activeTabName = AppTab.QURAN.name
                                },
                                listState = bookmarksListState,
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                section = openSettingsSection,
                                onOpenSection = { openSettingsSectionName = it?.name },
                                themeMode = themeMode,
                                dynamicColorEnabled = dynamicColorEnabled,
                                fontSizePreset = fontSizePreset,
                                showLatin = showLatin,
                                showTranslation = showTranslation,
                                keepScreenOnReading = keepScreenOnReading,
                                selectedQariId = selectedQariId,
                                selectedRegularMuazinId = selectedRegularMuazinId,
                                selectedFajrMuazinId = selectedFajrMuazinId,
                                downloader = downloader,
                                audioRevision = audioRevision,
                                muazinRev = muazinRev,
                                muazinProgress = muazinProgress,
                                alFatihah = surahIndex.firstOrNull { it.nomor == 1 },
                                playback = playback,
                                testQuranDownloadProgress = downloadProgress["$selectedQariId:1"],
                                updateChannel = updateChannel,
                                autoCheckUpdate = autoCheckUpdate,
                                checkingUpdate = checkingUpdate,
                                updateStatus = updateStatus,
                                updateIsError = updateIsError,
                                latestFoundUpdate = latestFoundUpdate,
                                onShowPendingUpdate = {
                                    latestFoundUpdate?.let {
                                        updateError = null
                                        availableUpdate = it
                                    }
                                },
                                onThemeChange = onThemeChange,
                                onDynamicColorChange = onDynamicColorChange,
                                onFontSizeChange = { preset ->
                                    fontSizePreset = preset
                                    store.fontSizePreset = preset
                                },
                                onShowLatinChange = { enabled ->
                                    showLatin = enabled
                                    store.showLatin = enabled
                                },
                                onShowTranslationChange = { enabled ->
                                    showTranslation = enabled
                                    store.showTranslation = enabled
                                },
                                onKeepScreenOnChange = { enabled ->
                                    keepScreenOnReading = enabled
                                    store.keepScreenOnReading = enabled
                                },
                                onSelectQari = ::selectQari,
                                onSelectRegularMuazin = { id ->
                                    selectedRegularMuazinId = id
                                    store.selectedRegularMuazinId = id
                                },
                                onSelectFajrMuazin = { id ->
                                    selectedFajrMuazinId = id
                                    store.selectedFajrMuazinId = id
                                },
                                onDownloadMuazin = ::downloadMuazin,
                                onCancelMuazinDownload = ::cancelMuazinDownload,
                                onDeleteMuazin = ::deleteMuazin,
                                onPlayTestQuran = { s -> playOrToggle(s, selectedQariId) },
                                onDownloadTestQuran = { s -> downloadSurah(s, selectedQariId) },
                                onCancelTestQuranDownload = { s -> cancelAudioDownload("$selectedQariId:${s.nomor}") },
                                onUpdateChannelChange = ::changeUpdateChannel,
                                onAutoCheckUpdateChange = { enabled ->
                                    autoCheckUpdate = enabled
                                    store.autoCheckUpdate = enabled
                                },
                                onCheckUpdateNow = { runUpdateCheck(manual = true) },
                                onMessage = ::showMessage,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showFloatingBar,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(160)),
            ) {
                FloatingPillNavBar(
                    activeTab = previewTab ?: activeTab,
                    onSelectTab = {
                        openSettingsSectionName = null
                        tabTapSeq++
                        activeTabName = it.name
                    },
                )
            }
        }
    }

    val pendingUpdate = availableUpdate
    if (pendingUpdate != null && !isIntroVisible) {
        val dlProgress = updateDownloadProgress
        val channelLabel = if (pendingUpdate.isPrerelease) "CI" else "Stabil"
        AlertDialog(
            onDismissRequest = {
                if (dlProgress == null) {
                    store.dismissedUpdateTag = pendingUpdate.tagName
                    availableUpdate = null
                }
            },
            title = { Text("Update ${pendingUpdate.tagName} ($channelLabel)") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Versi terpasang: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pendingUpdate.notes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(pendingUpdate.notes, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (pendingUpdate.apkSize > 0L) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Ukuran APK: ${AudioDownloader.formatBytes(pendingUpdate.apkSize)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (dlProgress != null) {
                        Spacer(Modifier.height(12.dp))
                        if (dlProgress < 0f) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Mengunduh dan memeriksa SHA-256...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { dlProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Mengunduh dan memeriksa SHA-256 (${(dlProgress * 100).toInt()}%)...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    updateError?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (dlProgress != null) {
                            updateDownloadJob?.cancel()
                            updateDownloadJob = null
                            updateDownloadProgress = null
                            showMessage("Unduhan update dibatalkan.")
                        } else {
                            store.dismissedUpdateTag = pendingUpdate.tagName
                            availableUpdate = null
                        }
                    },
                ) {
                    Text(if (dlProgress != null) "Batal" else "Nanti")
                }
            },
            confirmButton = {
                TextButton(
                    enabled = dlProgress == null,
                    onClick = {
                        if (!canInstallApk(context)) {
                            promptInstallUnknownApps(context, ::showMessage)
                            return@TextButton
                        }
                        updateError = null
                        updateDownloadProgress = 0f
                        val job = scope.launch(start = CoroutineStart.LAZY) {
                            val currentJob = coroutineContext[Job]
                            try {
                                val res = AppUpdater.downloadAndVerifyApk(context, pendingUpdate) { p ->
                                    mainHandler.post {
                                        if (updateDownloadJob === currentJob && updateDownloadProgress != null) {
                                            updateDownloadProgress = p
                                        }
                                    }
                                }
                                if (updateDownloadJob === currentJob) {
                                    updateDownloadProgress = null
                                    res.onSuccess { apkFile ->
                                        if (launchApkInstaller(context, apkFile, ::showMessage)) {
                                            availableUpdate = null
                                        }
                                    }.onFailure { err ->
                                        updateError = err.message ?: "Gagal mengunduh update"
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
                    },
                ) {
                    Text("Unduh & Pasang")
                }
            },
        )
    }
}

internal fun resolvePlaylistStartIndex(mediaIds: List<String>, targetId: String): Int =
    mediaIds.indexOfFirst { it == targetId }.coerceAtLeast(0)

internal fun resolveRepeatMode(mode: AudioPlaybackMode, itemCount: Int): Int =
    when (mode) {
        AudioPlaybackMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
        AudioPlaybackMode.REPEAT_SURAH -> if (itemCount > 1) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_ONE
        AudioPlaybackMode.SINGLE, AudioPlaybackMode.AUTO_NEXT -> Player.REPEAT_MODE_OFF
    }

internal fun nextPlaybackTarget(mediaId: String?, surahCounts: Map<Int, Int>): Pair<Int, Int?>? {
    val parts = mediaId?.split(":") ?: return null
    val surah = parts.getOrNull(1)?.toIntOrNull() ?: return null
    if (parts.size == 3) {
        val ayat = parts[2].toIntOrNull() ?: return null
        val maxAyat = surahCounts[surah] ?: return null
        return when {
            ayat < maxAyat -> surah to (ayat + 1)
            surah < 114 -> (surah + 1) to 1
            else -> null
        }
    }
    if (parts.size == 2) {
        return if (surah < 114) (surah + 1) to null else null
    }
    return null
}
