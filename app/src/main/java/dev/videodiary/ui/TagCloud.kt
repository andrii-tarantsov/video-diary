@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.videodiary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.videodiary.domain.TagCount
import dev.videodiary.util.spherePoints
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Every tag on a ball that is turned with a finger. The most used tags start in the middle and are bigger.
 * It lies over the upper part of the gallery, so the videos below show the effect of a selection at once.
 */
@Composable
fun TagCloud(
    counts: List<TagCount>,
    selected: List<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(counts, query) { counts.filter { it.tag.contains(query.trim(), ignoreCase = true) } }
    BackHandler(onBack = onDismiss)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "All tags (${counts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                if (selected.isNotEmpty()) TextButton(onClick = onClear) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Done") }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search tags") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            )
            if (shown.isEmpty()) {
                Text("No tags found", modifier = Modifier.padding(16.dp))
            } else {
                Ball(shown, selected, onToggle, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun Ball(tags: List<TagCount>, selected: List<String>, onToggle: (String) -> Unit, modifier: Modifier) {
    val points = remember(tags.size) { spherePoints(tags.size) }
    val yaw = remember { Animatable(0f) }
    val pitch = remember { Animatable(0f) }
    val grow = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    // A search leaves few tags; they are turned back to the front.
    LaunchedEffect(tags.size) {
        launch { yaw.animateTo(0f) }
        pitch.animateTo(0f)
    }
    val min = tags.minOf { it.count }
    val max = tags.maxOf { it.count }
    // A finger moved across the ball turns it by about the same angle.
    val radiansPerPixel = with(LocalDensity.current) { 1f / 130.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .pointerInput(Unit) {
                val velocity = VelocityTracker()
                detectDragGestures(
                    onDragStart = { velocity.resetTracking() },
                    onDragEnd = {
                        val speed = velocity.calculateVelocity()
                        scope.launch { yaw.animateDecay(speed.x * radiansPerPixel, exponentialDecay()) }
                        scope.launch { pitch.animateDecay(speed.y * radiansPerPixel, exponentialDecay()) }
                    },
                ) { change, drag ->
                    change.consume()
                    velocity.addPosition(change.uptimeMillis, change.position)
                    scope.launch { yaw.snapTo(yaw.value + drag.x * radiansPerPixel) }
                    scope.launch { pitch.snapTo(pitch.value + drag.y * radiansPerPixel) }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val radiusX = constraints.maxWidth * 0.34f
        val radiusY = constraints.maxHeight * 0.40f
        tags.forEachIndexed { index, item ->
            val point = points[index]
            // Turned around the vertical axis, then around the horizontal one; z points to the viewer.
            val x = point.x * cos(yaw.value) + point.z * sin(yaw.value)
            val turned = point.z * cos(yaw.value) - point.x * sin(yaw.value)
            val y = point.y * cos(pitch.value) + turned * sin(pitch.value)
            val z = turned * cos(pitch.value) - point.y * sin(pitch.value)
            val depth = (z + 1f) / 2f
            val size = if (max > min) 13f + 9f * (item.count - min) / (max - min) else 15f
            key(item.tag) {
                TagChip(
                    tag = item.tag,
                    selected = item.tag in selected,
                    onClick = { onToggle(item.tag) },
                    count = item.count,
                    fontSize = size.sp,
                    modifier = Modifier
                        .zIndex(z)
                        .graphicsLayer {
                            translationX = x * radiusX * grow.value
                            translationY = y * radiusY * grow.value
                            val scale = (0.6f + 0.45f * depth) * grow.value
                            scaleX = scale
                            scaleY = scale
                            alpha = 0.35f + 0.65f * depth
                        },
                )
            }
        }
    }
}
