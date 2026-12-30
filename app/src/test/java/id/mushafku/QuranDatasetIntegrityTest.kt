package id.mushafku

import id.mushafku.data.DailyQuote
import id.mushafku.data.SurahDetail
import id.mushafku.data.SurahSummary
import id.mushafku.data.SurahTafsir
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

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

        val shaLines = File(root, "SHA256SUMS.txt").readLines().filter { it.isNotBlank() }
        assertTrue("SHA256SUMS.txt must cover index + 114 surah + 114 tafsir", shaLines.size == 229)

        shaLines.forEach { line ->
            val (expectedHash, relPath) = line.split("  ", limit = 2)
            val file = File(root, relPath)
            assertTrue("Missing file $relPath", file.isFile)
            val actualHash = MessageDigest.getInstance("SHA-256")
                .digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }
            assertEquals("Checksum mismatch for $relPath", expectedHash, actualHash)
        }

        val index = json.decodeFromString<List<SurahSummary>>(File(root, "index.json").readText())
        assertEquals(114, index.size)

        var totalAyat = 0
        var totalTafsir = 0
        index.forEach { s ->
            val padded = "%03d".format(s.nomor)
            val detail = json.decodeFromString<SurahDetail>(File(root, "surah/$padded.json").readText())
            val tafsir = json.decodeFromString<SurahTafsir>(File(root, "tafsir/$padded.json").readText())
            assertEquals(s.jumlahAyat, detail.ayat.size)
            assertEquals(s.jumlahAyat, tafsir.tafsir.size)
            assertTrue(detail.ayat.all { it.teksArab.isNotBlank() && it.teksIndonesia.isNotBlank() })
            totalAyat += detail.ayat.size
            totalTafsir += tafsir.tafsir.size
        }
        assertEquals(6236, totalAyat)
        assertEquals(6236, totalTafsir)

        val quotesFile = File(root.parentFile, "daily_quotes.json")
        assertTrue("Missing assets/daily_quotes.json", quotesFile.isFile)
        val quotes = json.decodeFromString<List<DailyQuote>>(quotesFile.readText())
        assertTrue("Expected at least 10 daily quotes", quotes.size >= 10)
        assertTrue(quotes.all { it.text.isNotBlank() && it.source.isNotBlank() })
    }
}
