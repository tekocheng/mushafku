package id.mushafku.prayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AdzanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PrayerScheduler.ACTION_TRIGGER_ADZAN -> {
                val slotKey = intent.getStringExtra(PrayerScheduler.EXTRA_SLOT_KEY) ?: return
                val svcIntent = Intent(context, AdzanService::class.java).apply {
                    action = PrayerScheduler.ACTION_TRIGGER_ADZAN
                    putExtra(PrayerScheduler.EXTRA_SLOT_KEY, slotKey)
                }
                ContextCompat.startForegroundService(context, svcIntent)
                // Schedule the next occurrence immediately so daily alarms never drop.
                PrayerScheduler.rescheduleAll(context)
                PrayerWidgetProvider.updateAll(context)
            }

            PrayerScheduler.ACTION_STOP_ADZAN -> {
                context.stopService(Intent(context, AdzanService::class.java))
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> {
                PrayerScheduler.rescheduleAll(context)
                PrayerWidgetProvider.updateAll(context)
            }
        }
    }
}
