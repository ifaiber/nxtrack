package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun BackAction(onBack: () -> Unit, label: String = uiStrings()(Strings.string.copy_volver), enabled: Boolean = true) {
    IconButton(onClick = onBack, enabled = enabled) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = label)
    }
}

@Composable
fun AddAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(Icons.Default.Add, contentDescription = label)
    }
}

@Composable
fun RecurringAction(label: String, pendingCount: Int, onClick: () -> Unit) {
    val color = LocalContentColor.current
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        BadgedBox(badge = {
            if (pendingCount > 0) Badge { Text(if (pendingCount > 99) "99+" else pendingCount.toString()) }
        }) {
            Canvas(Modifier.size(24.dp)) {
                val stroke = 2.dp.toPx()
                val center = this.center
                val radius = size.minDimension / 2 - stroke
                drawCircle(color, radius, style = Stroke(stroke))
                drawLine(color, center, center.copy(y = center.y - radius * 0.55f), stroke, StrokeCap.Round)
                drawLine(color, center, Offset(center.x + radius * 0.45f, center.y + radius * 0.22f), stroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
fun ActionMenu(label: String, modifier: Modifier = Modifier, items: @Composable (close: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val close = { expanded = false }
    Box(modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = label)
        }
        DropdownMenu(expanded, onDismissRequest = close) { items(close) }
    }
}

@Composable
fun ActionMenuItem(label: String, close: () -> Unit, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, onClick = {
        close()
        onClick()
    })
}

@Composable
fun EditAction(onEdit: () -> Unit, label: String = uiStrings()(Strings.string.copy_editar)) {
    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = label) }
}

@Composable
internal fun ScreenToolbar(
    title: String,
    onBack: (() -> Unit)? = null,
    backLabel: String = uiStrings()(Strings.string.copy_volver),
    backEnabled: Boolean = true,
    actions: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(
            start = if (onBack == null) 22.dp else 4.dp,
            end = 4.dp
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) BackAction(onBack, backLabel, backEnabled)
        Text(
            title,
            Modifier.weight(1f).padding(end = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        actions?.invoke()
    }
}

@Composable
fun FormHeader(
    title: String, onBack: () -> Unit,
    onConfirm: (() -> Unit)? = null, enabled: Boolean = true, busy: Boolean = false,
    confirmLabel: String = uiStrings()(Strings.string.copy_guardar), backLabel: String = uiStrings()(Strings.string.copy_volver),
    actions: (@Composable () -> Unit)? = null,
) {
    ScreenToolbar(title, onBack, backLabel, backEnabled = !busy) {
        actions?.invoke()
        if (busy) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        } else if (onConfirm != null) {
            IconButton(onClick = onConfirm, enabled = enabled) {
                Icon(Icons.Default.Check, contentDescription = confirmLabel)
            }
        }
    }
}

@Composable
fun FormDialog(
    title: String, onClose: () -> Unit, onApply: () -> Unit,
    enabled: Boolean = true, confirmLabel: String = uiStrings()(Strings.string.copy_aplicar),
    fitViewport: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val text = uiStrings()
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = !fitViewport),
    ) {
        val window = if (fitViewport) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
        Box(window, contentAlignment = Alignment.Center) {
            if (fitViewport) {
                Box(Modifier.matchParentSize()
                    .clickable(interactionSource = null, indication = null, onClick = onClose)
                    .clearAndSetSemantics {})
            }
            val panelArea = if (fitViewport) Modifier.safeDrawingPadding().padding(vertical = 12.dp) else Modifier
            Box(panelArea.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Surface(
                    Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.dismissKeyboardOnBackgroundTap()) {
                        FormHeader(title, onClose, onApply, enabled, confirmLabel = confirmLabel, backLabel = text(Strings.string.copy_cancelar))
                        Column(
                            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                                .padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp), content = content
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SelectField(label: String, value: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value, onValueChange = {}, readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            singleLine = true
        )
        Box(Modifier.matchParentSize().clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label. $value" })
    }
}
