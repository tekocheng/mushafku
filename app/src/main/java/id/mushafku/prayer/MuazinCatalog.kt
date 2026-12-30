package id.mushafku.prayer

import android.content.Context
import java.io.File

data class MuazinInfo(
    val id: String,
    val name: String,
    val note: String,
    val downloadUrl: String?,
    val isBundled: Boolean = downloadUrl == null,
)

/**
 * Verified Public Domain Mark 1.0 recordings from Archive.org (adhan.notifications).
 */
object MuazinCatalog {
    const val DEFAULT_REGULAR_ID = "nasser"
    const val DEFAULT_FAJR_ID = "afasy_fajr"
    const val FAJR_FOLLOW_REGULAR_ID = "use_regular"

    val regular: List<MuazinInfo> = listOf(
        MuazinInfo(
            id = "nasser",
            name = "Nasser al Qatami",
            note = "Bawaan offline · 1,1 MB",
            downloadUrl = null,
        ),
        MuazinInfo(
            id = "majed",
            name = "Majed al Hamathani",
            note = "1,8 MB · belum diunduh",
            downloadUrl = "https://archive.org/download/adhan.notifications/Majed_al_Hamathani_Adhan.mp3",
        ),
        MuazinInfo(
            id = "ahmed",
            name = "Ahmed al Imadi",
            note = "2,8 MB · belum diunduh",
            downloadUrl = "https://archive.org/download/adhan.notifications/Ahmed_al_Imadi_Adhan.mp3",
        ),
        MuazinInfo(
            id = "mokhtar",
            name = "Mokhtar Hadj Slimane",
            note = "3,1 MB · belum diunduh",
            downloadUrl = "https://archive.org/download/adhan.notifications/Mokhtar_Hadj_Slimane_Adhan.mp3",
        ),
    )

    val fajr: List<MuazinInfo> = listOf(
        MuazinInfo(
            id = "afasy_fajr",
            name = "Misyari Rasyid Al-Afasi (Subuh)",
            note = "Bawaan offline · 3,0 MB",
            downloadUrl = null,
        ),
        MuazinInfo(
            id = FAJR_FOLLOW_REGULAR_ID,
            name = "Ikuti muazin adzan biasa",
            note = "Pakai suara pilihan di atas",
            downloadUrl = null,
        ),
    )

    fun regularById(id: String): MuazinInfo =
        regular.firstOrNull { it.id == id } ?: regular.first { it.id == DEFAULT_REGULAR_ID }

    fun fajrById(id: String): MuazinInfo =
        fajr.firstOrNull { it.id == id } ?: fajr.first { it.id == DEFAULT_FAJR_ID }

    private val SAFE_ID_REGEX = Regex("[^a-z0-9_]")

    fun localFile(context: Context, muazinId: String): File {
        val safe = muazinId.replace(SAFE_ID_REGEX, "").ifEmpty { DEFAULT_REGULAR_ID }
        return File(File(context.applicationContext.noBackupFilesDir, "adzan"), "$safe.mp3")
    }

    fun isAvailableOffline(context: Context, info: MuazinInfo): Boolean {
        if (info.isBundled) return true
        val f = localFile(context, info.id)
        return f.isFile && f.length() > 0L
    }

    fun deleteDownloaded(context: Context, muazinId: String): Boolean {
        val f = localFile(context, muazinId)
        val part = File(f.parentFile, "${f.name}.part")
        part.delete()
        return !f.exists() || f.delete()
    }
}
