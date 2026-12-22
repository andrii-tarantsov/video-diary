@file:OptIn(ExperimentalMaterial3Api::class)

package dev.videodiary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.videodiary.data.VideoNote
import dev.videodiary.sync.SyncController
import dev.videodiary.util.TagCount
import dev.videodiary.util.Tags
import dev.videodiary.util.formatDay
import dev.videodiary.util.formatDuration
import dev.videodiary.util.formatShortDateTime
import dev.videodiary.util.tagColor
import java.io.File

/** How many of the most used tags are always shown above the grid. */
private const val QUICK_TAGS = 6

@Composable
fun LibraryScreen(
    visible: List<VideoNote>,
    sync: SyncController?,
    query: String,
    onQueryChange: (String) -> Unit,
    searchFailed: Boolean,
    hasNotes: Boolean,
    tagCounts: List<TagCount>,
    selectedTags: List<String>,
    onToggleTag: (String) -> Unit,
    onShowAllTags: () -> Unit,
    dayRange: Pair<Long, Long>?,
    onOpenCalendar: () -> Unit,
    onClearDates: () -> Unit,
    gridState: LazyGridState,
    onRecord: () -> Unit,
    onHelp: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (VideoNote) -> Unit,
) {
    // Selected tags first, then the most used ones.
    val quickTags = remember(tagCounts, selectedTags) {
        selectedTags + tagCounts.map { it.tag }.filter { it !in selectedTags }.take(QUICK_TAGS)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Video Diary", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = onOpenCalendar) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = "Calendar")
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                    IconButton(onClick = onHelp) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Help")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onRecord,
                icon = { Icon(Icons.Filled.Videocam, contentDescription = "Record") },
                text = { Text("Record") },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sync != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val user by sync.user.collectAsStateWithLifecycle()
                    if (user != null) SearchField(query, onQueryChange, searchFailed)
                }
            }

            if (dayRange != null || quickTags.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        if (dayRange != null) {
                            item { DateChip(dayRange, onClear = onClearDates) }
                        }
                        items(quickTags) { tag ->
                            TagChip(
                                tag = tag,
                                selected = tag in selectedTags,
                                onClick = { onToggleTag(tag) },
                            )
                        }
                        if (tagCounts.isNotEmpty()) {
                            item { AllTagsChip(onClick = onShowAllTags) }
                        }
                    }
                }
            }

            if (visible.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        if (hasNotes) {
                            "No videos match the search, tags and dates."
                        } else {
                            "Nothing here yet. Tap Record to save your first video."
                        },
                    )
                }
            }

            items(visible, key = { it.id }) { note ->
                NoteCard(note = note, sync = sync, onClick = { onOpen(note) })
            }
        }
    }
}

/** Searches in transcripts and tags on the server. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, failed: Boolean) {
    OutlinedTextField(
        value = query,
        onValueChange = { onChange(it.take(200)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Search what you said") },
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                }
            }
        },
        isError = failed,
        supportingText = if (failed) {
            { Text("The search needs a connection to the server.") }
        } else {
            null
        },
    )
}

@Composable
private fun DateChip(range: Pair<Long, Long>, onClear: () -> Unit) {
    val label = if (range.first == range.second) {
        formatDay(range.first)
    } else {
        "${formatDay(range.first)} – ${formatDay(range.second)}"
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Clear dates", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AllTagsChip(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = "All tags",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun EmptyState(message: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.Videocam,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** A thumbnail of fixed size. Date and length are on the picture, tags are colour stripes. */
@Composable
private fun NoteCard(note: VideoNote, sync: SyncController?, onClick: () -> Unit) {
    val image by produceState(File(note.filePath).takeIf { note.hasLocalFile }, note.uuid) {
        if (value == null) value = sync?.thumbnail(note.uuid)
    }
    val label = formatShortDateTime(note.createdAt)
    val tags = note.tags.filterNot(Tags::isDefaultTag)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Note $label" },
    ) {
        AsyncImage(
            model = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 10.dp),
        ) {
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
        Surface(
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.6f),
        ) {
            Text(
                text = formatDuration(note.durationMs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (tags.isNotEmpty()) {
            Row(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp)) {
                tags.take(4).forEach { tag ->
                    Box(Modifier.weight(1f).fillMaxHeight().background(tagColor(tag)))
                }
            }
        }
    }
}
