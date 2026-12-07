package com.archelper.app.core.data

import android.content.Context

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("archelper_prefs", Context.MODE_PRIVATE)

    var deepSeekApiKey: String
        get() = prefs.getString(KEY_DEEPSEEK_API, "")?.trim().orEmpty()
        set(value) {
            prefs.edit().putString(KEY_DEEPSEEK_API, value.trim()).apply()
        }

    var arcaeaPackage: String
        get() = prefs.getString(KEY_ARCAEA_PKG, DEFAULT_ARCAEA_PKG)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_ARCAEA_PKG
        set(value) {
            prefs.edit().putString(KEY_ARCAEA_PKG, value.trim().ifEmpty { DEFAULT_ARCAEA_PKG }).apply()
        }

    var lastSt3ImportMillis: Long
        get() = prefs.getLong(KEY_LAST_ST3_IMPORT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_ST3_IMPORT, value).apply()
        }

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.key))
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.key).apply()
        }

    var dynamicColorEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, value).apply()
        }

    var completionUpperTenths: Int
        get() = prefs.getInt(KEY_COMPLETION_UPPER, 120)
        set(value) {
            prefs.edit().putInt(KEY_COMPLETION_UPPER, value).apply()
        }

    var completionLowerTenths: Int
        get() = prefs.getInt(KEY_COMPLETION_LOWER, 90)
        set(value) {
            prefs.edit().putInt(KEY_COMPLETION_LOWER, value).apply()
        }

    var completionHideUnplayed: Boolean
        get() = prefs.getBoolean(KEY_COMPLETION_HIDE_UNPLAYED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_COMPLETION_HIDE_UNPLAYED, value).apply()
        }

    var pttHistoryExpanded: Boolean
        get() = prefs.getBoolean(KEY_PTT_HISTORY_EXPANDED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_PTT_HISTORY_EXPANDED, value).apply()
        }

    var autoReadSt3OnLaunch: Boolean
        get() = prefs.getBoolean(KEY_AUTO_READ_ST3_ON_LAUNCH, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_READ_ST3_ON_LAUNCH, value).apply()
        }

    companion object {
        const val DEFAULT_ARCAEA_PKG = "moe.low.arc"
        private const val KEY_DEEPSEEK_API = "deepseek_api_key"
        private const val KEY_ARCAEA_PKG = "arcaea_package"
        private const val KEY_LAST_ST3_IMPORT = "last_st3_import_ms"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_COMPLETION_UPPER = "completion_upper_tenths"
        private const val KEY_COMPLETION_LOWER = "completion_lower_tenths"
        private const val KEY_COMPLETION_HIDE_UNPLAYED = "completion_hide_unplayed"
        private const val KEY_PTT_HISTORY_EXPANDED = "ptt_history_expanded"
        private const val KEY_AUTO_READ_ST3_ON_LAUNCH = "auto_read_st3_on_launch"
    }
}
