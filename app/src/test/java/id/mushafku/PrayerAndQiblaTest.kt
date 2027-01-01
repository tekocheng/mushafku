package id.mushafku

import androidx.media3.common.Player
import id.mushafku.data.AudioPlaybackMode
import id.mushafku.data.AyatItem
import id.mushafku.data.DailyQuote
import id.mushafku.data.SavedLocation
import id.mushafku.data.UserStore
import id.mushafku.prayer.AlarmScheduleKind
import id.mushafku.prayer.IslamicCalendar
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.prayer.PrayerSlot
import id.mushafku.prayer.PrayerWidgetProvider
import id.mushafku.qibla.HeadingMath
import id.mushafku.ui.AppTab
import id.mushafku.ui.formatAyatShareText
import id.mushafku.ui.nextPlaybackTarget
import id.mushafku.ui.pillTabBoundsPx
import id.mushafku.ui.playingAyatForSurah
import id.mushafku.ui.resolvePagerPillState
import id.mushafku.ui.resolvePillDragTarget
import id.mushafku.ui.resolvePlaylistStartIndex
import id.mushafku.ui.resolveRepeatMode
import id.mushafku.ui.toArabicDigits
import id.mushafku.ui.truncateGraphemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

class PrayerAndQiblaTest {
    private val date = LocalDate.of(2026, 12, 1)

    // Reference times fetched live from GET https://equran.id/api/v2/shalat on 2026-12-30.
    private fun assertCityParity(
        label: String,
        lat: Double,
        lon: Double,
        tz: String,
        expectedSubuh: String,
        expectedDzuhur: String,
        expectedAshar: String,
        expectedMaghrib: String,
        expectedIsya: String,
        toleranceMin: Long = 3L,
    ) {
        val loc = SavedLocation(label, lat, lon, tz)
        val sched = PrayerCalculator.calculate(loc, date)
        val expected = mapOf(
            PrayerSlot.SUBUH to expectedSubuh,
            PrayerSlot.DZUHUR to expectedDzuhur,
            PrayerSlot.ASHAR to expectedAshar,
            PrayerSlot.MAGHRIB to expectedMaghrib,
            PrayerSlot.ISYA to expectedIsya,
        )
        expected.forEach { (slot, hhmm) ->
            val actual = LocalTime.parse(sched.formatTime(sched.prayers.getValue(slot)))
            val ref = LocalTime.parse(hhmm)
            val diffSec = abs(actual.toSecondOfDay() - ref.toSecondOfDay()).toLong()
            assertTrue(
                "$label ${slot.label}: actual=$actual ref=$ref diff=${diffSec}s (> ${toleranceMin * 60L}s)",
                diffSec <= toleranceMin * 60L,
            )
        }
        // Assert timezone-aware ordering.
        val times = PrayerSlot.entries.map { sched.prayers.getValue(it) }
        assertTrue("$label times must increase monotonically", times == times.sorted())
        assertEquals(ZoneId.of(tz), sched.zoneId)
    }

    @Test
    fun kemenagParityAcrossIndonesianTimeZones() {
        assertCityParity("Jakarta", -6.2088, 106.8456, "Asia/Jakarta", "04:06", "11:45", "15:10", "17:58", "19:13")
        assertCityParity("Banda Aceh", 5.5483, 95.3238, "Asia/Jakarta", "05:13", "12:31", "15:53", "18:26", "19:39")
        assertCityParity("Makassar", -5.1477, 119.4327, "Asia/Makassar", "04:18", "11:55", "15:19", "18:06", "19:21")
        assertCityParity("Jayapura", -2.5337, 140.7181, "Asia/Jayapura", "03:58", "11:30", "14:54", "17:37", "18:51")
    }

