@file:OptIn(ExperimentalMaterial3Api::class)

package dev.videodiary.ui

import dev.videodiary.design.LocalSkin
import dev.videodiary.design.Skin
import dev.videodiary.design.SkinScreen
import dev.videodiary.design.Scene
import dev.videodiary.design.skinShape
import dev.videodiary.design.skinScreenColor
import dev.videodiary.design.skinTopBarColors
import dev.videodiary.design.CockpitConsole
import dev.videodiary.design.ConsoleKey
import androidx.compose.foundation.BorderStroke
import dev.videodiary.design.PopIn
import dev.videodiary.domain.TagGroup
import dev.videodiary.domain.TagOrder
import androidx.compose.animation.core.animateFloatAsState as animateTurn
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.FilterChip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import coil.request.videoFrameMillis
import coil.request.ImageRequest
import dev.videodiary.domain.VideoNote
import dev.videodiary.domain.TagCount
import dev.videodiary.domain.Tags
import dev.videodiary.design.tagColor
import java.io.File

/** The three ways to look at the diary. */
enum class LibraryView(val label: String, val icon: ImageVector) {
    CALENDAR("Calendar", Icons.Outlined.CalendarViewMonth),
    BY_TAG("By tag", Icons.Outlined.Collections),
    TAGS("Tags", Icons.AutoMirrored.Outlined.Label),
}

