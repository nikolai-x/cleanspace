package com.cleanspace.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cleanspace.core.rules.MediaSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A chip that opens a menu with every choice, so nothing hides behind repeated taps. */
@Composable
fun <T> ChoiceChip(
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    highlighted: Boolean,
    chipLabel: String = label(selected),
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        FilterChip(
            selected = highlighted,
            onClick = { open = true },
            label = { Text(chipLabel, maxLines = 1) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    trailingIcon = if (option == selected) {
                        { Icon(Icons.Default.Check, contentDescription = "Selected") }
                    } else null,
                    onClick = {
                        open = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
fun SortChip(sort: MediaSort, onSelect: (MediaSort) -> Unit) =
    ChoiceChip(sort, MediaSort.entries, { it.label }, onSelect, highlighted = false)

/**
 * Works out [compute] away from the main thread, so a large library cannot freeze the screen.
 * Null until the first result; afterwards the previous result stays until the new one is ready.
 */
@Composable
fun <T : Any> rememberInBackground(vararg keys: Any?, compute: () -> T): State<T?> =
    produceState<T?>(initialValue = null, *keys) {
        value = withContext(Dispatchers.Default) { compute() }
    }
