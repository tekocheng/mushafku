package id.mushafku.data

import java.util.Locale

data class QariInfo(
    val id: String,
    val name: String,
)

/**
 * Verified mapping from EQuran.id API v2 (https://equran.id/api/v2/surat/1).
 */
object QariCatalog {
    val all: List<QariInfo> = listOf(
        QariInfo("01", "Abdullah Al-Juhany"),
        QariInfo("02", "Abdul Muhsin Al-Qasim"),
        QariInfo("03", "Abdurrahman as-Sudais"),
        QariInfo("04", "Ibrahim Al-Dossari"),
        QariInfo("05", "Misyari Rasyid Al-Afasi"),
        QariInfo("06", "Yasser Al-Dosari"),
    )

    const val DEFAULT_ID = "05"

    fun byId(id: String): QariInfo = all.firstOrNull { it.id == id } ?: all.first { it.id == DEFAULT_ID }

    /**
     * Derives the per-ayah URL from EQuran.id's verified pattern:
     * https://cdn.equran.id/audio-full/{slug}/{SSS}.mp3 -> .../audio-partial/{slug}/{SSS}{AAA}.mp3
     */
    fun ayahAudioUrl(audioFullUrl: String, surahNumber: Int, ayatNumber: Int): String? {
        if (surahNumber !in 1..114 || ayatNumber < 1) return null
        if (!audioFullUrl.startsWith("https://")) return null
        val dir = audioFullUrl.substringBeforeLast('/')
        val segmentIdx = dir.lastIndexOf("/audio-full/")
        if (segmentIdx < 0) return null
        val base = dir.substring(0, segmentIdx) + "/audio-partial/" + dir.substring(segmentIdx + "/audio-full/".length)
        val file = String.format(Locale.ROOT, "%03d%03d.mp3", surahNumber, ayatNumber)
        return "$base/$file"
    }
}
