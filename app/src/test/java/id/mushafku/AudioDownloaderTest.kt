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
        assertNull(QariCatalog.ayahAudioUrl("http://insecure/audio-full/x/001.mp3", 1, 1))
        assertNull(QariCatalog.ayahAudioUrl("https://cdn.equran.id/other/001.mp3", 1, 1))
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
            val (count, bytes) = AudioDownloader.statsForDir(qariDir)
            assertEquals(3, count)
            assertEquals(200L, bytes)
            assertEquals(setOf(1, 2), AudioDownloader.ayahNumbersInDir(ayahDir))
        } finally {
            root.deleteRecursively()
        }
    }
}
