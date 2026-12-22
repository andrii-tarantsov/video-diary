package dev.videodiary.design

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The whole look of the app: pictures, colours, font, shapes and controls. A theme changes colours only.
 * Screens ask the skin for the parts that differ, so a new skin is added in this module.
 */
enum class Skin(val label: String) {
    Classic("Classic"),
    Cockpit("Cockpit"),
    ;

    companion object {
        fun of(name: String?): Skin = values().firstOrNull { it.name == name } ?: Classic
    }
}

val LocalSkin = staticCompositionLocalOf { Skin.Classic }

/** The picture behind a screen, for skins that have pictures. */
enum class Scene { Hyperspace, Planet }

private val Cyan = Color(0xFF2EE6E6)
private val Amber = Color(0xFFFFAB2E)
private val Deep = Color(0xFF07101D)
private val Ice = Color(0xFFEAF6FF)

internal val CockpitColors = darkColorScheme(
    primary = Cyan, onPrimary = Deep,
    primaryContainer = Color(0xFF0D4E5C), onPrimaryContainer = Ice,
    secondary = Cyan, onSecondary = Deep,
    secondaryContainer = Color(0xFF0D4E5C), onSecondaryContainer = Ice,
    tertiary = Amber, onTertiary = Deep,
    background = Deep, onBackground = Ice,
    surface = Color(0xFF0B1626), onSurface = Ice,
    surfaceVariant = Color(0xFF17293D), onSurfaceVariant = Color(0xFF9FC3DD),
    surfaceContainerLowest = Deep, surfaceContainerLow = Color(0xFF0B1626),
    surfaceContainer = Color(0xFF0F1D30), surfaceContainerHigh = Color(0xFF132337),
    surfaceContainerHighest = Color(0xFF17293D),
    outline = Color(0xFF4A7A99),
)

internal val CockpitShapes = Shapes(
    extraSmall = CutCornerShape(8.dp), small = CutCornerShape(10.dp), medium = CutCornerShape(12.dp),
    large = CutCornerShape(14.dp), extraLarge = CutCornerShape(18.dp),
)

internal val CockpitTypography = Typography().run {
    val mono = FontFamily.Monospace
    Typography(
        displayLarge.copy(fontFamily = mono), displayMedium.copy(fontFamily = mono), displaySmall.copy(fontFamily = mono),
        headlineLarge.copy(fontFamily = mono), headlineMedium.copy(fontFamily = mono), headlineSmall.copy(fontFamily = mono),
        titleLarge.copy(fontFamily = mono), titleMedium.copy(fontFamily = mono), titleSmall.copy(fontFamily = mono),
        bodyLarge.copy(fontFamily = mono), bodyMedium.copy(fontFamily = mono), bodySmall.copy(fontFamily = mono),
        labelLarge.copy(fontFamily = mono), labelMedium.copy(fontFamily = mono), labelSmall.copy(fontFamily = mono),
    )
}

/** [classic] in the Classic skin, a shape with cut corners in the cockpit. */
@Composable
fun skinShape(classic: Shape): Shape = if (LocalSkin.current == Skin.Cockpit) CutCornerShape(10.dp) else classic

/** The colour of a large panel: see-through over a picture. */
@Composable
fun skinPanelColor(classic: Color): Color =
    if (LocalSkin.current == Skin.Cockpit) classic.copy(alpha = 0.25f) else classic

/** The colour a screen paints itself with; transparent where [SkinScreen] shows a picture. */
@Composable
fun skinScreenColor(): Color =
    if (LocalSkin.current == Skin.Cockpit) Color.Transparent else MaterialTheme.colorScheme.background

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun skinTopBarColors(): TopAppBarColors =
    if (LocalSkin.current == Skin.Cockpit) {
        TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Deep.copy(alpha = 0.9f),
            titleContentColor = Cyan,
        )
    } else {
        TopAppBarDefaults.topAppBarColors()
    }

