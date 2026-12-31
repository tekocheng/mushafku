package id.mushafku

import id.mushafku.data.CityPreset
import id.mushafku.data.DailyQuote
import id.mushafku.data.QariCatalog
import id.mushafku.data.SurahDetail
import id.mushafku.data.SurahSummary
import id.mushafku.data.SurahTafsir
import id.mushafku.data.normalizeKemenagArabic
import id.mushafku.prayer.PrayerWidgetProvider
import id.mushafku.ui.matchesRegionQuery
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.time.ZoneId

class QuranDatasetIntegrityTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun quranDir(): File {
        val fromApp = File("src/main/assets/quran")
        return if (fromApp.isDirectory) fromApp else File("app/src/main/assets/quran")
    }

    @Test
    fun checksumsAndVerseCountsMatchCanonicalQuran() {
        val root = quranDir()
        assertTrue("Missing assets/quran directory: ${root.absolutePath}", root.isDirectory)

        val sumsFromApp = File("src/test/resources/quran/SHA256SUMS.txt")
        val sumsFile = if (sumsFromApp.isFile) sumsFromApp else File("app/src/test/resources/quran/SHA256SUMS.txt")
        val shaLines = sumsFile.readLines().filter { it.isNotBlank() }
        assertEquals("SHA256SUMS.txt must cover index + 114 surah + 114 tafsir", 229, shaLines.size)

        val listedPaths = mutableSetOf<String>()
        shaLines.forEach { line ->
            val (expectedHash, relPath) = line.split("  ", limit = 2)
            listedPaths += relPath
            val file = File(root, relPath)
            assertTrue("Missing file $relPath", file.isFile)
            val actualHash = MessageDigest.getInstance("SHA-256")
                .digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }
            assertEquals("Checksum mismatch for $relPath", expectedHash, actualHash)
        }
        val actualJsonPaths = root.walkTopDown()
            .filter { it.isFile && it.extension == "json" }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toSet()
        assertEquals("Unlisted JSON files found in assets/quran", listedPaths, actualJsonPaths)

        val index = json.decodeFromString<List<SurahSummary>>(File(root, "index.json").readText())
        assertEquals(114, index.size)
        val expectedQariIds = QariCatalog.all.map { it.id }.toSet()

        var totalAyat = 0
        var totalTafsir = 0
        index.forEach { s ->
            val padded = "%03d".format(s.nomor)
            val detail = json.decodeFromString<SurahDetail>(File(root, "surah/$padded.json").readText())
            val tafsir = json.decodeFromString<SurahTafsir>(File(root, "tafsir/$padded.json").readText())
            assertEquals(s.nomor, detail.nomor)
            assertEquals(s.nomor, tafsir.nomor)
            assertEquals(s.jumlahAyat, detail.ayat.size)
            assertEquals(s.jumlahAyat, tafsir.tafsir.size)
            assertEquals(expectedQariIds, detail.audioFull.keys)
            assertTrue(detail.audioFull.values.all { url ->
                url.startsWith("https://") && QariCatalog.ayahAudioUrl(url, s.nomor, 1) != null
            })
            assertEquals((1..s.jumlahAyat).toList(), detail.ayat.map { it.nomorAyat })
            assertEquals((1..s.jumlahAyat).toList(), tafsir.tafsir.map { it.ayat })
            assertTrue(
                detail.ayat.all {
                    it.teksArab.isNotBlank() && it.teksLatin.isNotBlank() && it.teksIndonesia.isNotBlank()
                },
            )
            assertTrue(detail.ayat.all { '\u08D6' !in normalizeKemenagArabic(it.teksArab) })
            assertTrue(tafsir.tafsir.all { it.teks.isNotBlank() })
            totalAyat += detail.ayat.size
            totalTafsir += tafsir.tafsir.size
        }
        assertEquals(6236, totalAyat)
        assertEquals(6236, totalTafsir)

        val citiesFile = File(root.parentFile, "cities.json")
        assertTrue("Missing assets/cities.json", citiesFile.isFile)
        val cities = json.decodeFromString<List<CityPreset>>(citiesFile.readText())
        assertEquals("Expected all 514 Indonesian kabupaten/kota in cities.json", 514, cities.size)
        assertEquals("Expected 38 provinces in cities.json", 38, cities.map { it.province }.toSet().size)
        assertEquals("Duplicate city names in cities.json", cities.size, cities.map { it.name }.toSet().size)
        val validZones = setOf("Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura")
        cities.forEach { city ->
            assertTrue("Blank name or province in cities.json", city.name.isNotBlank() && city.province.isNotBlank())
            assertTrue("Invalid lat for ${city.name}", city.lat in -12.0..7.0)
            assertTrue("Invalid lon for ${city.name}", city.lon in 94.0..142.0)
            assertTrue("Unexpected tz ${city.tz} for ${city.name}", city.tz in validZones)
            ZoneId.of(city.tz)
        }
        val kabBandung = cities.first { it.name == "Kab. Bandung" }
        assertTrue(matchesRegionQuery(kabBandung, "kabupaten bandung"))
        assertTrue(matchesRegionQuery(kabBandung, "kab bandung"))
        assertTrue(matchesRegionQuery(kabBandung, "jawa barat"))
        assertFalse(matchesRegionQuery(kabBandung, "makassar"))

        val quotesFile = File(root.parentFile, "daily_quotes.json")
        assertTrue("Missing assets/daily_quotes.json", quotesFile.isFile)
        val quotes = json.decodeFromString<List<DailyQuote>>(quotesFile.readText())
        assertTrue("Expected at least 10 daily quotes", quotes.size >= 10)
        assertTrue(quotes.all { it.kind in setOf("ayat", "hadits") && it.text.isNotBlank() && it.source.isNotBlank() })
        assertNotNull(
            "Widget must find at least one short hadith in daily_quotes.json",
            PrayerWidgetProvider.pickDailyHadith(quotes, epochDay = 0L),
        )

        val juzList = id.mushafku.data.JuzCatalog.all
        assertEquals("JuzCatalog must contain 30 Juz", 30, juzList.size)
        assertEquals((1..30).toList(), juzList.map { it.number })
        var prevKey = -1
        juzList.forEach { juz ->
            assertTrue("Juz ${juz.number} surah out of range", juz.startSurah in 1..114)
            val key = juz.startSurah * 1000 + juz.startAyat
            assertTrue("Juz ${juz.number} must be strictly after previous", key > prevKey)
            prevKey = key
            val padded = "%03d".format(juz.startSurah)
            val detail = json.decodeFromString<SurahDetail>(File(root, "surah/$padded.json").readText())
            val startVerse = detail.ayat.firstOrNull { it.nomorAyat == juz.startAyat }
            assertNotNull("Juz ${juz.number} missing ${juz.startSurah}:${juz.startAyat}", startVerse)
            assertTrue(
                "Juz ${juz.number} expected Latin prefix '${juz.expectedLatinPrefix}' got '${startVerse!!.teksLatin.take(20)}'",
                startVerse.teksLatin.startsWith(juz.expectedLatinPrefix),
            )
        }
    }
}
