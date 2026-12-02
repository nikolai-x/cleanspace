package com.personal.storagecleaner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun PermissionOnboardingScreen(
    hasAllFilesAccess: Boolean,
    hasMediaReadAccess: Boolean,
    onRequestAllFilesAccess: () -> Unit,
    onRequestMediaReadAccess: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Security,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "On-Device S23 Storage Cleaner",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "100% offline • Zero auto-deletes • Every cleanup passes through Staging, Final Manifest, and reversible Trash.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "1. All Files Access (MANAGE_EXTERNAL_STORAGE)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Required to scan Download/ and .nomedia WhatsApp Sent folders and manage /.CleanerTrash/.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = onRequestAllFilesAccess,
                    enabled = !hasAllFilesAccess,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (hasAllFilesAccess) "Granted" else "Grant All Files Access")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "2. Photos & Videos Access",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Required to read Gallery metadata and surface MediaStore Trash in the Built-In Restore screen.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = onRequestMediaReadAccess,
                    enabled = !hasMediaReadAccess,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (hasMediaReadAccess) "Granted" else "Grant Photos & Videos Access")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Extra OS Lock Active: MANAGE_MEDIA is intentionally omitted so Android shows its own native confirmation popup for every Gallery Trash action.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
