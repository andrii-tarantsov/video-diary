package dev.videodiary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.videodiary.domain.ProcessingMode
import dev.videodiary.domain.Recognizer
import dev.videodiary.domain.SPEECH_LANGUAGES
import dev.videodiary.domain.SearchModel
import java.util.Locale
import kotlinx.coroutines.launch

/** The choices between the ways to get tags, for comparing them in one build. */
class ProcessingSettings(
    val mode: ProcessingMode,
    val onMode: (ProcessingMode) -> Unit,
    val recognizer: Recognizer,
    val onRecognizer: (Recognizer) -> Unit,
    val language: String,
    val onLanguage: (String) -> Unit,
    val searchModel: SearchModel,
    val onSearchModel: (SearchModel) -> Unit,
    val prepareRecognizer: suspend () -> String,
    val chatGptSignedIn: Boolean,
    /** Returns null on success, else what went wrong. */
    val signInChatGpt: suspend (Any) -> String?,
    val signOutChatGpt: () -> Unit,
    /** The last recordings with the time until their tags, newest first. */
    val runs: List<String>,
    val developer: Boolean,
    val onDeveloper: (Boolean) -> Unit,
    /** What is being done for the newest recording, null when nothing is. */
    val now: String?,
) {
    /** The chosen way, for the strip of the developer mode. */
    val chosen: String
        get() = mode.label + if (mode.onPhone) " · ${recognizer.label} · $language" else ""
}

@Composable
internal fun ProcessingSection(settings: ProcessingSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recognizerState by remember(settings.recognizer, settings.language) { mutableStateOf<String?>(null) }
    var signInError by remember { mutableStateOf<String?>(null) }

    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { open = !open }
            .semantics(mergeDescendants = true) { contentDescription = "How tags are made" }
            .padding(vertical = 8.dp),
    ) {
        Text("How tags are made", style = MaterialTheme.typography.titleMedium)
        Text(settings.mode.label + if (open) "" else ". Tap to change and compare.", style = MaterialTheme.typography.bodySmall)
    }
    if (!open) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(settings.developer, role = Role.Switch, onValueChange = settings.onDeveloper)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Developer mode", style = MaterialTheme.typography.titleMedium)
            Text("Shows on every screen how tags are made and what happened.", style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = settings.developer, onCheckedChange = null)
    }
    ProcessingMode.entries.forEach { mode ->
        Choice(mode.label, mode.description, mode == settings.mode) { settings.onMode(mode) }
    }
    if (settings.mode.onPhone) {
        Text("Recognizer on the phone", style = MaterialTheme.typography.titleSmall)
        Recognizer.entries.forEach { recognizer ->
            Choice(recognizer.label, null, recognizer == settings.recognizer) { settings.onRecognizer(recognizer) }
        }
        Text("Language you speak", style = MaterialTheme.typography.titleSmall)
        SPEECH_LANGUAGES.forEach { tag ->
            val name = Locale.forLanguageTag(tag).getDisplayName(Locale.getDefault())
            Choice(name, null, tag == settings.language) { settings.onLanguage(tag) }
        }
        TextButton(onClick = {
            recognizerState = "Checking…"
            scope.launch { recognizerState = runCatching { settings.prepareRecognizer() }.getOrElse { "Error: ${it.message}" } }
        }) { Text("Check and download the recognizer") }
        recognizerState?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
    if (settings.mode == ProcessingMode.PhoneChatGpt) {
        if (settings.chatGptSignedIn) {
            TextButton(onClick = settings.signOutChatGpt) { Text("Sign out of ChatGPT") }
        } else {
            TextButton(onClick = {
                signInError = null
                scope.launch { signInError = settings.signInChatGpt(context) }
            }) { Text("Sign in with ChatGPT") }
        }
        signInError?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
    Text("Search answers: meaning model", style = MaterialTheme.typography.titleSmall)
    SearchModel.entries.forEach { model ->
        Choice(model.label, null, model == settings.searchModel) { settings.onSearchModel(model) }
    }
    if (settings.runs.isNotEmpty()) {
        Text("Time from Stop to tags", style = MaterialTheme.typography.titleSmall)
        settings.runs.take(10).forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}

/** The strip of the developer mode: the chosen way and what happens or happened to the newest recording. */
@Composable
internal fun DeveloperStrip(settings: ProcessingSettings, modifier: Modifier = Modifier) {
    // No clicks of its own: a tap goes through to what is under it.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.55f))
            .navigationBarsPadding()
            .semantics(mergeDescendants = true) { contentDescription = "Developer strip" }
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text("DEV  ${settings.chosen}", color = Color.Yellow, style = MaterialTheme.typography.labelMedium)
        val what = settings.now?.let { "Now $it" } ?: settings.runs.firstOrNull()?.let { "Last $it" }
        if (what != null) {
            Text(
                what,
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Choice(label: String, description: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall)
        }
    }
}
