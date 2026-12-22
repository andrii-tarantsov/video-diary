package dev.videodiary.ui

import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.AnimatedVisibility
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

private data class MoodOption(val value: String, val face: String, val label: String)

/** The common moods, from the best to the worst. The model suggests one of these. */
private val COMMON_MOODS = listOf(
    MoodOption("very_good", "\uD83D\uDE04", "very good"),
    MoodOption("good", "\uD83D\uDE42", "good"),
    MoodOption("neutral", "\uD83D\uDE10", "neutral"),
    MoodOption("bad", "\uD83D\uDE41", "bad"),
    MoodOption("very_bad", "\uD83D\uDE22", "very bad"),
)

/** Further moods that only the user chooses. The values are the ones the server accepts. */
private val MORE_MOODS = listOf(
    MoodOption("excited", "\uD83E\uDD29", "excited"),
    MoodOption("loved", "\uD83E\uDD70", "loved"),
    MoodOption("grateful", "\uD83D\uDE4F", "grateful"),
    MoodOption("proud", "\uD83D\uDE0E", "proud"),
    MoodOption("calm", "\uD83D\uDE0C", "calm"),
    MoodOption("amused", "\uD83D\uDE02", "amused"),
    MoodOption("thoughtful", "\uD83E\uDD14", "thoughtful"),
    MoodOption("surprised", "\uD83D\uDE2E", "surprised"),
    MoodOption("tired", "\uD83D\uDE34", "tired"),
    MoodOption("anxious", "\uD83D\uDE30", "anxious"),
    MoodOption("angry", "\uD83D\uDE20", "angry"),
    MoodOption("sick", "\uD83E\uDD12", "sick"),
)

private val ALL_MOODS = COMMON_MOODS + MORE_MOODS

/**
 * One button over the video that says what it is for. A tap slides out the common faces and a button for all of them.
 * The highlighted face is the user's choice, or else the suggestion of the model; a tap on the own choice returns to
 * the suggestion.
 */
@Composable
fun MoodPanel(note: VideoNote, onMoodChange: (String?) -> Unit, onMore: () -> Unit) {
    var open by rememberSaveable(note.uuid) { mutableStateOf(false) }
    val shown = note.moodUser ?: note.moodModel
    val mood = ALL_MOODS.firstOrNull { it.value == shown }
    val source = if (note.moodUser != null) "your choice" else "suggested"
    Column(
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.6f))
            .animateContentSize()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { open = !open }
                .semantics { contentDescription = "Choose mood" }
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            if (mood == null) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White)
            } else {
                Text(mood.face, fontSize = 24.sp)
            }
            Text(
                text = if (mood == null) "Add mood" else "Mood: ${mood.label} ($source)",
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = expandHorizontally() + fadeIn(),
            exit = shrinkHorizontally() + fadeOut(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                COMMON_MOODS.forEach { option ->
                    Face(option, highlighted = option.value == shown) {
                        onMoodChange(option.value.takeIf { it != note.moodUser })
                        open = false
                    }
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable {
                            open = false
                            onMore()
                        }
                        .semantics { contentDescription = "More moods" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = null, tint = Color.White)
                }
            }
        }
    }
}

/** All moods in a see-through layer over the screen. A tap outside closes it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllMoods(visible: Boolean, note: VideoNote, onMoodChange: (String?) -> Unit, onClose: () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            FlowRow(
                modifier = Modifier
                    .padding(24.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    // A tap between the faces does not close the layer.
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                horizontalArrangement = Arrangement.Center,
                maxItemsInEachRow = 4,
            ) {
                ALL_MOODS.forEach { option ->
                    Column(modifier = Modifier.width(76.dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Face(option, highlighted = option.value == (note.moodUser ?: note.moodModel)) {
                            onMoodChange(option.value.takeIf { it != note.moodUser })
                            onClose()
                        }
                        Text(option.label, color = Color.White, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun Face(option: MoodOption, highlighted: Boolean, onClick: () -> Unit) {
    // The highlighted face grows with a bounce.
    val scale by animateFloatAsState(
        targetValue = if (highlighted) 1.3f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium),
        label = "mood",
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (highlighted) Color.White.copy(alpha = 0.3f) else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "Mood: ${option.label}"
                selected = highlighted
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(option.face, fontSize = 28.sp, modifier = Modifier.scale(scale))
    }
}
