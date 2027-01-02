package id.mushafku.prayer

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class AdzanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        when {
            action == PrayerScheduler.ACTION_TRIGGER_ADZAN -> {
                val slotKey = intent.getStringExtra(PrayerScheduler.EXTRA_SLOT_KEY) ?: return
                val slot = PrayerSlot.entries.firstOrNull { it.key == slotKey } ?: return
                val wakeLock = acquireShortWakeLock(context)
                var handedOff = false
                try {
                    val mode = id.mushafku.data.AppServices.store(context).getAlarmModes()[slot]
                        ?: PrayerAlertMode.OFF
                    when (mode) {
                        PrayerAlertMode.OFF -> Unit
                        PrayerAlertMode.SILENT -> AdzanService.showNormalReminder(context, slot)
                        PrayerAlertMode.NOTIF_ADZAN -> AdzanService.showAdzanNotification(context, slot)
                        PrayerAlertMode.ADZAN -> {
                            val svcIntent = Intent(context, AdzanService::class.java).apply {
                                this.action = PrayerScheduler.ACTION_TRIGGER_ADZAN
                                putExtra(PrayerScheduler.EXTRA_SLOT_KEY, slotKey)
                            }
                            // Fall back to adzan notification if API 31+ FGS limits block AdzanService.
                            runCatching { ContextCompat.startForegroundService(context, svcIntent) }
                                .onFailure { AdzanService.showAdzanNotification(context, slot) }
                        }
                    }
                    runAsyncRefresh(context, updateWidget = true, wakeLock = wakeLock)
                    handedOff = true
                } finally {
                    if (!handedOff) releaseWakeLock(wakeLock)
                }
            }

            action == PrayerScheduler.ACTION_TRIGGER_IMSAK -> {
                val wakeLock = acquireShortWakeLock(context)
                var handedOff = false
                try {
                    AdzanService.showImsakReminder(context)
                    runAsyncRefresh(context, updateWidget = false, wakeLock = wakeLock)
                    handedOff = true
                } finally {
                    if (!handedOff) releaseWakeLock(wakeLock)
                }
            }

            action == PrayerScheduler.ACTION_STOP_ADZAN -> {
                context.stopService(Intent(context, AdzanService::class.java))
            }

            action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == Intent.ACTION_TIME_CHANGED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) -> {
                runAsyncRefresh(context, updateWidget = true, wakeLock = null)
            }
        }
    }

    private fun acquireShortWakeLock(context: Context): PowerManager.WakeLock? =
        runCatching {
            context.applicationContext.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mushafku:adzan-rx")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(WAKE_LOCK_TIMEOUT_MS)
                }
        }.getOrNull()

    private fun releaseWakeLock(wakeLock: PowerManager.WakeLock?) {
        if (wakeLock?.isHeld == true) {
            runCatching { wakeLock.release() }
        }
    }

    private fun runAsyncRefresh(context: Context, updateWidget: Boolean, wakeLock: PowerManager.WakeLock?) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        try {
            refreshExecutor.execute {
                try {
                    PrayerScheduler.rescheduleAll(appContext)
                    if (updateWidget) PrayerWidgetProvider.updateAll(appContext)
                } finally {
                    releaseWakeLock(wakeLock)
                    pendingResult.finish()
                }
            }
        } catch (t: Throwable) {
            releaseWakeLock(wakeLock)
            pendingResult.finish()
            throw t
        }
    }

    companion object {
        private const val WAKE_LOCK_TIMEOUT_MS = 15_000L
        private val refreshExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mushafku-alarm-refresh").apply { isDaemon = true }
        }
    }
}
