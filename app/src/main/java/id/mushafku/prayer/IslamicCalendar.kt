package id.mushafku.prayer

import id.mushafku.data.SavedLocation
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

data class HijriDateParts(
    val year: Int,
    val month: Int,
    val day: Int,
) {
    val monthName: String get() = IslamicCalendar.monthName(month)
    fun format(): String = "$day $monthName $year H"
}

data class ImsakiyahDay(
    val ramadhanDay: Int,
    val gregorianDate: LocalDate,
    val schedule: DailySchedule,
)

data class IslamicEvent(
    val hijriLabel: String,
    val title: String,
    val note: String,
    val startDate: LocalDate,
    val endDate: LocalDate = startDate,
)

/**
 * Offline Hijri calendar, Ramadhan Imsakiyah, and Islamic observance calculator backed by
 * Android's built-in Umm al-Qura HijrahDate (API 26+).
 * Dates roll over at civil midnight rather than Maghrib and may differ by ±1 day from Kemenag RI sidang isbat.
 */
object IslamicCalendar {
    const val MIN_SUPPORTED_YEAR = 1400
    const val MAX_SUPPORTED_YEAR = 1500
    const val RAMADHAN_MONTH = 9
    private val MAX_SUPPORTED_DATE: LocalDate = LocalDate.from(HijrahDate.of(MAX_SUPPORTED_YEAR, 12, 29))

    private val MONTH_NAMES = listOf(
        "Muharram",
        "Safar",
        "Rabi'ul Awal",
        "Rabi'ul Akhir",
        "Jumadil Awal",
        "Jumadil Akhir",
        "Rajab",
        "Sya'ban",
        "Ramadhan",
        "Syawal",
        "Dzulqa'dah",
        "Dzulhijjah",
    )

    fun monthName(month: Int): String = MONTH_NAMES.getOrElse(month - 1) { "-" }

    fun toHijri(date: LocalDate): HijriDateParts? =
        runCatching {
            val h = HijrahDate.from(date)
            val year = h.get(ChronoField.YEAR)
            if (year !in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR) return null
            HijriDateParts(
                year = year,
                month = h.get(ChronoField.MONTH_OF_YEAR),
                day = h.get(ChronoField.DAY_OF_MONTH),
            )
        }.getOrNull()

    fun toGregorian(hYear: Int, hMonth: Int, hDay: Int): LocalDate? {
        if (hYear !in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR) return null
        return runCatching { LocalDate.from(HijrahDate.of(hYear, hMonth, hDay)) }.getOrNull()
    }

    /**
     * Returns the current Ramadhan year during months 1..9, or the upcoming Ramadhan year during months 10..12.
     */
    fun ramadhanYearFor(today: LocalDate): Int {
        val h = toHijri(today) ?: return if (today.isAfter(MAX_SUPPORTED_DATE)) MAX_SUPPORTED_YEAR else MIN_SUPPORTED_YEAR
        val year = if (h.month <= RAMADHAN_MONTH) h.year else h.year + 1
        return year.coerceIn(MIN_SUPPORTED_YEAR, MAX_SUPPORTED_YEAR)
    }

    fun ramadhanSchedule(location: SavedLocation, hYear: Int, offsetMinutes: Int = 0): List<ImsakiyahDay> {
        if (hYear !in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR) return emptyList()
        return runCatching {
            val first = HijrahDate.of(hYear, RAMADHAN_MONTH, 1)
            val totalDays = first.lengthOfMonth()
            val startGregorian = LocalDate.from(first)
            (1..totalDays).map { day ->
                val date = startGregorian.plusDays((day - 1).toLong())
                ImsakiyahDay(
                    ramadhanDay = day,
                    gregorianDate = date,
                    schedule = PrayerCalculator.calculate(location, date, offsetMinutes),
                )
            }
        }.getOrDefault(emptyList())
    }

    private data class EventSpec(
        val month: Int,
        val day: Int,
        val spanDays: Int = 1,
        val hijriLabel: String,
        val title: String,
        val note: String,
    )

    private val EVENT_SPECS = listOf(
        EventSpec(1, 1, 1, "1 Muharram", "Tahun Baru Islam", "Awal tahun Hijriah"),
        EventSpec(1, 10, 1, "10 Muharram", "Hari Asyura", "Anjuran puasa sunnah Asyura"),
        EventSpec(3, 12, 1, "12 Rabi'ul Awal", "Maulid Nabi Muhammad SAW", "Peringatan kelahiran Nabi"),
        EventSpec(7, 27, 1, "27 Rajab", "Isra Mi'raj Nabi Muhammad SAW", "Peringatan perintah sholat lima waktu"),
        EventSpec(8, 15, 1, "15 Sya'ban", "Nisfu Sya'ban", "Pertengahan bulan Sya'ban"),
        EventSpec(9, 1, 1, "1 Ramadhan", "Awal Puasa Ramadhan", "Hari pertama puasa wajib"),
        EventSpec(9, 17, 1, "17 Ramadhan", "Nuzulul Qur'an", "Peringatan turunnya Al-Qur'an"),
        EventSpec(10, 1, 1, "1 Syawal", "Hari Raya Idul Fitri", "Sholat Id dan hari kemenangan"),
        EventSpec(12, 9, 1, "9 Dzulhijjah", "Hari Arafah", "Anjuran puasa Arafah"),
        EventSpec(12, 10, 1, "10 Dzulhijjah", "Hari Raya Idul Adha", "Sholat Id dan ibadah kurban"),
        EventSpec(12, 11, 3, "11-13 Dzulhijjah", "Hari Tasyrik", "Hari makan dan minum, tidak berpuasa"),
    )

    fun eventsForYear(hYear: Int): List<IslamicEvent> {
        if (hYear !in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR) return emptyList()
        return EVENT_SPECS.mapNotNull { spec ->
            val start = runCatching { LocalDate.from(HijrahDate.of(hYear, spec.month, spec.day)) }.getOrNull()
                ?: return@mapNotNull null
            val end = start.plusDays((spec.spanDays - 1).toLong())
            IslamicEvent(
                hijriLabel = spec.hijriLabel,
                title = spec.title,
                note = spec.note,
                startDate = start,
                endDate = end,
            )
        }
    }
}
