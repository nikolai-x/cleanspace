package com.personal.storagecleaner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.storagecleaner.data.db.ProtectedPathEntity
import com.personal.storagecleaner.data.settings.CleanerSettings

@Composable
fun SettingsScreen(
    settings: CleanerSettings,
    protectedPaths: List<ProtectedPathEntity>,
    onUpdateSettings: ((CleanerSettings) -> CleanerSettings) -> Unit,
    onAddProtectedPath: (String, String) -> Unit,
    onRemoveProtectedPath: (String) -> Unit
) {
    var newPathInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "hdr_thresholds") {
            Text(
                text = "Manual Detection Thresholds",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        item(key = "card_thresholds") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Minimum Duplicate Size: ${settings.minDuplicateSizeKb} KB",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.minDuplicateSizeKb.toFloat(),
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(minDuplicateSizeKb = value.toLong()) }
                        },
                        valueRange = 10f..1000f
                    )

                    Text(
                        text = "Screenshot Old-Age Threshold: ${settings.screenshotOldAgeDays} days",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.screenshotOldAgeDays.toFloat(),
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(screenshotOldAgeDays = value.toInt()) }
                        },
                        valueRange = 14f..365f
                    )

                    Text(
                        text = "Large Video Threshold: ${settings.largeVideoThresholdMb} MB",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.largeVideoThresholdMb.toFloat(),
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(largeVideoThresholdMb = value.toLong()) }
                        },
                        valueRange = 25f..1000f
                    )

                    Text(
                        text = "Recent-File Auto-Protection Window: ${settings.recentProtectionHours} hours",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.recentProtectionHours.toFloat(),
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(recentProtectionHours = value.toInt()) }
                        },
                        valueRange = 0f..168f
                    )
                }
            }
        }

        item(key = "hdr_protected") {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Protected Custom Folders",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Favorites, edited photos, and folders listed below are never pre-selected.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item(key = "add_protected") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newPathInput,
                    onValueChange = { newPathInput = it },
                    label = { Text("Folder path (e.g. /storage/emulated/0/Pictures/Family)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (newPathInput.isNotBlank()) {
                            onAddProtectedPath(newPathInput, newPathInput.substringAfterLast('/'))
                            newPathInput = ""
                        }
                    }
                ) {
                    Text("Add")
                }
            }
        }

        items(protectedPaths, key = { it.pathPrefix }) { path ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(path.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            path.pathPrefix,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!path.isDefault) {
                        IconButton(onClick = { onRemoveProtectedPath(path.pathPrefix) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove")
                        }
                    }
                }
            }
        }
    }
}
