package dev.videodiary.design

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What the instrument shows, as ready texts. */
class RecorderReadouts(
    /** "REC", "PAUSED" or "STANDBY". */
    val status: String,
    val timer: String,
    val log: String,
    val dateTime: String,
    val coordinates: String,
    val place: String,
    /** Compass direction of the active camera; null without a compass. */
    val heading: Int?,
    val battery: String,
    val camera: String,
    /** Loudness of the voice from 0 to 1, the oldest value first; the last one is the current one. */
    val levels: List<Float>,
)

private val Line = Color(0xFF5FE3F0)
private val Warm = Color(0xFFFFB03A)
private val Alarm = Color(0xFFFF4B4B)
private val Text1 = Color(0xFFEAF6FF)
private val Glass = Color(0x8C081420)

/** The number of bars of the voice wave. */
const val VOICE_BARS = 44

/**
 * The recording screen as an instrument: see-through panels and a sight over the live picture. Nothing of it is
 * written into the video.
 */
@Composable
fun CockpitRecorder(
    readouts: RecorderReadouts,
    recording: Boolean,
    paused: Boolean,
    ready: Boolean,
    canSwitch: Boolean,
    onBack: () -> Unit,
    onRecord: () -> Unit,
    onPause: () -> Unit,
    onSwitch: () -> Unit,
    twoCameras: Boolean,
    dualSupported: Boolean,
    onTwoCameras: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Sight(readouts.levels.lastOrNull() ?: 0f)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            TopPanel(readouts, recording, paused, onBack, twoCameras, dualSupported, onTwoCameras)
            Spacer(Modifier.weight(1f))
            VoiceWave(readouts.levels)
            Spacer(Modifier.height(8.dp))
            Controls(recording, paused, ready, canSwitch, onRecord, onPause, onSwitch)
        }
    }
}

private fun Modifier.glass(): Modifier {
    val shape = CutCornerShape(14.dp)
    return clip(shape).background(Glass).border(1.dp, Line.copy(alpha = 0.55f), shape)
}

@Composable
private fun Readout(text: String, color: Color = Text1, size: Int = 12, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(
        text = text,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = size.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = modifier,
    )
}

@Composable
private fun TopPanel(
    readouts: RecorderReadouts,
    recording: Boolean,
    paused: Boolean,
    onBack: () -> Unit,
    twoCameras: Boolean,
    dualSupported: Boolean,
    onTwoCameras: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().glass().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) {
                Readout("<", Line, 20)
            }
            Spacer(Modifier.width(6.dp))
            val blink by rememberInfiniteTransition(label = "rec").animateFloat(
                initialValue = 1f,
                targetValue = 0.15f,
                animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
                label = "recBlink",
            )
            val lamp = if (recording) Alarm else Line
            Box(Modifier.size(14.dp).alpha(if (recording && !paused) blink else 1f).background(lamp, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(
                text = readouts.status,
                color = lamp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
            )
            Spacer(Modifier.width(10.dp))
            Readout(readouts.timer, Text1, 24)
            Spacer(Modifier.weight(1f))
            val chip = CutCornerShape(6.dp)
            Box(
                modifier = Modifier
                    .alpha(if (dualSupported) 1f else 0.4f)
                    .clip(chip)
                    .border(1.5.dp, if (twoCameras) Warm else Line.copy(alpha = 0.8f), chip)
                    .clickable(onClick = onTwoCameras)
                    .semantics { contentDescription = "Two cameras" }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Readout(if (twoCameras) "2CAM ON" else "2CAM OFF", if (twoCameras) Warm else Line)
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.35f)))
        Spacer(Modifier.height(6.dp))
        Row {
            Readout(readouts.log, modifier = Modifier.weight(1f))
            Readout(readouts.dateTime, align = TextAlign.End)
        }
        Row {
            Readout(readouts.battery, modifier = Modifier.weight(1f))
            Readout(readouts.camera, align = TextAlign.End)
        }
        Row {
            Readout(readouts.coordinates, Line, modifier = Modifier.weight(1f))
            Readout(readouts.heading?.let { "HDG %03d".format(it) } ?: "HDG ---", Warm)
        }
        if (readouts.place.isNotEmpty()) Readout(readouts.place, Line)
        readouts.heading?.let { Compass(it) }
    }
}

/** A tape with a mark every 5 degrees; the middle is the current direction. */
@Composable
private fun Compass(heading: Int) {
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val perDegree = size.width / 120f
        var degree = (heading - 60) / 5 * 5
        while (degree <= heading + 60) {
            val x = size.width / 2 + (degree - heading) * perDegree
            val major = Math.floorMod(degree, 45) == 0
            if (x in 0f..size.width) {
                drawLine(
                    color = if (Math.floorMod(degree, 90) == 0) Warm else Line.copy(alpha = if (major) 1f else 0.6f),
                    start = Offset(x, if (major) 2.dp.toPx() else 8.dp.toPx()),
                    end = Offset(x, size.height - 2.dp.toPx()),
                    strokeWidth = (if (major) 2 else 1).dp.toPx(),
                )
            }
            degree += 5
        }
        drawLine(Warm, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2.dp.toPx())
    }
}

