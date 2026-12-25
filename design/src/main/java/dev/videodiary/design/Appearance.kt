package dev.videodiary.design

/** Colour themes of the app. [Wallpaper] takes the colours from the wallpaper (Android 12+). */
enum class ColorTheme(val label: String) {
    Wallpaper("Wallpaper colors"),
    Violet("Violet"),
    Ocean("Ocean"),
    Sunset("Sunset"),
    ;

    companion object {
        fun of(name: String?): ColorTheme = values().firstOrNull { it.name == name } ?: Violet
    }
}

/** Background of the screens, with one colour for the light and one for the dark mode. */
enum class Background(val label: String, val light: Long?, val dark: Long?) {
    Theme("Theme", null, null),
    Cream("Cream", 0xFFFFF3D6, 0xFF29210F),
    Peach("Peach", 0xFFFFE4D9, 0xFF2D1A14),
    Rose("Rose", 0xFFFDE2EC, 0xFF2C1520),
    Lavender("Lavender", 0xFFEBE3FF, 0xFF1E1830),
    Sky("Sky", 0xFFDDEEFF, 0xFF0F1F2E),
    Mint("Mint", 0xFFDBF5E8, 0xFF0F261C),
    ;

    companion object {
        fun of(name: String?): Background = values().firstOrNull { it.name == name } ?: Theme
    }
}
