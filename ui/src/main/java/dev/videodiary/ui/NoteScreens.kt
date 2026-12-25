@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.videodiary.ui

import dev.videodiary.design.PopIn
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import android.view.LayoutInflater
import android.net.Uri
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import dev.videodiary.domain.VideoNote
import dev.videodiary.domain.Tags
import java.util.Locale
import java.io.File

private const val CONTROLS_TIMEOUT_MS = 2_000

/** Video player with built-in controls. Pauses when the app goes to the background. */
@Composable
fun VideoPlayer(uri: Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }
    val playerView = remember(player) {
        (LayoutInflater.from(context).inflate(R.layout.player, null) as PlayerView).apply {
            this.player = player
            useController = true
            // One video is open, so there is no previous or next one.
            setShowPreviousButton(false)
            setShowNextButton(false)
            controllerShowTimeoutMs = CONTROLS_TIMEOUT_MS
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    DisposableEffect(player) {
        // Keep the screen on only while the video is playing.
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playerView.keepScreenOn = isPlaying
            }

            // Pressing Play clears the picture at once.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) playerView.hideController()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    AndroidView(factory = { playerView }, modifier = modifier)
}

/** Full-screen view of a saved note. Tags are edited in a bottom sheet. */
@Composable
fun NoteScreen(
    note: VideoNote,
    account: AccountState?,
    actions: AccountActions,
    videoUri: suspend (VideoNote) -> Uri?,
    transcript: suspend (VideoNote) -> String?,
    justRecorded: Boolean,
    developer: Boolean,
    suggestions: List<String>,
    onBack: () -> Unit,
    onTagsChange: (List<String>) -> Unit,
    onMoodChange: (String?) -> Unit,
    onDelete: () -> Unit,
) {
    var showTags by remember { mutableStateOf(false) }
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var allMoods by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("") }

    val video by produceState<Uri?>(
        if (note.hasLocalFile) Uri.fromFile(File(note.filePath)) else null,
        note.uuid,
    ) {
        if (value == null) value = videoUri(note)
    }

    // Adds the typed tag, so that text left in the field is not lost.
    fun commitInput() {
        val tag = Tags.normalize(tagInput)
        if (tag.isNotEmpty()) onTagsChange((note.tags + tag).distinct())
        tagInput = ""
    }

    ImmersiveMode()
    BackHandler(enabled = fullScreen) { fullScreen = false }
    BackHandler(enabled = allMoods) { allMoods = false }

    // The panels are below the player and never cover its controls.
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val panelsMaxHeight = maxHeight * 0.45f
        Column(modifier = Modifier.fillMaxSize()) {
            if (!fullScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .safeDrawingPadding()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (justRecorded) "Saved" else formatDateTime(note.createdAt),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        note.location?.let {
                            Text(
                                text = it.placeName ?: String.format(Locale.getDefault(), "%.4f, %.4f", it.lat, it.lon),
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    IconButton(onClick = { showTags = true }) {
                        Icon(Icons.Filled.Sell, "Tags", tint = Color.White)
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, "Delete", tint = Color.White)
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                video?.let {
                    VideoPlayer(
                        uri = it,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(if (fullScreen) 0.dp else 24.dp)),
                    )
                }
                // At the top, away from the controls of the player.
                if (fullScreen) {
                    // In words, so that the way back is obvious; clear of the camera cutout and rounded corners.
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .safeDrawingPadding()
                            .padding(16.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .clickable { fullScreen = false }
                            .semantics { contentDescription = "Exit full screen" }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                        Text("Exit full screen", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    IconButton(
                        onClick = { fullScreen = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Icon(Icons.Filled.Fullscreen, contentDescription = "Full screen", tint = Color.White)
                    }
                }
            }
            if (!fullScreen) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = panelsMaxHeight)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding(),
                ) {
                    // The panels pop up one after another.
                    PopIn(delayMillis = 300) {
                        Rounded(Modifier.animateContentSize()) {
                            TagPanel(
                                note, account, actions, developer,
                                onEditTags = { showTags = true },
                                onMoodChange = onMoodChange,
                                onMoreMoods = { allMoods = true },
                            )
                        }
                    }
                }
            }
        }
        AllMoods(
            visible = allMoods && !fullScreen,
            note = note,
            onMoodChange = onMoodChange,
            onClose = { allMoods = false },
        )
    }

    if (showTags) {
        ModalBottomSheet(
            onDismissRequest = {
                commitInput()
                showTags = false
            },
        ) {
            TagEditor(
                tags = note.tags,
                suggestions = suggestions,
                input = tagInput,
                onInputChange = { tagInput = it },
                onAddTyped = { commitInput() },
                onTagsChange = onTagsChange,
                transcript = {
                    if (account != null) TranscriptSection(note, account.status.aiProcessing, transcript, actions)
                },
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete note?") },
            text = { Text("The video will be deleted permanently.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

/** A panel with rounded corners and a gap to its neighbours. */
@Composable
private fun Rounded(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(Modifier.padding(horizontal = 8.dp, vertical = 3.dp).clip(RoundedCornerShape(20.dp)).then(modifier)) {
        content()
    }
}

/** Tags of a note (the cross removes one), a field for a new tag and previously used tags. */
@Composable
private fun TagEditor(
    tags: List<String>,
    suggestions: List<String>,
    input: String,
    onInputChange: (String) -> Unit,
    onAddTyped: () -> Unit,
    onTagsChange: (List<String>) -> Unit,
    transcript: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { tag ->
                InputChip(
                    selected = true,
                    onClick = {},
                    label = { Text(tag) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove tag",
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onTagsChange(tags - tag) },
                        )
                    },
                )
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = onInputChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("New tag") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAddTyped() }),
            trailingIcon = {
                if (input.isNotBlank()) {
                    IconButton(onClick = onAddTyped) {
                        Icon(Icons.Filled.Add, contentDescription = "Add tag")
                    }
                }
            },
        )

        if (suggestions.isNotEmpty()) {
            Text("Used before", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { tag ->
                    SuggestionChip(
                        onClick = { onTagsChange(tags + tag) },
                        label = { Text(tag) },
                    )
                }
            }
        }

        transcript()
    }
}