/** Corners, arcs and crosses that help to keep the face in the middle. The arcs widen with the voice. */
@Composable
private fun Sight(level: Float) {
    val voice by animateFloatAsState(level, tween(120), label = "voice")
    Canvas(Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2, size.height * 0.48f)
        val radius = size.width * 0.34f
        val thin = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)

        fun arcs(r: Float, sweep: Float, color: Color, stroke: Stroke) {
            val box = Size(r * 2, r * 2)
            val corner = Offset(center.x - r, center.y - r)
            drawArc(color, 180f - sweep / 2, sweep, false, corner, box, style = stroke)
            drawArc(color, -sweep / 2, sweep, false, corner, box, style = stroke)
        }
        arcs(radius, 70f, Line.copy(alpha = 0.8f), thin)
        arcs(radius + 14.dp.toPx() + voice * 16.dp.toPx(), 44f, Line.copy(alpha = 0.45f), thin)

        // Corners of the sight.
        val half = Size(size.width * 0.30f, size.width * 0.40f)
        val arm = 26.dp.toPx()
        for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
            val corner = Offset(center.x + sx * half.width, center.y + sy * half.height)
            drawLine(Line, corner, Offset(corner.x - sx * arm, corner.y), 2.dp.toPx())
            drawLine(Line, corner, Offset(corner.x, corner.y - sy * arm), 2.dp.toPx())
        }
        cross(Offset(center.x, center.y - half.height - 14.dp.toPx()))
        cross(Offset(center.x, center.y + half.height + 14.dp.toPx()))
        tick(center.x - radius, center.y)
        tick(center.x + radius, center.y)
        meter(voice, size.width * 0.045f, center.y)
        meter(voice, size.width * 0.955f, center.y)
    }
}

private fun DrawScope.cross(at: Offset) {
    val arm = 9.dp.toPx()
    drawLine(Line.copy(alpha = 0.8f), Offset(at.x - arm, at.y), Offset(at.x + arm, at.y), 1.dp.toPx())
    drawLine(Line.copy(alpha = 0.8f), Offset(at.x, at.y - arm), Offset(at.x, at.y + arm), 1.dp.toPx())
}

private fun DrawScope.tick(x: Float, y: Float) {
    drawLine(Warm, Offset(x - 8.dp.toPx(), y), Offset(x + 8.dp.toPx(), y), 2.dp.toPx())
}

/** A column of segments at the side of the screen that fills with the voice. */
private fun DrawScope.meter(level: Float, x: Float, middle: Float) {
    val segments = 22
    val step = 8.dp.toPx()
    val bottom = middle + segments * step / 2
    val lit = (level * segments).toInt()
    repeat(segments) { i ->
        val color = when {
            i >= lit -> Line.copy(alpha = 0.2f)
            i > segments * 3 / 4 -> Warm
            else -> Line
        }
        val y = bottom - i * step
        drawLine(color, Offset(x - 6.dp.toPx(), y), Offset(x + 6.dp.toPx(), y), 4.dp.toPx())
    }
}

/** The voice of the last few seconds; the newest bar is at the right. */
@Composable
private fun VoiceWave(levels: List<Float>) {
    Box(Modifier.fillMaxWidth().glass().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val step = size.width / VOICE_BARS
            val missing = VOICE_BARS - levels.size
            repeat(VOICE_BARS) { i ->
                val level = levels.getOrNull(i - missing) ?: 0f
                val half = 1.5.dp.toPx() + level * (size.height / 2 - 1.5.dp.toPx())
                val x = step * i + step / 2
                drawLine(
                    color = if (level > 0.55f) Warm else Line,
                    start = Offset(x, size.height / 2 - half),
                    end = Offset(x, size.height / 2 + half),
                    strokeWidth = step * 0.55f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun Controls(
    recording: Boolean,
    paused: Boolean,
    ready: Boolean,
    canSwitch: Boolean,
    onRecord: () -> Unit,
    onPause: () -> Unit,
    onSwitch: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().glass().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SideControl(
            description = if (paused) "Resume recording" else "Pause recording",
            visible = recording,
            onClick = onPause,
        ) {
            val bar = 5.dp.toPx()
            if (paused) {
                val side = 18.dp.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(center.x - side / 3, center.y - side / 2)
                    lineTo(center.x + side / 2, center.y)
                    lineTo(center.x - side / 3, center.y + side / 2)
                    close()
                }
                drawPath(path, Line)
            } else {
                for (dx in listOf(-bar, bar)) {
                    drawLine(Line, Offset(center.x + dx, center.y - 9.dp.toPx()), Offset(center.x + dx, center.y + 9.dp.toPx()), bar)
                }
            }
        }
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .border(3.dp, Line, CircleShape)
                .clickable(enabled = ready, onClick = onRecord)
                .semantics { contentDescription = if (recording) "Stop recording" else "Start recording" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(70.dp).border(1.dp, Warm, CircleShape))
            Box(
                Modifier
                    .size(if (recording) 30.dp else 56.dp)
                    .background(
                        if (ready) Alarm.copy(alpha = 0.85f) else Color.Gray,
                        if (recording) CutCornerShape(5.dp) else CircleShape,
                    ),
            )
        }
        SideControl(description = "Switch camera", visible = canSwitch, onClick = onSwitch) {
            val r = 11.dp.toPx()
            val box = Size(r * 2, r * 2)
            val corner = Offset(center.x - r, center.y - r)
            val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Line, 200f, 130f, false, corner, box, style = stroke)
            drawArc(Line, 20f, 130f, false, corner, box, style = stroke)
            drawCircle(Line, 3.dp.toPx(), Offset(center.x + r * 0.87f, center.y - r * 0.5f))
            drawCircle(Line, 3.dp.toPx(), Offset(center.x - r * 0.87f, center.y + r * 0.5f))
        }
    }
}

/** A round button beside the record button; its place stays empty while it cannot be used. */
@Composable
private fun SideControl(description: String, visible: Boolean, onClick: () -> Unit, icon: DrawScope.() -> Unit) {
    Box(Modifier.size(56.dp)) {
        if (visible) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(1.5.dp, Line.copy(alpha = 0.8f), CircleShape)
                    .clickable(onClick = onClick)
                    .semantics { contentDescription = description },
                icon,
            )
        }
    }
}
