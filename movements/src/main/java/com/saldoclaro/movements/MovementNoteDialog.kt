package com.saldoclaro.movements

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.ui.FormDialog
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MovementNoteDialog(
    note: String, recent: List<String>, onClose: () -> Unit, onSave: (String) -> Unit,
) {
    val text = uiStrings()
    var draft by rememberSaveable(note) { mutableStateOf(note) }
    val focus = remember { FocusRequester() }
    FormDialog(
        title = text(Strings.string.movement_note_title),
        onClose = onClose,
        onApply = { onSave(draft.trim()) },
        fitViewport = true,
    ) {
        val keyboard = LocalSoftwareKeyboardController.current
        val window = LocalWindowInfo.current
        OutlinedTextField(
            value = draft, onValueChange = { draft = it },
            label = { Text(text(Strings.string.copy_nota_opcional)) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus), maxLines = 4,
            trailingIcon = if (draft.isEmpty()) null else ({
                IconButton(onClick = { draft = "" }) {
                    Icon(Icons.Default.Close, text(Strings.string.movement_note_clear))
                }
            }),
        )
        LaunchedEffect(Unit) {
            snapshotFlow { window.isWindowFocused }.first { it }
            focus.requestFocus()
            keyboard?.show()
        }
        if (recent.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            recent.forEach { value ->
                SuggestionChip(
                    onClick = { draft = value },
                    label = { Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        if (note.isNotBlank()) TextButton(onClick = { onSave("") }) {
            Text(text(Strings.string.movement_note_remove), color = MaterialTheme.colorScheme.error)
        }
    }
}
