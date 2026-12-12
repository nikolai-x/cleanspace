package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.BuildConfig
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.GradientActionButton
import com.cleanspace.app.ui.components.LuminousPanel
import com.cleanspace.app.ui.components.StatusPill
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.BackupAnswer
import com.cleanspace.core.model.CloudTestOutcome
import com.cleanspace.core.rules.DateAndSourceRules

@OptIn(ExperimentalLayoutApi::class)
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
    val ext = CleanSpaceTheme.extended
    var showCloudSection by remember { mutableStateOf(state.cloudTestPhoto != null) }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            Surface(
                color = ext.panelMid.copy(alpha = 0.94f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                border = BorderStroke(1.dp, ext.glassBorder),
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!state.hasAnyScanPermission) {
                        Text(
                            "Grant at least Photos & Videos access above so CleanSpace can scan your phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.warning
                        )
                    }
                    GradientActionButton(
                        text = if (state.hasAnyScanPermission) "Scan & Start CleanSpace" else "Grant permission to continue",
                        onClick = onFinishSetup,
                        enabled = state.hasAnyScanPermission,
                        showTrailingArrow = state.hasAnyScanPermission,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Welcome hero
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(ext.actionStart, ext.actionMid, ext.actionEnd)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    "Free up space calmly",
                    style = MaterialTheme.typography.headlineLarge
                )
                Text(
                    "CleanSpace finds duplicates, huge videos, blurry shots, and old clutter — and lets you review everything fast.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactTag(
                        text = "100% Offline",
                        containerColor = ext.successContainer,
                        contentColor = ext.success
                    )
                    CompactTag(
                        text = "30-Day Safe Trash",
                        containerColor = ext.blueContainer,
                        contentColor = ext.blue
                    )
                    CompactTag(
                        text = "No Auto-Delete",
                        containerColor = ext.purpleContainer,
                        contentColor = ext.purple
                    )
                }
            }

            // Step 1: Permissions with live status pills
            LuminousPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "Step 1 · Storage permissions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    PermissionRow(
                        icon = Icons.Outlined.PhotoLibrary,
                        title = "Photos & Videos",
                        subtitle = if (state.hasPartialMediaOnly) {
                            "Only selected photos shared. Allow all for full suggestions."
                        } else {
                            "Required to find duplicates, bursts, blurry shots, and large videos."
                        },
                        statusLabel = when {
                            state.hasMediaPermission -> "Granted"
                            state.hasPartialMediaOnly -> "Limited"
                            else -> "Required"
                        },
                        granted = state.hasMediaPermission,
                        buttonLabel = when {
                            state.hasMediaPermission -> "Granted"
                            state.hasPartialMediaOnly -> "Allow All Photos"
                            else -> "Allow Photos & Videos"
                        },
                        isPrimary = !state.hasMediaPermission,
                        onClick = onRequestMediaPermissions
                    )

                    if (BuildConfig.IS_FULL_FLAVOR) {
                        HorizontalDivider(color = ext.cardBorder)

                        PermissionRow(
                            icon = Icons.Outlined.FolderOpen,
                            title = "All Files Access",
                            subtitle = "Recommended to scan Downloads, APKs, and WhatsApp/Telegram folders.",
                            statusLabel = if (state.hasAllFilesPermission) "Granted" else "Recommended",
                            granted = state.hasAllFilesPermission,
                            buttonLabel = if (state.hasAllFilesPermission) "Granted" else "Allow All Files Access",
                            isPrimary = false,
                            onClick = onRequestAllFilesAccess
                        )

                        HorizontalDivider(color = ext.cardBorder)

                        PermissionRow(
                            icon = Icons.Outlined.DeleteOutline,
                            title = "Skip-Confirmation Trash",
                            subtitle = "Optional — skips Android's popup each time you move a batch to trash.",
                            statusLabel = if (state.hasManageMediaPermission) "Enabled" else "Optional",
                            granted = state.hasManageMediaPermission,
                            buttonLabel = if (state.hasManageMediaPermission) "Enabled" else "Enable Smooth Trash",
                            isPrimary = false,
                            onClick = onRequestManageMedia
                        )
                    }
                }
            }

            // Step 2: Optional Backup & Cloud Check (collapsible so Setup stays clean)
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCloudSection = !showCloudSection },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Outlined.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    "Backup & cloud sync check",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (state.settings.cloudTestOutcome != CloudTestOutcome.NOT_TESTED) {
                                        "Completed"
                                    } else {
                                        "Optional — check if deleting affects Google Photos / OneDrive"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            if (showCloudSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = showCloudSection || state.cloudTestPhoto != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(color = ext.cardBorder)

                            Text("Are your photos backed up?", style = MaterialTheme.typography.labelLarge)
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
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Shield,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            "Tip: CleanSpace uses a 30-day trash, and having Google Photos, OneDrive, or a PC copy keeps you safe if you lose your phone.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            val testPhoto = state.cloudTestPhoto
                            if (testPhoto == null) {
                                OutlinedButton(
                                    onClick = onStartCloudTest,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Run 1-photo cloud sync test")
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
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Temporarily trashed newest photo:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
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
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Google Photos")
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenCloudApp("com.microsoft.skydrive") },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("OneDrive")
                                    }
                                }

                                Text("Did it disappear from your cloud app too?", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onFinishCloudTest(CloudTestOutcome.DELETES_CLOUD_TOO) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Yes, cloud too")
                                    }
                                    OutlinedButton(
                                        onClick = { onFinishCloudTest(CloudTestOutcome.PHONE_ONLY) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("No, phone only")
                                    }
                                }
                            }

                            if (state.settings.cloudTestOutcome != CloudTestOutcome.NOT_TESTED) {
                                val summary = when (state.settings.cloudTestOutcome) {
                                    CloudTestOutcome.DELETES_CLOUD_TOO -> "Recorded: deleting on this phone also removes cloud copies."
                                    CloudTestOutcome.PHONE_ONLY -> "Recorded: deleting on this phone keeps cloud copies."
                                    else -> "Recorded."
                                }
                                Text(summary, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    statusLabel: String,
    granted: Boolean,
    buttonLabel: String,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) CleanSpaceTheme.extended.success else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(text = statusLabel, granted = granted)
        }
        if (!granted) {
            if (isPrimary) {
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(buttonLabel)
                }
            } else {
                OutlinedButton(
                    onClick = onClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}