@Composable
fun LibraryScreen(
    state: LibraryState,
    query: String,
    onQueryChange: (String) -> Unit,
    /** Search exists only in a build with a server. */
    hasServer: Boolean,
    asked: LibraryViewModel.Asked?,
    onAsk: () -> Unit,
    /** The note with this server id is opened. */
    notesById: Map<String, VideoNote>,
    thumbnail: suspend (VideoNote) -> File?,
    onToggleTag: (String) -> Unit,
    view: LibraryView,
    onViewChange: (LibraryView) -> Unit,
    onClearTags: () -> Unit,
    onOpenCalendar: () -> Unit,
    onClearDates: () -> Unit,
    calendarState: LazyGridState,
    byTagState: LazyGridState,
    onTagOrder: (TagOrder) -> Unit,
    onToggleFolder: (String) -> Unit,
    onToggleMonth: (String) -> Unit,
    onAllMonths: (Boolean) -> Unit,
    onRecord: () -> Unit,
    onHelp: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (VideoNote) -> Unit,
) {
    val visible = state.visible
    val tagCounts = state.tagCounts
    val selectedTags = state.selectedTags
    val dayRange = state.dayRange
    val cockpit = LocalSkin.current == Skin.Cockpit
    SkinScreen(if (view == LibraryView.CALENDAR) Scene.Planet else Scene.Hyperspace) {
    Scaffold(
        containerColor = skinScreenColor(),
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = skinTopBarColors(),
                title = { Text("Video Diary", fontWeight = FontWeight.SemiBold) },
                actions = {
                    // One button for all months: it opens them if all are closed, and closes them otherwise.
                    if (view == LibraryView.CALENDAR && state.weeks.isNotEmpty()) {
                        val anyOpen = state.weeks.any { it.month.toString() in state.openMonths }
                        IconButton(onClick = { onAllMonths(!anyOpen) }) {
                            Icon(
                                imageVector = if (anyOpen) Icons.Filled.UnfoldLess else Icons.Filled.UnfoldMore,
                                contentDescription = if (anyOpen) "Collapse all" else "Expand all",
                            )
                        }
                    }
                    IconButton(onClick = onOpenCalendar) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = "Filter by date")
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
        bottomBar = {
            if (cockpit) {
                CockpitConsole(
                    keys = LibraryView.entries.map { entry ->
                        ConsoleKey(entry.label.uppercase(), "${entry.label} view", view == entry) { onViewChange(entry) }
                    },
                    recordDescription = "Record",
                    onRecord = onRecord,
                )
            } else NavigationBar {
                LibraryView.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = view == entry,
                        onClick = { onViewChange(entry) },
                        icon = { Icon(entry.icon, contentDescription = null) },
                        label = { Text(entry.label) },
                        // Material drops the description of the icon when there is a label.
                        modifier = Modifier.semantics { contentDescription = "${entry.label} view" },
                    )
                }
            }
        },
        floatingActionButton = {
            // The cockpit has its record button on the console.
            if (!cockpit) PopIn(delayMillis = 150) {
                ExtendedFloatingActionButton(
                    onClick = onRecord,
                    icon = { Icon(Icons.Filled.Videocam, contentDescription = "Record") },
                    text = { Text("Record") },
                )
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = view,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(spring(Spring.DampingRatioLowBouncy), initialScale = 0.92f)) togetherWith
                    fadeOut(tween(150))
            },
            modifier = Modifier.fillMaxSize().padding(padding),
            label = "view",
        ) { current ->
            if (current == LibraryView.TAGS) {
                TagsView(state, onToggleTag, onClearTags, onClearDates, onShow = { onViewChange(LibraryView.CALENDAR) })
                return@AnimatedContent
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                state = if (current == LibraryView.CALENDAR) calendarState else byTagState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Always the first item, also when empty: a list at the top then stays at the top, and what is added
                // here is seen. Only what filters the list is pinned here.
                item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        if (hasServer && state.signedIn) {
                            SearchField(query, onQueryChange, state.searchFailed, onAsk)
                            if (query.isNotBlank()) AnswerCard(asked, onAsk, notesById, onOpen)
                        }
                        if (dayRange != null || selectedTags.isNotEmpty()) {
                            LazyRow(
                                modifier = Modifier.padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (dayRange != null) {
                                    item { DateChip(dayRange, onClear = onClearDates) }
                                }
                                itemsIndexed(selectedTags, key = { _, tag -> tag }) { index, tag ->
                                    PopIn(delayMillis = index * 60, modifier = Modifier.animateItem()) {
                                        TagChip(tag = tag, selected = true, onClick = { onToggleTag(tag) })
                                    }
                                }
                            }
                        }
                    }
                }

                // An answer to a question stands above the list, even when no words of the question are in a recording.
                if (visible.isEmpty() && asked == null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PopIn { EmptyState(emptyMessage(state)) }
                    }
                }

                @Composable
                fun LazyGridItemScope.Card(note: VideoNote) {
                    // Cards glide to their new places and fade in and out when the list changes.
                    NoteCard(note = note, state = state, thumbnail = thumbnail, onClick = { onOpen(note) }, modifier = Modifier.animateItem())
                }

                if (current == LibraryView.CALENDAR) {
                    val months = state.weeks.groupBy { it.month }
                    months.entries.forEachIndexed { index, (month, weeks) ->
                        val open = month.toString() in state.openMonths
                        item(key = "month $month", span = { GridItemSpan(maxLineSpan) }) {
                            val name = formatMonth(month)
                            val count = weeks.sumOf { it.notes.size }
                            FolderRow(
                                index = index,
                                name = name,
                                count = count,
                                description = "Month $name, $count",
                                dot = null,
                                open = open,
                                onClick = { onToggleMonth(month.toString()) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        if (open) {
                            weeks.forEach { week ->
                                item(key = "week ${week.firstDay}", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        text = formatDays(week.firstDay, week.lastDay),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                                items(week.notes, key = { it.id }) { Card(it) }
                            }
                        }
                    }
                } else {
                    if (state.tagGroups.isNotEmpty()) {
                        item(key = "order", span = { GridItemSpan(maxLineSpan) }) {
                            OrderChips(state.tagOrder, onTagOrder, Modifier.animateItem())
                        }
                    }
                    state.tagGroups.forEachIndexed { index, group ->
                        val folder = group.tag ?: UNTAGGED
                        val open = folder in state.openFolders
                        item(key = "folder $folder", span = { GridItemSpan(maxLineSpan) }) {
                            val name = group.tag ?: "No tags"
                            FolderRow(
                                index = index,
                                name = name,
                                count = group.notes.size,
                                description = "Folder $name, ${group.notes.size}",
                                dot = group.tag?.let { tagColor(it) } ?: MaterialTheme.colorScheme.outline,
                                open = open,
                                onClick = { onToggleFolder(folder) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        if (open) items(group.notes, key = { "$folder/${it.id}" }) { Card(it) }
                    }
                }
            }
        }
    }
    }
}

private fun emptyMessage(state: LibraryState) = if (state.hasNotes) {
    "No videos match the search, tags and dates."
} else {
    "Nothing here yet. Tap Record to save your first video."
}

/** The first view: the ball of all tags, and the way to the videos of the selected ones. */
@Composable
private fun TagsView(
    state: LibraryState,
    onToggleTag: (String) -> Unit,
    onClearTags: () -> Unit,
    onClearDates: () -> Unit,
    onShow: () -> Unit,
) {
    if (state.tagCounts.isEmpty()) {
        PopIn { EmptyState(if (state.hasNotes) "No tags yet. Your videos are in Calendar." else emptyMessage(state)) }
        return
    }
    Column(modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 8.dp)) {
        state.dayRange?.let { DateChip(it, onClear = onClearDates) }
        TagCloud(
            counts = state.tagCounts,
            selected = state.selectedTags,
            onToggle = onToggleTag,
            onClear = onClearTags,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        // Room on the right is left for the Record button.
        Box(modifier = Modifier.fillMaxWidth().height(88.dp), contentAlignment = Alignment.CenterStart) {
            val count = state.visible.size
            FilledTonalButton(onClick = onShow) { Text(if (count == 1) "Show 1 video" else "Show $count videos") }
        }
    }
}

@Composable
private fun OrderChips(order: TagOrder, onChange: (TagOrder) -> Unit, modifier: Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(TagOrder.COUNT to "By number", TagOrder.NAME to "A–Z").forEach { (value, label) ->
            FilterChip(
                selected = order == value,
                onClick = { onChange(value) },
                label = { Text(label) },
                shape = RoundedCornerShape(50),
            )
        }
    }
}

/** A tag or a month with the number of its videos. A tap opens and closes it. */
@Composable
private fun FolderRow(
    index: Int,
    name: String,
    count: Int,
    description: String,
    /** The colour of a tag; a month has none. */
    dot: Color?,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val cockpit = LocalSkin.current == Skin.Cockpit
    val turn by animateTurn(if (open) 180f else 0f, label = "folder")
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics {
            contentDescription = description
            stateDescription = if (open) "Open" else "Closed"
        },
        shape = skinShape(RoundedCornerShape(16.dp)),
        color = when {
            !cockpit -> MaterialTheme.colorScheme.surfaceVariant
            open -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
        },
        contentColor = when {
            !cockpit -> MaterialTheme.colorScheme.onSurfaceVariant
            open -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        },
        border = if (cockpit) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (cockpit) {
                Text(
                    "[$index]",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (open) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.tertiary,
                )
            }
            if (dot != null) Box(Modifier.size(12.dp).background(dot, CircleShape))
            Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(count.toString(), style = MaterialTheme.typography.titleMedium)
            Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.rotate(turn))
        }
    }
}

