package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun Page(
    title: String,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    backLabel: String = uiStrings()(Strings.string.copy_volver),
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Page(
        toolbar = { ScreenToolbar(title, onBack, backLabel, actions = actions) },
        subtitle = subtitle,
        content = content
    )
}

@Composable
fun Page(
    toolbar: @Composable () -> Unit,
    subtitle: String = "",
    content: @Composable ColumnScope.() -> Unit
) {
    ScreenFrame(toolbar) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (subtitle.isNotBlank()) PageSubtitle(subtitle)
            content()
            Spacer(Modifier.height(76.dp))
        }
    }
}

@Composable
fun ListPage(
    title: String,
    subtitle: String,
    onBack: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    ScreenFrame(toolbar = { ScreenToolbar(title, onBack, actions = actions) }) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (subtitle.isNotBlank()) item { PageSubtitle(subtitle) }
            content()
        }
    }
}

@Composable
private fun ScreenFrame(
    toolbar: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().dismissKeyboardOnBackgroundTap()) {
        toolbar()
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun PageSubtitle(subtitle: String) {
    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun PanelLink(
    title: String,
    actionLabel: String,
    onClick: () -> Unit,
    amount: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.weight(1f),
            style = if (amount == null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge)
        if (amount != null) Text(amount, style = MaterialTheme.typography.titleSmall)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Picker(label: String, values: List<T>, selected: T?, display: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it && values.isNotEmpty() }) {
        OutlinedTextField(
            value = selected?.let(display).orEmpty(), onValueChange = {}, readOnly = true,
            label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(), singleLine = true
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { option ->
                DropdownMenuItem(text = { Text(display(option)) }, onClick = {
                    onSelect(option)
                    expanded = false
                })
            }
        }
    }
}

@Composable
fun EditDialog(
    title: String, onClose: () -> Unit, enabled: Boolean, onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val text = uiStrings()
    FormDialog(title, onClose, onSave, enabled, confirmLabel = text(Strings.string.copy_guardar), content = content)
}

@Composable
fun DeleteDialog(title: String, onClose: () -> Unit, confirmLabel: String = uiStrings()(Strings.string.copy_eliminar), onDelete: () -> Unit) {
    val text = uiStrings()
    AlertDialog(
        onDismissRequest = onClose, title = { FormHeader(title, onClose, backLabel = text(Strings.string.copy_cancelar)) },
        confirmButton = { Button(onClick = onDelete) { Text(confirmLabel) } }
    )
}