/** A screen over its picture. [shade] darkens the picture where there is much text. */
@Composable
fun SkinScreen(scene: Scene, shade: Float = 0f, content: @Composable () -> Unit) {
    val cockpit = LocalSkin.current == Skin.Cockpit
    // [content] has one call site for every skin, so that a switch keeps the state of the screen.
    Box(Modifier.fillMaxSize()) {
        if (cockpit) {
            Box(Modifier.fillMaxSize().background(Deep))
            Crossfade(targetState = scene, animationSpec = tween(400), label = "scene") { shown ->
                CockpitPicture(if (shown == Scene.Planet) R.drawable.cockpit_planet else R.drawable.cockpit_hyperspace)
            }
            val dark by animateColorAsState(Deep.copy(alpha = shade), label = "shade")
            Box(Modifier.fillMaxSize().background(dark))
        }
        content()
    }
}

/** The window frame and the console over the camera preview. */
@Composable
fun SkinCameraFrame() {
    if (LocalSkin.current == Skin.Cockpit) CockpitPicture(R.drawable.cockpit_frame)
}

// Parts of the source picture, as fractions of its height, that keep their proportions on a tall screen.
private const val TOP = 0.17f
private const val BOTTOM = 0.74f

/**
 * Phones are taller than the 9:16 pictures. The top and the console are scaled with the width and the window between
 * them is stretched, so that nothing is cut off at the sides. A wide screen gets the middle of the picture instead.
 */
@Composable
private fun CockpitPicture(resource: Int) {
    val image = ImageBitmap.imageResource(resource)
    Canvas(Modifier.fillMaxSize()) {
        val width = size.width.roundToInt()
        val scale = size.width / image.width
        val top = (image.height * TOP).roundToInt()
        val bottom = (image.height * BOTTOM).roundToInt()
        val topHeight = (top * scale).roundToInt()
        val bottomHeight = ((image.height - bottom) * scale).roundToInt()
        val middleHeight = size.height.roundToInt() - topHeight - bottomHeight
        if (size.height < size.width * 1.5f || middleHeight <= 0) {
            drawCropped(image)
            return@Canvas
        }
        fun part(from: Int, to: Int, at: Int, height: Int) = drawImage(
            image,
            srcOffset = IntOffset(0, from),
            srcSize = IntSize(image.width, to - from),
            dstOffset = IntOffset(0, at),
            dstSize = IntSize(width, height),
        )
        part(0, top, 0, topHeight)
        part(top, bottom, topHeight, middleHeight)
        part(bottom, image.height, topHeight + middleHeight, bottomHeight)
    }
}

private fun DrawScope.drawCropped(image: ImageBitmap) {
    val scale = max(size.width / image.width, size.height / image.height)
    val width = (image.width * scale).roundToInt()
    val height = (image.height * scale).roundToInt()
    drawImage(
        image,
        dstOffset = IntOffset((size.width.roundToInt() - width) / 2, (size.height.roundToInt() - height) / 2),
        dstSize = IntSize(width, height),
    )
}

/** One switch of the console. */
class ConsoleKey(val label: String, val description: String, val selected: Boolean, val onClick: () -> Unit)

/** The cockpit's bottom bar: the switches of the views and the record button. */
@Composable
fun CockpitConsole(keys: List<ConsoleKey>, recordDescription: String, onRecord: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { key ->
            val shape = CutCornerShape(9.dp)
            val fill by animateColorAsState(
                if (key.selected) Color(0xFF0D4E5C) else Deep.copy(alpha = 0.85f),
                label = "key",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(shape)
                    .background(fill)
                    .border(1.5.dp, if (key.selected) Cyan else Color(0xFF3F566E), shape)
                    .clickable(onClick = key.onClick)
                    .semantics { contentDescription = key.description },
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = key.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (key.selected) Ice else Color(0xFF8FB3CC),
                    maxLines = 1,
                )
                Box(Modifier.width(22.dp).height(3.dp).background(if (key.selected) Cyan else Color(0xFF2A3A4C)))
            }
        }
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(Color(0xFF3A0D12))
                .border(2.dp, Amber, CircleShape)
                .clickable(onClick = onRecord)
                .semantics { contentDescription = recordDescription },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(40.dp).background(Color(0xFFFF4B4B), CircleShape))
        }
    }
}
