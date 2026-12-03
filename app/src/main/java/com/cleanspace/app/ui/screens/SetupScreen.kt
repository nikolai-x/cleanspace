package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.BuildConfig
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.core.model.BackupAnswer
import com.cleanspace.core.model.CloudTestOutcome
import com.cleanspace.core.rules.DateAndSourceRules

@Composable
fun SetupScreen(
    state: CleanSpaceUiState,
    onRequestMediaPermissions: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestManageMedia: () -> Unit,
    onAnswerBackup: (BackupAnswer) -> Unit,
    onStartCloudTest: () -> Unit,
    onOpenCloudApp: (String) -> Unit,
    onFinishCloudTest: (CloudTestOutcome) -> Unit,
    onFinishSetup: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Welcome to CleanSpace", style = MaterialTheme.typography.headlineMedium)
        Text(
            "CleanSpace finds what might be worth deleting and makes it fast to decide. Everything runs on your phone with no internet permission, and removals always go to the trash first.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Step 1: Permissions
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("1. Permissions", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Photos & videos: lets CleanSpace scan your gallery and move chosen items to trash.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onRequestMediaPermissions, modifier = Modifier.fillMaxWidth()) {
                    Text("Grant Photos & Videos Access")
                }

                if (BuildConfig.IS_FULL_FLAVOR) {
                    Text(
                        "All files access (full flavor): lets CleanSpace scan non-media files and hidden messenger folders.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onRequestAllFilesAccess, modifier = Modifier.fillMaxWidth()) {
                        Text("Grant All Files Access")
                    }
                    Text(
                        "Manage media (optional): skips the Android system confirmation popup when trashing batches.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onRequestManageMedia, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow Skip-Confirmation Trash")
                    }
                }
            }
        }

        // Step 2: Backup check
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("2. Are your photos backed up somewhere?", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        BackupAnswer.YES to "Yes",
                        BackupAnswer.NO to "No",
                        BackupAnswer.NOT_SURE to "Not sure"
                    ).forEach { (answer, label) ->
                        FilterChip(
                            selected = state.settings.backupAnswer == answer,
                            onClick = { onAnswerBackup(answer) },
                            label = { Text(label) }
                        )
                    }
                }
                if (state.settings.backupAnswer == BackupAnswer.NO || state.settings.backupAnswer == BackupAnswer.NOT_SURE) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Text(
                            "Tip: Set up Google Photos, OneDrive, or a PC copy before your first big cleanup. CleanSpace always uses the 30-day trash, but a backup protects against losing your phone.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // Step 3: Cloud test (uses NEWEST photo + 1-tap open cloud app buttons)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("3. Quick cloud-sync test (optional)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "CleanSpace moves your newest photo to trash so it's right at the top of your cloud app. Tap to open your cloud app, check if it disappeared there too, then we restore it automatically.",
                    style = MaterialTheme.typography.bodySmall
                )

                val testPhoto = state.cloudTestPhoto
                if (testPhoto == null) {
                    OutlinedButton(onClick = onStartCloudTest, modifier = Modifier.fillMaxWidth()) {
                        Text("Run Cloud Test (uses newest photo)")
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = Uri.parse(testPhoto.uri),
                            contentDescription = testPhoto.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Trashed your newest photo:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(testPhoto.displayName, fontWeight = FontWeight.Medium)
                            Text(
                                Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(testPhoto)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onOpenCloudApp("com.google.android.apps.photos") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Open Google Photos")
                        }
                        OutlinedButton(
                            onClick = { onOpenCloudApp("com.microsoft.skydrive") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Open OneDrive")
                        }
                    }

                    Text("Did it disappear from your cloud app too?", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onFinishCloudTest(CloudTestOutcome.DELETES_CLOUD_TOO) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Yes, cloud too")
                        }
                        OutlinedButton(
                            onClick = { onFinishCloudTest(CloudTestOutcome.PHONE_ONLY) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("No, phone only")
                        }
                    }
                }

                if (state.settings.cloudTestOutcome != CloudTestOutcome.NOT_TESTED) {
                    val summary = when (state.settings.cloudTestOutcome) {
                        CloudTestOutcome.DELETES_CLOUD_TOO -> "Recorded: deletes on this phone also remove cloud copies."
                        CloudTestOutcome.PHONE_ONLY -> "Recorded: deletes on this phone keep cloud copies."
                        else -> "Recorded."
                    }
                    Text(summary, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(onClick = onFinishSetup, modifier = Modifier.fillMaxWidth()) {
            Text("Start CleanSpace")
        }
    }
}
