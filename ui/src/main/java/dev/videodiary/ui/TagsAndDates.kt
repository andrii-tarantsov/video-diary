@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.videodiary.ui

import dev.videodiary.design.skinShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.videodiary.domain.TagCount
import dev.videodiary.design.tagColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A tag in its own colour. Selected: filled, with a cross. Not selected: outlined. */
@Composable
fun TagChip(
    tag: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    fontSize: TextUnit = 14.sp,
    /** 0 is a chip in front; towards 1 its colours approach [behind]. The chip stays opaque. */
    fade: Float = 0f,
    behind: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    fun Color.faded() = lerp(this, behind, fade)
    val color = tagColor(tag).faded()
    val fill = if (selected) color else MaterialTheme.colorScheme.surface.faded()
    val content = (if (selected) Color.White else MaterialTheme.colorScheme.onSurface).faded()
    val countColor = (if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant).faded()
    val shape = skinShape(RoundedCornerShape(50))
    Row(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .border(1.5.dp, color, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!selected) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = tag,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            color = content,
        )
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = count.toString(),
                fontSize = fontSize * 0.8f,
                color = countColor,
            )
        }
        if (selected) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.Close, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        }
    }
}

// The date picker works with UTC midnight timestamps; notes are compared by epoch day.
private fun dayToPickerMillis(epochDay: Long): Long =
    LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun pickerMillisToDay(millis: Long): Long =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

/** Full-screen calendar: tap one day, or two days for a range. */
@Composable
fun DateRangeDialog(
    startDay: Long?,
    endDay: Long?,
    onApply: (Long, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = startDay?.let(::dayToPickerMillis),
        initialSelectedEndDateMillis = endDay?.let(::dayToPickerMillis),
    )
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.safeDrawingPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close calendar")
                    }
                    Text(
                        text = "Select a day or a range",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = state.selectedStartDateMillis != null,
                        onClick = {
                            val start = state.selectedStartDateMillis ?: return@TextButton
                            val end = state.selectedEndDateMillis ?: start
                            onApply(pickerMillisToDay(start), pickerMillisToDay(end))
                        },
                    ) { Text("Apply") }
                }
                DateRangePicker(
                    state = state,
                    title = null,
                    showModeToggle = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
