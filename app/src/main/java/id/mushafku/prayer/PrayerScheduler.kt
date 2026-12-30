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
    NOTIF_ADZAN("Notif adzan", "Suara adzan bawaan tanpa alarm, berhenti saat digeser"),
    ADZAN("Alarm adzan", "Alarm suara penuh (menembus mode hening)"),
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
    // Kemenag RI parameters: Fajr 20°, Isha 18°, Shafi'i Asr, +2 min ihtiyat margin plus optional user offset.
    fun kemenagParameters(offsetMinutes: Int = 0): CalculationParameters {
        val adj = offsetMinutes.coerceIn(MIN_OFFSET_MIN, MAX_OFFSET_MIN)
        return CalculationMethod.SINGAPORE.parameters.copy(
            madhab = Madhab.SHAFI,
            methodAdjustments = PrayerAdjustments(),
            prayerAdjustments = PrayerAdjustments(
                fajr = 2 + adj,
                sunrise = adj,
                dhuhr = 2 + adj,
                asr = 2 + adj,
                maghrib = 2 + adj,
                isha = 2 + adj,
            ),
        )
    }

    const val MIN_OFFSET_MIN = -10
    const val MAX_OFFSET_MIN = 10

    fun calculate(location: SavedLocation, date: LocalDate, offsetMinutes: Int = 0): DailySchedule {
        val zoneId = runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
        val coords = Coordinates(location.lat, location.lon)
        val components = DateComponents(date.year, date.monthValue, date.dayOfMonth)
        val times = PrayerTimes(coords, components, kemenagParameters(offsetMinutes))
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

    fun nextPrayer(location: SavedLocation, nowMillis: Long, offsetMinutes: Int = 0): NextPrayer {
        val zoneId = runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val todaySchedule = calculate(location, today, offsetMinutes)
        PrayerSlot.entries.forEach { slot ->
            val t = todaySchedule.prayers.getValue(slot)
            if (t > nowMillis) return NextPrayer(slot, t)
        }
        val tomorrow = calculate(location, today.plusDays(1), offsetMinutes)
        return NextPrayer(PrayerSlot.SUBUH, tomorrow.prayers.getValue(PrayerSlot.SUBUH))
    }

    fun qiblaDirectionDegrees(lat: Double, lon: Double): Double =
        Qibla(Coordinates(lat, lon)).direction
}

internal enum class AlarmScheduleKind { NONE, ALARM_CLOCK, EXACT, INEXACT }

object PrayerScheduler {
    const val ACTION_TRIGGER_ADZAN = "id.mushafku.action.TRIGGER_ADZAN"
    const val ACTION_TRIGGER_IMSAK = "id.mushafku.action.TRIGGER_IMSAK"
    const val ACTION_STOP_ADZAN = "id.mushafku.action.STOP_ADZAN"
    const val EXTRA_SLOT_KEY = "slot_key"
    const val EXTRA_ALERT_MODE = "alert_mode"
    private const val IMSAK_REQUEST_CODE = 1006

    internal fun resolveScheduleKind(mode: PrayerAlertMode, canScheduleExact: Boolean): AlarmScheduleKind =
        when {
            mode == PrayerAlertMode.OFF -> AlarmScheduleKind.NONE
            mode == PrayerAlertMode.ADZAN && canScheduleExact -> AlarmScheduleKind.ALARM_CLOCK
            canScheduleExact -> AlarmScheduleKind.EXACT
            else -> AlarmScheduleKind.INEXACT
        }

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
        val offsetMin = store.prayerOffsetMinutes
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val zoneId = runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
        val today = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val todaySchedule = PrayerCalculator.calculate(location, today, offsetMin)
        val tomorrowSchedule = PrayerCalculator.calculate(location, today.plusDays(1), offsetMin)
        val exact = canScheduleExact(context)

        PrayerSlot.entries.forEach { slot ->
            val mode = modes[slot] ?: PrayerAlertMode.OFF
            val pi = triggerPendingIntent(context, slot, mode)
            am.cancel(pi)
            val kind = resolveScheduleKind(mode, exact)
            if (kind == AlarmScheduleKind.NONE) return@forEach
            val targetTime = nextTriggerMillis(
                todayTime = todaySchedule.prayers.getValue(slot),
                tomorrowTime = tomorrowSchedule.prayers.getValue(slot),
                nowMillis = now,
            )
            when (kind) {
                AlarmScheduleKind.NONE -> Unit
                AlarmScheduleKind.ALARM_CLOCK -> {
                    val showIntent = PendingIntent.getActivity(
                        context,
                        slot.requestCode + 100,
                        Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    // setAlarmClock still needs SCHEDULE_EXACT_ALARM on API 33+; fall back if denied or revoked.
                    if (runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(targetTime, showIntent), pi) }.isFailure) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, pi)
                    }
                }
                AlarmScheduleKind.EXACT -> {
                    if (runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, pi) }.isFailure) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, pi)
                    }
                }
                AlarmScheduleKind.INEXACT -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, pi)
            }
        }

        val imsakPi = imsakPendingIntent(context)
        am.cancel(imsakPi)
        if (store.imsakReminderEnabled) {
            val targetTime = nextTriggerMillis(
                todayTime = todaySchedule.imsakMillis,
                tomorrowTime = tomorrowSchedule.imsakMillis,
                nowMillis = now,
            )
            val imsakKind = resolveScheduleKind(PrayerAlertMode.SILENT, exact)
            if (imsakKind == AlarmScheduleKind.EXACT) {
                if (runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, imsakPi) }.isFailure) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, imsakPi)
                }
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, imsakPi)
            }
        }
    }

    fun imsakPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AdzanReceiver::class.java).apply {
            action = ACTION_TRIGGER_IMSAK
        }
        return PendingIntent.getBroadcast(
            context,
            IMSAK_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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
