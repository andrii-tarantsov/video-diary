package dev.videodiary.ui

import androidx.compose.ui.draw.scale
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.videodiary.domain.VideoNote

/** The server values of a mood with the face and the name that are shown for them. */
private val MOODS = listOf(
    Triple("very_good", "😄", "very good"),
    Triple("good", "🙂", "good"),
    Triple("neutral", "😐", "neutral"),
    Triple("bad", "🙁", "bad"),
    Triple("very_bad", "😢", "very bad"),
)

/**
 * Five faces over the video. The highlighted one is the user's choice, or else the suggestion of the model.
 * A tap chooses; a tap on the own choice returns to the suggestion.
 */
@Composable
fun MoodPanel(note: VideoNote, onMoodChange: (String?) -> Unit) {
    val shown = note.moodUser ?: note.moodModel
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        val name = MOODS.firstOrNull { it.first == shown }?.third
        val source = if (note.moodUser != null) "your choice" else "suggested"
        Text(
            text = if (name == null) "Mood: not set" else "Mood: $name ($source)",
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MOODS.forEach { (value, face, label) ->
                // The highlighted face grows with a bounce.
                val scale by animateFloatAsState(
                    targetValue = if (value == shown) 1.3f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium),
                    label = "mood",
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (value == shown) Color.White.copy(alpha = 0.3f) else Color.Transparent)
                        .clickable { onMoodChange(value.takeIf { it != note.moodUser }) }
                        .semantics {
                            contentDescription = "Mood: $label"
                            selected = value == shown
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(face, fontSize = 28.sp, modifier = Modifier.scale(scale))
                }
            }
        }
    }
}
