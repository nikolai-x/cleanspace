package com.cleanspace.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.cleanspace.core.model.MediaItem

/** Extra actions for the current selection; "Open" is offered only for a single item. */
@Composable
fun SelectionMoreMenu(
    selected: List<MediaItem>,
    onProtect: (List<MediaItem>) -> Unit
) {
    if (selected.isEmpty()) return
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var confirmProtect by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "More actions")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            selected.singleOrNull()?.let { item ->
                DropdownMenuItem(
                    text = { Text("Open") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                    onClick = {
                        expanded = false
                        openItemExternally(context, item)
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Protect forever") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                onClick = {
                    expanded = false
                    confirmProtect = true
                }
            )
        }
    }

    if (confirmProtect) {
        val what = selected.singleOrNull()?.displayName ?: "${selected.size} files"
        AlertDialog(
            onDismissRequest = { confirmProtect = false },
            title = { Text("Protect forever?") },
            text = { Text("$what will never be suggested for cleanup again.") },
            confirmButton = {
                Button(onClick = {
                    confirmProtect = false
                    onProtect(selected)
                }) { Text("Protect forever") }
            },
            dismissButton = { TextButton(onClick = { confirmProtect = false }) { Text("Cancel") } }
        )
    }
}
