package dev.videodiary.ui

import kotlinx.coroutines.launch
import dev.videodiary.domain.LocalCopies
import androidx.compose.runtime.rememberCoroutineScope
import android.text.format.Formatter
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.saveable.rememberSaveable
import dev.videodiary.design.PopIn
import android.content.Intent
import android.content.Context
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.videodiary.domain.VideoNote
import dev.videodiary.domain.SyncStatus

/** Account, synchronisation and AI consent in the settings. */
@Composable
fun SyncSection(account: AccountState?, actions: AccountActions) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Account and sync", style = MaterialTheme.typography.titleMedium)
        if (account == null) {
            Text("This build has no server. Your videos are kept on this phone only.")
            return@Column
        }
        val status = account.status
        // setContent of the activity provides the activity itself as the context.
        val activity = LocalContext.current as? Activity

        val name = account.user
        if (name == null) {
            Text("Sign in to back up your videos and see them on your other devices.")
            Button(onClick = { if (activity != null) actions.signIn(activity) }) { Text("Sign in with Google") }
            return@Column
        }

        Text("Signed in as $name")
        Text(
            text = describe(status),
            color = if (status.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchRow("Upload videos on Wi-Fi only", account.wifiOnly, onChange = actions::setWifiOnly)
        if (status.aiInPlan) {
            AiSwitch(status.aiProcessing, actions::setAiProcessing)
        } else {
            Text("Transcripts and automatic tags are not part of your plan.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = actions::syncNow, enabled = !status.running) { Text("Sync now") }
            TextButton(onClick = actions::signOut) { Text("Sign out") }
        }
        val context = LocalContext.current
        TextButton(onClick = { shareLog(context, actions.technicalLog()) }) { Text("Share technical log") }
        if (status.backupInPlan) LocalCopiesButton(status, actions)
        DeleteAccountButton(actions::deleteAccount)
    }
}

private fun shareLog(context: Context, log: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Video Diary technical log, build ${context.appVersion().build}")
        .putExtra(Intent.EXTRA_TEXT, log.ifEmpty { "No events yet." })
    context.startActivity(Intent.createChooser(intent, "Share technical log"))
}

/** Frees space on the phone: removes the video files that the server also has. */
@Composable
private fun LocalCopiesButton(status: SyncStatus, actions: AccountActions) {
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val copies by produceState(LocalCopies(), status.lastSuccess, busy) { value = actions.localCopies() }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    TextButton(onClick = { ask = true }, enabled = status.online && !busy && copies.count > 0) {
        Text("Delete local copies")
    }
    Text(
        when {
            busy -> "Deleting…"
            copies.count > 0 -> "${copies.count} uploaded videos take ${size(copies.bytes)} on this phone."
            else -> "No uploaded videos take space on this phone."
        } + result?.let { "\n$it" }.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
    )
    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("Delete local copies?") },
            text = {
                Text(
                    "${copies.count} video files (${size(copies.bytes)}) are removed from this phone. The videos stay " +
                        "on the server with their tags and transcripts, and play from there when there is a network.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = false
                    busy = true
                    scope.launch {
                        val removed = actions.deleteLocalCopies()
                        result = "Deleted ${removed.count}, freed ${size(removed.bytes)}."
                        busy = false
                    }
                }) { Text("Delete copies") }
            },
            dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DeleteAccountButton(onConfirm: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    TextButton(onClick = { ask = true }) {
        Text("Delete account", color = MaterialTheme.colorScheme.error)
    }
    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("Delete your account?") },
            text = {
                Text(
                    "All videos, transcripts and tags on the server are deleted. This cannot be undone. " +
                        "Videos recorded on this phone stay on it. Videos from your other devices disappear from this phone, " +
                        "as do videos whose local copy you have deleted.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = false
                    onConfirm()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AiSwitch(enabled: Boolean?, onChange: (Boolean) -> Unit) {
    var askConsent by remember { mutableStateOf(false) }
    SwitchRow(
        label = "Transcripts and automatic tags",
        checked = enabled == true,
        enabled = enabled != null,
        onChange = { if (it) askConsent = true else onChange(false) },
    )
    if (askConsent) {
        AlertDialog(
            onDismissRequest = { askConsent = false },
            title = { Text("Turn on AI processing?") },
            text = {
                Text(
                    "The sound of your new recordings is sent to OpenAI to create a transcript. The transcript, the place " +
                        "name and your tags are sent to OpenAI to suggest tags and your mood. The video itself is not sent. You can " +
                        "turn this off at any time.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askConsent = false
                    onChange(true)
                }) { Text("Turn on") }
            },
            dismissButton = { TextButton(onClick = { askConsent = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

private fun describe(status: SyncStatus): String {
    val error = status.error
    val lastSuccess = status.lastSuccess
    return when {
        !status.backupInPlan -> "Backup is not part of your plan. Your videos are kept on this phone."
        !status.online -> "No network. Changes are sent when it returns."
        status.running -> "Synchronising…"
        error != null -> error
        status.uploadsWaiting -> "Videos are waiting for Wi-Fi"
        lastSuccess != null -> "Synchronised ${formatDateTime(lastSuccess)}"
        else -> "Waiting for the network"
    }
}

/** Transcript of a note, or its state. Shows nothing for a note that is not on the server yet. */
@Composable
fun TranscriptSection(
    note: VideoNote,
    aiProcessing: Boolean?,
    transcript: suspend (VideoNote) -> String?,
    actions: AccountActions,
) {
    val status = note.transcriptStatus ?: return
    val text by produceState<String?>(null, note.uuid, status) {
        value = if (status == "ready") transcript(note) else null
    }
    Text("Transcript", style = MaterialTheme.typography.titleMedium)
    when (status) {
        "ready" -> Text(
            when {
                text == null -> "Loading…"
                text!!.isEmpty() -> "No speech was recognised."
                else -> text!!
            },
        )
        "pending" -> Text("The transcript is being created.")
        "disabled", "failed" -> {
            Text(if (status == "failed") "The transcript could not be created." else "There is no transcript.")
            if (aiProcessing == true) {
                TextButton(onClick = { actions.reprocess(note.uuid) }) { Text("Create transcript") }
            } else {
                Text("Transcripts can be turned on in the settings.")
            }
        }
        else -> Text("The video has not been processed yet.")
    }
}

/**
 * The tags of a video, shown over it, and what is still to come: the upload, then the automatic tags and the
 * transcript. Without a server it shows the tags only.
 */
private const val TAG_DELAY_MILLIS = 120

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPanel(
    note: VideoNote,
    account: AccountState?,
    actions: AccountActions,
    developer: Boolean,
    onEditTags: () -> Unit,
    onMoodChange: (String?) -> Unit,
    onMoreMoods: () -> Unit,
) {
    var moodsOpen by rememberSaveable(note.uuid) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.align(Alignment.CenterVertically)) { MoodButton(note) { moodsOpen = !moodsOpen } }
            // Tags pop up one after another, also those that arrive from the server while the screen is open.
            note.tags.forEachIndexed { index, tag ->
                key(tag) {
                    Box(Modifier.align(Alignment.CenterVertically)) {
                        PopIn(delayMillis = index * TAG_DELAY_MILLIS) {
                            SuggestionChip(
                                onClick = onEditTags,
                                label = { Text(tag) },
                                colors = SuggestionChipDefaults.suggestionChipColors(labelColor = Color.White),
                            )
                        }
                    }
                }
            }
        }
        MoodChoices(moodsOpen, note, onMoodChange, onMore = onMoreMoods, onDone = { moodsOpen = false })
        val reason = note.moodReason
        if (developer && reason != null) {
            Text(
                "Model mood: ${note.moodModel?.replace('_', ' ') ?: "unclear"}. $reason",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (account != null) ProcessingState(note, account, actions, onEditTags)
    }
}

@Composable
private fun ProcessingState(
    note: VideoNote,
    account: AccountState,
    actions: AccountActions,
    onShowTranscript: () -> Unit,
) {
    val user = account.user
    val status = account.status

    @Composable
    fun Line(text: String, busy: Boolean = false) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
        }
    }

    val off = "Automatic tags and transcripts are off. You can turn them on in Settings."
    when {
        user == null -> Line("Sign in in Settings to get automatic tags and a transcript.")
        !note.uploaded && !status.backupInPlan -> Line("Backup is not part of your plan. This video stays on the phone.")
        !note.uploaded && !status.online ->
            Line("No network. The video is uploaded when it returns, and automatic tags follow.")
        !note.uploaded && note.syncError != null -> Line("This video was not uploaded: ${note.syncError}")
        !note.uploaded && status.aiProcessing == false -> Line(off)
        !note.uploaded && status.uploadsWaiting ->
            Line("Waiting for Wi-Fi. Automatic tags appear here after the upload.")
        !note.uploaded && status.upload?.first == note.uuid ->
            Line("Uploading ${status.upload?.second}%. Automatic tags appear here after the upload.", busy = true)
        !note.uploaded && status.error != null -> Line("The upload is interrupted. ${status.error}")
        !note.uploaded -> Line("Waiting to upload. Automatic tags appear here after the upload.", busy = true)
        note.transcriptStatus == "ready" -> TextButton(onClick = onShowTranscript) { Text("Read transcript") }
        !status.aiInPlan -> Line("Transcripts and automatic tags are not part of your plan.")
        note.transcriptStatus == "failed" -> {
            Line("Automatic tags and the transcript could not be created.")
            TextButton(onClick = { actions.reprocess(note.uuid) }) { Text("Try again") }
        }
        note.transcriptStatus == "disabled" && status.aiProcessing == true -> {
            Line("This video has no transcript.")
            TextButton(onClick = { actions.reprocess(note.uuid) }) { Text("Create transcript and tags") }
        }
        note.transcriptStatus == "disabled" || status.aiProcessing == false -> Line(off)
        else -> Line("Creating tags and transcript. They appear here in about a minute.", busy = true)
    }
}

