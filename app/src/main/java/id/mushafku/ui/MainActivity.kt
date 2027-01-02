package id.mushafku.ui

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.DragInteraction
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import id.mushafku.data.AppRuntime
import id.mushafku.data.AppServices
import id.mushafku.data.AudioDownloader
import id.mushafku.data.AudioPlaybackMode
import id.mushafku.data.CityPreset
import id.mushafku.data.DailyQuote
import id.mushafku.data.FontSizePreset
import id.mushafku.data.NavBarStyle
import id.mushafku.data.QariCatalog
import id.mushafku.data.QuranRepository
import id.mushafku.data.SavedLocation
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.data.UpdateCheckReceiver
import id.mushafku.data.UserStore
import id.mushafku.prayer.AdzanService
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.ui.theme.MushafkuTheme
import kotlinx.coroutines.CancellationException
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

private data class MiniPlayerInfo(
    val qariId: String,
    val surah: Int,
    val ayat: Int?,
    val title: String,
    val subtitle: String,
)

class MainActivity : ComponentActivity() {
    private val openUpdateTick = mutableIntStateOf(0)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenUpdateIntent(intent)
    }

    private fun consumeOpenUpdateIntent(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(UpdateCheckReceiver.EXTRA_OPEN_UPDATE, false) == true) {
            intent.removeExtra(UpdateCheckReceiver.EXTRA_OPEN_UPDATE)
            openUpdateTick.intValue++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Keep navigation bar transparent behind the floating pill bar (same approach as KernelSU-Next).
            window.isNavigationBarContrastEnforced = false
        }
        AdzanService.ensureChannel(this)
        UpdateCheckReceiver.ensureChannel(this)
        consumeOpenUpdateIntent(intent)
        setContent {
            val context = LocalContext.current
            val store = remember(context) { AppServices.store(context) }
            val repo = remember(context) { AppServices.repo(context) }
            val downloader = remember(context) { AppServices.downloader(context) }
            val runtime = remember(context) { AppServices.runtime(context) }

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
                            runtime = runtime,
                            themeMode = themeMode,
                            dynamicColorEnabled = dynamicColor,
                            isIntroVisible = showIntro,
                            openUpdateTick = openUpdateTick.intValue,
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
    runtime: AppRuntime,
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    isIntroVisible: Boolean,
    openUpdateTick: Int,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val bookmarksListState = rememberLazyListState()

    var activeTabName by rememberSaveable { mutableStateOf(AppTab.QURAN.name) }
    val activeTab = AppTab.entries.firstOrNull { it.name == activeTabName } ?: AppTab.QURAN
    var returnTabName by rememberSaveable { mutableStateOf<String?>(null) }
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
    var citiesError by remember { mutableStateOf<String?>(null) }

    var selectedQariId by remember { mutableStateOf(store.selectedQariId) }
    val selectedRegularMuazinId by runtime.selectedRegularMuazinId.collectAsState()
    var selectedFajrMuazinId by remember { mutableStateOf(store.selectedFajrMuazinId) }
    var bookmarks by remember { mutableStateOf(store.getBookmarks()) }
    var lastRead by remember { mutableStateOf(store.lastRead) }
    var savedLocation by remember { mutableStateOf(store.savedLocation) }
    var alarmModes by remember { mutableStateOf(store.getAlarmModes()) }
    var prayerOffsetMinutes by remember { mutableIntStateOf(store.prayerOffsetMinutes) }
    var imsakReminderEnabled by remember { mutableStateOf(store.imsakReminderEnabled) }
    val audioRevision by runtime.audioRevision.collectAsState()
    val muazinRev by runtime.muazinRev.collectAsState()
    val downloadProgress by runtime.downloadProgress.collectAsState()
    val muazinProgress by runtime.muazinProgress.collectAsState()
    val batchAyahStatus by runtime.batchAyahStatus.collectAsState()

    var updateChannel by remember { mutableStateOf(store.updateChannel) }
    var autoCheckUpdate by remember { mutableStateOf(store.autoCheckUpdate) }
    val checkingUpdate by runtime.checkingUpdate.collectAsState()
    val updateStatus by runtime.updateStatus.collectAsState()
    val updateIsError by runtime.updateIsError.collectAsState()
    val latestFoundUpdate by runtime.latestFoundUpdate.collectAsState()
    val availableUpdate by runtime.availableUpdate.collectAsState()
    val updateDownloadProgress by runtime.updateDownloadProgress.collectAsState()
    val updateError by runtime.updateError.collectAsState()
    val readyUpdateApk by runtime.readyUpdateApk.collectAsState()
    val fcmActive by runtime.fcmActive.collectAsState()
    var playJob by remember { mutableStateOf<Job?>(null) }
    var gpsJob by remember { mutableStateOf<Job?>(null) }
    var setupCompleted by remember { mutableStateOf(store.setupCompleted) }
    var fontSizePreset by remember { mutableStateOf(store.fontSizePreset) }
    var showLatin by remember { mutableStateOf(store.showLatin) }
    var showTranslation by remember { mutableStateOf(store.showTranslation) }
    var keepScreenOnReading by remember { mutableStateOf(store.keepScreenOnReading) }
    var fullReadMode by remember { mutableStateOf(store.fullReadMode) }
    var audioPlaybackMode by remember { mutableStateOf(store.audioPlaybackMode) }
    var navBarStyle by remember { mutableStateOf(store.navBarStyle) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var playback by remember { mutableStateOf(PlaybackState()) }
    val latestOpenSurahNum by rememberUpdatedState(openSurahNum)
    val latestUpdateChannel by rememberUpdatedState(updateChannel)
    val latestAudioPlaybackMode by rememberUpdatedState(audioPlaybackMode)

    fun showMessage(msg: String) {
        runtime.emitMessage(msg)
    }

    LaunchedEffect(runtime) {
        runtime.messages.collect { msg ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    LaunchedEffect(readyUpdateApk) {
        val apk = readyUpdateApk ?: return@LaunchedEffect
        launchApkInstaller(context, apk, ::showMessage)
        runtime.consumeReadyUpdateApk()
    }

    LaunchedEffect(setupCompleted, autoCheckUpdate, updateChannel) {
        UpdateCheckReceiver.schedule(context, setupCompleted && autoCheckUpdate)
        runtime.syncPushRegistration()
    }

    var handledOpenUpdateTick by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(openUpdateTick) {
        if (openUpdateTick > handledOpenUpdateTick) {
            handledOpenUpdateTick = openUpdateTick
            UpdateCheckReceiver.cancelNotification(context)
            val expectedTag = store.notifiedUpdateTag
            val cached = latestFoundUpdate
            if (cached != null && (expectedTag == null || cached.tagName == expectedTag)) {
                runtime.showPendingUpdateDialog()
            } else {
                runtime.checkForUpdates(BuildConfig.VERSION_NAME, latestUpdateChannel, manual = true)
            }
        }
    }

    fun syncRepeatMode(
        mc: MediaController,
        mode: AudioPlaybackMode = latestAudioPlaybackMode,
        itemCount: Int = mc.mediaItemCount,
    ) {
        mc.repeatMode = resolveRepeatMode(mode, itemCount)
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
                                        showMessage("Memutar audio full offline (tanpa highlight per ayat).")
                                    } else {
                                        playback = playback.copy(isPlaying = false, isBuffering = false)
                                        showMessage("Gagal memutar audio. Periksa koneksi atau unduh untuk offline.")
                                    }
                                }
                            } else {
                                playback = playback.copy(isPlaying = false, isBuffering = false)
                                showMessage("Gagal memutar audio. Periksa koneksi atau unduh untuk offline.")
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
                // Reset preference when its downloaded MP3 is missing on disk.
                MuazinCatalog.DEFAULT_REGULAR_ID
            }
        }
        if (validMuazin != selectedRegularMuazinId) {
            runtime.setSelectedRegularMuazinId(validMuazin)
        }
        try {
            surahIndex = repo.getIndex()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            indexError = "Gagal memuat data Al-Qur'an lokal: ${e.message}"
        }
        try {
            cities = repo.getCities()
            citiesError = null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            citiesError = "Gagal memuat daftar kota lokal: ${e.message}"
        }
        try {
            dailyQuotes = repo.getDailyQuotes()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            dailyQuotes = emptyList()
        }
    }

    fun closeReader() {
        openSurahNum = 0
        openSurahAyat = 0
        returnTabName?.let {
            activeTabName = it
            returnTabName = null
        }
    }

    fun selectQari(id: String) {
        selectedQariId = id
        store.selectedQariId = id
    }

    fun rescheduleIfActive() {
        if (imsakReminderEnabled || alarmModes.values.any { it != PrayerAlertMode.OFF }) {
            runtime.rescheduleAndRefreshWidget(reschedule = true, updateWidget = false)
        }
    }

    fun changeUpdateChannel(ch: UpdateChannel) {
        updateChannel = ch
        runtime.changeUpdateChannel(ch)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, setupCompleted, autoCheckUpdate, updateChannel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && setupCompleted) {
                runtime.maybeAutoCheckUpdate(BuildConfig.VERSION_NAME, latestUpdateChannel, autoCheckUpdate)
                val needsPushRetry = (autoCheckUpdate && !runtime.fcmActive.value) ||
                    (!autoCheckUpdate && store.subscribedFcmTopics.isNotEmpty())
                if (needsPushRetry) {
                    runtime.syncPushRegistration()
                }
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
        playJob?.cancel()
        playJob = null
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
        autoPlay: Boolean = true,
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
            syncRepeatMode(currentMc, mode = latestAudioPlaybackMode, itemCount = items.size)
            currentMc.prepare()
            if (autoPlay) currentMc.play()
        }
        playJob = job
        job.start()
    }

    LaunchedEffect(controller, audioPlaybackMode) {
        val mc = controller ?: return@LaunchedEffect
        if (audioPlaybackMode == AudioPlaybackMode.REPEAT_SURAH && mc.mediaItemCount == 1) {
            val parts = mc.currentMediaItem?.mediaId?.split(":")
            val qari = parts?.getOrNull(0)
            val surahNum = parts?.getOrNull(1)?.toIntOrNull()
            val ayat = parts?.getOrNull(2)?.toIntOrNull()
            val surah = surahNum?.let { n -> surahIndex.firstOrNull { it.nomor == n } }
            if (parts?.size == 3 && qari != null && surah != null && ayat != null) {
                playSurahPlaylist(surah, qari, startAyat = ayat, toggleIfSameSurah = false, autoPlay = mc.playWhenReady)
                return@LaunchedEffect
            }
        }
        syncRepeatMode(mc, audioPlaybackMode)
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

    fun deleteSurahAudio(qariId: String, surah: SurahSummary) {
        val key = "$qariId:${surah.nomor}"
        if (hasQueuedItemMatching { it == key }) clearPlayback()
        runtime.deleteSurahAudio(qariId, surah)
    }

    fun deleteAyahAudio(qariId: String, surah: SurahSummary, ayat: Int) {
        val key = "$qariId:${surah.nomor}:$ayat"
        if (hasQueuedItemMatching { it == key }) clearPlayback()
        runtime.deleteAyahAudio(qariId, surah, ayat)
    }

    fun deleteAllAyahsAudio(qariId: String, surah: SurahSummary) {
        val prefix = "$qariId:${surah.nomor}:"
        if (hasQueuedItemMatching { it.startsWith(prefix) }) clearPlayback()
        runtime.deleteAllAyahsAudio(qariId, surah)
    }

    fun deleteQariAudio(qariId: String) {
        val prefix = "$qariId:"
        if (hasQueuedItemMatching { it.startsWith(prefix) }) clearPlayback()
        runtime.deleteQariAudio(qariId)
    }

    fun downloadAyah(surah: SurahSummary, ayatNumber: Int, qariId: String) {
        val url = surah.audioFull[qariId]?.let { QariCatalog.ayahAudioUrl(it, surah.nomor, ayatNumber) } ?: run {
            showMessage("Tautan audio ayat tidak tersedia.")
            return
        }
        runtime.startAudioDownload(
            key = "$qariId:${surah.nomor}:$ayatNumber",
            successMessage = null,
            failurePrefix = "Unduhan ayat $ayatNumber gagal",
        ) { onProgress -> downloader.downloadAyah(qariId, surah.nomor, ayatNumber, url, onProgress) }
    }

    fun downloadSurah(surah: SurahSummary, qariId: String) {
        val url = surah.audioFull[qariId] ?: run {
            showMessage("Tautan audio surat tidak tersedia.")
            return
        }
        runtime.startAudioDownload(
            key = "$qariId:${surah.nomor}",
            successMessage = "${surah.namaLatin} siap diputar offline.",
            failurePrefix = "Unduhan gagal",
        ) { onProgress -> downloader.download(qariId, surah.nomor, url, onProgress) }
    }

    fun updateLocation(newLoc: SavedLocation) {
        savedLocation = newLoc
        store.savedLocation = newLoc
        val shouldReschedule = imsakReminderEnabled || alarmModes.values.any { it != PrayerAlertMode.OFF }
        runtime.rescheduleAndRefreshWidget(reschedule = shouldReschedule, updateWidget = true)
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
    val activeMiniInfo = remember(playback.mediaId, surahIndex) {
        val parts = playback.mediaId?.split(":") ?: return@remember null
        val qariId = parts.getOrNull(0) ?: return@remember null
        val surahNum = parts.getOrNull(1)?.toIntOrNull() ?: return@remember null
        val ayat = parts.getOrNull(2)?.toIntOrNull()
        val surahName = surahIndex.firstOrNull { it.nomor == surahNum }?.namaLatin ?: "Surat $surahNum"
        val title = if (ayat != null) "$surahName · Ayat $ayat" else surahName
        MiniPlayerInfo(
            qariId = qariId,
            surah = surahNum,
            ayat = ayat,
            title = title,
            subtitle = QariCatalog.byId(qariId).name,
        )
    }
    var renderedMiniInfo by remember { mutableStateOf<MiniPlayerInfo?>(null) }
    if (activeMiniInfo != null) renderedMiniInfo = activeMiniInfo
    val showMainMiniPlayer = showFloatingBar && activeMiniInfo != null
    val showReaderMiniPlayer = currentSurahTarget != null &&
        activeMiniInfo != null &&
        (activeMiniInfo.surah != currentSurahTarget.first || activeMiniInfo.qariId != selectedQariId)
    val mainBottomClearance = floatingBarBottomSpace(showMiniPlayer = showMainMiniPlayer, navBarStyle = navBarStyle)
    val screenKey = when {
        !setupCompleted -> "wizard"
        currentSurahTarget != null -> "reader:${currentSurahTarget.first}:${currentSurahTarget.second ?: 0}"
        else -> "main"
    }
    val isMainScreen = screenKey == "main"
    val pagerState = rememberPagerState(initialPage = activeTab.ordinal) { AppTab.entries.size }
    val haptics = LocalHapticFeedback.current
    val pagePositionProvider = remember(pagerState) {
        { (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, AppTab.entries.lastIndex.toFloat()) }
    }
    var wasMainScreen by remember { mutableStateOf(isMainScreen) }
    var programmaticTarget by remember { mutableStateOf<Int?>(null) }

    fun selectMainTab(tab: AppTab) {
        openSettingsSectionName = null
        programmaticTarget = tab.ordinal
        if (tab.ordinal != pagerState.currentPage) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        tabTapSeq++
        activeTabName = tab.name
    }

    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                programmaticTarget = null
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
            .distinctUntilChanged()
            .collect { (scrolling, settled) ->
                val update = resolvePagerPillState(
                    scrolling = scrolling,
                    settledPage = settled,
                    activeTabName = activeTabName,
                    programmaticTarget = programmaticTarget,
                )
                programmaticTarget = update.programmaticTarget
                if (update.clearSettingsSection) openSettingsSectionName = null
                if (update.activeTabName != activeTabName) activeTabName = update.activeTabName
                if (update.triggerHaptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
    }

    LaunchedEffect(activeTab, isMainScreen, tabTapSeq) {
        if (isMainScreen &&
            (pagerState.currentPage != activeTab.ordinal ||
                pagerState.settledPage != activeTab.ordinal ||
                pagerState.isScrollInProgress)
        ) {
            programmaticTarget = activeTab.ordinal
            // Snap immediately when returning from reader (e.g. opened from Simpan) so exit animation cannot strand pager.
            if (!wasMainScreen) {
                pagerState.scrollToPage(activeTab.ordinal)
            } else {
                pagerState.animateScrollToPage(
                    page = activeTab.ordinal,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            if (programmaticTarget == activeTab.ordinal) {
                programmaticTarget = null
            }
        } else if (isMainScreen && programmaticTarget == activeTab.ordinal) {
            programmaticTarget = null
        }
        wasMainScreen = isMainScreen
    }

    BackHandler(enabled = setupCompleted && (currentSurahTarget != null || openSettingsSection != null || activeTab != AppTab.QURAN)) {
        when {
            openSurah != null -> closeReader()
            openSettingsSection != null -> openSettingsSectionName = null
            activeTab != AppTab.QURAN -> selectMainTab(AppTab.QURAN)
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.padding(
                    bottom = when {
                        showFloatingBar -> mainBottomClearance
                        showReaderMiniPlayer -> MiniPlayerClearance
                        else -> 0.dp
                    },
                ),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = padding.calculateTopPadding(),
                    // Keep main shell bottom inset at 0dp so toggling Settings subsections never jumps the layout.
                    bottom = if (isMainScreen) 0.dp else padding.calculateBottomPadding(),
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
                        citiesError = citiesError,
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
                            runtime.rescheduleAndRefreshWidget(reschedule = true, updateWidget = false)
                        },
                        onSelectQari = ::selectQari,
                        onPlayTestQuran = { s -> playOrToggle(s, selectedQariId) },
                        onDownloadTestQuran = { s -> downloadSurah(s, selectedQariId) },
                        onCancelTestQuranDownload = { s -> runtime.cancelAudioDownload("$selectedQariId:${s.nomor}") },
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
                            activeSurahNumProvider = { latestOpenSurahNum },
                            bottomExtraPadding = if (showReaderMiniPlayer) MiniPlayerClearance else 0.dp,
                            onOpenSurah = { num, ayat ->
                                openSurahNum = num
                                openSurahAyat = ayat ?: 0
                            },
                            onCycleFontSize = {
                                val presets = FontSizePreset.entries
                                val next = presets[(fontSizePreset.ordinal + 1) % presets.size]
                                fontSizePreset = next
                                store.fontSizePreset = next
                                showMessage("Ukuran huruf: ${next.label}")
                            },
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
                            onCancelDownload = { s -> runtime.cancelAudioDownload("$selectedQariId:${s.nomor}") },
                            onDeleteAudio = { s -> deleteSurahAudio(selectedQariId, s) },
                            onPlayAyahToggle = { s, a -> playOrToggleAyah(s, a, selectedQariId) },
                            onDownloadAyah = { s, a -> downloadAyah(s, a, selectedQariId) },
                            onCancelAyahDownload = { s, a -> runtime.cancelAudioDownload("$selectedQariId:${s.nomor}:$a") },
                            onDeleteAyah = { s, a -> deleteAyahAudio(selectedQariId, s, a) },
                            onToggleBatchAyahs = { s -> runtime.toggleBatchAyahs(s, selectedQariId) },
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
                                bottomClearance = mainBottomClearance,
                                onOpenSurah = { num, ayat ->
                                    openSurahNum = num
                                    openSurahAyat = ayat ?: 0
                                },
                            )

                            AppTab.PRAYER -> PrayerScreen(
                                location = savedLocation,
                                cities = cities,
                                citiesError = citiesError,
                                alarmModes = alarmModes,
                                offsetMinutes = prayerOffsetMinutes,
                                imsakReminderEnabled = imsakReminderEnabled,
                                usingCustomRegularMuazin = selectedRegularMuazinId != MuazinCatalog.DEFAULT_REGULAR_ID,
                                isActive = pagerState.settledPage == AppTab.PRAYER.ordinal &&
                                    currentSurahTarget == null &&
                                    openSettingsSection == null,
                                bottomClearance = mainBottomClearance,
                                onSelectCity = ::selectCity,
                                onRequestGps = { onDone -> fetchGpsLocation(onDone) },
                                onSetAlarmMode = { slot, mode ->
                                    alarmModes = store.setAlarmMode(slot, mode)
                                    runtime.rescheduleAndRefreshWidget(reschedule = true, updateWidget = false)
                                },
                                onOffsetMinutesChange = { offset ->
                                    val clamped = offset.coerceIn(
                                        PrayerCalculator.MIN_OFFSET_MIN,
                                        PrayerCalculator.MAX_OFFSET_MIN,
                                    )
                                    prayerOffsetMinutes = clamped
                                    store.prayerOffsetMinutes = clamped
                                    runtime.rescheduleAndRefreshWidget(reschedule = true, updateWidget = true)
                                },
                                onImsakReminderChange = { enabled ->
                                    imsakReminderEnabled = enabled
                                    store.imsakReminderEnabled = enabled
                                    runtime.rescheduleAndRefreshWidget(reschedule = true, updateWidget = false)
                                    showMessage(if (enabled) "Pengingat Imsak aktif." else "Pengingat Imsak dimatikan.")
                                },
                                onMessage = ::showMessage,
                            )

                            AppTab.QIBLA -> QiblaScreen(
                                location = savedLocation,
                                isActive = pagerState.settledPage == AppTab.QIBLA.ordinal &&
                                    currentSurahTarget == null &&
                                    openSettingsSection == null,
                                bottomClearance = mainBottomClearance,
                            )

                            AppTab.SAVED -> BookmarksScreen(
                                bookmarks = bookmarks,
                                downloader = downloader,
                                selectedQariId = selectedQariId,
                                audioRevision = audioRevision,
                                bottomClearance = mainBottomClearance,
                                onOpenBookmark = { bm ->
                                    returnTabName = AppTab.SAVED.name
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
                                onBrowseSurahs = { selectMainTab(AppTab.QURAN) },
                                listState = bookmarksListState,
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                section = openSettingsSection,
                                onOpenSection = { openSettingsSectionName = it?.name },
                                themeMode = themeMode,
                                dynamicColorEnabled = dynamicColorEnabled,
                                navBarStyle = navBarStyle,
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
                                fcmActive = fcmActive,
                                checkingUpdate = checkingUpdate,
                                updateStatus = updateStatus,
                                updateIsError = updateIsError,
                                latestFoundUpdate = latestFoundUpdate,
                                bottomClearance = mainBottomClearance,
                                onShowPendingUpdate = runtime::showPendingUpdateDialog,
                                onThemeChange = onThemeChange,
                                onDynamicColorChange = onDynamicColorChange,
                                onNavBarStyleChange = { style ->
                                    navBarStyle = style
                                    store.navBarStyle = style
                                },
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
                                onSelectRegularMuazin = runtime::setSelectedRegularMuazinId,
                                onSelectFajrMuazin = { id ->
                                    selectedFajrMuazinId = id
                                    store.selectedFajrMuazinId = id
                                },
                                onDownloadMuazin = runtime::downloadMuazin,
                                onCancelMuazinDownload = runtime::cancelMuazinDownload,
                                onDeleteMuazin = runtime::deleteMuazin,
                                onPlayTestQuran = { s -> playOrToggle(s, selectedQariId) },
                                onDownloadTestQuran = { s -> downloadSurah(s, selectedQariId) },
                                onCancelTestQuranDownload = { s -> runtime.cancelAudioDownload("$selectedQariId:${s.nomor}") },
                                onUpdateChannelChange = ::changeUpdateChannel,
                                onAutoCheckUpdateChange = { enabled ->
                                    autoCheckUpdate = enabled
                                    store.autoCheckUpdate = enabled
                                },
                                onCheckUpdateNow = {
                                    runtime.checkForUpdates(BuildConfig.VERSION_NAME, updateChannel, manual = true)
                                },
                                onExportBackupJson = { store.exportBackupJson() },
                                onImportBackupJson = { raw ->
                                    store.importBackupJson(raw).map {
                                        bookmarks = store.getBookmarks()
                                        lastRead = store.lastRead
                                        savedLocation = store.savedLocation
                                        alarmModes = store.getAlarmModes()
                                        prayerOffsetMinutes = store.prayerOffsetMinutes
                                        imsakReminderEnabled = store.imsakReminderEnabled
                                        selectedQariId = store.selectedQariId
                                        selectedFajrMuazinId = store.selectedFajrMuazinId
                                        fontSizePreset = store.fontSizePreset
                                        showLatin = store.showLatin
                                        showTranslation = store.showTranslation
                                        keepScreenOnReading = store.keepScreenOnReading
                                        fullReadMode = store.fullReadMode
                                        audioPlaybackMode = store.audioPlaybackMode
                                        navBarStyle = store.navBarStyle
                                        val prevChannel = updateChannel
                                        updateChannel = store.updateChannel
                                        if (prevChannel != updateChannel) runtime.changeUpdateChannel(updateChannel)
                                        autoCheckUpdate = store.autoCheckUpdate
                                        onThemeChange(store.themeMode)
                                        onDynamicColorChange(store.dynamicColorEnabled)
                                        val restoredRegular = store.selectedRegularMuazinId
                                        runtime.setSelectedRegularMuazinId(restoredRegular)
                                        scope.launch {
                                            val available = withContext(Dispatchers.IO) {
                                                MuazinCatalog.isAvailableOffline(context, MuazinCatalog.regularById(restoredRegular))
                                            }
                                            if (!available && runtime.selectedRegularMuazinId.value == restoredRegular) {
                                                runtime.setSelectedRegularMuazinId(MuazinCatalog.DEFAULT_REGULAR_ID)
                                            }
                                        }
                                        runtime.rescheduleAndRefreshWidget(reschedule = true, updateWidget = true)
                                    }
                                },
                                onMessage = ::showMessage,
                            )
                        }
                    }
                }
            }

            val showMiniPlayer = showMainMiniPlayer || showReaderMiniPlayer
            Column(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = showMiniPlayer,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(160)),
                ) {
                    val info = renderedMiniInfo
                    if (info != null) {
                        GlobalMiniPlayer(
                            title = info.title,
                            subtitle = info.subtitle,
                            isPlaying = playback.isPlaying,
                            isBuffering = playback.isBuffering,
                            modifier = Modifier.padding(
                                bottom = if (showFloatingBar && navBarStyle == NavBarStyle.PILL) 0.dp else 8.dp,
                            ),
                            onOpen = {
                                if (currentSurahTarget == null) returnTabName = activeTabName
                                if (info.qariId != selectedQariId) selectQari(info.qariId)
                                openSurahNum = info.surah
                                openSurahAyat = info.ayat ?: 0
                            },
                            onTogglePlay = { controller?.let(::togglePlayPause) },
                            onStop = ::clearPlayback,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showFloatingBar,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(160)),
                ) {
                    if (navBarStyle == NavBarStyle.BAR) {
                        CompactBottomNavBar(
                            selectedIndex = pagerState.currentPage,
                            onSelectTab = ::selectMainTab,
                        )
                    } else {
                        FloatingPillNavBar(
                            selectedIndex = pagerState.currentPage,
                            pagePositionProvider = pagePositionProvider,
                            onSelectTab = ::selectMainTab,
                        )
                    }
                }
            }
        }
    }

    val pendingUpdate = availableUpdate
    if (pendingUpdate != null && !isIntroVisible) {
        val dlProgress = updateDownloadProgress
        val channelLabel = if (pendingUpdate.isPrerelease) "CI" else "Stabil"
        AlertDialog(
            onDismissRequest = {
                if (dlProgress == null) runtime.dismissUpdateDialog()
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
                        if (dlProgress != null) runtime.cancelUpdateDownload()
                        else runtime.dismissUpdateDialog()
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
                        runtime.downloadUpdate(pendingUpdate)
                    },
                ) {
                    Text("Unduh & Pasang")
                }
            },
        )
    }
}

internal data class PagerPillUpdate(
    val activeTabName: String,
    val programmaticTarget: Int?,
    val triggerHaptic: Boolean,
    val clearSettingsSection: Boolean,
)

internal fun resolvePagerPillState(
    scrolling: Boolean,
    settledPage: Int,
    activeTabName: String,
    programmaticTarget: Int?,
): PagerPillUpdate {
    if (scrolling) {
        return PagerPillUpdate(activeTabName, programmaticTarget, triggerHaptic = false, clearSettingsSection = false)
    }
    if (programmaticTarget != null) {
        val done = settledPage == programmaticTarget
        return PagerPillUpdate(
            activeTabName = activeTabName,
            programmaticTarget = if (done) null else programmaticTarget,
            triggerHaptic = false,
            clearSettingsSection = false,
        )
    }
    val target = AppTab.entries.getOrNull(settledPage)
        ?: return PagerPillUpdate(activeTabName, null, triggerHaptic = false, clearSettingsSection = false)
    val changed = target.name != activeTabName
    return PagerPillUpdate(
        activeTabName = target.name,
        programmaticTarget = null,
        triggerHaptic = changed,
        clearSettingsSection = changed,
    )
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
