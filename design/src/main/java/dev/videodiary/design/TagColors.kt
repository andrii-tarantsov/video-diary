package dev.videodiary.design

import androidx.compose.ui.graphics.Color

// Dark enough for white text on top.
private val palette = listOf(
    Color(0xFFD32F2F), Color(0xFFC2185B), Color(0xFF7B1FA2), Color(0xFF512DA8),
    Color(0xFF303F9F), Color(0xFF1565C0), Color(0xFF00838F), Color(0xFF00796B),
    Color(0xFF2E7D32), Color(0xFFE65100), Color(0xFF6D4C41),
)

/** A tag always has the same colour, whatever the theme. */
fun tagColor(tag: String): Color =
    palette[Math.floorMod(tag.lowercase().hashCode(), palette.size)]
