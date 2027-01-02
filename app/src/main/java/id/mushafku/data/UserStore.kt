package id.mushafku.data

import android.content.Context
import androidx.core.content.edit
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerSlot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class NavBarStyle(val label: String) {
    PILL("Kapsul"),
    BAR("Bawah"),
}

enum class AudioPlaybackMode(val label: String) {
    SINGLE("Sekali"),
    REPEAT_ONE("Ulang Ayat"),
    REPEAT_SURAH("Ulang Surat"),
    AUTO_NEXT("Lanjut"),
}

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
    private val mutationLock = Any()

    private inline fun <reified T : Enum<T>> readEnum(key: String, default: T): T =
        runCatching { enumValueOf<T>(prefs.getString(key, default.name) ?: default.name) }
            .getOrDefault(default)

    var selectedQariId: String
        get() = prefs.getString(KEY_QARI, QariCatalog.DEFAULT_ID) ?: QariCatalog.DEFAULT_ID
        set(value) = prefs.edit { putString(KEY_QARI, value) }

    var themeMode: ThemeMode
        get() = readEnum(KEY_THEME, ThemeMode.SYSTEM)
        set(value) = prefs.edit { putString(KEY_THEME, value.name) }

    var lastRead: Pair<Int, Int>?
        get() {
            val s = prefs.getInt(KEY_LAST_SURAH, 0)
            val a = prefs.getInt(KEY_LAST_AYAT, 0)
            return if (s in 1..114 && a >= 1) s to a else null
        }
        set(value) {
            prefs.edit {
                if (value == null) {
                    remove(KEY_LAST_SURAH)
                    remove(KEY_LAST_AYAT)
                } else {
                    putInt(KEY_LAST_SURAH, value.first).putInt(KEY_LAST_AYAT, value.second)
                }
            }
        }

    var savedLocation: SavedLocation
        get() {
            val raw = prefs.getString(KEY_LOCATION, null)
            if (!raw.isNullOrBlank()) {
                runCatching { return AppJson.decodeFromString<SavedLocation>(raw) }
            }
            return DEFAULT_LOCATION
        }
        set(value) = prefs.edit { putString(KEY_LOCATION, AppJson.encodeToString(value)) }

    var selectedRegularMuazinId: String
        get() = prefs.getString(KEY_MUAZIN_REGULAR, MuazinCatalog.DEFAULT_REGULAR_ID)
            ?: MuazinCatalog.DEFAULT_REGULAR_ID
        set(value) = prefs.edit { putString(KEY_MUAZIN_REGULAR, value) }

    var selectedFajrMuazinId: String
        get() = prefs.getString(KEY_MUAZIN_FAJR, MuazinCatalog.DEFAULT_FAJR_ID)
            ?: MuazinCatalog.DEFAULT_FAJR_ID
        set(value) = prefs.edit { putString(KEY_MUAZIN_FAJR, value) }

    fun getAlarmModes(): Map<PrayerSlot, PrayerAlertMode> {
        val raw = prefs.getString(KEY_ALARM_MODES, null)
        val legacy = prefs.getStringSet(KEY_ALARMS, emptySet())?.toSet() ?: emptySet()
        return resolveAlarmModes(raw, legacy, AppJson)
    }

    fun setAlarmMode(slot: PrayerSlot, mode: PrayerAlertMode): Map<PrayerSlot, PrayerAlertMode> =
        synchronized(mutationLock) {
            val updated = getAlarmModes().toMutableMap().apply { put(slot, mode) }
            saveAlarmModes(updated)
            updated
        }

    fun setAllAlarmModes(mode: PrayerAlertMode): Map<PrayerSlot, PrayerAlertMode> =
        synchronized(mutationLock) {
            val updated = PrayerSlot.entries.associateWith { mode }
            saveAlarmModes(updated)
            updated
        }

    private fun saveAlarmModes(modes: Map<PrayerSlot, PrayerAlertMode>) {
        val raw = modes.entries.associate { it.key.key to it.value.name }
        prefs.edit {
            putString(KEY_ALARM_MODES, AppJson.encodeToString(raw))
            remove(KEY_ALARMS)
        }
    }

    var updateChannel: UpdateChannel
        get() = readEnum(KEY_UPDATE_CHANNEL, UpdateChannel.STABLE)
        set(value) = prefs.edit { putString(KEY_UPDATE_CHANNEL, value.name) }

    var autoCheckUpdate: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATE, true)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_CHECK_UPDATE, value) }

    var lastUpdateCheckMillis: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(value) = prefs.edit { putLong(KEY_LAST_UPDATE_CHECK, value) }

    var dismissedUpdateTag: String?
        get() = prefs.getString(KEY_DISMISSED_UPDATE_TAG, null)
        set(value) = prefs.edit { putString(KEY_DISMISSED_UPDATE_TAG, value) }

    var notifiedUpdateTag: String?
        get() = prefs.getString(KEY_NOTIFIED_UPDATE_TAG, null)
        set(value) = prefs.edit { putString(KEY_NOTIFIED_UPDATE_TAG, value) }

    var subscribedFcmTopics: Set<String>
        get() = prefs.getStringSet(KEY_FCM_TOPICS, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit { putStringSet(KEY_FCM_TOPICS, value.toSet()) }

    var fcmTopicsSynced: Boolean
        get() = prefs.getBoolean(KEY_FCM_TOPICS_SYNCED, false)
        set(value) = prefs.edit { putBoolean(KEY_FCM_TOPICS_SYNCED, value) }

    var setupCompleted: Boolean
        get() = prefs.getBoolean(KEY_SETUP_COMPLETED, false)
        set(value) = prefs.edit { putBoolean(KEY_SETUP_COMPLETED, value) }

    var dynamicColorEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        set(value) = prefs.edit { putBoolean(KEY_DYNAMIC_COLOR, value) }

    var fontSizePreset: FontSizePreset
        get() = readEnum(KEY_FONT_SIZE, FontSizePreset.NORMAL)
        set(value) = prefs.edit { putString(KEY_FONT_SIZE, value.name) }

    var showLatin: Boolean
        get() = prefs.getBoolean(KEY_SHOW_LATIN, true)
        set(value) = prefs.edit { putBoolean(KEY_SHOW_LATIN, value) }

    var showTranslation: Boolean
        get() = prefs.getBoolean(KEY_SHOW_TRANSLATION, true)
        set(value) = prefs.edit { putBoolean(KEY_SHOW_TRANSLATION, value) }

    var keepScreenOnReading: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        set(value) = prefs.edit { putBoolean(KEY_KEEP_SCREEN_ON, value) }

    var fullReadMode: Boolean
        get() = prefs.getBoolean(KEY_FULL_READ_MODE, false)
        set(value) = prefs.edit { putBoolean(KEY_FULL_READ_MODE, value) }

    var audioPlaybackMode: AudioPlaybackMode
        get() = readEnum(KEY_AUDIO_PLAYBACK_MODE, AudioPlaybackMode.SINGLE)
        set(value) = prefs.edit { putString(KEY_AUDIO_PLAYBACK_MODE, value.name) }

    var navBarStyle: NavBarStyle
        get() = readEnum(KEY_NAV_BAR_STYLE, NavBarStyle.PILL)
        set(value) = prefs.edit { putString(KEY_NAV_BAR_STYLE, value.name) }

    var prayerOffsetMinutes: Int
        get() = prefs.getInt(KEY_PRAYER_OFFSET_MIN, 0).coerceIn(-10, 10)
        set(value) = prefs.edit { putInt(KEY_PRAYER_OFFSET_MIN, value.coerceIn(-10, 10)) }

    var imsakReminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_IMSAK_REMINDER, false)
        set(value) = prefs.edit { putBoolean(KEY_IMSAK_REMINDER, value) }

    fun getBookmarks(): List<BookmarkEntry> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return runCatching { AppJson.decodeFromString<List<BookmarkEntry>>(raw) }.getOrDefault(emptyList())
    }

    fun toggleBookmark(entry: BookmarkEntry): List<BookmarkEntry> = synchronized(mutationLock) {
        val current = getBookmarks().toMutableList()
        val idx = current.indexOfFirst { it.surah == entry.surah && it.ayat == entry.ayat }
        if (idx >= 0) {
            current.removeAt(idx)
        } else {
            current.add(0, entry)
        }
        prefs.edit { putString(KEY_BOOKMARKS, AppJson.encodeToString(current)) }
        current
    }

    fun addBookmark(entry: BookmarkEntry): List<BookmarkEntry> = synchronized(mutationLock) {
        val current = getBookmarks().toMutableList()
        if (current.none { it.surah == entry.surah && it.ayat == entry.ayat }) {
            current.add(0, entry)
            prefs.edit { putString(KEY_BOOKMARKS, AppJson.encodeToString(current)) }
        }
        current
    }

    fun removeBookmark(surah: Int, ayat: Int): List<BookmarkEntry> = synchronized(mutationLock) {
        val updated = getBookmarks().filterNot { it.surah == surah && it.ayat == ayat }
        prefs.edit { putString(KEY_BOOKMARKS, AppJson.encodeToString(updated)) }
        updated
    }

    fun hasAskedPermission(key: String): Boolean =
        prefs.getStringSet(KEY_ASKED_PERMISSIONS, emptySet())?.contains(key) == true

    fun markPermissionAsked(key: String) = synchronized(mutationLock) {
        val updated = prefs.getStringSet(KEY_ASKED_PERMISSIONS, emptySet())?.toMutableSet() ?: mutableSetOf()
        updated.add(key)
        prefs.edit { putStringSet(KEY_ASKED_PERMISSIONS, updated) }
    }

    fun exportBackupJson(): String = synchronized(mutationLock) {
        val lr = lastRead
        val backup = UserBackup(
            version = 1,
            bookmarks = getBookmarks(),
            lastReadSurah = lr?.first,
            lastReadAyat = lr?.second,
            savedLocation = savedLocation,
            selectedQariId = selectedQariId,
            selectedRegularMuazinId = selectedRegularMuazinId,
            selectedFajrMuazinId = selectedFajrMuazinId,
            alarmModes = getAlarmModes().entries.associate { it.key.key to it.value.name },
            prayerOffsetMinutes = prayerOffsetMinutes,
            imsakReminderEnabled = imsakReminderEnabled,
            themeMode = themeMode.name,
            dynamicColorEnabled = dynamicColorEnabled,
            fontSizePreset = fontSizePreset.name,
            showLatin = showLatin,
            showTranslation = showTranslation,
            keepScreenOnReading = keepScreenOnReading,
            fullReadMode = fullReadMode,
            audioPlaybackMode = audioPlaybackMode.name,
            navBarStyle = navBarStyle.name,
            updateChannel = updateChannel.name,
            autoCheckUpdate = autoCheckUpdate,
        )
        AppJson.encodeToString(backup)
    }

    fun importBackupJson(raw: String): Result<UserBackup> = synchronized(mutationLock) {
        runCatching {
            val backup = parseAndValidateBackup(raw, AppJson)
            val resolvedAlarmModes = PrayerSlot.entries.associateWith { slot ->
                runCatching { PrayerAlertMode.valueOf(backup.alarmModes[slot.key] ?: PrayerAlertMode.OFF.name) }
                    .getOrDefault(PrayerAlertMode.OFF)
            }
            val safeQari = QariCatalog.byId(backup.selectedQariId).id
            val safeRegular = MuazinCatalog.regularById(backup.selectedRegularMuazinId).id
            val safeFajr = MuazinCatalog.fajrById(backup.selectedFajrMuazinId).id
            val safeTheme = runCatching { ThemeMode.valueOf(backup.themeMode) }.getOrDefault(ThemeMode.SYSTEM)
            val safeFont = runCatching { FontSizePreset.valueOf(backup.fontSizePreset) }.getOrDefault(FontSizePreset.NORMAL)
            val safePlay = runCatching { AudioPlaybackMode.valueOf(backup.audioPlaybackMode) }.getOrDefault(AudioPlaybackMode.SINGLE)
            val safeNavBar = runCatching { NavBarStyle.valueOf(backup.navBarStyle) }.getOrDefault(NavBarStyle.PILL)
            val safeChannel = runCatching { UpdateChannel.valueOf(backup.updateChannel) }.getOrDefault(UpdateChannel.STABLE)
            val rawModes = resolvedAlarmModes.entries.associate { it.key.key to it.value.name }
            prefs.edit {
                putString(KEY_BOOKMARKS, AppJson.encodeToString(backup.bookmarks))
                if (backup.lastReadSurah != null && backup.lastReadAyat != null) {
                    putInt(KEY_LAST_SURAH, backup.lastReadSurah)
                    putInt(KEY_LAST_AYAT, backup.lastReadAyat)
                } else {
                    remove(KEY_LAST_SURAH)
                    remove(KEY_LAST_AYAT)
                }
                backup.savedLocation?.let { putString(KEY_LOCATION, AppJson.encodeToString(it)) }
                putString(KEY_QARI, safeQari)
                putString(KEY_MUAZIN_REGULAR, safeRegular)
                putString(KEY_MUAZIN_FAJR, safeFajr)
                putString(KEY_ALARM_MODES, AppJson.encodeToString(rawModes))
                remove(KEY_ALARMS)
                putInt(KEY_PRAYER_OFFSET_MIN, backup.prayerOffsetMinutes.coerceIn(-10, 10))
                putBoolean(KEY_IMSAK_REMINDER, backup.imsakReminderEnabled)
                putString(KEY_THEME, safeTheme.name)
                putBoolean(KEY_DYNAMIC_COLOR, backup.dynamicColorEnabled)
                putString(KEY_FONT_SIZE, safeFont.name)
                putBoolean(KEY_SHOW_LATIN, backup.showLatin)
                putBoolean(KEY_SHOW_TRANSLATION, backup.showTranslation)
                putBoolean(KEY_KEEP_SCREEN_ON, backup.keepScreenOnReading)
                putBoolean(KEY_FULL_READ_MODE, backup.fullReadMode)
                putString(KEY_AUDIO_PLAYBACK_MODE, safePlay.name)
                putString(KEY_NAV_BAR_STYLE, safeNavBar.name)
                putString(KEY_UPDATE_CHANNEL, safeChannel.name)
                putBoolean(KEY_AUTO_CHECK_UPDATE, backup.autoCheckUpdate)
            }
            backup
        }
    }

    companion object {
        const val MAX_BACKUP_BYTES = 512 * 1024

        fun parseAndValidateBackup(raw: String, json: Json = AppJson): UserBackup {
            require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
                "File cadangan terlalu besar (maks 512 KB)."
            }
            val parsed = json.decodeFromString<UserBackup>(raw)
            require(parsed.version == 1) { "Versi cadangan tidak didukung (${parsed.version})." }
            val validBookmarks = parsed.bookmarks
                .filter { it.surah in 1..114 && it.ayat >= 1 && it.surahName.isNotBlank() }
                .distinctBy { it.surah to it.ayat }
                .take(1000)
            val validLastRead = if (
                parsed.lastReadSurah != null && parsed.lastReadSurah in 1..114 &&
                parsed.lastReadAyat != null && parsed.lastReadAyat >= 1
            ) {
                parsed.lastReadSurah to parsed.lastReadAyat
            } else {
                null
            }
            val validLoc = parsed.savedLocation?.takeIf {
                it.lat.isFinite() && it.lon.isFinite() && it.lat in -90.0..90.0 && it.lon in -180.0..180.0 &&
                    it.label.isNotBlank() && it.tz.isNotBlank()
            }
            return parsed.copy(
                bookmarks = validBookmarks,
                lastReadSurah = validLastRead?.first,
                lastReadAyat = validLastRead?.second,
                savedLocation = validLoc,
                prayerOffsetMinutes = parsed.prayerOffsetMinutes.coerceIn(-10, 10),
            )
        }

        fun resolveAlarmModes(
            modesJson: String?,
            legacyEnabledKeys: Set<String>,
            json: Json = AppJson,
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
        const val PERM_NOTIFICATIONS = "post_notifications"
        const val PERM_LOCATION = "location"
        private const val KEY_ASKED_PERMISSIONS = "asked_permissions"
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
        private const val KEY_NOTIFIED_UPDATE_TAG = "notified_update_tag"
        private const val KEY_FCM_TOPICS = "fcm_topics"
        private const val KEY_FCM_TOPICS_SYNCED = "fcm_topics_synced"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        private const val KEY_FONT_SIZE = "font_size_preset"
        private const val KEY_SHOW_LATIN = "show_latin"
        private const val KEY_SHOW_TRANSLATION = "show_translation"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_reading"
        private const val KEY_FULL_READ_MODE = "full_read_mode"
        private const val KEY_AUDIO_PLAYBACK_MODE = "audio_playback_mode"
        private const val KEY_NAV_BAR_STYLE = "nav_bar_style"
        private const val KEY_PRAYER_OFFSET_MIN = "prayer_offset_min"
        private const val KEY_IMSAK_REMINDER = "imsak_reminder_enabled"
    }
}

@kotlinx.serialization.Serializable
data class UserBackup(
    val version: Int = 1,
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val lastReadSurah: Int? = null,
    val lastReadAyat: Int? = null,
    val savedLocation: SavedLocation? = null,
    val selectedQariId: String = QariCatalog.DEFAULT_ID,
    val selectedRegularMuazinId: String = MuazinCatalog.DEFAULT_REGULAR_ID,
    val selectedFajrMuazinId: String = MuazinCatalog.DEFAULT_FAJR_ID,
    val alarmModes: Map<String, String> = emptyMap(),
    val prayerOffsetMinutes: Int = 0,
    val imsakReminderEnabled: Boolean = false,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val dynamicColorEnabled: Boolean = true,
    val fontSizePreset: String = FontSizePreset.NORMAL.name,
    val showLatin: Boolean = true,
    val showTranslation: Boolean = true,
    val keepScreenOnReading: Boolean = true,
    val fullReadMode: Boolean = false,
    val audioPlaybackMode: String = AudioPlaybackMode.SINGLE.name,
    val navBarStyle: String = NavBarStyle.PILL.name,
    val updateChannel: String = UpdateChannel.STABLE.name,
    val autoCheckUpdate: Boolean = true,
)
