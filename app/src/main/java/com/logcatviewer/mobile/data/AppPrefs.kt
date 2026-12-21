package com.logcatviewer.mobile.data

import android.content.Context
import com.logcatviewer.mobile.core.LEVEL_ORDER
import com.logcatviewer.mobile.core.LogStore

data class SettingsState(
    val autoStart: Boolean = true,
    val bufferSize: Int = LogStore.DEFAULT_CAPACITY,
    val tailLines: Int = 200,
    val smartMatch: Boolean = true,
    val loadCrashBuffer: Boolean = true,
    val includeSystemPackages: Boolean = false,
    val includeTags: String = "",
    val excludeTags: String = "bauth, adbd",
    val levels: String = "VDIWEFA",
    val fontSize: Int = 12,
)

class AppPrefs(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("logcat_viewer", Context.MODE_PRIVATE)

    fun loadSettings(): SettingsState {
        val storedVersion = prefs.getInt(KEY_LEVELS_VERSION, 1)
        val rawLevels = prefs.getString(KEY_LEVELS, DEFAULT_LEVELS).orEmpty()
        // Version 2 enables Verbose by default. Only the old default value
        // ("DIWEFA") is migrated; custom level selections are left alone.
        val migratedLevels =
            if (storedVersion < 2 && rawLevels == "DIWEFA") DEFAULT_LEVELS else rawLevels
        val settings = SettingsState(
            autoStart = prefs.getBoolean(KEY_AUTO_START, true),
            bufferSize = prefs.getInt(KEY_BUFFER_SIZE, LogStore.DEFAULT_CAPACITY)
                .coerceIn(LogStore.MIN_CAPACITY, LogStore.MAX_CAPACITY),
            tailLines = prefs.getInt(KEY_TAIL_LINES, 200).coerceIn(0, 5000),
            smartMatch = prefs.getBoolean(KEY_SMART_MATCH, true),
            loadCrashBuffer = prefs.getBoolean(KEY_LOAD_CRASH, true),
            includeSystemPackages = prefs.getBoolean(KEY_INCLUDE_SYSTEM, false),
            includeTags = prefs.getString(KEY_INCLUDE_TAGS, "").orEmpty(),
            excludeTags = prefs.getString(KEY_EXCLUDE_TAGS, "bauth, adbd").orEmpty(),
            levels = migratedLevels,
            fontSize = prefs.getInt(KEY_FONT_SIZE, 12).coerceIn(9, 20),
        )
        val validLevels = settings.levels.filter { it in LEVEL_ORDER }
        val normalized = validLevels.ifEmpty { DEFAULT_LEVELS }
        if (storedVersion < 2) {
            prefs.edit()
                .putString(KEY_LEVELS, normalized)
                .putInt(KEY_LEVELS_VERSION, 2)
                .apply()
        }
        return settings.copy(levels = normalized)
    }

    fun saveSettings(settings: SettingsState) {
        prefs.edit()
            .putBoolean(KEY_AUTO_START, settings.autoStart)
            .putInt(KEY_BUFFER_SIZE, settings.bufferSize)
            .putInt(KEY_TAIL_LINES, settings.tailLines)
            .putBoolean(KEY_SMART_MATCH, settings.smartMatch)
            .putBoolean(KEY_LOAD_CRASH, settings.loadCrashBuffer)
            .putBoolean(KEY_INCLUDE_SYSTEM, settings.includeSystemPackages)
            .putString(KEY_INCLUDE_TAGS, settings.includeTags)
            .putString(KEY_EXCLUDE_TAGS, settings.excludeTags)
            .putString(KEY_LEVELS, settings.levels)
            .putInt(KEY_LEVELS_VERSION, 2)
            .putInt(KEY_FONT_SIZE, settings.fontSize)
            .apply()
    }

    var selectedPackages: Set<String>
        get() = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty()
        set(value) {
            prefs.edit().putStringSet(KEY_PACKAGES, value).apply()
        }

    /**
     * True while a stream was started and has not been stopped by the user.
     * A sticky foreground service uses it to restore the stream after a
     * process restart.
     */
    var wasLive: Boolean
        get() = prefs.getBoolean(KEY_WAS_LIVE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_WAS_LIVE, value).apply()
        }

    private companion object {
        const val KEY_AUTO_START = "auto_start"
        const val KEY_BUFFER_SIZE = "buffer_size"
        const val KEY_TAIL_LINES = "tail_lines"
        const val KEY_SMART_MATCH = "smart_match"
        const val KEY_LOAD_CRASH = "load_crash_buffer"
        const val KEY_INCLUDE_SYSTEM = "include_system_packages"
        const val KEY_INCLUDE_TAGS = "include_tags"
        const val KEY_EXCLUDE_TAGS = "exclude_tags"
        const val KEY_LEVELS = "levels"
        const val KEY_LEVELS_VERSION = "levels_version"
        const val DEFAULT_LEVELS = "VDIWEFA"
        const val KEY_FONT_SIZE = "font_size"
        const val KEY_PACKAGES = "selected_packages"
        const val KEY_WAS_LIVE = "was_live"
    }
}
