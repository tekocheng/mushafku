package id.mushafku.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.Locale

val AppJson = Json { ignoreUnknownKeys = true }

class QuranRepository(context: Context) {
    private val appContext = context.applicationContext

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
        val text = appContext.assets.open("quran/index.json").bufferedReader().use { it.readText() }
        AppJson.decodeFromString<List<SurahSummary>>(text).also { cachedIndex = it }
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
        val text = appContext.assets.open("cities.json").bufferedReader().use { it.readText() }
        AppJson.decodeFromString<List<CityPreset>>(text).also { cachedCities = it }
    }

    suspend fun getDailyQuotes(): List<DailyQuote> = withContext(Dispatchers.IO) {
        cachedQuotes?.let { return@withContext it }
        val text = appContext.assets.open("daily_quotes.json").bufferedReader().use { it.readText() }
        AppJson.decodeFromString<List<DailyQuote>>(text).also { cachedQuotes = it }
    }
}
