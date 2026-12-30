package id.mushafku.prayer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import id.mushafku.R
import id.mushafku.data.UserStore
import id.mushafku.ui.MainActivity
import java.time.Instant
import java.time.ZoneId

class PrayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val views = buildViews(context)
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(context)
            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val location = UserStore(context).savedLocation
            val now = System.currentTimeMillis()
            val zoneId = runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
            val today = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
            val schedule = PrayerCalculator.calculate(location, today)
            val next = PrayerCalculator.nextPrayer(location, now)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                3001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            return RemoteViews(context.packageName, R.layout.widget_prayer).apply {
                setOnClickPendingIntent(R.id.widget_root, pending)
                setTextViewText(R.id.widget_location, location.label.substringBefore(','))
                setTextViewText(
                    R.id.widget_next,
                    "${next.slot.label} ${schedule.formatTime(next.epochMillis)}",
                )
                setTextViewText(R.id.time_subuh, schedule.formatTime(schedule.prayers.getValue(PrayerSlot.SUBUH)))
                setTextViewText(R.id.time_dzuhur, schedule.formatTime(schedule.prayers.getValue(PrayerSlot.DZUHUR)))
                setTextViewText(R.id.time_ashar, schedule.formatTime(schedule.prayers.getValue(PrayerSlot.ASHAR)))
                setTextViewText(R.id.time_maghrib, schedule.formatTime(schedule.prayers.getValue(PrayerSlot.MAGHRIB)))
                setTextViewText(R.id.time_isya, schedule.formatTime(schedule.prayers.getValue(PrayerSlot.ISYA)))
            }
        }
    }
}
