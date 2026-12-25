@file:OptIn(ExperimentalMaterial3Api::class)

package dev.videodiary.ui

import dev.videodiary.design.skinScreenColor
import dev.videodiary.design.skinTopBarColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val helpSections = listOf(
    "Record" to "Tap Record on the main screen. The front camera opens; set up what you want and tap the red " +
        "button to start. In Settings you can make the recording start by itself. " +
        "The button on the left pauses the recording, the one on the right changes between the front and the back " +
        "camera; both work while recording. \"2 CAM\" at the top shows both cameras at once: the back " +
        "one fills the picture and your face is in a small window that you can drag; a double tap on it swaps the two pictures. It works during a recording " +
        "too, on phones that support it.",
    "Saving" to "A recording is saved as soon as it stops, and the saved video opens. " +
        "Press Play to watch it, or delete it. If you leave the app " +
        "in the middle of a recording, the part recorded so far is kept.",
    "Location" to "With your permission the app saves where each video was recorded and shows the place above the " +
        "video. By default the position is rounded to about 1 km; Settings has a switch for the exact one. " +
        "The place goes to your account with the video.",
    "Tags" to "Every video gets a tag with its date and time. Open a video and tap the tag icon " +
        "to add your own tags, remove tags, or pick tags you used before.",
    "Mood" to "Open a video, tap the mood button and choose a face; the last button shows more moods. With transcripts turned on, the app also suggests " +
        "a mood from your words. Your choice is shown instead of the suggestion; tap your choice again to return " +
        "to the suggestion.",
    "Technical log" to "While you are signed in, the app sends technical events to the server: network changes, " +
        "upload progress and errors. They contain no video, text or tags and are deleted after 30 days.",
    "Cloud marks" to "When you are signed in, a cloud with a check mark means that the video is on the server. " +
        "A cloud with an arrow means that it is not there yet; a line around the picture shows the upload.",
    "One-tap recording" to "Add the record button to the home screen in Settings, or hold the app icon and choose " +
        "Record. The recording starts at once.",
    "Three views" to "The app opens with Tags: a ball with every tag. Turn it with a finger, tap tags and then " +
        "Show videos. Calendar lists the months, closed at first; tap a month " +
        "or use the icon at the top to open or close all months and see the videos by week. By tag shows one folder per tag with the number of its videos; " +
        "tap a folder to open or close it, and sort the folders by number or alphabet. The bar at the bottom " +
        "changes the view.",
    "Find" to "With several tags chosen you see the videos that have at least one of them. Tap a chosen tag again " +
        "to remove it. The background colour is chosen in Settings.",
    "Look" to "Settings has two looks: Classic, with a colour theme and a background of your choice, and Cockpit, " +
        "the bridge of a spaceship.",
    "Dates" to "The calendar icon at the top selects one day or a range of days. " +
        "Dates and tags work together. The cross on the date chip clears the dates.",
    "Settings" to "The gear icon opens the settings: your account, synchronisation and the colour theme.",
    "Account and sync" to "Sign in with Google in the settings to back up your videos and see them on your other devices. " +
        "Videos are uploaded on Wi-Fi only, unless you change it. Without an account the app works on this phone only.",
    "Transcripts and search" to "If you turn on transcripts in the settings, the app writes down what you say in new " +
        "recordings and suggests tags. Open the tags of a video to read the transcript. The search field on the main " +
        "screen finds videos by the words you said. To get an answer instead, write a question there and tap " +
        "Answer my question; the recordings the answer comes from are listed under it.",
    "How tags are made" to "In the settings, under How tags are made, you can compare ways: the server does everything, " +
        "only the sound is sent first, the phone turns speech into text, or the phone uses your ChatGPT plan. " +
        "The time each recording needed for its tags is listed there.",
    "Play and delete" to "Tap a video to play it full screen. " +
        "The bin icon deletes the video after you confirm, also from your account.",
    "Storage" to "Videos are kept inside the app. Uninstalling the app deletes every recording " +
        "that has not been uploaded to your account.",
)

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) { context.appVersion() }

    Scaffold(
        containerColor = skinScreenColor(),
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = skinTopBarColors(),
                title = { Text("How to use", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = version.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            helpSections.forEach { (title, text) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
