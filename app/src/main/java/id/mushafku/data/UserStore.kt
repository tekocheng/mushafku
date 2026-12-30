package id.mushafku.data

import android.content.Context
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerSlot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class FontSizePreset(
    val label: String,
    val arabSp: Int,
    val arabLineHeightSp: Int,
    val latinSp: Int,
    val translationSp: Int,
) {
    SMALL("Kecil", 22, 42, 13, 13),
    NORMAL("Normal", 26, 50, 14, 15),
    LARGE("Besar", 30, 58, 16, 17),
    XLARGE("Ekstra", 34, 66, 18, 19),
}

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

    var selectedRegularMuazinId: String
        get() = prefs.getString(KEY_MUAZIN_REGULAR, MuazinCatalog.DEFAULT_REGULAR_ID)
            ?: MuazinCatalog.DEFAULT_REGULAR_ID
        set(value) = prefs.edit().putString(KEY_MUAZIN_REGULAR, value).apply()

    var selectedFajrMuazinId: String
        get() = prefs.getString(KEY_MUAZIN_FAJR, MuazinCatalog.DEFAULT_FAJR_ID)
            ?: MuazinCatalog.DEFAULT_FAJR_ID
        set(value) = prefs.edit().putString(KEY_MUAZIN_FAJR, value).apply()

    fun getAlarmModes(): Map<PrayerSlot, PrayerAlertMode> {
        val raw = prefs.getString(KEY_ALARM_MODES, null)
        val legacy = prefs.getStringSet(KEY_ALARMS, emptySet())?.toSet() ?: emptySet()
        return resolveAlarmModes(raw, legacy, json)
    }

    fun setAlarmMode(slot: PrayerSlot, mode: PrayerAlertMode): Map<PrayerSlot, PrayerAlertMode> {
        val updated = getAlarmModes().toMutableMap().apply { put(slot, mode) }
        saveAlarmModes(updated)
        return updated
    }

    fun setAllAlarmModes(mode: PrayerAlertMode): Map<PrayerSlot, PrayerAlertMode> {
        val updated = PrayerSlot.entries.associateWith { mode }
        saveAlarmModes(updated)
        return updated
    }

    private fun saveAlarmModes(modes: Map<PrayerSlot, PrayerAlertMode>) {
        val raw = modes.entries.associate { it.key.key to it.value.name }
        prefs.edit().putString(KEY_ALARM_MODES, json.encodeToString(raw)).apply()
    }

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

    var dynamicColorEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        set(value) = prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, value).apply()

    var fontSizePreset: FontSizePreset
        get() = runCatching {
            FontSizePreset.valueOf(prefs.getString(KEY_FONT_SIZE, FontSizePreset.NORMAL.name) ?: FontSizePreset.NORMAL.name)
        }.getOrDefault(FontSizePreset.NORMAL)
        set(value) = prefs.edit().putString(KEY_FONT_SIZE, value.name).apply()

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
        fun resolveAlarmModes(
            modesJson: String?,
            legacyEnabledKeys: Set<String>,
            json: Json = Json { ignoreUnknownKeys = true },
        ): Map<PrayerSlot, PrayerAlertMode> {
            if (!modesJson.isNullOrBlank()) {
                runCatching {
                    val map = json.decodeFromString<Map<String, String>>(modesJson)
                    return PrayerSlot.entries.associateWith { slot ->
                        runCatching { PrayerAlertMode.valueOf(map[slot.key] ?: PrayerAlertMode.OFF.name) }
                            .getOrDefault(PrayerAlertMode.OFF)
                    }
                }
            }
            // Migrate legacy boolean alarm set so upgraded users keep their adzan preferences.
            return PrayerSlot.entries.associateWith { slot ->
                if (slot.key in legacyEnabledKeys) PrayerAlertMode.ADZAN else PrayerAlertMode.OFF
            }
        }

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
        private const val KEY_ALARM_MODES = "alarm_modes_json"
        private const val KEY_MUAZIN_REGULAR = "muazin_regular_id"
        private const val KEY_MUAZIN_FAJR = "muazin_fajr_id"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_UPDATE_CHANNEL = "update_channel"
        private const val KEY_AUTO_CHECK_UPDATE = "auto_check_update"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
        private const val KEY_DISMISSED_UPDATE_TAG = "dismissed_update_tag"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        private const val KEY_FONT_SIZE = "font_size_preset"
    }
}