    @Test
    fun qiblaBearingsMatchReference() {
        assertEquals(295.15, PrayerCalculator.qiblaDirectionDegrees(-6.2088, 106.8456), 0.15)
        assertEquals(292.48, PrayerCalculator.qiblaDirectionDegrees(-5.1477, 119.4327), 0.15)
        assertEquals(291.34, PrayerCalculator.qiblaDirectionDegrees(-2.5337, 140.7181), 0.15)
        assertEquals(292.17, PrayerCalculator.qiblaDirectionDegrees(5.5483, 95.3238), 0.15)
    }

    @Test
    fun compassSmoothingHandlesNorthWrapAround() {
        assertEquals(2f, HeadingMath.shortestAngleDelta(359f, 1f), 0.001f)
        assertEquals(-2f, HeadingMath.shortestAngleDelta(1f, 359f), 0.001f)
        assertEquals(45f, HeadingMath.shortestAngleDelta(250f, 295f), 0.001f)
        assertEquals(-45f, HeadingMath.shortestAngleDelta(340f, 295f), 0.001f)
        val smoothed = HeadingMath.smoothAngle(359f, 1f, alpha = 0.5f)
        assertEquals(0f, smoothed, 0.001f)
        assertTrue(HeadingMath.isAligned(358f, 1.0, toleranceDeg = 5f))
        assertEquals("Barat Laut", HeadingMath.cardinalLabel(295.15))
        assertEquals("Utara", HeadingMath.cardinalLabel(359.0))
        assertEquals("Utara", HeadingMath.cardinalLabel(1.0))
    }

    @Test
    fun nextPrayerWrapsAfterIshaToTomorrowSubuh() {
        val jakarta = SavedLocation("Jakarta", -6.2088, 106.8456, "Asia/Jakarta")
        val today = PrayerCalculator.calculate(jakarta, date)
        val afterIsha = today.prayers.getValue(PrayerSlot.ISYA) + 60_000L
        val next = PrayerCalculator.nextPrayer(jakarta, afterIsha)
        val tomorrow = PrayerCalculator.calculate(jakarta, date.plusDays(1))
        assertEquals(PrayerSlot.SUBUH, next.slot)
        assertEquals(tomorrow.prayers.getValue(PrayerSlot.SUBUH), next.epochMillis)

        // Positive ihtiyat pushes today's late Isya past midnight boundary relative to offset=0.
        val justAfterBaseIsha = today.prayers.getValue(PrayerSlot.ISYA) + 60_000L
        val nextOffset = PrayerCalculator.nextPrayer(jakarta, justAfterBaseIsha, offsetMinutes = 10)
        assertEquals(PrayerSlot.ISYA, nextOffset.slot)
        assertEquals(today.prayers.getValue(PrayerSlot.ISYA) + 10L * 60_000L, nextOffset.epochMillis)
    }

    @Test
    fun alarmModeMigrationAndCatalogValidation() {
        val migrated = UserStore.resolveAlarmModes(null, setOf("subuh", "maghrib"))
        assertEquals(PrayerAlertMode.ADZAN, migrated[PrayerSlot.SUBUH])
        assertEquals(PrayerAlertMode.OFF, migrated[PrayerSlot.DZUHUR])
        assertEquals(PrayerAlertMode.ADZAN, migrated[PrayerSlot.MAGHRIB])

        val corrupt = UserStore.resolveAlarmModes("{not-json", setOf("ashar"))
        assertEquals(PrayerAlertMode.ADZAN, corrupt[PrayerSlot.ASHAR])
        assertEquals(PrayerAlertMode.OFF, corrupt[PrayerSlot.SUBUH])

        val parsed = UserStore.resolveAlarmModes(
            """{"subuh":"ADZAN","dzuhur":"SILENT","ashar":"BOGUS","maghrib":"NOTIF_ADZAN"}""",
            setOf("isya"),
        )
        assertEquals(PrayerAlertMode.ADZAN, parsed[PrayerSlot.SUBUH])
        assertEquals(PrayerAlertMode.SILENT, parsed[PrayerSlot.DZUHUR])
        assertEquals(PrayerAlertMode.OFF, parsed[PrayerSlot.ASHAR])
        assertEquals(PrayerAlertMode.NOTIF_ADZAN, parsed[PrayerSlot.MAGHRIB])
        assertEquals(PrayerAlertMode.OFF, parsed[PrayerSlot.ISYA])

        assertEquals(MuazinCatalog.regular.size, MuazinCatalog.regular.map { it.id }.toSet().size)
        assertTrue(MuazinCatalog.regularById(MuazinCatalog.DEFAULT_REGULAR_ID).isBundled)
        assertTrue(MuazinCatalog.fajrById(MuazinCatalog.DEFAULT_FAJR_ID).isBundled)
        assertTrue(MuazinCatalog.regular.all { it.downloadUrl == null || it.downloadUrl.startsWith("https://") })
    }

