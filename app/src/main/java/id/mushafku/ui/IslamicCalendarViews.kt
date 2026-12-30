package id.mushafku.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mushafku.R
import id.mushafku.data.SavedLocation
import id.mushafku.prayer.IslamicCalendar
import id.mushafku.prayer.PrayerSlot
import id.mushafku.ui.theme.LocalExtraColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val IdLocale: Locale = Locale.forLanguageTag("id-ID")
private val ShortDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", IdLocale)
private val FullDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", IdLocale)

@Composable
fun ImsakiyahView(
    location: SavedLocation,
    today: LocalDate,
    ramadhanYear: Int,
    offsetMinutes: Int = 0,
    onYearChange: (Int) -> Unit,
) {
    val extra = LocalExtraColors.current
    val days = remember(location.lat, location.lon, location.tz, ramadhanYear, offsetMinutes) {
        IslamicCalendar.ramadhanSchedule(location, ramadhanYear, offsetMinutes)
    }
    val startDate = days.firstOrNull()?.gregorianDate
    val endDate = days.lastOrNull()?.gregorianDate
    val statusText = when {
        startDate == null || endDate == null -> ""
        today.isBefore(startDate) -> {
            val left = ChronoUnit.DAYS.between(today, startDate)
            "Dimulai dalam ±$left hari (${startDate.format(FullDateFmt)})"
        }
        !today.isAfter(endDate) -> {
            val currentDay = ChronoUnit.DAYS.between(startDate, today) + 1
            "Hari ke-$currentDay dari ${days.size} Ramadhan"
        }
        else -> "${startDate.format(ShortDateFmt)} – ${endDate.format(FullDateFmt)}"
    }

    YearSelectorCard(
        title = "Ramadhan $ramadhanYear H",
        subtitle = if (statusText.isEmpty()) location.shortLabel() else "${location.shortLabel()} · $statusText",
        year = ramadhanYear,
        onYearChange = onYearChange,
    )

    Spacer(Modifier.height(10.dp))

    Text(
        "Geser tabel ke kiri untuk melihat Dzuhur, Ashar, dan Isya.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(8.dp))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        // Order Imsak, Subuh, and Maghrib first so fasting essentials fit on a 360dp screen without scrolling.
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TableCell("Hari", 38.dp, bold = true, align = TextAlign.Start)
                TableCell("Tgl", 60.dp, bold = true, align = TextAlign.Start)
                TableCell("Imsak", 58.dp, bold = true)
                TableCell("Subuh", 58.dp, bold = true)
                TableCell("Maghrib", 62.dp, bold = true)
                TableCell("Dzuhur", 58.dp, bold = true)
                TableCell("Ashar", 58.dp, bold = true)
                TableCell("Isya", 58.dp, bold = true)
            }
            days.forEachIndexed { idx, row ->
                val isToday = row.gregorianDate == today
                val bg = if (isToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
                val fg = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                val muted = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                val s = row.schedule
                Row(
                    modifier = Modifier
                        .background(bg)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TableCell(row.ramadhanDay.toString(), 38.dp, bold = isToday, color = fg, align = TextAlign.Start)
                    TableCell(row.gregorianDate.format(ShortDateFmt), 60.dp, color = muted, align = TextAlign.Start)
                    TableCell(s.formatTime(s.imsakMillis), 58.dp, bold = isToday, color = fg)
                    TableCell(s.formatTime(s.prayers.getValue(PrayerSlot.SUBUH)), 58.dp, bold = isToday, color = fg)
                    TableCell(s.formatTime(s.prayers.getValue(PrayerSlot.MAGHRIB)), 62.dp, bold = true, color = if (isToday) fg else MaterialTheme.colorScheme.primary)
                    TableCell(s.formatTime(s.prayers.getValue(PrayerSlot.DZUHUR)), 58.dp, color = fg)
                    TableCell(s.formatTime(s.prayers.getValue(PrayerSlot.ASHAR)), 58.dp, color = fg)
                    TableCell(s.formatTime(s.prayers.getValue(PrayerSlot.ISYA)), 58.dp, color = fg)
                }
                if (idx < days.lastIndex) HorizontalDivider(color = extra.divider)
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    IsbatDisclaimer()
}

@Composable
fun MuslimCalendarView(
    today: LocalDate,
    hijriYear: Int,
    onYearChange: (Int) -> Unit,
) {
    val extra = LocalExtraColors.current
    val todayHijri = remember(today) { IslamicCalendar.toHijri(today) }
    val events = remember(hijriYear) { IslamicCalendar.eventsForYear(hijriYear) }
    val nextEvent = remember(events, today, hijriYear, todayHijri?.year) {
        events.firstOrNull { !it.endDate.isBefore(today) }
            ?: if (todayHijri != null && hijriYear == todayHijri.year && hijriYear < IslamicCalendar.MAX_SUPPORTED_YEAR) {
                // Keep countdown useful after Hari Tasyrik during the last ~16 days of Dzulhijjah.
                IslamicCalendar.eventsForYear(hijriYear + 1).firstOrNull()
            } else {
                null
            }
    }

    YearSelectorCard(
        title = "Kalender Muslim $hijriYear H",
        subtitle = todayHijri?.let { "Hari ini: ${it.format()}" } ?: "Tanggal Hijriah di luar rentang dukungan",
        year = hijriYear,
        onYearChange = onYearChange,
    )

    if (nextEvent != null) {
        val daysLeft = ChronoUnit.DAYS.between(today, nextEvent.startDate)
        val badge = when {
            daysLeft <= 0L -> "Berlangsung hari ini"
            else -> "$daysLeft hari lagi"
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Hari besar terdekat · $badge",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    nextEvent.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "${nextEvent.hijriLabel} · ${nextEvent.startDate.format(FullDateFmt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column {
            events.forEachIndexed { idx, event ->
                val isToday = !today.isBefore(event.startDate) && !today.isAfter(event.endDate)
                val isPast = event.endDate.isBefore(today)
                val daysLeft = ChronoUnit.DAYS.between(today, event.startDate)
                val dateRange = if (event.startDate == event.endDate) {
                    event.startDate.format(FullDateFmt)
                } else {
                    "${event.startDate.format(ShortDateFmt)} – ${event.endDate.format(FullDateFmt)}"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            event.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${event.hijriLabel} · ${event.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            dateRange,
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            ),
                            textAlign = TextAlign.End,
                        )
                        Text(
                            when {
                                isToday -> "Hari ini"
                                isPast -> "Lewat"
                                else -> "$daysLeft hari lagi"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                isToday -> MaterialTheme.colorScheme.primary
                                isPast -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                if (idx < events.lastIndex) HorizontalDivider(color = extra.divider)
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    IsbatDisclaimer()
}

@Composable
private fun YearSelectorCard(
    title: String,
    subtitle: String,
    year: Int,
    onYearChange: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                enabled = year > IslamicCalendar.MIN_SUPPORTED_YEAR,
                onClick = { onYearChange(year - 1) },
            ) {
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "Tahun Hijriah sebelumnya",
                    modifier = Modifier.size(20.dp).rotate(180f),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            IconButton(
                enabled = year < IslamicCalendar.MAX_SUPPORTED_YEAR,
                onClick = { onYearChange(year + 1) },
            ) {
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "Tahun Hijriah berikutnya",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    width: Dp,
    bold: Boolean = false,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    align: TextAlign = TextAlign.Center,
) {
    val scaledWidth = width * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Text(
        text = text,
        modifier = Modifier.width(scaledWidth),
        style = TextStyle(
            fontSize = 12.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            fontFeatureSettings = "tnum",
            color = color,
        ),
        textAlign = align,
        maxLines = 1,
    )
}

@Composable
private fun IsbatDisclaimer() {
    Text(
        "Tanggal Hijriah dihitung offline (Umm al-Qura). Awal Ramadhan, Idul Fitri, dan Idul Adha di Indonesia mengikuti sidang isbat Kemenag RI (dapat berbeda ±1 hari).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
