@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.videodiary.ui

import dev.videodiary.design.Skin
import dev.videodiary.design.skinScreenColor
import dev.videodiary.design.skinTopBarColors
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import dev.videodiary.design.Background
import androidx.compose.material3.TextButton
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.videodiary.design.ColorTheme
import dev.videodiary.design.colorSchemeFor

/** App settings. New settings are added as new sections of the column. */
@Composable
fun SettingsScreen(
    selectedSkin: Skin,
    onSelectSkin: (Skin) -> Unit,
    selectedTheme: ColorTheme,
    onSelectTheme: (ColorTheme) -> Unit,
    selectedBackground: Background,
    onSelectBackground: (Background) -> Unit,
    account: AccountState?,
    actions: AccountActions,
    /** Returns false if the home screen cannot add a widget on request. */
    onAddWidget: () -> Boolean,
    location: LocationSettings,
    autoRecord: AutoRecordSetting,
    noise: NoiseSetting,
    /** Null in a build without a server. */
    processing: ProcessingSettings?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    Scaffold(
        containerColor = skinScreenColor(),
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = skinTopBarColors(),
                title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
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
        ) {
            SyncSection(account, actions)
            processing?.let { ProcessingSection(it) }
            LocationSection(location)
            Text("Quick recording", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = autoRecord.enabled, role = Role.Switch, onValueChange = autoRecord.onChange)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Start recording automatically", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Off: the camera opens and waits for the record button. " +
                            "The home screen widget always records at once.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = autoRecord.enabled, onCheckedChange = null)
            }
            TextButton(onClick = {
                if (!onAddWidget()) {
                    Toast.makeText(context, "Add the widget from the home screen", Toast.LENGTH_LONG).show()
                }
            }) { Text("Add record button to home screen") }
            Text("Sound", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = noise.enabled, role = Role.Switch, onValueChange = noise.onChange)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reduce noise", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Removes street and room noise while recording (RNNoise).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = noise.enabled, onCheckedChange = null)
            }
            Text("Look", style = MaterialTheme.typography.titleMedium)
            Skin.values().forEach { skin ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.RadioButton) { onSelectSkin(skin) }
                        .semantics(mergeDescendants = true) { contentDescription = "Look ${skin.label}" }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = skin == selectedSkin, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Text(skin.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
            // Theme and background are choices of the Classic look.
            if (selectedSkin != Skin.Classic) return@Column
            Text("Theme", style = MaterialTheme.typography.titleMedium)

            ColorTheme.values()
                .filter { it != ColorTheme.Wallpaper || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
                .forEach { theme ->
                    val scheme = colorSchemeFor(theme, dark, context)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { onSelectTheme(theme) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = theme == selectedTheme, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = theme.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Swatch(scheme.primary)
                            Swatch(scheme.secondary)
                            Swatch(scheme.tertiary)
                        }
                    }
                }
            Text("Background", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(vertical = 12.dp),
            ) {
                Background.values().forEach { option ->
                    val color = (if (dark) option.dark else option.light)?.let { Color(it) }
                        ?: colorSchemeFor(selectedTheme, dark, context).background
                    val selected = option == selectedBackground
                    val size by animateDpAsState(if (selected) 52.dp else 44.dp, label = "swatch")
                    Box(
                        modifier = Modifier
                            .size(size)
                            .background(color, CircleShape)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape,
                            )
                            .clickable(role = Role.RadioButton) { onSelectBackground(option) }
                            .semantics { contentDescription = "Background ${option.label}" },
                    )
                }
            }
        }
    }
}

@Composable
private fun LocationSection(location: LocationSettings) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(locationGranted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = locationGranted(context)
        if (!granted) Toast.makeText(context, "Allow location in the app settings", Toast.LENGTH_LONG).show()
    }
    // The permission may have been changed in the system settings.
    LifecycleResumeEffect(Unit) {
        granted = locationGranted(context)
        onPauseOrDispose { }
    }

    Text("Location", style = MaterialTheme.typography.titleMedium)
    if (!granted) {
        TextButton(onClick = { launcher.launch(locationPermissions(location.exact)) }) { Text("Allow location") }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = location.exact, role = Role.Switch) { exact ->
                location.onExactChange(exact)
                if (exact) launcher.launch(locationPermissions(true))
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Exact location", style = MaterialTheme.typography.bodyLarge)
            Text("Off: rounded to about 1 km", style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = location.exact, onCheckedChange = null)
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(Modifier.size(24.dp).background(color, CircleShape))
}
