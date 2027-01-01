package com.saldoclaro.categories

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.ui.*

@Composable
fun CategoriesScreen(
    data: FinanceSnapshot, onSave: (Category) -> Unit, onDelete: (String, () -> Unit) -> Unit,
    suggestAppearance: (suspend (String) -> List<IconSuggestion>)? = null,
) {
    val text = uiStrings()
    var type by rememberSaveable { mutableStateOf(MovementType.EXPENSE) }
    var focused by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val current = focused?.let(data.categoryById::get)
    val visible = data.categories.filter {
        it.type == type && it.parentId == current?.id && (showArchived || !it.archived)
    }
    val title = current?.name ?: text(Strings.string.copy_categorias)
    val subtitle = if (current == null) text(Strings.string.copy_organiza_tus_ingresos_y_gastos)
        else data.categoryPath(current.id).dropLast(1).joinToString(" › ") { it.name }
    val onBack: (() -> Unit)? = current?.let { category -> { focused = category.parentId } }
    Page(title, subtitle, onBack = onBack, backLabel = text(Strings.string.copy_subir_un_nivel), actions = {
        AddAction(text(if (current == null) Strings.string.copy_nueva_categoria else Strings.string.copy_nueva_subcategoria),
            enabled = data.categoryPath(current?.id).none(Category::archived)) { adding = true }
        if (current != null) {
            ActionMenu(text(Strings.string.category_options)) { close ->
                ActionMenuItem(text(Strings.string.copy_editar_categoria), close) { editing = current.id }
                ActionMenuItem(text(Strings.string.copy_eliminar), close) { confirmingDelete = true }
            }
        }
    }) {
        if (current == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(MovementType.EXPENSE, MovementType.INCOME).forEach { option ->
                    FilterChip(type == option, { type = option }, { Text(text(if (option == MovementType.INCOME) Strings.string.copy_ingresos else Strings.string.copy_gastos)) })
                }
            }
        }
        if (visible.isEmpty()) Text(if (current == null) text(Strings.string.copy_sin_categorias_en_esta_vista) else text(Strings.string.copy_aun_no_hay_subcategorias))
        visible.forEach { category ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    focused = category.id
                }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FinanceIcon(category.icon, category.iconColor)
                Column(Modifier.weight(1f)) {
                    Text(category.name, style = MaterialTheme.typography.titleMedium)
                    if (category.archived) Text(text(Strings.string.copy_archivada), style = MaterialTheme.typography.labelSmall)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
        FilterChip(showArchived, { showArchived = !showArchived }, { Text(text(Strings.string.copy_mostrar_archivadas)) })
    }
    BackHandlerIf(current != null) { focused = current?.parentId }

    if (confirmingDelete && current != null) {
        DeleteDialog(text(Strings.string.category_delete_confirmation, current.name), { confirmingDelete = false }) {
            confirmingDelete = false
            onDelete(current.id) {
                if (focused == current.id) focused = current.parentId
            }
        }
    }

    val selected = editing?.let(data.categoryById::get)
    if (adding || selected != null) {
        CategoryEditor(selected, type, current?.id, suggestAppearance, onClose = { adding = false; editing = null }) {
            onSave(it)
            adding = false
            editing = null
        }
    }
}

@Composable
private fun BackHandlerIf(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled, onBack)
}

@Composable
private fun CategoryEditor(
    existing: Category?, type: MovementType, parentId: String?,
    suggestAppearance: (suspend (String) -> List<IconSuggestion>)?,
    onClose: () -> Unit, onSave: (Category) -> Unit
) {
    val text = uiStrings()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(existing?.icon ?: CategoryIcon.GENERAL) }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }
    var iconColor by rememberSaveable { mutableStateOf(existing?.iconColor) }
    var choosingAppearance by rememberSaveable { mutableStateOf(false) }
    val title = when {
        existing != null -> text(if (existing.parentId == null) Strings.string.copy_editar_categoria else Strings.string.copy_editar_subcategoria)
        parentId == null -> text(Strings.string.copy_nueva_categoria)
        else -> text(Strings.string.copy_nueva_subcategoria)
    }
    EditDialog(title, onClose, name.isNotBlank() && name.trim().length <= 50, onSave = {
        onSave(existing?.copy(name = name, icon = icon, archived = archived, iconColor = iconColor)
            ?: Category(name = name, type = type, icon = icon, parentId = parentId, iconColor = iconColor))
    }) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(text(Strings.string.copy_nombre)) }, singleLine = true)
        IconAppearanceButton(icon, iconColor) { choosingAppearance = true }
        if (existing != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text(Strings.string.copy_archivada), modifier = Modifier.weight(1f))
                Switch(checked = archived, onCheckedChange = { archived = it })
            }
        }
    }
    if (choosingAppearance) {
        IconAppearanceDialog(icon, iconColor, { choosingAppearance = false }, name, suggestAppearance) { selected, background ->
            icon = selected
            iconColor = background
            choosingAppearance = false
        }
    }
}
