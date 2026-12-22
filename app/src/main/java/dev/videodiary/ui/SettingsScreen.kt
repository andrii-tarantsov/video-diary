@file:OptIn(ExperimentalMaterial3Api::class)

package dev.videodiary.ui

import dev.videodiary.RecordWidget
import androidx.compose.material3.TextButton
import android.widget.Toast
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
import dev.videodiary.data.ColorTheme
import dev.videodiary.sync.SyncController
import dev.videodiary.ui.theme.colorSchemeFor

/** App settings. New settings are added as new sections of the column. */
@Composable
fun SettingsScreen(
    selectedTheme: ColorTheme,
    onSelectTheme: (ColorTheme) -> Unit,
    sync: SyncController?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    Scaffold(
        topBar = {
            TopAppBar(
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
            SyncSection(sync)
            Text("Quick recording", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = {
                if (!RecordWidget.pin(context)) {
                    Toast.makeText(context, "Add the widget from the home screen", Toast.LENGTH_LONG).show()
                }
            }) { Text("Add record button to home screen") }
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
        }
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(Modifier.size(24.dp).background(color, CircleShape))
}
