package id.mushafku.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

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
            val rawCi = match.groupValues[4]
            val ci = if (rawCi.isEmpty()) null else rawCi.toIntOrNull() ?: return null
            return ParsedVersion(major, minor, patch, ci)
        }
    }
}

@Serializable
data class GhRelease(
    @SerialName("tag_name") val tagName: String,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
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
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256Url: String,
)

sealed interface UpdateCheckResult {
    data class UpdateFound(val update: AvailableUpdate) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

object AppUpdater {
    const val REPO = "tekocheng/mushafku"
    private const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"
    const val RELEASES_API = "https://api.github.com/repos/$REPO/releases?per_page=20"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO/releases/latest"
    const val AUTO_CHECK_INTERVAL_MS = 15L * 60L * 1000L
    const val AUTO_COLD_START_MIN_INTERVAL_MS = 60L * 1000L
    const val AUTO_RETRY_COOLDOWN_MS = 10L * 60L * 1000L
    private const val MAX_API_JSON_BYTES = 2 * 1024 * 1024
    private const val MAX_SUMS_BYTES = 64 * 1024
    private const val MAX_APK_BYTES = 150L * 1024L * 1024L
    private const val STALE_PART_MS = 60L * 60L * 1000L
    private val HEX_SHA256 = Regex("[0-9a-f]{64}")
    private val activeTargets = ConcurrentHashMap.newKeySet<String>()

    fun shouldAutoCheck(
        lastSuccessMillis: Long,
        nowMillis: Long,
        enabled: Boolean,
    ): Boolean = shouldAutoCheck(
        lastSuccessMillis = lastSuccessMillis,
        lastFailMillis = 0L,
        nowMillis = nowMillis,
        enabled = enabled,
        coldStart = false,
    )

