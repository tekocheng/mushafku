package id.mushafku.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemeMode { SYSTEM, LIGHT, DARK }

class UserStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mushafku_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    var selectedQariId: String
        get() = prefs.getString(KEY_QARI, QariCatalog.DEFAULT_ID) ?: QariCatalog.DEFAULT_ID
        set(value) = prefs.edit().putString(KEY_QARI, value).apply()

    var themeMode: ThemeMode
        get() = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

    var lastRead: Pair<Int, Int>?
        get() {
            val s = prefs.getInt(KEY_LAST_SURAH, 0)
            val a = prefs.getInt(KEY_LAST_AYAT, 0)
            return if (s in 1..114 && a >= 1) s to a else null
        }
        set(value) {
            if (value == null) return
            prefs.edit().putInt(KEY_LAST_SURAH, value.first).putInt(KEY_LAST_AYAT, value.second).apply()
        }

    var savedLocation: SavedLocation
        get() {
            val raw = prefs.getString(KEY_LOCATION, null)
            if (!raw.isNullOrBlank()) {
                runCatching { return json.decodeFromString<SavedLocation>(raw) }
            }
            return DEFAULT_LOCATION
        }
        set(value) = prefs.edit().putString(KEY_LOCATION, json.encodeToString(value)).apply()

    var enabledAlarms: Set<String>
        get() = prefs.getStringSet(KEY_ALARMS, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_ALARMS, value.toSet()).apply()

    var updateChannel: UpdateChannel
        get() = runCatching {
            UpdateChannel.valueOf(prefs.getString(KEY_UPDATE_CHANNEL, UpdateChannel.STABLE.name) ?: UpdateChannel.STABLE.name)
        }.getOrDefault(UpdateChannel.STABLE)
        set(value) = prefs.edit().putString(KEY_UPDATE_CHANNEL, value.name).apply()

    var autoCheckUpdate: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATE, value).apply()

    var lastUpdateCheckMillis: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply()

    var dismissedUpdateTag: String?
        get() = prefs.getString(KEY_DISMISSED_UPDATE_TAG, null)
        set(value) = prefs.edit().putString(KEY_DISMISSED_UPDATE_TAG, value).apply()

    var setupCompleted: Boolean
        get() = prefs.getBoolean(KEY_SETUP_COMPLETED, false)
        set(value) = prefs.edit().putBoolean(KEY_SETUP_COMPLETED, value).apply()

    fun getBookmarks(): List<BookmarkEntry> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<BookmarkEntry>>(raw) }.getOrDefault(emptyList())
    }

    fun toggleBookmark(entry: BookmarkEntry): List<BookmarkEntry> {
        val current = getBookmarks().toMutableList()
        val idx = current.indexOfFirst { it.surah == entry.surah && it.ayat == entry.ayat }
        if (idx >= 0) {
            current.removeAt(idx)
        } else {
            current.add(0, entry)
        }
        prefs.edit().putString(KEY_BOOKMARKS, json.encodeToString(current)).apply()
        return current
    }

    fun removeBookmark(surah: Int, ayat: Int): List<BookmarkEntry> {
        val updated = getBookmarks().filterNot { it.surah == surah && it.ayat == ayat }
        prefs.edit().putString(KEY_BOOKMARKS, json.encodeToString(updated)).apply()
        return updated
    }

    companion object {
        val DEFAULT_LOCATION = SavedLocation(
            label = "Jakarta (default)",
            lat = -6.2088,
            lon = 106.8456,
            tz = "Asia/Jakarta",
            isGps = false,
        )
        private const val KEY_QARI = "selected_qari"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_LAST_SURAH = "last_surah"
        private const val KEY_LAST_AYAT = "last_ayat"
        private const val KEY_LOCATION = "saved_location"
        private const val KEY_ALARMS = "enabled_alarms"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_UPDATE_CHANNEL = "update_channel"
        private const val KEY_AUTO_CHECK_UPDATE = "auto_check_update"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
        private const val KEY_DISMISSED_UPDATE_TAG = "dismissed_update_tag"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
    }
}
