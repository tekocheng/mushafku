package id.mushafku.prayer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import id.mushafku.R
import id.mushafku.audio.QuranPlaybackService
import id.mushafku.data.AppServices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AdzanService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var lastStartId: Int = 0
    private var isStopping: Boolean = false
    private var isPrepared: Boolean = false
    private var pausedForFocus: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId

        val slotKey = intent?.getStringExtra(PrayerScheduler.EXTRA_SLOT_KEY)
        val slot = PrayerSlot.entries.firstOrNull { it.key == slotKey } ?: PrayerSlot.DZUHUR
        val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST, false) == true
        ensureChannel(this)

        val notification = buildNotification(slot, isTest)
        val fgStarted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }
        if (fgStarted.isFailure) {
            if (!isTest) showAdzanNotification(this, slot)
            stopSelf(lastStartId)
            return START_NOT_STICKY
        }

        isStopping = false
        pausedForFocus = false
        mainHandler.removeCallbacksAndMessages(null)
        _activeLabel.value = if (isTest) "Uji Adzan ${slot.label}" else "Waktu ${slot.label}"
        _isRunning.value = true
        QuranPlaybackService.pauseIfPlaying()
        acquireWakeLock()
        if (!requestAlarmFocus()) {
            showNormalReminder(this, slot)
            stopAndCleanup()
            return START_NOT_STICKY
        }
        playSelectedAdzan(slot)
        return START_NOT_STICKY
    }

    private fun requestAlarmFocus(): Boolean {
        val am = getSystemService(AudioManager::class.java) ?: return true
        abandonAlarmFocus()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(alarmAudioAttributes())
            .setOnAudioFocusChangeListener({ focusChange ->
                if (isStopping) return@setOnAudioFocusChangeListener
                when (focusChange) {
                    AudioManager.AUDIOFOCUS_LOSS -> stopAndCleanup()
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        pausedForFocus = true
                        mediaPlayer?.let { mp ->
                            if (isPrepared && runCatching { mp.isPlaying }.getOrDefault(false)) {
                                runCatching { mp.pause() }
                            }
                        }
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        pausedForFocus = false
                        mediaPlayer?.let { mp ->
                            if (isPrepared && runCatching { !mp.isPlaying }.getOrDefault(false)) {
                                runCatching { mp.start() }
                            }
                        }
                    }
                }
            }, mainHandler)
            .build()
        audioFocusRequest = req
        val result = runCatching { am.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        return result != AudioManager.AUDIOFOCUS_REQUEST_FAILED
    }

    private fun abandonAlarmFocus() {
        val req = audioFocusRequest ?: return
        audioFocusRequest = null
        getSystemService(AudioManager::class.java)?.let { am ->
            runCatching { am.abandonAudioFocusRequest(req) }
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mushafku:adzan").apply {
            setReferenceCounted(false)
            acquire(6L * 60_000L)
        }
    }

    private fun playSelectedAdzan(slot: PrayerSlot) {
        val store = AppServices.store(this)
        val fajrChoice = MuazinCatalog.fajrById(store.selectedFajrMuazinId)
        if (slot.isFajr && fajrChoice.id == MuazinCatalog.DEFAULT_FAJR_ID) {
            playRawAdzan(R.raw.adzan_fajr)
            return
        }
        val regularInfo = MuazinCatalog.regularById(store.selectedRegularMuazinId)
        if (regularInfo.id != MuazinCatalog.DEFAULT_REGULAR_ID && MuazinCatalog.isAvailableOffline(this, regularInfo)) {
            playFileAdzan(MuazinCatalog.localFile(this, regularInfo.id).absolutePath)
        } else {
            playRawAdzan(R.raw.adzan_regular)
        }
    }

    private val prepareWatchdog = Runnable {
        if (!isStopping) stopAndCleanup()
    }

    private fun playFileAdzan(path: String) {
        if (isStopping) return
        releasePlayer()
        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setAudioAttributes(alarmAudioAttributes())
            player.setDataSource(path)
            player.setOnPreparedListener { mp ->
                mainHandler.removeCallbacks(prepareWatchdog)
                if (isStopping || mediaPlayer !== mp) return@setOnPreparedListener
                isPrepared = true
                if (!pausedForFocus) mp.start()
            }
            player.setOnCompletionListener { stopAndCleanup() }
            player.setOnErrorListener { _, _, _ ->
                // Defer fallback so we do not release the MediaPlayer dispatching this callback.
                mainHandler.post { if (!isStopping) playRawAdzan(R.raw.adzan_regular) }
                true
            }
            mainHandler.postDelayed(prepareWatchdog, PREPARE_TIMEOUT_MS)
            player.prepareAsync()
        }.onFailure {
            releasePlayer()
            if (!isStopping) playRawAdzan(R.raw.adzan_regular)
        }
    }

    private fun playRawAdzan(rawResId: Int) {
        if (isStopping) return
        releasePlayer()
        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setAudioAttributes(alarmAudioAttributes())
            resources.openRawResourceFd(rawResId).use { afd ->
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            player.setOnPreparedListener { mp ->
                mainHandler.removeCallbacks(prepareWatchdog)
                if (isStopping || mediaPlayer !== mp) return@setOnPreparedListener
                isPrepared = true
                if (!pausedForFocus) mp.start()
            }
            player.setOnCompletionListener { stopAndCleanup() }
            player.setOnErrorListener { _, _, _ ->
                // Defer stop so we do not release the MediaPlayer dispatching this callback.
                mainHandler.post { if (!isStopping) stopAndCleanup() }
                true
            }
            mainHandler.postDelayed(prepareWatchdog, PREPARE_TIMEOUT_MS)
            player.prepareAsync()
        }.onFailure {
            stopAndCleanup()
        }
    }

    private fun alarmAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    private fun buildNotification(slot: PrayerSlot, isTest: Boolean) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mushafku_mark)
            .setContentTitle(if (isTest) "Uji Adzan ${slot.label}" else "Waktu ${slot.label}")
            .setContentText(
                if (isTest) "Ketuk Hentikan untuk mengakhiri uji suara." else "Adzan sedang berkumandang.",
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(PrayerScheduler.mainActivityPendingIntent(this, 2001))
            .addAction(
                R.drawable.ic_close,
                getString(R.string.action_stop_adzan),
                stopPendingIntent(this),
            )
            .build()

    private fun releasePlayer() {
        mainHandler.removeCallbacks(prepareWatchdog)
        isPrepared = false
        mediaPlayer?.run {
            runCatching { if (isPlaying) stop() }
            runCatching { release() }
        }
        mediaPlayer = null
    }

    private fun releaseResources() {
        isStopping = true
        mainHandler.removeCallbacksAndMessages(null)
        releasePlayer()
        abandonAlarmFocus()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        _isRunning.value = false
        _activeLabel.value = null
    }

    private fun stopAndCleanup() {
        releaseResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    override fun onDestroy() {
        releaseResources()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "adzan_alarm"
        const val REMINDER_CHANNEL_ID = "prayer_reminder"
        private const val LEGACY_NOTIF_ADZAN_REGULAR_ID = "prayer_notif_adzan_regular_v1"
        private const val LEGACY_NOTIF_ADZAN_FAJR_ID = "prayer_notif_adzan_fajr_v1"
        const val NOTIF_ADZAN_REGULAR_CHANNEL_ID = "prayer_notif_adzan_regular_v2"
        const val NOTIF_ADZAN_FAJR_CHANNEL_ID = "prayer_notif_adzan_fajr_v2"
        const val NOTIF_ID = 4101
        const val REMINDER_NOTIF_ID_BASE = 4200
        const val EXTRA_IS_TEST = "is_test"
        private const val PREPARE_TIMEOUT_MS = 15_000L

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activeLabel = MutableStateFlow<String?>(null)
        val activeLabel: StateFlow<String?> = _activeLabel.asStateFlow()

        fun startTest(context: Context, slot: PrayerSlot): Boolean {
            val intent = Intent(context, AdzanService::class.java).apply {
                action = PrayerScheduler.ACTION_TRIGGER_ADZAN
                putExtra(PrayerScheduler.EXTRA_SLOT_KEY, slot.key)
                putExtra(EXTRA_IS_TEST, true)
            }
            return runCatching {
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            }.isSuccess
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AdzanService::class.java))
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.deleteNotificationChannel(LEGACY_NOTIF_ADZAN_REGULAR_ID)
            nm.deleteNotificationChannel(LEGACY_NOTIF_ADZAN_FAJR_ID)
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_adzan),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_adzan_desc)
                // Audio is played by AdzanService via USAGE_ALARM so it can be dismissed cleanly.
                setSound(null, null)
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
            val reminder = NotificationChannel(
                REMINDER_CHANNEL_ID,
                context.getString(R.string.notif_channel_reminder),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_reminder_desc)
            }
            nm.createNotificationChannel(reminder)
            val notifSoundAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val regularSound = NotificationChannel(
                NOTIF_ADZAN_REGULAR_CHANNEL_ID,
                context.getString(R.string.notif_channel_adzan_notif_regular),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_adzan_notif_desc)
                // Use resource name rather than numeric R.raw ID so aapt2 ID shifts never mute notifications.
                setSound("android.resource://${context.packageName}/raw/adzan_regular".toUri(), notifSoundAttrs)
                enableVibration(true)
            }
            nm.createNotificationChannel(regularSound)
            val fajrSound = NotificationChannel(
                NOTIF_ADZAN_FAJR_CHANNEL_ID,
                context.getString(R.string.notif_channel_adzan_notif_fajr),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_adzan_notif_desc)
                setSound("android.resource://${context.packageName}/raw/adzan_fajr".toUri(), notifSoundAttrs)
                enableVibration(true)
            }
            nm.createNotificationChannel(fajrSound)
        }

        fun showImsakReminder(context: Context) =
            postReminder(context, 4210, "Waktu Imsak", "Sekitar 10 menit menuju Subuh.", REMINDER_CHANNEL_ID)

        fun showNormalReminder(context: Context, slot: PrayerSlot) =
            postReminder(
                context,
                REMINDER_NOTIF_ID_BASE + slot.ordinal,
                "Waktu ${slot.label}",
                "Saatnya menunaikan sholat ${slot.label}.",
                REMINDER_CHANNEL_ID,
            )

        fun showAdzanNotification(context: Context, slot: PrayerSlot) {
            val useFajr = slot.isFajr &&
                MuazinCatalog.fajrById(AppServices.store(context).selectedFajrMuazinId).id == MuazinCatalog.DEFAULT_FAJR_ID
            val channelId = if (useFajr) NOTIF_ADZAN_FAJR_CHANNEL_ID else NOTIF_ADZAN_REGULAR_CHANNEL_ID
            postReminder(
                context,
                REMINDER_NOTIF_ID_BASE + slot.ordinal,
                "Waktu ${slot.label}",
                "Saatnya menunaikan sholat ${slot.label}. Geser untuk hentikan suara.",
                channelId,
                highPriority = true,
            )
        }

        fun cancelReminder(context: Context, slot: PrayerSlot) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.cancel(REMINDER_NOTIF_ID_BASE + slot.ordinal)
        }

        private fun postReminder(
            context: Context,
            notifId: Int,
            title: String,
            text: String,
            channelId: String,
            highPriority: Boolean = false,
        ) {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val openApp = PrayerScheduler.mainActivityPendingIntent(
                context,
                2003 + (notifId - REMINDER_NOTIF_ID_BASE).coerceAtLeast(0),
            )
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_mushafku_mark)
                .setContentTitle(title)
                .setContentText(text)
                .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(if (highPriority) NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openApp)
                .build()
            nm.notify(notifId, notif)
        }

        fun stopPendingIntent(context: Context): PendingIntent {
            val stopIntent = Intent(context, AdzanReceiver::class.java).apply {
                action = PrayerScheduler.ACTION_STOP_ADZAN
            }
            return PendingIntent.getBroadcast(
                context,
                2002,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
