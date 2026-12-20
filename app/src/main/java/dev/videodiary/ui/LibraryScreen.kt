@file:OptIn(ExperimentalMaterial3Api::class)

package dev.videodiary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.videodiary.data.VideoNote
import dev.videodiary.util.Tags
import dev.videodiary.util.formatDateTime
import dev.videodiary.util.formatDuration
import java.io.File

@Composable
fun LibraryScreen(
    notes: List<VideoNote>,
    filterTag: String?,
    onFilterChange: (String?) -> Unit,
    gridState: LazyStaggeredGridState,
    onRecord: () -> Unit,
    onHelp: () -> Unit,
    onOpen: (VideoNote) -> Unit,
) {
    // Automatic date tags are unique per note, so they are useless as filters.
    val allTags = remember(notes) {
        notes.flatMap { it.tags }.distinct().filterNot(Tags::isDefaultTag)
    }
    val visible = remember(notes, filterTag) {
        filterTag?.let { tag -> notes.filter { tag in it.tags } } ?: notes
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Video Diary", fontWeight = FontWeight.SemiBold) },
                actions = {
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
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(160.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
        ) {
            if (allTags.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = filterTag == null,
                                onClick = { onFilterChange(null) },
                                label = { Text("All") },
                            )
                        }
                        items(allTags) { tag ->
                            FilterChip(
                                selected = filterTag == tag,
                                onClick = { onFilterChange(if (filterTag == tag) null else tag) },
                                label = { Text(tag) },
                            )
                        }
                    }
                }
            }

            if (visible.isEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) { EmptyState() }
            }

            items(visible, key = { it.id }) { note ->
                NoteCard(note = note, onClick = { onOpen(note) })
            }
        }
    }
}

@Composable
private fun EmptyState() {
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
            text = "Nothing here yet. Tap Record to save your first video.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun NoteCard(note: VideoNote, onClick: () -> Unit) {
    // The preview has the same shape as the video: vertical or horizontal.
    val ratio = if (note.width > 0 && note.height > 0) {
        note.width.toFloat() / note.height
    } else {
        3f / 4f
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = File(note.filePath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.6f),
            ) {
                Text(
                    text = formatDuration(note.durationMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = formatDateTime(note.createdAt),
                style = MaterialTheme.typography.titleSmall,
            )
            if (note.tags.isNotEmpty()) {
                Text(
                    text = note.tags.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
