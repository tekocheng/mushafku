package id.mushafku.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.coroutines.coroutineContext

val AppJson = Json { ignoreUnknownKeys = true }

class QuranRepository(context: Context) {
    private val appContext = context.applicationContext

    private val cacheMutex = Mutex()

    @Volatile
    private var cachedIndex: List<SurahSummary>? = null

    @Volatile
    private var cachedCities: List<CityPreset>? = null

    @Volatile
    private var cachedQuotes: List<DailyQuote>? = null

    private val surahCache = object : LinkedHashMap<Int, SurahDetail>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, SurahDetail>?): Boolean = size > 3
    }

    private val tafsirCache = object : LinkedHashMap<Int, SurahTafsir>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, SurahTafsir>?): Boolean = size > 3
    }

    suspend fun getIndex(): List<SurahSummary> = withContext(Dispatchers.IO) {
        cachedIndex?.let { return@withContext it }
        cacheMutex.withLock {
            cachedIndex?.let { return@withLock it }
            val text = appContext.assets.open("quran/index.json").bufferedReader().use { it.readText() }
            AppJson.decodeFromString<List<SurahSummary>>(text).also { cachedIndex = it }
        }
    }

    suspend fun getSurah(number: Int): SurahDetail = withContext(Dispatchers.IO) {
        require(number in 1..114) { "Nomor surat tidak valid: $number" }
        synchronized(surahCache) { surahCache[number]?.let { return@withContext it } }
        val fileName = String.format(Locale.ROOT, "quran/surah/%03d.json", number)
        val text = appContext.assets.open(fileName).bufferedReader().use { it.readText() }
        val detail = AppJson.decodeFromString<SurahDetail>(text)
        synchronized(surahCache) { surahCache[number] = detail }
        detail
    }

    suspend fun getTafsir(number: Int): SurahTafsir = withContext(Dispatchers.IO) {
        require(number in 1..114) { "Nomor surat tidak valid: $number" }
        synchronized(tafsirCache) { tafsirCache[number]?.let { return@withContext it } }
        val fileName = String.format(Locale.ROOT, "quran/tafsir/%03d.json", number)
        val text = appContext.assets.open(fileName).bufferedReader().use { it.readText() }
        val tafsir = AppJson.decodeFromString<SurahTafsir>(text)
        synchronized(tafsirCache) { tafsirCache[number] = tafsir }
        tafsir
    }

    suspend fun getCities(): List<CityPreset> = withContext(Dispatchers.IO) {
        cachedCities?.let { return@withContext it }
        cacheMutex.withLock {
            cachedCities?.let { return@withLock it }
            val text = appContext.assets.open("cities.json").bufferedReader().use { it.readText() }
            AppJson.decodeFromString<List<CityPreset>>(text).also { cachedCities = it }
        }
    }

    suspend fun getDailyQuotes(): List<DailyQuote> = withContext(Dispatchers.IO) {
        cachedQuotes?.let { return@withContext it }
        cacheMutex.withLock {
            cachedQuotes?.let { return@withLock it }
            val text = appContext.assets.open("daily_quotes.json").bufferedReader().use { it.readText() }
            AppJson.decodeFromString<List<DailyQuote>>(text).also { cachedQuotes = it }
        }
    }

    private class SearchableAyat(
        val surahNumber: Int,
        val surahName: String,
        val ayatNumber: Int,
        val teksArab: String,
        val teksLatin: String,
        val teksIndonesia: String,
        val indoLower: String,
        val latinNorm: String,
        val arabNorm: String,
    )

    @Volatile
    private var cachedSearchIndex: List<SearchableAyat>? = null

    private suspend fun ensureSearchIndex(): List<SearchableAyat> {
        cachedSearchIndex?.let { return it }
        return cacheMutex.withLock {
            cachedSearchIndex?.let { return@withLock it }
            val built = ArrayList<SearchableAyat>(6236)
            for (number in 1..114) {
                coroutineContext.ensureActive()
                val fileName = String.format(Locale.ROOT, "quran/surah/%03d.json", number)
                val raw = appContext.assets.open(fileName).bufferedReader().use { it.readText() }
                val detail = AppJson.decodeFromString<SurahDetail>(raw)
                for (ayat in detail.ayat) {
                    built.add(
                        SearchableAyat(
                            surahNumber = detail.nomor,
                            surahName = detail.namaLatin,
                            ayatNumber = ayat.nomorAyat,
                            teksArab = ayat.teksArab,
                            teksLatin = ayat.teksLatin,
                            teksIndonesia = ayat.teksIndonesia,
                            indoLower = ayat.teksIndonesia.lowercase(Locale.ROOT),
                            latinNorm = normalizeLatinSearch(ayat.teksLatin),
                            arabNorm = normalizeArabicSearch(ayat.teksArab),
                        ),
                    )
                }
            }
            cachedSearchIndex = built
            built
        }
    }

    suspend fun searchQuran(query: String, limit: Int = 40): List<AyatSearchHit> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            if (q.length < 3 || limit <= 0) return@withContext emptyList()
            val qLower = q.lowercase(Locale.ROOT)
            val isArabQuery = q.any { it in '\u0600'..'\u06FF' }
            val qArab = if (isArabQuery) normalizeArabicSearch(q) else ""
            val qLatin = if (!isArabQuery) normalizeLatinSearch(q) else ""
            val hits = ArrayList<AyatSearchHit>(minOf(limit, 16))
            val index = ensureSearchIndex()
            for (entry in index) {
                coroutineContext.ensureActive()
                val match = when {
                    isArabQuery && qArab.isNotEmpty() && entry.arabNorm.contains(qArab) ->
                        "Arab" to normalizeKemenagArabic(entry.teksArab.trim())
                    !isArabQuery && entry.indoLower.contains(qLower) ->
                        "Terjemahan" to entry.teksIndonesia
                    !isArabQuery && qLatin.length >= 3 && entry.latinNorm.contains(qLatin) ->
                        "Latin" to entry.teksLatin
                    else -> null
                } ?: continue
                hits.add(
                    AyatSearchHit(
                        surahNumber = entry.surahNumber,
                        surahName = entry.surahName,
                        ayatNumber = entry.ayatNumber,
                        textIndonesia = entry.teksIndonesia,
                        matchField = match.first,
                        snippet = match.second,
                    ),
                )
                if (hits.size >= limit) return@withContext hits
            }
            hits
        }

    companion object {
        fun normalizeArabicSearch(text: String): String = buildString(text.length) {
            for (ch in text) {
                when (ch) {
                    in '\u0610'..'\u061A',
                    in '\u064B'..'\u065F',
                    '\u0670',
                    in '\u06D6'..'\u06ED',
                    '\u0640',
                    '\u08D6',
                    -> Unit
                    '\u0622', '\u0623', '\u0625', '\u0671' -> append('\u0627')
                    '\u0649' -> append('\u064A')
                    '\u0629' -> append('\u0647')
                    else -> append(ch)
                }
            }
        }.trim()

        fun normalizeLatinSearch(text: String): String =
            java.text.Normalizer.normalize(text.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .filter { ch -> ch.isLetterOrDigit() || ch == ' ' }
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}

object AppServices {
    @Volatile private var storeRef: UserStore? = null
    @Volatile private var repoRef: QuranRepository? = null
    @Volatile private var downloaderRef: AudioDownloader? = null
    @Volatile private var runtimeRef: AppRuntime? = null

    fun store(context: Context): UserStore =
        storeRef ?: synchronized(this) { storeRef ?: UserStore(context.applicationContext).also { storeRef = it } }

    fun repo(context: Context): QuranRepository =
        repoRef ?: synchronized(this) { repoRef ?: QuranRepository(context.applicationContext).also { repoRef = it } }

    fun downloader(context: Context): AudioDownloader =
        downloaderRef ?: synchronized(this) { downloaderRef ?: AudioDownloader(context.applicationContext).also { downloaderRef = it } }

    fun runtime(context: Context): AppRuntime =
        runtimeRef ?: synchronized(this) {
            runtimeRef ?: AppRuntime(context.applicationContext, store(context), downloader(context))
                .also { runtimeRef = it }
        }
}
