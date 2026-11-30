package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saldoclaro.core.CategoryIcon
import com.saldoclaro.core.IconColor

@Composable
fun FinanceIcon(
    icon: CategoryIcon, background: IconColor?, modifier: Modifier = Modifier, size: Dp = 40.dp
) {
    Box(
        modifier.size(size).background((background ?: icon.defaultColor).swatch, RoundedCornerShape(size * 0.30f)),
        contentAlignment = Alignment.Center
    ) { FinanceGlyph(icon, Color.White, Modifier.size(size * 0.54f)) }
}

@Composable
fun IconAppearanceButton(icon: CategoryIcon, background: IconColor?, onClick: () -> Unit) {
    val text = uiStrings()
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(8.dp)) {
        FinanceIcon(icon, background, size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(text(Strings.string.copy_personalizar_icono))
    }
}

@Composable
fun IconAppearanceDialog(
    icon: CategoryIcon, background: IconColor?, onClose: () -> Unit,
    onApply: (CategoryIcon, IconColor?) -> Unit
) {
    val text = uiStrings()
    var selectedIcon by rememberSaveable { mutableStateOf(icon) }
    var selectedColor by rememberSaveable { mutableStateOf(background) }

    FormDialog(text(Strings.string.copy_icono_y_fondo), onClose, { onApply(selectedIcon, selectedColor) }) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            FinanceIcon(selectedIcon, selectedColor, size = 64.dp)
        }
        Text(text(Strings.string.copy_color_de_fondo), style = MaterialTheme.typography.labelLarge)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            IconColor.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { color ->
                        val active = selectedColor == color
                        Box(Modifier.weight(1f).heightIn(min = 48.dp)
                            .selectable(active, role = Role.RadioButton) { selectedColor = color }
                            .semantics { contentDescription = text.label(color) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(32.dp).background(color.swatch, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (active) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
            FilterChip(selectedColor == null, { selectedColor = null }, { Text(text(Strings.string.copy_color_automatico)) })
        }
        Text(text(Strings.string.copy_icono), style = MaterialTheme.typography.labelLarge)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CategoryIcon.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { option ->
                        val active = selectedIcon == option
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .selectable(active, role = Role.RadioButton) { selectedIcon = option }
                            .semantics { contentDescription = text.label(option) },
                            contentAlignment = Alignment.Center
                        ) { FinanceGlyph(option, MaterialTheme.colorScheme.onSurface, Modifier.size(23.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceGlyph(icon: CategoryIcon, tint: Color, modifier: Modifier) {
    val painter = when (icon) {
        CategoryIcon.BANK -> painterResource(Strings.drawable.ic_account_bank)
        CategoryIcon.CASH -> painterResource(Strings.drawable.ic_account_cash)
        CategoryIcon.CARD -> painterResource(Strings.drawable.ic_account_card)
        CategoryIcon.SAVINGS -> painterResource(Strings.drawable.ic_account_savings)
        else -> rememberVectorPainter(when (icon) {
            CategoryIcon.FOOD -> Icons.Default.Favorite
            CategoryIcon.HOME -> Icons.Default.Home
            CategoryIcon.SHOPPING -> Icons.Default.ShoppingCart
            CategoryIcon.TRANSPORT -> Icons.Default.Place
            CategoryIcon.HEALTH -> Icons.Default.Add
            CategoryIcon.LEISURE -> Icons.Default.Star
            CategoryIcon.MONEY -> Icons.Default.AccountBox
            else -> Icons.AutoMirrored.Filled.List
        })
    }
    Icon(painter, contentDescription = null, tint = tint, modifier = modifier)
}

private val IconColor.swatch: Color
    get() = when (this) {
        IconColor.TEAL -> Color(0xFF00796D)
        IconColor.BLUE -> Color(0xFF3461BB)
        IconColor.VIOLET -> Color(0xFF7151BD)
        IconColor.GREEN -> Color(0xFF327445)
        IconColor.ROSE -> Color(0xFFAA3773)
        IconColor.CORAL -> Color(0xFFB04436)
        IconColor.AMBER -> Color(0xFF926007)
        IconColor.SLATE -> Color(0xFF546579)
    }

private val CategoryIcon.defaultColor: IconColor
    get() = when (this) {
        CategoryIcon.FOOD, CategoryIcon.HEALTH -> IconColor.CORAL
        CategoryIcon.HOME, CategoryIcon.LEISURE -> IconColor.VIOLET
        CategoryIcon.SHOPPING -> IconColor.ROSE
        CategoryIcon.BANK, CategoryIcon.TRANSPORT -> IconColor.BLUE
        CategoryIcon.MONEY, CategoryIcon.SAVINGS -> IconColor.GREEN
        CategoryIcon.CASH -> IconColor.TEAL
        CategoryIcon.GENERAL, CategoryIcon.CARD -> IconColor.SLATE
    }
