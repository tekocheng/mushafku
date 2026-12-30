package id.mushafku.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class AudioDownloader(context: Context) {
    // Store audio in noBackupFilesDir so Android Auto Backup skips multi-MB MP3s.
    private val audioRoot = File(context.applicationContext.noBackupFilesDir, "audio")
    private val semaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)

    fun localFile(qariId: String, surahNumber: Int): File =
        fileFor(audioRoot, qariId, surahNumber)

    fun isDownloaded(qariId: String, surahNumber: Int): Boolean {
        val f = localFile(qariId, surahNumber)
        return f.isFile && f.length() > 0L
    }

    fun downloadedBytesForQari(qariId: String): Long {
        val dir = File(audioRoot, qariId)
        if (!dir.isDirectory) return 0L
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".mp3") }
            ?.sumOf { it.length() } ?: 0L
    }

    fun downloadedCountForQari(qariId: String): Int {
        val dir = File(audioRoot, qariId)
        if (!dir.isDirectory) return 0
        return dir.listFiles()?.count { it.isFile && it.name.endsWith(".mp3") && it.length() > 0L } ?: 0
    }

    fun deleteSurah(qariId: String, surahNumber: Int): Boolean {
        val target = localFile(qariId, surahNumber)
        val part = File(target.parentFile, "${target.name}.part")
        part.delete()
        return !target.exists() || target.delete()
    }

    fun deleteQari(qariId: String): Boolean {
        val dir = File(audioRoot, qariId)
        return !dir.exists() || dir.deleteRecursively()
    }

    suspend fun download(
        qariId: String,
        surahNumber: Int,
        httpsUrl: String,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(httpsUrl.startsWith("https://")) { "URL audio harus HTTPS" }
            val target = localFile(qariId, surahNumber)
            if (target.isFile && target.length() > 0L) {
                onProgress(1f)
                return@runCatching target
            }
            semaphore.withPermit {
                val conn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mushafku/0.1")
                }
                try {
                    val code = conn.responseCode
                    if (code != HttpURLConnection.HTTP_OK) {
                        error("Gagal mengunduh (HTTP $code)")
                    }
                    val contentLength = conn.contentLengthLong
                    conn.inputStream.use { input ->
                        var lastPercent = -1
                        writeAtomically(
                            input = input,
                            target = target,
                            expectedBytes = contentLength,
                            deletePartOnError = false,
                            onProgress = { p ->
                                val pct = (p * 100f).toInt()
                                if (pct != lastPercent) {
                                    lastPercent = pct
                                    onProgress(p)
                                }
                            },
                        )
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }
    }

    companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 2

        fun fileFor(root: File, qariId: String, surahNumber: Int): File {
            val safeQari = qariId.filter { it.isDigit() }.ifEmpty { QariCatalog.DEFAULT_ID }
            val name = String.format(Locale.ROOT, "%03d.mp3", surahNumber)
            return File(File(root, safeQari), name)
        }

        /**
         * Writes into a sibling .part file and only renames to .mp3 after a full, non-empty read.
         */
        fun writeAtomically(
            input: InputStream,
            target: File,
            expectedBytes: Long,
            deletePartOnError: Boolean,
            onProgress: (Float) -> Unit = {},
        ): File {
            target.parentFile?.mkdirs()
            val part = File(target.parentFile, "${target.name}.part")
            if (part.exists()) part.delete()
            try {
                var written = 0L
                val buf = ByteArray(16 * 1024)
                part.outputStream().use { out ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        written += read
                        if (expectedBytes > 0L) {
                            onProgress((written.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    out.flush()
                }
                if (written <= 0L) error("File audio kosong")
                if (expectedBytes > 0L && written != expectedBytes) {
                    error("Unduhan terputus ($written dari $expectedBytes byte)")
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                onProgress(1f)
                return target
            } catch (t: Throwable) {
                if (deletePartOnError && part.exists()) part.delete()
                throw t
            }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.ROOT, "%.0f KB", kb)
            val mb = kb / 1024.0
            return String.format(Locale.ROOT, "%.1f MB", mb)
        }
    }
}
