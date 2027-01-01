package com.saldoclaro.movements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.model.MovementTemplate
import com.saldoclaro.domain.rules.canUseTemplate
import com.saldoclaro.domain.model.defaultIcon
import com.saldoclaro.domain.rules.searchTemplates
import com.saldoclaro.ui.ActionMenu
import com.saldoclaro.ui.ActionMenuItem
import com.saldoclaro.ui.AddAction
import com.saldoclaro.ui.DeleteDialog
import com.saldoclaro.ui.FinanceIcon
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.FormHeader
import com.saldoclaro.ui.money
import com.saldoclaro.ui.uiStrings

class MovementTemplateActions(
    val save: (MovementTemplate, () -> Unit) -> Unit,
    val delete: (Long, () -> Unit) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MovementTemplatesSheet(
    data: FinanceSnapshot, onClose: () -> Unit, onAdd: () -> Unit, onEdit: (Long) -> Unit,
    onUse: (MovementTemplate) -> Unit, onDelete: (Long, () -> Unit) -> Unit, busy: Boolean,
) {
    val text = uiStrings()
    var query by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val matches = remember(data, query) { data.searchTemplates(query) }
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onClose() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets.safeDrawing },
        dragHandle = null,
    ) {
        FormHeader(text(Strings.string.movement_templates), onBack = onClose, busy = busy) {
            AddAction(text(Strings.string.movement_template_new), onClick = onAdd)
        }
        OutlinedTextField(query, { query = it },
            Modifier.fillMaxWidth().padding(horizontal = 18.dp), singleLine = true,
            label = { Text(text(Strings.string.movement_template_search)) },
            leadingIcon = { Icon(Icons.Default.Search, null) })
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(16.dp, 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (matches.isEmpty()) item {
                Text(text(if (data.movementTemplates.isEmpty()) Strings.string.movement_template_empty else Strings.string.movement_template_no_results),
                    Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(matches, key = MovementTemplate::id) { template ->
                val movement = template.movement
                val source = data.accountById[movement.accountId]
                val category = data.categoryById[movement.subcategory] ?: data.categoryById[movement.category]
                val canUse = data.canUseTemplate(template)
                val amount = if (template.amountUndefined) text(Strings.string.movement_template_amount_undefined)
                    else source?.let { money(movement.amountMinor, it.currency) }.orEmpty()
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ListItem(
                            modifier = Modifier.weight(1f).clickable(enabled = canUse && !busy) { onUse(template) },
                            headlineContent = { Text(template.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    if (canUse) listOfNotNull(source?.name, category?.name).joinToString(" · ")
                                    else text(Strings.string.movement_template_unavailable),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingContent = {
                                if (category != null) FinanceIcon(category.icon, category.iconColor)
                                else if (source != null) FinanceIcon(source.icon ?: source.type.defaultIcon, source.iconColor)
                            },
                            trailingContent = { Text(amount, style = MaterialTheme.typography.labelMedium) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        )
                        ActionMenu(text(Strings.string.movement_template_options)) { close ->
                            ActionMenuItem(text(Strings.string.copy_editar), close) { onEdit(template.id) }
                            ActionMenuItem(text(Strings.string.copy_eliminar), close) { deleting = template.id }
                        }
                    }
                }
            }
        }
    }
    if (deleting != null) {
        DeleteDialog(text(Strings.string.movement_template_delete), onClose = { if (!busy) deleting = null }) {
            if (!busy) deleting?.let { onDelete(it) { deleting = null } }
        }
    }
}
