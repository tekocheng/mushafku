package id.mushafku.audio

import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import java.lang.ref.WeakReference

class QuranPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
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
        mediaSession = MediaSession.Builder(this, player).build()
        activeRef = WeakReference(this)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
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
            if (player.isPlaying) player.pause()
        }
    }

    companion object {
        @Volatile
        private var activeRef: WeakReference<QuranPlaybackService>? = null

        fun pauseIfPlaying() {
            val svc = activeRef?.get() ?: return
            Handler(Looper.getMainLooper()).post { svc.pauseInternal() }
        }
    }
}
