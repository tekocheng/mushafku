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
import id.mushafku.data.UserStore
import id.mushafku.ui.MainActivity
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
            showNormalReminder(this, slot)
            stopSelf(lastStartId)
            return START_NOT_STICKY
        }

        isStopping = false
        mainHandler.removeCallbacksAndMessages(null)
        _activeLabel.value = if (isTest) "Uji Adzan ${slot.label}" else "Waktu ${slot.label}"
        _isRunning.value = true
        QuranPlaybackService.pauseIfPlaying()
        acquireWakeLock()
        requestAlarmFocus()
        playSelectedAdzan(slot)
        return START_NOT_STICKY
    }

    private fun requestAlarmFocus() {
        val am = getSystemService(AudioManager::class.java) ?: return
        abandonAlarmFocus()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(alarmAudioAttributes())
            .setOnAudioFocusChangeListener({ focusChange ->
                if (!isStopping && (
                        focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                        )
                ) {
                    stopAndCleanup()
                }
            }, mainHandler)
            .build()
        audioFocusRequest = req
        runCatching { am.requestAudioFocus(req) }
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
        val store = UserStore(this)
        if (slot.isFajr && store.selectedFajrMuazinId == MuazinCatalog.DEFAULT_FAJR_ID) {
            playRawAdzan(R.raw.adzan_fajr)
            return
        }
        val regularId = store.selectedRegularMuazinId
        val localFile = MuazinCatalog.localFile(this, regularId)
        if (regularId != MuazinCatalog.DEFAULT_REGULAR_ID && localFile.isFile && localFile.length() > 0L) {
            playFileAdzan(localFile.absolutePath)
        } else {
            playRawAdzan(R.raw.adzan_regular)
        }
    }

    private fun playFileAdzan(path: String) {
        if (isStopping) return
        releasePlayer()
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(alarmAudioAttributes())
                setDataSource(path)
                setOnPreparedListener { mp ->
                    if (!isStopping) mp.start() else stopAndCleanup()
                }
                setOnCompletionListener { stopAndCleanup() }
                setOnErrorListener { _, _, _ ->
                    // Defer fallback so we do not release the MediaPlayer dispatching this callback.
                    mainHandler.post { if (!isStopping) playRawAdzan(R.raw.adzan_regular) }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        }.onFailure {
            if (!isStopping) playRawAdzan(R.raw.adzan_regular)
        }
    }

    private fun playRawAdzan(rawResId: Int) {
        if (isStopping) return
        releasePlayer()
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(alarmAudioAttributes())
                resources.openRawResourceFd(rawResId).use { afd ->
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                setOnPreparedListener { mp ->
                    if (!isStopping) mp.start() else stopAndCleanup()
                }
                setOnCompletionListener { stopAndCleanup() }
                setOnErrorListener { _, _, _ ->
                    stopAndCleanup()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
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
            .setSmallIcon(R.drawable.ic_mosque_dome)
            .setContentTitle(if (isTest) "Uji Adzan ${slot.label}" else "Waktu ${slot.label}")
            .setContentText(
                if (isTest) "Ketuk Hentikan untuk mengakhiri uji suara." else "Adzan sedang berkumandang.",
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .addAction(
                R.drawable.ic_close,
                getString(R.string.action_stop_adzan),
                stopPendingIntent(this),
            )
            .build()

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            2001,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun releasePlayer() {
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
        const val NOTIF_ADZAN_REGULAR_CHANNEL_ID = "prayer_notif_adzan_regular_v1"
        const val NOTIF_ADZAN_FAJR_CHANNEL_ID = "prayer_notif_adzan_fajr_v1"
        const val NOTIF_ID = 4101
        const val REMINDER_NOTIF_ID_BASE = 4200
        const val EXTRA_IS_TEST = "is_test"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activeLabel = MutableStateFlow<String?>(null)
        val activeLabel: StateFlow<String?> = _activeLabel.asStateFlow()

        fun startTest(context: Context, slot: PrayerSlot) {
            val intent = Intent(context, AdzanService::class.java).apply {
                action = PrayerScheduler.ACTION_TRIGGER_ADZAN
                putExtra(PrayerScheduler.EXTRA_SLOT_KEY, slot.key)
                putExtra(EXTRA_IS_TEST, true)
            }
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AdzanService::class.java))
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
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
            }
            if (nm.getNotificationChannel(REMINDER_CHANNEL_ID) == null) {
                val reminder = NotificationChannel(
                    REMINDER_CHANNEL_ID,
                    context.getString(R.string.notif_channel_reminder),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.notif_channel_reminder_desc)
                }
                nm.createNotificationChannel(reminder)
            }
            val notifSoundAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (nm.getNotificationChannel(NOTIF_ADZAN_REGULAR_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    NOTIF_ADZAN_REGULAR_CHANNEL_ID,
                    context.getString(R.string.notif_channel_adzan_notif_regular),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notif_channel_adzan_notif_desc)
                    setSound("android.resource://${context.packageName}/${R.raw.adzan_regular}".toUri(), notifSoundAttrs)
                    enableVibration(true)
                }
                nm.createNotificationChannel(ch)
            }
            if (nm.getNotificationChannel(NOTIF_ADZAN_FAJR_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    NOTIF_ADZAN_FAJR_CHANNEL_ID,
                    context.getString(R.string.notif_channel_adzan_notif_fajr),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notif_channel_adzan_notif_desc)
                    setSound("android.resource://${context.packageName}/${R.raw.adzan_fajr}".toUri(), notifSoundAttrs)
                    enableVibration(true)
                }
                nm.createNotificationChannel(ch)
            }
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
                UserStore(context).selectedFajrMuazinId == MuazinCatalog.DEFAULT_FAJR_ID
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
            val openApp = PendingIntent.getActivity(
                context,
                2003 + (notifId - REMINDER_NOTIF_ID_BASE).coerceAtLeast(0),
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_mosque_dome)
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
