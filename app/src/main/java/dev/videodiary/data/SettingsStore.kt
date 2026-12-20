package dev.videodiary.data

import android.content.Context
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
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val themeState = MutableStateFlow(readTheme())
    val theme: StateFlow<ColorTheme> = themeState

    fun setTheme(theme: ColorTheme) {
        prefs.edit().putString(KEY_THEME, theme.name).apply()
        themeState.value = theme
    }

    private fun readTheme(): ColorTheme {
        val saved = prefs.getString(KEY_THEME, null)
        return ColorTheme.values().firstOrNull { it.name == saved } ?: ColorTheme.Violet
    }

    private companion object {
        const val KEY_THEME = "theme"
    }
}
