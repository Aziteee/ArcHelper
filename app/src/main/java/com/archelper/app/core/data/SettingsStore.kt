package com.archelper.app.core.data

import android.content.Context
import com.archelper.app.BuildConfig

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("archelper_prefs", Context.MODE_PRIVATE)

    var deepSeekApiKey: String
        get() {
            val saved = prefs.getString(KEY_DEEPSEEK_API, null)
            return if (!saved.isNullOrBlank()) saved else BuildConfig.DEFAULT_DEEPSEEK_API_KEY
        }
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

    companion object {
        const val DEFAULT_ARCAEA_PKG = "moe.low.arc"
        private const val KEY_DEEPSEEK_API = "deepseek_api_key"
        private const val KEY_ARCAEA_PKG = "arcaea_package"
        private const val KEY_LAST_ST3_IMPORT = "last_st3_import_ms"
    }
}
