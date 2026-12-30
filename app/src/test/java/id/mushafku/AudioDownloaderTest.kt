package id.mushafku

import id.mushafku.data.AudioDownloader
import id.mushafku.data.QariCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

class AudioDownloaderTest {
    @Test
    fun derivesPerAyahUrlFromEquranFullUrl() {
        val full = "https://cdn.equran.id/audio-full/Misyari-Rasyid-Al-Afasi/002.mp3"
        assertEquals(
            "https://cdn.equran.id/audio-partial/Misyari-Rasyid-Al-Afasi/002255.mp3",
            QariCatalog.ayahAudioUrl(full, 2, 255),
        )
        assertEquals(
            "https://cdn.equran.id/audio-full/nested/audio-partial/x/001001.mp3",
            QariCatalog.ayahAudioUrl("https://cdn.equran.id/audio-full/nested/audio-full/x/001.mp3", 1, 1),
        )
        assertNull(QariCatalog.ayahAudioUrl("http://insecure/audio-full/x/001.mp3", 1, 1))
        assertNull(QariCatalog.ayahAudioUrl("https://cdn.equran.id/other/001.mp3", 1, 1))
        assertNull(QariCatalog.ayahAudioUrl(full, 0, 1))
        assertNull(QariCatalog.ayahAudioUrl(full, 115, 1))
        assertNull(QariCatalog.ayahAudioUrl(full, 1, 0))
        assertNull(QariCatalog.ayahAudioUrl(full, 1, -1))
    }

