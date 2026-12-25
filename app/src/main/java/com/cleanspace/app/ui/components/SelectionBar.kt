package com.cleanspace.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.ports.ShrinkTarget

/** Up to this many files go straight to the trash; undo is one tap away. More ask once first. */
private const val TRASH_WITHOUT_ASKING = 20

/** What to do with the selected files: trash or compress them directly, or look at the list first. */
@Composable
fun SelectionBar(
    selected: List<MediaItem>,
    /** A reminder that must be seen before the first delete, e.g. about cloud copies. */
    trashNotice: String?,
    onMoveToTrash: () -> Unit,
    onCompress: (List<Pair<List<MediaItem>, ShrinkTarget?>>) -> Unit,
    onShowList: () -> Unit,
    onProtect: (List<MediaItem>) -> Unit,
    onClear: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val videos = remember(selected) { selected.filter { it.type == MediaType.VIDEO } }
    val bytes = remember(selected) { selected.sumOf { it.sizeBytes } }
    var compressing by remember { mutableStateOf<List<MediaItem>?>(null) }
    var confirmTrash by remember { mutableStateOf(false) }

    compressing?.let { picked ->
        BatchCompressDialog(
            videos = picked,
            onDismiss = { compressing = null },
            onConfirm = { plan ->
                onCompress(plan)
                compressing = null
            }
        )
    }
    if (confirmTrash) {
        AlertDialog(
            onDismissRequest = { confirmTrash = false },
            title = { Text("Move ${selected.size} file${if (selected.size == 1) "" else "s"} to trash?") },
            text = {
                Text(listOfNotNull("${Formatters.formatBytes(bytes)}. You can restore them for 30 days.", trashNotice).joinToString("\n\n"))
            },
            confirmButton = {
                Button(onClick = {
                    confirmTrash = false
                    onMoveToTrash()
                }) { Text("Move to trash") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmTrash = false
                    onShowList()
                }) { Text("Show list") }
            }
        )
    }

    Surface(
        color = ext.panelMid.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, ext.glassBorderBright),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClickLabel = "Show selected files", onClick = onShowList)
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        "${selected.size} selected · ${Formatters.formatBytes(bytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("Show list", style = MaterialTheme.typography.labelSmall, color = ext.success)
                }
                SelectionMoreMenu(selected = selected, onProtect = onProtect)
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "Clear selection", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tight = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                if (videos.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { compressing = videos },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = tight,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Compress, contentDescription = null, tint = ext.success, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        // Name the number only when it differs from everything selected.
                        val count = if (videos.size == selected.size) "" else " (${videos.size})"
                        Text("Compress$count", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
                Button(
                    onClick = {
                        if (selected.size > TRASH_WITHOUT_ASKING || trashNotice != null) confirmTrash = true else onMoveToTrash()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA94D58), contentColor = Color(0xFFFFF5F6)),
                    contentPadding = tight,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Move to trash", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
