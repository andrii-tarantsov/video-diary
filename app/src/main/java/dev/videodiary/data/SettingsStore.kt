package dev.videodiary.data

import android.content.Context
import dev.videodiary.sync.SyncMemory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Colour themes of the app. [Wallpaper] takes the colours from the wallpaper (Android 12+). */
enum class ColorTheme(val label: String) {
    Wallpaper("Wallpaper colors"),
    Violet("Violet"),
    Ocean("Ocean"),
    Sunset("Sunset"),
}

/** App settings kept on the phone. New settings are added here as properties. */
class SettingsStore(context: Context) : SyncMemory {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val themeState = MutableStateFlow(readTheme())
    val theme: StateFlow<ColorTheme> = themeState

    fun setTheme(theme: ColorTheme) {
        prefs.edit().putString(KEY_THEME, theme.name).apply()
        themeState.value = theme
    }

    private val wifiOnlyState = MutableStateFlow(prefs.getBoolean(KEY_WIFI_ONLY, true))

    /** Videos are uploaded on unmetered networks only. */
    val wifiOnly: StateFlow<Boolean> = wifiOnlyState

    fun setWifiOnly(value: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply()
        wifiOnlyState.value = value
    }

    override var accountId: String?
        get() = prefs.getString(KEY_ACCOUNT, null)
        set(value) = prefs.edit().putString(KEY_ACCOUNT, value).apply()

    override var cursor: String?
        get() = prefs.getString(KEY_CURSOR, null)
        set(value) = prefs.edit().putString(KEY_CURSOR, value).apply()

    private fun readTheme(): ColorTheme {
        val saved = prefs.getString(KEY_THEME, null)
        return ColorTheme.values().firstOrNull { it.name == saved } ?: ColorTheme.Violet
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_ACCOUNT = "sync_account"
        const val KEY_CURSOR = "sync_cursor"
    }
}