    @Test
    fun interruptedDownloadLeavesPartFileAndNeverCreatesMp3() {
        val dir = Files.createTempDirectory("mushafku-dl-test").toFile()
        try {
            val target = AudioDownloader.fileFor(dir, "05", 1)
            val truncated = ByteArray(100) { 1 }
            var failed = false
            try {
                AudioDownloader.writeAtomically(
                    input = ByteArrayInputStream(truncated),
                    target = target,
                    expectedBytes = 500L,
                    deletePartOnError = false,
                )
            } catch (_: IllegalStateException) {
                failed = true
            }
            assertTrue("Expected truncated read to fail", failed)
            assertFalse("Target MP3 must not exist after interrupted read", target.exists())
            assertTrue("Sibling .part file should exist", File(target.parentFile, "001.mp3.part").isFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun completeDownloadRenamesAtomically() {
        val dir = Files.createTempDirectory("mushafku-dl-ok").toFile()
        try {
            val target = AudioDownloader.fileFor(dir, "05", 114)
            val bytes = ByteArray(256) { 7 }
            val result = AudioDownloader.writeAtomically(
                input = ByteArrayInputStream(bytes),
                target = target,
                expectedBytes = bytes.size.toLong(),
                deletePartOnError = false,
            )
            assertEquals(target.absolutePath, result.absolutePath)
            assertTrue(target.isFile)
            assertEquals(256L, target.length())
            assertFalse(File(target.parentFile, "114.mp3.part").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun deletePartOnErrorRemovesPartialAndPreservesExistingTarget() {
        val dir = Files.createTempDirectory("mushafku-dl-cleanup").toFile()
        try {
            val target = AudioDownloader.fileFor(dir, "05", 2)
            target.parentFile?.mkdirs()
            val original = ByteArray(64) { 3 }
            target.writeBytes(original)

            var failed = false
            try {
                AudioDownloader.writeAtomically(
                    input = ByteArrayInputStream(ByteArray(10) { 9 }),
                    target = target,
                    expectedBytes = 50L,
                    deletePartOnError = true,
                )
            } catch (_: IllegalStateException) {
                failed = true
            }
            assertTrue(failed)
            assertFalse(File(target.parentFile, "002.mp3.part").exists())
            assertTrue(target.readBytes().contentEquals(original))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun unknownLengthAndEmptyStreamAreHandledSafely() {
        val dir = Files.createTempDirectory("mushafku-dl-edge").toFile()
        try {
            val chunked = AudioDownloader.fileFor(dir, "05", 3)
            val payload = ByteArray(128) { 5 }
            AudioDownloader.writeAtomically(
                input = ByteArrayInputStream(payload),
                target = chunked,
                expectedBytes = -1L,
                deletePartOnError = true,
            )
            assertEquals(128L, chunked.length())

            val empty = AudioDownloader.fileFor(dir, "05", 4)
            var failed = false
            try {
                AudioDownloader.writeAtomically(
                    input = ByteArrayInputStream(ByteArray(0)),
                    target = empty,
                    expectedBytes = -1L,
                    deletePartOnError = true,
                )
            } catch (_: IllegalStateException) {
                failed = true
            }
            assertTrue(failed)
            assertFalse(empty.exists())
            assertFalse(File(empty.parentFile, "004.mp3.part").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun safeQariMaxBytesAndMp3HeaderValidation() {
        assertEquals("05", AudioDownloader.safeQari("../05"))
        assertEquals(QariCatalog.DEFAULT_ID, AudioDownloader.safeQari("abc"))

        val dir = Files.createTempDirectory("mushafku-dl-validate").toFile()
        try {
            val oversized = AudioDownloader.fileFor(dir, "05", 5)
            var tooBig = false
            try {
                AudioDownloader.writeAtomically(
                    input = ByteArrayInputStream(ByteArray(64) { 1 }),
                    target = oversized,
                    expectedBytes = -1L,
                    maxBytes = 32L,
                )
            } catch (_: IllegalStateException) {
                tooBig = true
            }
            assertTrue(tooBig)
            assertFalse(oversized.exists())

            val html = AudioDownloader.fileFor(dir, "05", 6)
            var badHeader = false
            try {
                AudioDownloader.writeAtomically(
                    input = ByteArrayInputStream("<html>error</html>".toByteArray()),
                    target = html,
                    expectedBytes = -1L,
                    validateMp3Header = true,
                )
            } catch (_: IllegalStateException) {
                badHeader = true
            }
            assertTrue(badHeader)
            assertFalse(html.exists())

            val id3 = AudioDownloader.fileFor(dir, "05", 7)
            val id3Bytes = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0)
            AudioDownloader.writeAtomically(
                input = ByteArrayInputStream(id3Bytes),
                target = id3,
                expectedBytes = id3Bytes.size.toLong(),
                validateMp3Header = true,
            )
            assertTrue(id3.isFile)

            val mpeg = AudioDownloader.fileFor(dir, "05", 8)
            val mpegBytes = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
            AudioDownloader.writeAtomically(
                input = ByteArrayInputStream(mpegBytes),
                target = mpeg,
                expectedBytes = mpegBytes.size.toLong(),
                validateMp3Header = true,
            )
            assertTrue(mpeg.isFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun statsForDirCountsFullAndAyahMp3AndIgnoresPartAndEmptyFiles() {
        val root = Files.createTempDirectory("mushafku-stats").toFile()
        try {
            val qariDir = File(root, "05").apply { mkdirs() }
            File(qariDir, "001.mp3").writeBytes(ByteArray(100))
            File(qariDir, "002.mp3.part").writeBytes(ByteArray(500))
            File(qariDir, "empty.mp3").writeBytes(ByteArray(0))
            val ayahDir = File(qariDir, "ayah/002").apply { mkdirs() }
            File(ayahDir, "002001.mp3").writeBytes(ByteArray(40))
            File(ayahDir, "002002.mp3").writeBytes(ByteArray(60))
            File(ayahDir, "002003.mp3").writeBytes(ByteArray(0))
            val (count, bytes) = AudioDownloader.statsForDir(qariDir)
            assertEquals(3, count)
            assertEquals(200L, bytes)
            File(ayahDir, "bad.mp3").writeBytes(ByteArray(10))
            File(ayahDir, "002abc.mp3").writeBytes(ByteArray(10))
            assertEquals(setOf(1, 2), AudioDownloader.ayahNumbersInDir(ayahDir))
        } finally {
            root.deleteRecursively()
        }
    }
}