/** Searches in transcripts and tags on the server. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, failed: Boolean, onAsk: () -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = { onChange(it.take(200)) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        label = { Text("Search or ask") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onAsk() }),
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

/** The button that asks the diary, and the answer with the recordings it rests on. */
@Composable
private fun AnswerCard(
    asked: LibraryViewModel.Asked?,
    onAsk: () -> Unit,
    notesById: Map<String, VideoNote>,
    onOpen: (VideoNote) -> Unit,
) {
    if (asked == null) {
        TextButton(onClick = onAsk) { Text("Answer my question") }
        return
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        when {
            asked.busy -> Text("Looking through your diary…")
            asked.failed -> Text("No answer. Check the connection and that AI processing is on.")
            else -> {
                val answer = asked.answer ?: return
                Text(answer.text, style = MaterialTheme.typography.bodyLarge)
                answer.sources.mapNotNull(notesById::get).forEach { note ->
                    TextButton(onClick = { onOpen(note) }) { Text("From ${Tags.defaultTag(note.createdAt)}") }
                }
            }
        }
    }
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
private fun NoteCard(
    note: VideoNote,
    state: LibraryState,
    thumbnail: suspend (VideoNote) -> File?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val image by produceState(File(note.filePath).takeIf { note.hasLocalFile }, note.uuid, note.hasLocalFile) {
        if (value == null || !note.hasLocalFile) value = thumbnail(note)
    }
    val label = formatShortDateTime(note.createdAt)
    val tags = note.tags.filterNot(Tags::isDefaultTag)
    val percent = state.upload?.takeIf { it.first == note.uuid && !note.uploaded }?.second

    val cockpit = LocalSkin.current == Skin.Cockpit
    val cardShape = skinShape(RoundedCornerShape(14.dp))
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (cockpit) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, cardShape) else Modifier,
            )
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Note $label" },
    ) {
        AsyncImage(
            // From about a second in, as on the server: the very first frame of a recording can be black.
            model = ImageRequest.Builder(LocalContext.current)
                .data(image)
                .videoFrameMillis(minOf(1000L, note.durationMs / 2))
                .build(),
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
        // Signed out, nothing is synchronised and nothing is marked.
        if (state.signedIn) {
            // The mark pops again when the video reaches the server.
            key(note.uploaded) {
                PopIn(modifier = Modifier.align(Alignment.TopStart).padding(6.dp)) {
                    SyncBadge(note.uploaded, percent, Modifier)
                }
            }
        }
        if (percent != null) UploadOutline(percent, Modifier.fillMaxSize())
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
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp).height(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                tags.take(4).forEach { tag ->
                    Box(Modifier.weight(1f).fillMaxHeight().background(tagColor(tag), RoundedCornerShape(50)))
                }
            }
        }
    }
}

@Composable
private fun SyncBadge(uploaded: Boolean, percent: Int?, modifier: Modifier) {
    val description = when {
        uploaded -> "Synchronised"
        percent != null -> "Uploading $percent%"
        else -> "Waiting to upload"
    }
    Surface(modifier = modifier, shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = 0.6f)) {
        Icon(
            imageVector = if (uploaded) Icons.Filled.CloudDone else Icons.Outlined.CloudUpload,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.padding(3.dp).size(16.dp),
        )
    }
}

/** A line along the edge of the card that grows clockwise with the upload. */
@Composable
private fun UploadOutline(percent: Int, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val part by animateFloatAsState(percent / 100f, label = "upload")
    Canvas(modifier) {
        val width = 4.dp.toPx()
        val radius = CornerRadius(14.dp.toPx() - width / 2)
        val edge = Path().apply {
            addRoundRect(RoundRect(width / 2, width / 2, size.width - width / 2, size.height - width / 2, radius))
        }
        val done = Path()
        val measure = PathMeasure().apply { setPath(edge, false) }
        // The path of a rounded rectangle runs counter-clockwise; its end part grows clockwise.
        measure.getSegment(measure.length * (1 - part), measure.length, done, true)
        drawPath(edge, Color.White.copy(alpha = 0.4f), style = Stroke(width))
        drawPath(done, color, style = Stroke(width, cap = StrokeCap.Round))
    }
}
