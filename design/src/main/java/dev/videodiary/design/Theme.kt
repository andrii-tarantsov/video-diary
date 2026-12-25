package dev.videodiary.design

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val VioletLight = lightColorScheme(
    primary = Color(0xFF5B3FD9), onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF), onPrimaryContainer = Color(0xFF1D0A66),
    secondary = Color(0xFF00897B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFBDF1EA), onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFFBF4B00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC4), onTertiaryContainer = Color(0xFF3A1700),
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFE6E0EC), onSurfaceVariant = Color(0xFF49454F),
    outline = Color(0xFF7A757F),
)

private val VioletDark = darkColorScheme(
    primary = Color(0xFFCBBEFF), onPrimary = Color(0xFF31208E),
    primaryContainer = Color(0xFF4A32B0), onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFF7FD5CB), onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF005046), onSecondaryContainer = Color(0xFFBDF1EA),
    tertiary = Color(0xFFFFB784), onTertiary = Color(0xFF4F2500),
    tertiaryContainer = Color(0xFF723600), onTertiaryContainer = Color(0xFFFFDCC4),
    background = Color(0xFF131318), onBackground = Color(0xFFE5E1E9),
    surface = Color(0xFF131318), onSurface = Color(0xFFE5E1E9),
    surfaceVariant = Color(0xFF49454F), onSurfaceVariant = Color(0xFFCAC4D0),
    outline = Color(0xFF948F99),
)

private val OceanLight = lightColorScheme(
    primary = Color(0xFF0B63C5), onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E4FF), onPrimaryContainer = Color(0xFF001C3A),
    secondary = Color(0xFF006874), onSecondary = Color.White,
    secondaryContainer = Color(0xFF9EF0FF), onSecondaryContainer = Color(0xFF001F24),
    tertiary = Color(0xFF8E4EB6), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF5D9FF), onTertiaryContainer = Color(0xFF2F0050),
    background = Color(0xFFF8F9FF), onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FF), onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFDEE3EB), onSurfaceVariant = Color(0xFF42474E),
    outline = Color(0xFF72777F),
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFFA5C8FF), onPrimary = Color(0xFF00315C),
    primaryContainer = Color(0xFF004880), onPrimaryContainer = Color(0xFFD3E4FF),
    secondary = Color(0xFF4FD8EB), onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFF004F58), onSecondaryContainer = Color(0xFF9EF0FF),
    tertiary = Color(0xFFE8B3FF), onTertiary = Color(0xFF4B1A6E),
    tertiaryContainer = Color(0xFF663090), onTertiaryContainer = Color(0xFFF5D9FF),
    background = Color(0xFF101418), onBackground = Color(0xFFE0E2E8),
    surface = Color(0xFF101418), onSurface = Color(0xFFE0E2E8),
    surfaceVariant = Color(0xFF42474E), onSurfaceVariant = Color(0xFFC2C7CF),
    outline = Color(0xFF8C9199),
)

private val SunsetLight = lightColorScheme(
    primary = Color(0xFFC2410C), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF), onPrimaryContainer = Color(0xFF3A0A00),
    secondary = Color(0xFFB3245F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E3), onSecondaryContainer = Color(0xFF3E001D),
    tertiary = Color(0xFF8A6D00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE08B), onTertiaryContainer = Color(0xFF261A00),
    background = Color(0xFFFFF8F6), onBackground = Color(0xFF201A18),
    surface = Color(0xFFFFF8F6), onSurface = Color(0xFF201A18),
    surfaceVariant = Color(0xFFF5DED6), onSurfaceVariant = Color(0xFF53433E),
    outline = Color(0xFF85736D),
)

private val SunsetDark = darkColorScheme(
    primary = Color(0xFFFFB59B), onPrimary = Color(0xFF5C1A00),
    primaryContainer = Color(0xFF7E2B00), onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFFFFB1C8), onSecondary = Color(0xFF650033),
    secondaryContainer = Color(0xFF8B0F46), onSecondaryContainer = Color(0xFFFFD9E3),
    tertiary = Color(0xFFE9C349), onTertiary = Color(0xFF3D2F00),
    tertiaryContainer = Color(0xFF584400), onTertiaryContainer = Color(0xFFFFE08B),
    background = Color(0xFF1A1110), onBackground = Color(0xFFF1DFDA),
    surface = Color(0xFF1A1110), onSurface = Color(0xFFF1DFDA),
    surfaceVariant = Color(0xFF53433E), onSurfaceVariant = Color(0xFFD8C2BA),
    outline = Color(0xFFA08D86),
)

/** Colours of a theme. Wallpaper colours need Android 12; on older versions Violet is used. */
fun colorSchemeFor(theme: ColorTheme, dark: Boolean, context: Context): ColorScheme {
    val effective =
        if (theme == ColorTheme.Wallpaper && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            ColorTheme.Violet
        } else {
            theme
        }
    return when (effective) {
        ColorTheme.Wallpaper ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        ColorTheme.Violet -> if (dark) VioletDark else VioletLight
        ColorTheme.Ocean -> if (dark) OceanDark else OceanLight
        ColorTheme.Sunset -> if (dark) SunsetDark else SunsetLight
    }
}

@Composable
fun VideoDiaryTheme(theme: ColorTheme, background: Background, skin: Skin, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = colorSchemeFor(theme, dark, LocalContext.current)
    val chosen = (if (dark) background.dark else background.light)?.let { Color(it) } ?: scheme.background
    // The colour changes smoothly.
    val color by animateColorAsState(chosen, tween(400), label = "background")
    // No sharp corners: text fields and menus use the two smallest shapes, 4 and 8 dp by default.
    val shapes = Shapes(extraSmall = RoundedCornerShape(16.dp), small = RoundedCornerShape(16.dp))
    // A skin brings its own colours; the theme and the background belong to Classic.
    val cockpit = skin == Skin.Cockpit
    // One place calls [content] for every skin: a second one would drop the state of the screens on a switch.
    CompositionLocalProvider(LocalSkin provides skin) {
        MaterialTheme(
            colorScheme = if (cockpit) CockpitColors else scheme.copy(background = color, surface = color),
            shapes = if (cockpit) CockpitShapes else shapes,
            typography = if (cockpit) CockpitTypography else Typography(),
            content = content,
        )
    }
}