    @Test
    fun nextTriggerMillisAdvancesToTomorrowWithinFiveSeconds() {
        val now = 1_000_000L
        val tomorrow = 87_400_000L
        assertEquals(1_006_000L, PrayerScheduler.nextTriggerMillis(1_006_000L, tomorrow, now))
        assertEquals(tomorrow, PrayerScheduler.nextTriggerMillis(1_005_000L, tomorrow, now))
        assertEquals(tomorrow, PrayerScheduler.nextTriggerMillis(999_000L, tomorrow, now))
    }

    @Test
    fun alarmScheduleKindAndRepeatModeMatchPermissionsAndQueueSize() {
        assertEquals(AlarmScheduleKind.NONE, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.OFF, canScheduleExact = true))
        assertEquals(AlarmScheduleKind.NONE, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.OFF, canScheduleExact = false))
        assertEquals(AlarmScheduleKind.ALARM_CLOCK, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.ADZAN, canScheduleExact = true))
        assertEquals(AlarmScheduleKind.INEXACT, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.ADZAN, canScheduleExact = false))
        assertEquals(AlarmScheduleKind.EXACT, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.NOTIF_ADZAN, canScheduleExact = true))
        assertEquals(AlarmScheduleKind.INEXACT, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.NOTIF_ADZAN, canScheduleExact = false))
        assertEquals(AlarmScheduleKind.EXACT, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.SILENT, canScheduleExact = true))
        assertEquals(AlarmScheduleKind.INEXACT, PrayerScheduler.resolveScheduleKind(PrayerAlertMode.SILENT, canScheduleExact = false))

        assertEquals(Player.REPEAT_MODE_OFF, resolveRepeatMode(AudioPlaybackMode.SINGLE, itemCount = 1))
        assertEquals(Player.REPEAT_MODE_OFF, resolveRepeatMode(AudioPlaybackMode.AUTO_NEXT, itemCount = 7))
        assertEquals(Player.REPEAT_MODE_ONE, resolveRepeatMode(AudioPlaybackMode.REPEAT_ONE, itemCount = 1))
        assertEquals(Player.REPEAT_MODE_ONE, resolveRepeatMode(AudioPlaybackMode.REPEAT_ONE, itemCount = 7))
        assertEquals(Player.REPEAT_MODE_ONE, resolveRepeatMode(AudioPlaybackMode.REPEAT_SURAH, itemCount = 1))
        assertEquals(Player.REPEAT_MODE_ALL, resolveRepeatMode(AudioPlaybackMode.REPEAT_SURAH, itemCount = 7))
    }

    @Test
    fun islamicCalendarComputesRamadhanAndMajorEventsOffline() {
        val jakarta = SavedLocation("Jakarta", -6.2088, 106.8456, "Asia/Jakarta")
        val ramadhanYear = IslamicCalendar.ramadhanYearFor(LocalDate.of(2026, 12, 30))
        val schedule = IslamicCalendar.ramadhanSchedule(jakarta, ramadhanYear)
        assertTrue("Ramadhan length must be 29 or 30, got ${schedule.size}", schedule.size in 29..30)
        assertTrue(schedule.all { it.schedule.imsakMillis < it.schedule.prayers.getValue(PrayerSlot.SUBUH) })
        assertTrue(
            schedule.all {
                it.schedule.prayers.getValue(PrayerSlot.SUBUH) < it.schedule.prayers.getValue(PrayerSlot.MAGHRIB)
            },
        )
        val startOfRamadhan = IslamicCalendar.toGregorian(ramadhanYear, 9, 1)
        assertNotNull(startOfRamadhan)
        assertEquals(schedule.first().gregorianDate, startOfRamadhan)

        assertNull(IslamicCalendar.toHijri(LocalDate.of(1970, 1, 1)))
        assertNull(IslamicCalendar.toGregorian(1200, 1, 1))
        assertTrue(IslamicCalendar.ramadhanSchedule(jakarta, 1200).isEmpty())
        assertTrue(IslamicCalendar.eventsForYear(1200).isEmpty())
        assertEquals(1500, IslamicCalendar.ramadhanYearFor(LocalDate.of(2100, 1, 1)))
        assertEquals("-", IslamicCalendar.monthName(0))
        assertEquals("-", IslamicCalendar.monthName(13))

        val events = IslamicCalendar.eventsForYear(1448)
        assertEquals(11, events.size)
        assertTrue(events.any { it.title.contains("Maulid Nabi") && it.hijriLabel == "12 Rabi'ul Awal" })
        assertTrue(events.any { it.title.contains("Isra Mi'raj") && it.hijriLabel == "27 Rajab" })
        assertTrue(events.any { it.title.contains("Idul Fitri") && it.hijriLabel == "1 Syawal" })
        assertTrue(events.any { it.title.contains("Idul Adha") && it.hijriLabel == "10 Dzulhijjah" })
        assertEquals(events.map { it.startDate }, events.map { it.startDate }.sorted())
        assertEquals("Lokasi GPS", SavedLocation("GPS (-6.209, 106.846)", -6.209, 106.846, "Asia/Jakarta", isGps = true).shortLabel())
        assertEquals("Jakarta", jakarta.shortLabel())

        val quotes = listOf(
            DailyQuote("ayat", "Ayat pendek", "QS. X"),
            DailyQuote("hadits", "Janganlah kamu marah.", "HR. Bukhari No. 6116"),
            DailyQuote("hadits", "x".repeat(200), "HR. Bukhari Panjang"),
        )
        val picked = PrayerWidgetProvider.pickDailyHadith(quotes, epochDay = 7L)
        assertEquals("hadits", picked?.kind)
        assertEquals("Janganlah kamu marah.", picked?.text)
    }

    @Test
    fun prayerOffsetShareTextArabicDigitsAndAutoNextWork() {
        val jakarta = SavedLocation("Jakarta", -6.2088, 106.8456, "Asia/Jakarta")
        val base = PrayerCalculator.calculate(jakarta, date, offsetMinutes = 0)
        val plus3 = PrayerCalculator.calculate(jakarta, date, offsetMinutes = 3)
        val clampedHigh = PrayerCalculator.calculate(jakarta, date, offsetMinutes = 99)
        val clampedLow = PrayerCalculator.calculate(jakarta, date, offsetMinutes = -99)
        assertEquals(3L * 60_000L, plus3.prayers.getValue(PrayerSlot.SUBUH) - base.prayers.getValue(PrayerSlot.SUBUH))
        assertEquals(3L * 60_000L, plus3.imsakMillis - base.imsakMillis)
        assertEquals(10L * 60_000L, clampedHigh.prayers.getValue(PrayerSlot.MAGHRIB) - base.prayers.getValue(PrayerSlot.MAGHRIB))
        assertEquals(-10L * 60_000L, clampedLow.prayers.getValue(PrayerSlot.MAGHRIB) - base.prayers.getValue(PrayerSlot.MAGHRIB))

        assertEquals(0, resolvePlaylistStartIndex(listOf("05:1:2", "05:1:3"), "05:1:2"))
        assertEquals(1, resolvePlaylistStartIndex(listOf("05:1:2", "05:1:3"), "05:1:3"))
        assertEquals(0, resolvePlaylistStartIndex(listOf("05:1:2", "05:1:3"), "05:1:1"))

        assertEquals("١٢٣", toArabicDigits(123))
        assertEquals("بِسْمِ", truncateGraphemes("بِسْمِ اللّٰهِ", 3))
        val share = formatAyatShareText(
            "Al-Fatihah",
            1,
            AyatItem(1, "بِسْمِ اللّٰهِ \u08D6", "Bismillāh", "Dengan nama Allah"),
        )
        assertTrue(share.contains("QS. Al-Fatihah (1): 1"))
        assertTrue(share.contains("Dengan nama Allah"))
        assertFalse(share.contains('—'))
        assertFalse(share.contains('\u08D6'))
        assertTrue(share.contains('ع'))

        val counts = mapOf(1 to 7, 2 to 286, 114 to 6)
        assertEquals(1 to 2, nextPlaybackTarget("05:1:1", counts))
        assertEquals(2 to 1, nextPlaybackTarget("05:1:7", counts))
        assertNull(nextPlaybackTarget("05:114:6", counts))
        assertEquals(2 to null, nextPlaybackTarget("05:1", counts))
        assertNull(nextPlaybackTarget("05:114", counts))
        assertNull(nextPlaybackTarget("invalid", counts))

        assertEquals(3, playingAyatForSurah("05:1:3", "05", 1))
        assertNull(playingAyatForSurah("05:1", "05", 1))
        assertNull(playingAyatForSurah("01:1:3", "05", 1))
        assertNull(playingAyatForSurah("05:2:3", "05", 1))
    }

    @Test
    fun backupValidationSearchNormalizationAndDisposeGuardWork() {
        assertTrue(id.mushafku.ui.shouldSaveLastReadOnDispose(exitingSurah = 1, activeSurah = 0))
        assertTrue(id.mushafku.ui.shouldSaveLastReadOnDispose(exitingSurah = 1, activeSurah = 1))
        assertFalse(id.mushafku.ui.shouldSaveLastReadOnDispose(exitingSurah = 1, activeSurah = 2))

        assertEquals(
            "بسم الله الرحمن الرحيم",
            id.mushafku.data.QuranRepository.normalizeArabicSearch("بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ \u08D6"),
        )
        assertEquals(
            "bismillahirrahmanirrahimi",
            id.mushafku.data.QuranRepository.normalizeLatinSearch("Bismillāhir-raḥmānir-raḥīm(i)."),
        )
        assertEquals(
            "alhamdu lillahi",
            id.mushafku.data.QuranRepository.normalizeLatinSearch("Al-ḥamdu  lillāhi"),
        )

        val validJson = """
            {
              "version": 1,
              "bookmarks": [
                {"surah": 1, "surahName": "Al-Fatihah", "ayat": 1, "previewArab": "بِسْمِ"},
                {"surah": 1, "surahName": "Al-Fatihah", "ayat": 1, "previewArab": "dup"},
                {"surah": 999, "surahName": "Bad", "ayat": 1, "previewArab": "x"}
              ],
              "lastReadSurah": 2,
              "lastReadAyat": 255,
              "savedLocation": {"label": "Bandung", "lat": -6.9175, "lon": 107.6191, "tz": "Asia/Jakarta", "isGps": false},
              "prayerOffsetMinutes": 42
            }
        """.trimIndent()
        val parsed = UserStore.parseAndValidateBackup(validJson)
        assertEquals(1, parsed.bookmarks.size)
        assertEquals(2, parsed.lastReadSurah)
        assertEquals(255, parsed.lastReadAyat)
        assertEquals(10, parsed.prayerOffsetMinutes)
        assertEquals("Bandung", parsed.savedLocation?.label)

        val badLocJson = """{"version":1,"savedLocation":{"label":"Bad","lat":999.0,"lon":0.0,"tz":"Asia/Jakarta"}}"""
        assertNull(UserStore.parseAndValidateBackup(badLocJson).savedLocation)

        var badVersionThrew = false
        try {
            UserStore.parseAndValidateBackup("""{"version":99}""")
        } catch (_: IllegalArgumentException) {
            badVersionThrew = true
        }
        assertTrue(badVersionThrew)
    }

    @Test
    fun pagerPillTransitionAndDragBoundsStayInSync() {
        val dragging = resolvePagerPillState(
            scrolling = true,
            currentPage = AppTab.PRAYER.ordinal,
            settledPage = AppTab.QURAN.ordinal,
            activeTabName = AppTab.QURAN.name,
            programmaticTarget = null,
        )
        assertEquals(AppTab.PRAYER, dragging.previewTab)
        assertEquals(AppTab.QURAN.name, dragging.activeTabName)
        assertFalse(dragging.triggerHaptic)

        // Settling updates activeTabName and clears previewTab together so the pill cannot flash the old tab.
        val settled = resolvePagerPillState(
            scrolling = false,
            currentPage = AppTab.PRAYER.ordinal,
            settledPage = AppTab.PRAYER.ordinal,
            activeTabName = AppTab.QURAN.name,
            programmaticTarget = null,
        )
        assertEquals(AppTab.PRAYER.name, settled.activeTabName)
        assertNull(settled.previewTab)
        assertTrue(settled.triggerHaptic)
        assertTrue(settled.clearSettingsSection)

        // Rapid tap glide ignores intermediate pages and only clears programmaticTarget at the target page.
        val midGlide = resolvePagerPillState(
            scrolling = true,
            currentPage = AppTab.QIBLA.ordinal,
            settledPage = AppTab.QURAN.ordinal,
            activeTabName = AppTab.SETTINGS.name,
            programmaticTarget = AppTab.SETTINGS.ordinal,
        )
        assertNull(midGlide.previewTab)
        assertEquals(AppTab.SETTINGS.ordinal, midGlide.programmaticTarget)

        val glideDone = resolvePagerPillState(
            scrolling = false,
            currentPage = AppTab.SETTINGS.ordinal,
            settledPage = AppTab.SETTINGS.ordinal,
            activeTabName = AppTab.SETTINGS.name,
            programmaticTarget = AppTab.SETTINGS.ordinal,
        )
        assertNull(glideDone.programmaticTarget)
        assertNull(glideDone.previewTab)
        assertFalse(glideDone.triggerHaptic)

        val bounds = pillTabBoundsPx(rowWidthPx = 310f, tabCount = 5, selectedIndex = 0, minTabWidthPx = 48f)
        assertEquals(5, bounds.size)
        assertEquals(0f, bounds.first().first, 0.001f)
        assertEquals(310f, bounds.last().second, 0.001f)
        assertEquals(110f, bounds[0].second - bounds[0].first, 0.001f)
        assertEquals(50f, bounds[1].second - bounds[1].first, 0.001f)
        assertEquals(0, resolvePillDragTarget(50f, 310f, 5, 0, 48f))
        assertEquals(1, resolvePillDragTarget(115f, 310f, 5, 0, 48f))
        assertEquals(4, resolvePillDragTarget(500f, 310f, 5, 0, 48f))
        assertEquals(0, resolvePillDragTarget(-20f, 310f, 5, 0, 48f))

        // Narrow row clamps unselected tabs to minTabWidthPx and trims selected tab to keep total width exact.
        val narrow = pillTabBoundsPx(rowWidthPx = 288f, tabCount = 5, selectedIndex = 2, minTabWidthPx = 48f)
        assertEquals(48f, narrow[0].second - narrow[0].first, 0.001f)
        assertEquals(96f, narrow[2].second - narrow[2].first, 0.001f)
        assertEquals(288f, narrow.last().second, 0.001f)
    }
}
