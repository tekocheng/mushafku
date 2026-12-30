package id.mushafku.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class UpdateChannel(val label: String) {
    STABLE("Stabil"),
    CI("CI"),
}

data class ParsedVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val ciBuild: Int?,
) : Comparable<ParsedVersion> {
    val isCi: Boolean get() = ciBuild != null

    override fun compareTo(other: ParsedVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        return when {
            ciBuild == null && other.ciBuild == null -> 0
            ciBuild == null -> 1 // Stable > CI for same base version.
            other.ciBuild == null -> -1
            else -> ciBuild.compareTo(other.ciBuild)
        }
    }

    companion object {
        private val PATTERN = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-ci\.(\d+)(?:\.[0-9a-fA-F]+)?)?(?:-debug)?$""")

        fun parse(raw: String): ParsedVersion? {
            val match = PATTERN.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            val ci = match.groupValues[4].takeIf { it.isNotEmpty() }?.toIntOrNull()
            return ParsedVersion(major, minor, patch, ci)
        }
    }
}

@Serializable
data class GhRelease(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String,
    val assets: List<GhAsset> = emptyList(),
)

@Serializable
data class GhAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0L,
)

data class AvailableUpdate(
    val tagName: String,
    val version: ParsedVersion,
    val isPrerelease: Boolean,
    val notes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256Url: String?,
)

sealed interface UpdateCheckResult {
    data class UpdateFound(val update: AvailableUpdate) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

object AppUpdater {
    const val REPO = "tekocheng/mushafku"
    const val RELEASES_API = "https://api.github.com/repos/$REPO/releases?per_page=20"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO/releases/latest"
    const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

    fun shouldAutoCheck(lastSuccessMillis: Long, nowMillis: Long, enabled: Boolean): Boolean =
        enabled && (nowMillis - lastSuccessMillis >= AUTO_CHECK_INTERVAL_MS)

    fun findUpdateFromJson(
        payload: String,
        currentVersionName: String,
        channel: UpdateChannel,
    ): AvailableUpdate? {
        val current = ParsedVersion.parse(currentVersionName) ?: return null
        val releases = AppJson.decodeFromString<List<GhRelease>>(payload)
        return selectBestUpdate(releases, current, channel)
    }

    fun findUpdateFromSingleReleaseJson(
        payload: String,
        currentVersionName: String,
        channel: UpdateChannel,
    ): AvailableUpdate? {
        val current = ParsedVersion.parse(currentVersionName) ?: return null
        val release = AppJson.decodeFromString<GhRelease>(payload)
        return selectBestUpdate(listOf(release), current, channel)
    }

    fun cleanReleaseNotes(raw: String?): String =
        raw.orEmpty()
            .lineSequence()
            .map { it.trim() }
            .filterNot { it.startsWith("**Full Changelog**") || it.startsWith("Full Changelog:") }
            .joinToString("\n") { it.replace("**", "") }
            .trim()
            .take(600)

    fun selectBestUpdate(
        releases: List<GhRelease>,
        current: ParsedVersion,
        channel: UpdateChannel,
    ): AvailableUpdate? {
        val candidates = releases.mapNotNull { rel ->
            if (rel.draft) return@mapNotNull null
            val parsed = ParsedVersion.parse(rel.tagName) ?: return@mapNotNull null
            val isPre = rel.prerelease || parsed.isCi
            if (channel == UpdateChannel.STABLE && isPre) return@mapNotNull null
            if (parsed <= current) return@mapNotNull null
            val apk = rel.assets.firstOrNull {
                it.name.endsWith(".apk") && it.downloadUrl.startsWith("https://github.com/$REPO/")
            } ?: return@mapNotNull null
            val sums = rel.assets.firstOrNull {
                it.name == "SHA256SUMS.txt" && it.downloadUrl.startsWith("https://github.com/$REPO/")
            }
            AvailableUpdate(
                tagName = rel.tagName,
                version = parsed,
                isPrerelease = isPre,
                notes = cleanReleaseNotes(rel.body),
                htmlUrl = rel.htmlUrl,
                apkName = apk.name,
                apkUrl = apk.downloadUrl,
                apkSize = apk.size,
                sha256Url = sums?.downloadUrl,
            )
        }
        return candidates.maxByOrNull { it.version }
    }

    fun parseSha256ForFile(sumsText: String, fileName: String): String? =
        sumsText.lineSequence()
            .map { it.trim() }
            .firstNotNullOfOrNull { line ->
                val parts = line.split(Regex("\\s+"), limit = 2)
                if (parts.size == 2) {
                    val hash = parts[0].lowercase()
                    val name = parts[1].removePrefix("*").substringAfterLast('/')
                    if (name == fileName && hash.matches(Regex("[0-9a-f]{64}"))) hash else null
                } else {
                    null
                }
            }

    fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun checkForUpdates(
        currentVersionName: String,
        channel: UpdateChannel,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            // Use /releases/latest for Stable so accumulating >20 CI prereleases never hides the latest stable release.
            val endpoint = if (channel == UpdateChannel.STABLE) LATEST_RELEASE_API else RELEASES_API
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Mushafku/$currentVersionName")
            }
            try {
                val code = conn.responseCode
                if (channel == UpdateChannel.STABLE && code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext UpdateCheckResult.UpToDate
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    return@withContext UpdateCheckResult.Failed("Gagal memeriksa update (HTTP $code)")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val found = if (channel == UpdateChannel.STABLE) {
                    findUpdateFromSingleReleaseJson(body, currentVersionName, channel)
                } else {
                    findUpdateFromJson(body, currentVersionName, channel)
                }
                if (found != null) UpdateCheckResult.UpdateFound(found) else UpdateCheckResult.UpToDate
            } finally {
                conn.disconnect()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            UpdateCheckResult.Failed("Tidak dapat memeriksa update: ${t.message ?: "offline"}")
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        update: AvailableUpdate,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(update.apkUrl.startsWith("https://")) { "URL APK harus HTTPS" }
            val expectedHash = update.sha256Url?.let { fetchText(it) }?.let {
                parseSha256ForFile(it, update.apkName)
            } ?: error("Checksum SHA256SUMS.txt tidak tersedia untuk rilis ini")

            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(updateDir, update.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_"))

            AudioDownloader.withTargetLock(target) {
                // Keep only the latest downloaded APK without deleting an active download's .part file.
                updateDir.listFiles()?.filter { it.name != target.name && !it.name.endsWith(".part") }
                    ?.forEach { it.delete() }

                val conn = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mushafku-Updater")
                }
                val ctx = currentCoroutineContext()
                val cancelHandle = ctx[Job]?.invokeOnCompletion { cause ->
                    if (cause != null) runCatching { conn.disconnect() }
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                        error("Gagal mengunduh APK (HTTP ${conn.responseCode})")
                    }
                    var lastPct = -1
                    conn.inputStream.use { input ->
                        AudioDownloader.writeAtomically(
                            input = input,
                            target = target,
                            expectedBytes = conn.contentLengthLong,
                            deletePartOnError = true,
                            onProgress = { p ->
                                val pct = (p * 100f).toInt()
                                if (pct != lastPct) {
                                    lastPct = pct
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

                verifyOrDeleteApk(target, expectedHash)
                target
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    fun verifyOrDeleteApk(apkFile: File, expectedSha256: String) {
        val actualHash = sha256Of(apkFile)
        if (actualHash != expectedSha256.lowercase()) {
            apkFile.delete()
            error("Verifikasi SHA-256 gagal. APK dihapus demi keamanan.")
        }
    }

    private fun fetchText(httpsUrl: String): String {
        require(httpsUrl.startsWith("https://")) { "URL checksum harus HTTPS" }
        val conn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mushafku-Updater")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                error("Gagal mengunduh checksum (HTTP ${conn.responseCode})")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
