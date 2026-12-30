package id.mushafku.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class AudioDownloader(context: Context) {
    // Store audio in noBackupFilesDir so Android Auto Backup skips multi-MB MP3s.
    private val audioRoot = File(context.applicationContext.noBackupFilesDir, "audio")
    private val semaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)

    fun localFile(qariId: String, surahNumber: Int): File =
        fileFor(audioRoot, qariId, surahNumber)

    fun localAyahFile(qariId: String, surahNumber: Int, ayatNumber: Int): File =
        ayahFileFor(audioRoot, qariId, surahNumber, ayatNumber)

    fun isDownloaded(qariId: String, surahNumber: Int): Boolean {
        val f = localFile(qariId, surahNumber)
        return f.isFile && f.length() > 0L
    }

    fun isAyahDownloaded(qariId: String, surahNumber: Int, ayatNumber: Int): Boolean {
        val f = localAyahFile(qariId, surahNumber, ayatNumber)
        return f.isFile && f.length() > 0L
    }

    fun downloadedAyahNumbers(qariId: String, surahNumber: Int): Set<Int> {
        val dir = ayahDirFor(audioRoot, qariId, surahNumber)
        return ayahNumbersInDir(dir)
    }

    fun downloadedAyahCount(qariId: String, surahNumber: Int): Int =
        downloadedAyahNumbers(qariId, surahNumber).size

    fun statsForQari(qariId: String): Pair<Int, Long> =
        statsForDir(File(audioRoot, safeQari(qariId)))

    fun deleteSurah(qariId: String, surahNumber: Int): Boolean {
        val target = localFile(qariId, surahNumber)
        val part = File(target.parentFile, "${target.name}.part")
        part.delete()
        return !target.exists() || target.delete()
    }

    fun deleteAyah(qariId: String, surahNumber: Int, ayatNumber: Int): Boolean {
        val target = localAyahFile(qariId, surahNumber, ayatNumber)
        val part = File(target.parentFile, "${target.name}.part")
        part.delete()
        return !target.exists() || target.delete()
    }

    fun deleteSurahAyahs(qariId: String, surahNumber: Int): Boolean {
        val dir = ayahDirFor(audioRoot, qariId, surahNumber)
        return !dir.exists() || dir.deleteRecursively()
    }

    fun deleteQari(qariId: String): Boolean {
        val dir = File(audioRoot, safeQari(qariId))
        return !dir.exists() || dir.deleteRecursively()
    }

    suspend fun download(
        qariId: String,
        surahNumber: Int,
        httpsUrl: String,
        onProgress: (Float) -> Unit,
    ): Result<File> = downloadToTarget(localFile(qariId, surahNumber), httpsUrl, onProgress)

    suspend fun downloadAyah(
        qariId: String,
        surahNumber: Int,
        ayatNumber: Int,
        httpsUrl: String,
        onProgress: (Float) -> Unit,
    ): Result<File> = downloadToTarget(localAyahFile(qariId, surahNumber, ayatNumber), httpsUrl, onProgress)

    suspend fun downloadToTarget(
        target: File,
        httpsUrl: String,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(httpsUrl.startsWith("https://")) { "URL audio harus HTTPS" }
            if (target.isFile && target.length() > 0L) {
                onProgress(1f)
                return@runCatching target
            }
            withTargetLock(target) {
                if (target.isFile && target.length() > 0L) {
                    onProgress(1f)
                    return@withTargetLock target
                }
                semaphore.withPermit {
                    val conn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Mushafku")
                    }
                    val ctx = currentCoroutineContext()
                    val cancelHandle = ctx[Job]?.invokeOnCompletion { cause ->
                        if (cause != null) runCatching { conn.disconnect() }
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
                                deletePartOnError = true,
                                onProgress = { p ->
                                    val pct = (p * 100f).toInt()
                                    if (pct != lastPercent) {
                                        lastPercent = pct
                                        onProgress(p)
                                    }
                                },
                                isCancelled = { !ctx.isActive },
                            )
                        }
                    } finally {
                        cancelHandle?.dispose()
                        conn.disconnect()
                    }
                }
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 2

        // shortcut: mutex map grows per unique downloaded file path; bounded in practice (~6.5k audio/update files max).
        private val targetLocks = ConcurrentHashMap<String, Mutex>()

        suspend fun <T> withTargetLock(target: File, block: suspend () -> T): T {
            val key = runCatching { target.canonicalPath }.getOrDefault(target.absolutePath)
            val mutex = targetLocks.getOrPut(key) { Mutex() }
            return mutex.withLock { block() }
        }

        private fun safeQari(qariId: String): String =
            qariId.filter { it.isDigit() }.ifEmpty { QariCatalog.DEFAULT_ID }

        fun fileFor(root: File, qariId: String, surahNumber: Int): File {
            val name = String.format(Locale.ROOT, "%03d.mp3", surahNumber)
            return File(File(root, safeQari(qariId)), name)
        }

        fun ayahDirFor(root: File, qariId: String, surahNumber: Int): File {
            val padded = String.format(Locale.ROOT, "%03d", surahNumber)
            return File(File(File(root, safeQari(qariId)), "ayah"), padded)
        }

        fun ayahFileFor(root: File, qariId: String, surahNumber: Int, ayatNumber: Int): File {
            val name = String.format(Locale.ROOT, "%03d%03d.mp3", surahNumber, ayatNumber)
            return File(ayahDirFor(root, qariId, surahNumber), name)
        }

        fun statsForDir(dir: File): Pair<Int, Long> {
            if (!dir.isDirectory) return 0 to 0L
            var count = 0
            var bytes = 0L
            dir.walkTopDown().forEach { f ->
                if (f.isFile && f.name.endsWith(".mp3") && f.length() > 0L) {
                    count++
                    bytes += f.length()
                }
            }
            return count to bytes
        }

        fun ayahNumbersInDir(dir: File): Set<Int> {
            if (!dir.isDirectory) return emptySet()
            return dir.listFiles()
                ?.mapNotNull { f ->
                    if (f.isFile && f.name.endsWith(".mp3") && f.length() > 0L && f.name.length >= 10) {
                        f.name.substring(3, f.name.length - 4).toIntOrNull()
                    } else {
                        null
                    }
                }
                ?.toSet()
                ?: emptySet()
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
            isCancelled: () -> Boolean = { false },
        ): File {
            target.parentFile?.mkdirs()
            val part = File(target.parentFile, "${target.name}.part")
            if (part.exists()) part.delete()
            try {
                var written = 0L
                val buf = ByteArray(16 * 1024)
                part.outputStream().use { out ->
                    while (true) {
                        if (isCancelled()) throw CancellationException("Unduhan dibatalkan")
                        val read = input.read(buf)
                        if (read == -1) break
                        if (isCancelled()) throw CancellationException("Unduhan dibatalkan")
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
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                onProgress(1f)
                return target
            } catch (t: Throwable) {
                if (deletePartOnError && part.exists()) part.delete()
                if (t !is CancellationException && isCancelled()) {
                    throw CancellationException("Unduhan dibatalkan")
                }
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
