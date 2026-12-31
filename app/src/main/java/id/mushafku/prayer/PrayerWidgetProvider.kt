package id.mushafku.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import id.mushafku.R
import id.mushafku.data.AppJson
import id.mushafku.data.AppServices
import id.mushafku.data.DailyQuote

class PrayerWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            updateAll(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        var nextBoundaryMs = 0L
        appWidgetIds.forEach { id ->
            val minHeightDp = appWidgetManager.getAppWidgetOptions(id)
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val (views, boundary) = buildViewsAndNextBoundary(context, minHeightDp)
            nextBoundaryMs = boundary
            appWidgetManager.updateAppWidget(id, views)
        }
        if (nextBoundaryMs > 0L) scheduleNextRefresh(context, nextBoundaryMs)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val minHeightDp = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val (views, _) = buildViewsAndNextBoundary(context, minHeightDp)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(refreshPendingIntent(context))
        super.onDisabled(context)
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "id.mushafku.action.WIDGET_REFRESH"
        private const val MAX_WIDGET_HADITH_CHARS = 130
        private const val MIN_HEIGHT_FOR_QUOTE_DP = 135

        /**
         * Selects a short daily hadith so 2-line widget text stays complete without mid-sentence truncation.
         */
        fun pickDailyHadith(quotes: List<DailyQuote>, epochDay: Long): DailyQuote? {
            val pool = quotes.filter { it.kind == "hadits" && it.text.length <= MAX_WIDGET_HADITH_CHARS }
                .ifEmpty { quotes.filter { it.kind == "hadits" } }
            if (pool.isEmpty()) return null
            return pool[Math.floorMod(epochDay.toInt(), pool.size)]
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidgetProvider::class.java))
            if (ids.isEmpty()) return
            var nextBoundaryMs = 0L
            ids.forEach { id ->
                val minHeightDp = manager.getAppWidgetOptions(id)
                    .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                val (views, boundary) = buildViewsAndNextBoundary(context, minHeightDp)
                nextBoundaryMs = boundary
                manager.updateAppWidget(id, views)
            }
            if (nextBoundaryMs > 0L) scheduleNextRefresh(context, nextBoundaryMs)
        }

        private fun scheduleNextRefresh(context: Context, triggerAtMs: Long) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val pi = refreshPendingIntent(context)
            am.cancel(pi)
            // Non-exact RTC refresh updates the highlight, Hijri date, and hadith even when adzan alarms are off.
            am.set(AlarmManager.RTC, triggerAtMs + 5_000L, pi)
        }

        private fun refreshPendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                3002,
                Intent(context, PrayerWidgetProvider::class.java).apply { action = ACTION_WIDGET_REFRESH },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        @Volatile
        private var cachedHadiths: List<DailyQuote>? = null

        private fun loadDailyHadith(context: Context, epochDay: Long): DailyQuote? =
            runCatching {
                val hadiths = cachedHadiths ?: run {
                    val raw = context.assets.open("daily_quotes.json").bufferedReader().use { it.readText() }
                    AppJson.decodeFromString<List<DailyQuote>>(raw)
                        .filter { it.kind == "hadits" }
                        .also { cachedHadiths = it }
                }
                pickDailyHadith(hadiths, epochDay)
            }.getOrNull()

        private fun buildViewsAndNextBoundary(context: Context, minHeightDp: Int): Pair<RemoteViews, Long> {
            val store = AppServices.store(context)
            val location = store.savedLocation
            val offsetMin = store.prayerOffsetMinutes
            val now = System.currentTimeMillis()
            val zoneId = location.resolveZoneId()
            val today = java.time.Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
            val schedule = PrayerCalculator.calculate(location, today, offsetMin)
            val next = PrayerCalculator.nextPrayer(location, now, offsetMin)
            val nextMidnightMs = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val nextRefreshMs = minOf(next.epochMillis, nextMidnightMs)
            val hijri = IslamicCalendar.toHijri(today)
            val hadith = loadDailyHadith(context, today.toEpochDay())
            val showQuote = hadith != null && (minHeightDp <= 0 || minHeightDp >= MIN_HEIGHT_FOR_QUOTE_DP)
            val pending = PrayerScheduler.mainActivityPendingIntent(context, 3001)

            val slots = listOf(
                Triple(PrayerSlot.SUBUH, R.id.col_subuh, R.id.lbl_subuh to R.id.time_subuh),
                Triple(PrayerSlot.DZUHUR, R.id.col_dzuhur, R.id.lbl_dzuhur to R.id.time_dzuhur),
                Triple(PrayerSlot.ASHAR, R.id.col_ashar, R.id.lbl_ashar to R.id.time_ashar),
                Triple(PrayerSlot.MAGHRIB, R.id.col_maghrib, R.id.lbl_maghrib to R.id.time_maghrib),
                Triple(PrayerSlot.ISYA, R.id.col_isya, R.id.lbl_isya to R.id.time_isya),
            )

            val views = RemoteViews(context.packageName, R.layout.widget_prayer).apply {
                setOnClickPendingIntent(R.id.widget_root, pending)
                setTextViewText(R.id.widget_location, location.shortLabel())
                if (hijri != null) {
                    setViewVisibility(R.id.widget_hijri, View.VISIBLE)
                    setTextViewText(R.id.widget_hijri, hijri.format())
                } else {
                    setViewVisibility(R.id.widget_hijri, View.GONE)
                }
                // Surface Imsak here so it does not duplicate the highlighted next-prayer column below.
                setTextViewText(R.id.widget_next, "Imsak ${schedule.formatTime(schedule.imsakMillis)}")

                slots.forEach { (slot, colId, textIds) ->
                    val (lblId, timeId) = textIds
                    val isNext = slot == next.slot
                    setTextViewText(timeId, schedule.formatTime(schedule.prayers.getValue(slot)))
                    setInt(colId, "setBackgroundResource", if (isNext) R.drawable.widget_chip_bg else 0)
                    // Omit setTextColor on non-highlighted columns so XML @color tokens follow dark/Monet switches.
                    if (isNext) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            setColorStateList(lblId, "setTextColor", R.color.widget_accent_text)
                            setColorStateList(timeId, "setTextColor", R.color.widget_accent_text)
                        } else {
                            // Matches fixed #1F5E4B drawable/widget_chip_bg on API 26-30 so theme flips keep 7.61:1 contrast.
                            setTextColor(lblId, Color.WHITE)
                            setTextColor(timeId, Color.WHITE)
                        }
                    }
                }

                if (showQuote && hadith != null) {
                    setViewVisibility(R.id.widget_divider, View.VISIBLE)
                    setViewVisibility(R.id.widget_quote, View.VISIBLE)
                    setViewVisibility(R.id.widget_quote_source, View.VISIBLE)
                    setTextViewText(R.id.widget_quote, "“${hadith.text.trimEnd('.')}”")
                    setTextViewText(R.id.widget_quote_source, hadith.source)
                } else {
                    setViewVisibility(R.id.widget_divider, View.GONE)
                    setViewVisibility(R.id.widget_quote, View.GONE)
                    setViewVisibility(R.id.widget_quote_source, View.GONE)
                }
            }
            return views to nextRefreshMs
        }
    }
}
