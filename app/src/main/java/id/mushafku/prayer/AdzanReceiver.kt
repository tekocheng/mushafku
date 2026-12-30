package id.mushafku.prayer

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class AdzanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        when {
            action == PrayerScheduler.ACTION_TRIGGER_ADZAN -> {
                val slotKey = intent.getStringExtra(PrayerScheduler.EXTRA_SLOT_KEY) ?: return
                val slot = PrayerSlot.entries.firstOrNull { it.key == slotKey } ?: return
                val modeName = intent.getStringExtra(PrayerScheduler.EXTRA_ALERT_MODE)
                val mode = modeName?.let {
                    runCatching { PrayerAlertMode.valueOf(it) }.getOrNull()
                } ?: PrayerAlertMode.OFF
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
                runAsyncRefresh(context, updateWidget = true)
            }

            action == PrayerScheduler.ACTION_TRIGGER_IMSAK -> {
                AdzanService.showImsakReminder(context)
                runAsyncRefresh(context, updateWidget = false)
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
                runAsyncRefresh(context, updateWidget = true)
            }
        }
    }

    private fun runAsyncRefresh(context: Context, updateWidget: Boolean) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        refreshExecutor.execute {
            try {
                PrayerScheduler.rescheduleAll(appContext)
                if (updateWidget) PrayerWidgetProvider.updateAll(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val refreshExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mushafku-alarm-refresh").apply { isDaemon = true }
        }
    }
}
