package id.mushafku.audio

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import id.mushafku.data.AppServices
import id.mushafku.data.AudioDownloader
import id.mushafku.data.AudioPlaybackMode
import id.mushafku.data.QariCatalog
import id.mushafku.data.QuranRepository
import id.mushafku.data.SurahSummary
import id.mushafku.data.UserStore
import id.mushafku.ui.nextPlaybackTarget
import id.mushafku.ui.resolvePlaylistStartIndex
import id.mushafku.ui.resolveRepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

class QuranPlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private lateinit var store: UserStore
    private lateinit var repo: QuranRepository
    private lateinit var downloader: AudioDownloader

    override fun onCreate() {
        super.onCreate()
        store = AppServices.store(this)
        repo = AppServices.repo(this)
        downloader = AppServices.downloader(this)
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(
            object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED && store.audioPlaybackMode == AudioPlaybackMode.AUTO_NEXT) {
                        val endedId = player.currentMediaItem?.mediaId ?: return
                        mainHandler.post { handleAutoNext(player, endedId) }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val failedItem = player.currentMediaItem ?: return
                    val parts = failedItem.mediaId.split(":")
                    val failedUri = failedItem.localConfiguration?.uri?.toString().orEmpty()
                    val qari = parts.getOrNull(0) ?: return
                    val surahNum = parts.getOrNull(1)?.toIntOrNull() ?: return
                    // Only fall back from streaming per-ayah items (parts.size == 3) to avoid retry loops on full MP3 errors.
                    if (parts.size != 3 || failedUri.startsWith("file:")) return
                    serviceScope.launch {
                        val fallback = withContext(Dispatchers.IO) {
                            val local = downloader.localFile(qari, surahNum)
                            if (local.isFile && local.length() > 0L) {
                                val title = runCatching {
                                    repo.getIndex().firstOrNull { it.nomor == surahNum }?.namaLatin
                                }.getOrNull() ?: "Surat $surahNum"
                                local.toURI().toString() to title
                            } else {
                                null
                            }
                        } ?: return@launch
                        if (player.currentMediaItem?.mediaId != failedItem.mediaId) return@launch
                        val item = MediaItem.Builder()
                            .setMediaId("$qari:$surahNum")
                            .setUri(fallback.first)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(fallback.second)
                                    .setArtist(QariCatalog.byId(qari).name)
                                    .build(),
                            )
                            .build()
                        player.setMediaItem(item)
                        player.repeatMode = resolveRepeatMode(store.audioPlaybackMode, itemCount = 1)
                        player.prepare()
                        player.play()
                    }
                }
            },
        )
        val callback = object : MediaSession.Callback {
            @OptIn(UnstableApi::class)
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                if (controller.packageName == packageName) {
                    return super.onConnect(session, controller)
                }
                val restricted = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                    .buildUpon()
                    .remove(Player.COMMAND_SET_MEDIA_ITEM)
                    .remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailablePlayerCommands(restricted)
                    .build()
            }
        }
        mediaSession = MediaSession.Builder(this, player).setCallback(callback).build()
        activeRef = WeakReference(this)
    }

    private fun handleAutoNext(player: Player, endedMediaId: String) {
        serviceScope.launch {
            val nextInfo = withContext(Dispatchers.IO) {
                val index = runCatching { repo.getIndex() }.getOrNull() ?: return@withContext null
                val counts = index.associate { it.nomor to it.jumlahAyat }
                val target = nextPlaybackTarget(endedMediaId, counts) ?: return@withContext null
                val nextSurah = index.firstOrNull { it.nomor == target.first } ?: return@withContext null
                val qari = endedMediaId.substringBefore(':').ifBlank { store.selectedQariId }
                val startAyat = target.second ?: 1
                buildQueueForSurah(nextSurah, qari, startAyat)
            } ?: return@launch
            if (player.currentMediaItem?.mediaId != endedMediaId) return@launch
            val (items, startIndex) = nextInfo
            player.setMediaItems(items, startIndex, 0L)
            player.repeatMode = resolveRepeatMode(store.audioPlaybackMode, itemCount = items.size)
            player.prepare()
            player.play()
        }
    }

    private fun buildQueueForSurah(
        surah: SurahSummary,
        qariId: String,
        startAyat: Int,
    ): Pair<List<MediaItem>, Int>? {
        val fullLocal = downloader.localFile(qariId, surah.nomor)
        val hasFullLocal = fullLocal.isFile && fullLocal.length() > 0L
        val offlineAyahs = downloader.downloadedAyahNumbers(qariId, surah.nomor)
        if (hasFullLocal && offlineAyahs.size < surah.jumlahAyat && startAyat == 1) {
            return listOf(
                MediaItem.Builder()
                    .setMediaId("$qariId:${surah.nomor}")
                    .setUri(fullLocal.toURI().toString())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(surah.namaLatin)
                            .setArtist(QariCatalog.byId(qariId).name)
                            .build(),
                    )
                    .build(),
            ) to 0
        }
        val items = (1..surah.jumlahAyat).mapNotNull { ayat ->
            val localFile = downloader.localAyahFile(qariId, surah.nomor, ayat)
            val uri = if (ayat in offlineAyahs) {
                localFile.toURI().toString()
            } else {
                surah.audioFull[qariId]?.let { QariCatalog.ayahAudioUrl(it, surah.nomor, ayat) }
                    ?: return@mapNotNull null
            }
            MediaItem.Builder()
                .setMediaId("$qariId:${surah.nomor}:$ayat")
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("${surah.namaLatin} · Ayat $ayat")
                        .setArtist(QariCatalog.byId(qariId).name)
                        .build(),
                )
                .build()
        }
        if (items.size < surah.jumlahAyat && hasFullLocal) {
            return listOf(
                MediaItem.Builder()
                    .setMediaId("$qariId:${surah.nomor}")
                    .setUri(fullLocal.toURI().toString())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(surah.namaLatin)
                            .setArtist(QariCatalog.byId(qariId).name)
                            .build(),
                    )
                    .build(),
            ) to 0
        }
        if (items.isEmpty()) return null
        val targetId = "$qariId:${surah.nomor}:$startAyat"
        return items to resolvePlaylistStartIndex(items.map { it.mediaId }, targetId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        activeRef = null
        super.onDestroy()
    }

    private fun pauseInternal() {
        mediaSession?.player?.let { player ->
            if (player.playWhenReady || player.isPlaying) player.pause()
        }
    }

    companion object {
        private val mainHandler = Handler(Looper.getMainLooper())

        @Volatile
        private var activeRef: WeakReference<QuranPlaybackService>? = null

        fun pauseIfPlaying() {
            val svc = activeRef?.get() ?: return
            mainHandler.post { svc.pauseInternal() }
        }
    }
}