    fun shouldAutoCheck(
        lastSuccessMillis: Long,
        lastFailMillis: Long,
        nowMillis: Long,
        enabled: Boolean,
        coldStart: Boolean = false,
    ): Boolean {
        if (!enabled) return false
        val inFailCooldown = lastFailMillis > 0L &&
            nowMillis >= lastFailMillis &&
            nowMillis - lastFailMillis < AUTO_RETRY_COOLDOWN_MS
        if (inFailCooldown) return false
        val interval = if (coldStart) AUTO_COLD_START_MIN_INTERVAL_MS else AUTO_CHECK_INTERVAL_MS
        return nowMillis < lastSuccessMillis || nowMillis - lastSuccessMillis >= interval
    }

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
                it.name.endsWith(".apk") && it.downloadUrl.startsWith(DOWNLOAD_PREFIX)
            } ?: return@mapNotNull null
            val sums = rel.assets.firstOrNull {
                it.name == "SHA256SUMS.txt" && it.downloadUrl.startsWith(DOWNLOAD_PREFIX)
            } ?: return@mapNotNull null
            AvailableUpdate(
                tagName = rel.tagName,
                version = parsed,
                isPrerelease = isPre,
                notes = cleanReleaseNotes(rel.body),
                apkName = apk.name,
                apkUrl = apk.downloadUrl,
                apkSize = apk.size,
                sha256Url = sums.downloadUrl,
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
                    if (name == fileName && hash.matches(HEX_SHA256)) hash else null
                } else {
                    null
                }
            }

    fun sha256Of(file: File): String = sha256Hex { update ->
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                update(buf, 0, n)
            }
        }
    }

    private fun sha256Bytes(bytes: ByteArray): String = sha256Hex { update ->
        update(bytes, 0, bytes.size)
    }

    private inline fun sha256Hex(feed: ((ByteArray, Int, Int) -> Unit) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        feed { buf, off, len -> digest.update(buf, off, len) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun checkForUpdates(
        currentVersionName: String,
        channel: UpdateChannel,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            // Use /releases/latest for Stable so accumulating >20 CI prereleases never hides the latest stable release.
            val endpoint = if (channel == UpdateChannel.STABLE) LATEST_RELEASE_API else RELEASES_API
            val body = fetchText(
                httpsUrl = endpoint,
                userAgent = "Mushafku/$currentVersionName",
                accept = "application/vnd.github+json",
                maxBytes = MAX_API_JSON_BYTES,
                allowNotFound = channel == UpdateChannel.STABLE,
            ) ?: return@withContext UpdateCheckResult.UpToDate
            val found = if (channel == UpdateChannel.STABLE) {
                findUpdateFromSingleReleaseJson(body, currentVersionName, channel)
            } else {
                findUpdateFromJson(body, currentVersionName, channel)
            }
            if (found != null) UpdateCheckResult.UpdateFound(found) else UpdateCheckResult.UpToDate
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            UpdateCheckResult.Failed("Tidak dapat memeriksa update: ${e.message ?: "offline"}")
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        update: AvailableUpdate,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            require(update.apkUrl.startsWith(DOWNLOAD_PREFIX)) { "URL APK tidak valid" }
            require(update.sha256Url.startsWith(DOWNLOAD_PREFIX)) { "URL checksum tidak valid" }
            val expectedHash = fetchText(
                httpsUrl = update.sha256Url,
                userAgent = "Mushafku-Updater",
                accept = null,
                maxBytes = MAX_SUMS_BYTES,
                allowNotFound = false,
            )?.let { parseSha256ForFile(it, update.apkName) }
                ?: error("Checksum SHA256SUMS.txt tidak tersedia untuk rilis ini")

            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = update.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(updateDir, safeName)

            AudioDownloader.withTargetLock(target) {
                activeTargets.add(safeName)
                try {
                    val now = System.currentTimeMillis()
                    updateDir.listFiles()?.forEach { file ->
                        val isPart = file.name.endsWith(".part")
                        val baseName = if (isPart) file.name.removeSuffix(".part") else file.name
                        if (baseName != safeName && baseName !in activeTargets) {
                            if (!isPart || now - file.lastModified() > STALE_PART_MS) {
                                file.delete()
                            }
                        }
                    }

                    AudioDownloader.downloadHttpsToFile(
                        httpsUrl = update.apkUrl,
                        target = target,
                        userAgent = "Mushafku-Updater",
                        maxBytes = MAX_APK_BYTES,
                        rejectTextContentType = true,
                        requireMp3Header = false,
                        onProgress = onProgress,
                    )
                    verifyOrDeleteApk(target, expectedHash)
                    verifyApkMatchesInstalled(context, target)
                    Result.success(target)
                } finally {
                    activeTargets.remove(safeName)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun verifyOrDeleteApk(apkFile: File, expectedSha256: String) {
        val actualHash = sha256Of(apkFile)
        if (actualHash != expectedSha256.lowercase()) {
            apkFile.delete()
            error("Verifikasi SHA-256 gagal. APK dihapus demi keamanan.")
        }
    }

    private fun verifyApkMatchesInstalled(context: Context, apkFile: File) {
        val pm = context.packageManager
        val archiveInfo: PackageInfo?
        val installedInfo: PackageInfo
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val flags = PackageManager.GET_SIGNING_CERTIFICATES
            archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            installedInfo = pm.getPackageInfo(context.packageName, flags)
        } else {
            @Suppress("DEPRECATION")
            val flags = PackageManager.GET_SIGNATURES
            @Suppress("DEPRECATION")
            archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            @Suppress("DEPRECATION")
            installedInfo = pm.getPackageInfo(context.packageName, flags)
        }
        val archive = archiveInfo ?: run {
            apkFile.delete()
            error("File APK rusak atau tidak terbaca.")
        }
        if (archive.packageName != context.packageName) {
            apkFile.delete()
            error("Identitas paket APK tidak cocok. APK dihapus demi keamanan.")
        }
        val archiveVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        val installedVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installedInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            installedInfo.versionCode.toLong()
        }
        if (archiveVersion < installedVersion) {
            apkFile.delete()
            error("Versi APK lebih lama dari aplikasi terpasang.")
        }
        val archiveSigners = signingCertDigests(archive)
        val installedSigners = signingCertDigests(installedInfo)
        if (archiveSigners.isEmpty() || archiveSigners != installedSigners) {
            apkFile.delete()
            error("Tanda tangan APK tidak cocok dengan aplikasi terpasang.")
        }
    }

    private fun signingCertDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { signing ->
                if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return signatures.orEmpty().mapTo(mutableSetOf()) { sha256Bytes(it.toByteArray()) }
    }

    private suspend fun fetchText(
        httpsUrl: String,
        userAgent: String,
        accept: String?,
        maxBytes: Int,
        allowNotFound: Boolean,
    ): String? {
        val conn = AudioDownloader.openHttpsConnection(
            httpsUrl = httpsUrl,
            userAgent = userAgent,
            connectTimeoutMs = 10_000,
            readTimeoutMs = 15_000,
            accept = accept,
        )
        val ctx = currentCoroutineContext()
        val cancelHandle = ctx[Job]?.invokeOnCompletion { cause ->
            if (cause != null) AudioDownloader.disconnectAsync(conn)
        }
        try {
            val code = conn.responseCode
            if (allowNotFound && code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code != HttpURLConnection.HTTP_OK) {
                error("Gagal memuat data update (HTTP $code)")
            }
            if (conn.url.protocol != "https") {
                error("Redirect non-HTTPS ditolak")
            }
            return conn.inputStream.use { AudioDownloader.readTextBounded(it, maxBytes) }
        } finally {
            cancelHandle?.dispose()
            AudioDownloader.disconnectAsync(conn)
        }
    }
}
