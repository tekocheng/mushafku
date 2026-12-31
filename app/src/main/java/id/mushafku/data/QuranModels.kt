package id.mushafku.data

import kotlinx.serialization.Serializable
import java.time.ZoneId

@Serializable
data class SurahSummary(
    val nomor: Int,
    val nama: String,
    val namaLatin: String,
    val jumlahAyat: Int,
    val tempatTurun: String,
    val arti: String,
    val audioFull: Map<String, String> = emptyMap(),
)

@Serializable
data class SurahDetail(
    val nomor: Int,
    val nama: String,
    val namaLatin: String,
    val jumlahAyat: Int,
    val tempatTurun: String,
    val arti: String,
    val audioFull: Map<String, String> = emptyMap(),
    val ayat: List<AyatItem>,
)

@Serializable
data class AyatItem(
    val nomorAyat: Int,
    val teksArab: String,
    val teksLatin: String,
    val teksIndonesia: String,
)

@Serializable
data class SurahTafsir(
    val nomor: Int,
    val tafsir: List<TafsirEntry>,
)

@Serializable
data class TafsirEntry(
    val ayat: Int,
    val teks: String,
)

@Serializable
data class CityPreset(
    val name: String,
    val province: String,
    val lat: Double,
    val lon: Double,
    val tz: String,
)

@Serializable
data class SavedLocation(
    val label: String,
    val lat: Double,
    val lon: Double,
    val tz: String,
    val isGps: Boolean = false,
) {
    fun shortLabel(): String =
        if (isGps) "Lokasi GPS" else label.substringBefore(',').trim()

    fun resolveZoneId(): ZoneId =
        runCatching { ZoneId.of(tz) }.getOrDefault(ZoneId.systemDefault())
}

@Serializable
data class BookmarkEntry(
    val surah: Int,
    val surahName: String,
    val ayat: Int,
    val previewArab: String,
)

fun normalizeKemenagArabic(text: String): String = text.replace('\u08D6', 'ع')

@Serializable
data class DailyQuote(
    val kind: String,
    val text: String,
    val source: String,
)

data class AyatSearchHit(
    val surahNumber: Int,
    val surahName: String,
    val ayatNumber: Int,
    val textIndonesia: String,
    val matchField: String = "Terjemahan",
    val snippet: String = textIndonesia,
)
