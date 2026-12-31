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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class AudioDownloader(context: Context) {
    // Keep downloaded MP3s in noBackupFilesDir separately from app prefs/files (allowBackup is also false).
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

    fun downloadedAyahNumbers(qariId: String, surahNumber: Int): Set<Int> =
        ayahNumbersInDir(ayahDirFor(audioRoot, qariId, surahNumber))

    fun statsForQari(qariId: String): Pair<Int, Long> =
        statsForDir(File(audioRoot, safeQari(qariId)))

    suspend fun deleteSurah(qariId: String, surahNumber: Int): Boolean = withContext(Dispatchers.IO) {
        val target = localFile(qariId, surahNumber)
        withTargetLock(target) {
            File(target.parentFile, "${target.name}.part").delete()
            !target.exists() || target.delete()
        }
    }

    suspend fun deleteAyah(qariId: String, surahNumber: Int, ayatNumber: Int): Boolean = withContext(Dispatchers.IO) {
        val target = localAyahFile(qariId, surahNumber, ayatNumber)
        withTargetLock(target) {
            File(target.parentFile, "${target.name}.part").delete()
            !target.exists() || target.delete()
        }
    }

    private suspend fun deleteDirLocked(dir: File): Boolean {
        if (!dir.exists()) return true
        var ok = true
        dir.walkBottomUp().forEach { entry ->
            if (entry.isFile) {
                val baseTarget = if (entry.name.endsWith(".part")) {
                    File(entry.parentFile, entry.name.removeSuffix(".part"))
                } else {
                    entry
                }
                withTargetLock(baseTarget) {
                    if (entry.exists() && !entry.delete()) ok = false
                }
            } else if (entry.list().isNullOrEmpty()) {
                if (!entry.delete() && entry.exists()) ok = false
            }
        }
        return ok
    }

    suspend fun deleteSurahAyahs(qariId: String, surahNumber: Int): Boolean = withContext(Dispatchers.IO) {
        deleteDirLocked(ayahDirFor(audioRoot, qariId, surahNumber))
    }

    suspend fun deleteQari(qariId: String): Boolean = withContext(Dispatchers.IO) {
        deleteDirLocked(File(audioRoot, safeQari(qariId)))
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
        try {
            require(httpsUrl.startsWith("https://")) { "URL audio harus HTTPS" }
            if (target.isFile && target.length() > 0L) {
                onProgress(1f)
                return@withContext Result.success(target)
            }
            withTargetLock(target) {
                if (target.isFile && target.length() > 0L) {
                    onProgress(1f)
                    return@withTargetLock Result.success(target)
                }
                semaphore.withPermit {
                    Result.success(
                        downloadHttpsToFile(
                            httpsUrl = httpsUrl,
                            target = target,
                            userAgent = "Mushafku",
                            maxBytes = MAX_AUDIO_BYTES,
                            rejectTextContentType = true,
                            requireMp3Header = true,
                            onProgress = onProgress,
                        ),
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val MAX_CONCURRENT_DOWNLOADS = 2
        const val MAX_AUDIO_BYTES = 100L * 1024L * 1024L

        private val disconnectExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mushafku-http-cancel").apply { isDaemon = true }
        }

        // shortcut: mutex map grows per unique downloaded file path; bounded in practice (~6.5k audio/update files max).
        private val targetLocks = ConcurrentHashMap<String, Mutex>()

        internal fun disconnectAsync(conn: HttpURLConnection) {
            disconnectExecutor.execute { runCatching { conn.disconnect() } }
        }

        internal fun openHttpsConnection(
            httpsUrl: String,
            userAgent: String,
            connectTimeoutMs: Int = 15_000,
            readTimeoutMs: Int = 30_000,
            accept: String? = null,
        ): HttpURLConnection {
            require(httpsUrl.startsWith("https://")) { "URL harus HTTPS" }
            return (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                if (accept != null) setRequestProperty("Accept", accept)
            }
        }

        internal fun readTextBounded(input: InputStream, maxBytes: Int): String {
            val out = ByteArrayOutputStream(minOf(maxBytes, 8 * 1024))
            val buf = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) error("Respons melebihi batas ukuran ($maxBytes byte)")
                out.write(buf, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }

        internal suspend fun downloadHttpsToFile(
            httpsUrl: String,
            target: File,
            userAgent: String,
            maxBytes: Long,
            rejectTextContentType: Boolean,
            requireMp3Header: Boolean,
            onProgress: (Float) -> Unit,
        ): File {
            val conn = openHttpsConnection(httpsUrl, userAgent)
            val ctx = currentCoroutineContext()
            val cancelHandle = ctx[Job]?.invokeOnCompletion { cause ->
                if (cause != null) disconnectAsync(conn)
            }
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    error("Gagal mengunduh (HTTP $code)")
                }
                if (conn.url.protocol != "https") {
                    error("Redirect non-HTTPS ditolak")
                }
                val contentType = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
                if (rejectTextContentType && (contentType.startsWith("text/") || contentType.contains("json") || contentType.contains("xml"))) {
                    error("Tipe konten tidak valid ($contentType)")
                }
                val contentLength = conn.contentLengthLong
                if (contentLength > maxBytes) {
                    error("Ukuran file melebihi batas (${formatBytes(maxBytes)})")
                }
                if (contentLength <= 0L) {
                    onProgress(-1f)
                }
                var lastPercent = -1
                return conn.inputStream.use { input ->
                    writeAtomically(
                        input = input,
                        target = target,
                        expectedBytes = contentLength,
                        deletePartOnError = true,
                        maxBytes = maxBytes,
                        validateMp3Header = requireMp3Header,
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
                disconnectAsync(conn)
            }
        }

        suspend fun <T> withTargetLock(target: File, block: suspend () -> T): T {
            val key = runCatching { target.canonicalPath }.getOrDefault(target.absolutePath)
            val mutex = targetLocks.getOrPut(key) { Mutex() }
            return mutex.withLock { block() }
        }

        internal fun safeQari(qariId: String): String =
            qariId.filter { it.isDigit() }.ifEmpty { QariCatalog.DEFAULT_ID }

        fun fileFor(root: File, qariId: String, surahNumber: Int): File {
            require(surahNumber in 1..114) { "Nomor surat tidak valid: $surahNumber" }
            val name = String.format(Locale.ROOT, "%03d.mp3", surahNumber)
            return File(File(root, safeQari(qariId)), name)
        }

        fun ayahDirFor(root: File, qariId: String, surahNumber: Int): File {
            require(surahNumber in 1..114) { "Nomor surat tidak valid: $surahNumber" }
            val padded = String.format(Locale.ROOT, "%03d", surahNumber)
            return File(File(File(root, safeQari(qariId)), "ayah"), padded)
        }

        fun ayahFileFor(root: File, qariId: String, surahNumber: Int, ayatNumber: Int): File {
            require(ayatNumber >= 1) { "Nomor ayat tidak valid: $ayatNumber" }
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

        internal fun hasMp3Header(header: ByteArray, length: Int): Boolean {
            if (length < 2) return false
            val b0 = header[0].toInt() and 0xFF
            val b1 = header[1].toInt() and 0xFF
            val isId3 = length >= 3 && b0 == 'I'.code && b1 == 'D'.code && (header[2].toInt() and 0xFF) == '3'.code
            val isMpegSync = b0 == 0xFF && (b1 and 0xE0) == 0xE0
            return isId3 || isMpegSync
        }

        /**
         * Writes into a sibling .part file and atomically moves to target after a full, valid read.
         */
        fun writeAtomically(
            input: InputStream,
            target: File,
            expectedBytes: Long,
            deletePartOnError: Boolean = true,
            maxBytes: Long = 0L,
            validateMp3Header: Boolean = false,
            onProgress: (Float) -> Unit = {},
            isCancelled: () -> Boolean = { false },
        ): File {
            target.parentFile?.mkdirs()
            val part = File(target.parentFile, "${target.name}.part")
            if (part.exists()) part.delete()
            try {
                var written = 0L
                val buf = ByteArray(16 * 1024)
                val header = ByteArray(4)
                var headerLen = 0
                part.outputStream().use { out ->
                    while (true) {
                        if (isCancelled()) throw CancellationException("Unduhan dibatalkan")
                        val read = input.read(buf)
                        if (read == -1) break
                        if (isCancelled()) throw CancellationException("Unduhan dibatalkan")
                        if (validateMp3Header && headerLen < header.size) {
                            val copyCount = minOf(read, header.size - headerLen)
                            System.arraycopy(buf, 0, header, headerLen, copyCount)
                            headerLen += copyCount
                            if (headerLen >= 3 && !hasMp3Header(header, headerLen)) {
                                error("File yang diunduh bukan audio MP3 yang valid")
                            }
                        }
                        written += read
                        if (maxBytes > 0L && written > maxBytes) {
                            error("Unduhan melebihi batas ukuran (${formatBytes(maxBytes)})")
                        }
                        out.write(buf, 0, read)
                        if (expectedBytes > 0L) {
                            onProgress((written.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    out.flush()
                }
                if (written <= 0L) error("File audio kosong")
                if (validateMp3Header && !hasMp3Header(header, headerLen)) {
                    error("File yang diunduh bukan audio MP3 yang valid")
                }
                if (expectedBytes > 0L && written != expectedBytes) {
                    error("Unduhan terputus ($written dari $expectedBytes byte)")
                }
                try {
                    Files.move(
                        part.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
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
