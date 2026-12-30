package id.mushafku.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerAdjustments
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.Qibla
import com.batoulapps.adhan2.data.DateComponents
import id.mushafku.data.SavedLocation
import id.mushafku.data.UserStore
import id.mushafku.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class PrayerSlot(val key: String, val label: String, val requestCode: Int, val isFajr: Boolean = false) {
    SUBUH("subuh", "Subuh", 1001, isFajr = true),
    DZUHUR("dzuhur", "Dzuhur", 1002),
    ASHAR("ashar", "Ashar", 1003),
    MAGHRIB("maghrib", "Maghrib", 1004),
    ISYA("isya", "Isya", 1005),
}

enum class PrayerAlertMode(val label: String, val description: String) {
    OFF("Mati", "Tidak ada pengingat"),
    SILENT("Notif saja", "Notifikasi biasa tanpa adzan"),
    ADZAN("Adzan", "Alarm suara adzan lengkap"),
}

data class DailySchedule(
    val date: LocalDate,
    val zoneId: ZoneId,
    val imsakMillis: Long,
    val sunriseMillis: Long,
    val prayers: Map<PrayerSlot, Long>,
) {
    fun formatTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime().format(TIME_FORMAT)

    companion object {
        private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    }
}

data class NextPrayer(
    val slot: PrayerSlot,
    val epochMillis: Long,
)

object PrayerCalculator {
    // Kemenag RI parameters: Fajr 20°, Isha 18°, Shafi'i Asr, +2 min ihtiyat margin.
    // shortcut: uses uniform +2 min ihtiyat matching common SIHAT schedules; verified within +-2 min in PrayerAndQiblaTest.
    fun kemenagParameters(): CalculationParameters =
        CalculationMethod.SINGAPORE.parameters.copy(
            madhab = Madhab.SHAFI,
            methodAdjustments = PrayerAdjustments(),
            prayerAdjustments = PrayerAdjustments(
                fajr = 2,
                sunrise = 0,
                dhuhr = 2,
                asr = 2,
                maghrib = 2,
                isha = 2,
            ),
        )

    fun calculate(location: SavedLocation, date: LocalDate): DailySchedule {
        val zoneId = runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
        val coords = Coordinates(location.lat, location.lon)
        val components = DateComponents(date.year, date.monthValue, date.dayOfMonth)
        val times = PrayerTimes(coords, components, kemenagParameters())
        val fajrMs = times.fajr.toEpochMilliseconds()
        return DailySchedule(
            date = date,
            zoneId = zoneId,
            imsakMillis = fajrMs - 10L * 60_000L,
            sunriseMillis = times.sunrise.toEpochMilliseconds(),
            prayers = mapOf(
                PrayerSlot.SUBUH to fajrMs,
                PrayerSlot.DZUHUR to times.dhuhr.toEpochMilliseconds(),
                PrayerSlot.ASHAR to times.asr.toEpochMilliseconds(),
                PrayerSlot.MAGHRIB to times.maghrib.toEpochMilliseconds(),
                PrayerSlot.ISYA to times.isha.toEpochMilliseconds(),
            ),
        )
    }

    fun nextPrayer(location: SavedLocation, nowMillis: Long): NextPrayer {
        val zoneId = runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val todaySchedule = calculate(location, today)
        PrayerSlot.entries.forEach { slot ->
            val t = todaySchedule.prayers.getValue(slot)
            if (t > nowMillis) return NextPrayer(slot, t)
        }
        val tomorrow = calculate(location, today.plusDays(1))
        return NextPrayer(PrayerSlot.SUBUH, tomorrow.prayers.getValue(PrayerSlot.SUBUH))
    }

    fun qiblaDirectionDegrees(lat: Double, lon: Double): Double =
        Qibla(Coordinates(lat, lon)).direction
}

object PrayerScheduler {
    const val ACTION_TRIGGER_ADZAN = "id.mushafku.action.TRIGGER_ADZAN"
    const val ACTION_STOP_ADZAN = "id.mushafku.action.STOP_ADZAN"
    const val EXTRA_SLOT_KEY = "slot_key"
    const val EXTRA_ALERT_MODE = "alert_mode"

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    fun nextTriggerMillis(todayTime: Long, tomorrowTime: Long, nowMillis: Long): Long =
        if (todayTime > nowMillis + 5_000L) todayTime else tomorrowTime

    fun rescheduleAll(context: Context) {
        val store = UserStore(context)
        val location = store.savedLocation
        val modes = store.getAlarmModes()
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val zoneId = runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
        val today = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val todaySchedule = PrayerCalculator.calculate(location, today)
        val tomorrowSchedule = PrayerCalculator.calculate(location, today.plusDays(1))
        val exact = canScheduleExact(context)

        PrayerSlot.entries.forEach { slot ->
            val pi = triggerPendingIntent(context, slot, modes[slot] ?: PrayerAlertMode.OFF)
            am.cancel(pi)
            val mode = modes[slot] ?: PrayerAlertMode.OFF
            if (mode == PrayerAlertMode.OFF) return@forEach
            val targetTime = nextTriggerMillis(
                todayTime = todaySchedule.prayers.getValue(slot),
                tomorrowTime = tomorrowSchedule.prayers.getValue(slot),
                nowMillis = now,
            )
            if (mode == PrayerAlertMode.ADZAN) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    slot.requestCode + 100,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                // setAlarmClock stays exempt from API 33+ SCHEDULE_EXACT_ALARM denial and Doze.
                am.setAlarmClock(AlarmManager.AlarmClockInfo(targetTime, showIntent), pi)
            } else if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, pi)
            }
        }
    }

    fun triggerPendingIntent(
        context: Context,
        slot: PrayerSlot,
        mode: PrayerAlertMode = PrayerAlertMode.ADZAN,
    ): PendingIntent {
        val intent = Intent(context, AdzanReceiver::class.java).apply {
            action = ACTION_TRIGGER_ADZAN
            putExtra(EXTRA_SLOT_KEY, slot.key)
            putExtra(EXTRA_ALERT_MODE, mode.name)
        }
        return PendingIntent.getBroadcast(
            context,
            slot.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
