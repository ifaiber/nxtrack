package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.saldoclaro.domain.model.CategoryIcon
import com.saldoclaro.domain.model.EmojiIcon
import com.saldoclaro.domain.model.IconBackground
import com.saldoclaro.domain.model.IconColor
import com.saldoclaro.domain.model.IconGlyph
import com.saldoclaro.domain.model.IconSuggestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale

@Composable
fun FinanceIcon(
    icon: IconGlyph, background: IconBackground?, modifier: Modifier = Modifier, size: Dp = 40.dp
) {
    val swatch = (background ?: icon.defaultColor).swatch
    val tint = swatch.contrastingInk
    val isEmoji = icon is EmojiIcon && remember(icon) { icon.isRenderable }
    Box(
        modifier.size(size).background(swatch, RoundedCornerShape(size * 0.30f)),
        contentAlignment = Alignment.Center,
    ) {
        if (isEmoji) {
            // Color emoji retain their own colors, so give them a contrasting backing.
            Box(
                Modifier.size(size * 0.72f).background(tint.copy(alpha = 0.88f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { FinanceGlyph(icon, tint, size * 0.54f) }
        } else {
            FinanceGlyph(icon, tint, size * 0.54f)
        }
    }
}

@Composable
fun IconAppearanceButton(icon: IconGlyph, background: IconBackground?, onClick: () -> Unit) {
    val text = uiStrings()
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(8.dp)) {
        FinanceIcon(icon, background, size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(text(Strings.string.copy_personalizar_icono))
    }
}

@Composable
fun IconAppearanceDialog(
    icon: IconGlyph, background: IconBackground?, onClose: () -> Unit,
    name: String,
    suggestAppearance: (suspend (String) -> List<IconSuggestion>)?,
    onApply: (IconGlyph, IconBackground?) -> Unit
) {
    val text = uiStrings()
    var selectedIcon by rememberSaveable { mutableStateOf(icon) }
    var selectedColor by rememberSaveable { mutableStateOf(background) }
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<IconGroup?>(null) }
    val scope = rememberCoroutineScope()
    var suggestions by remember(name) { mutableStateOf(emptyList<IconSuggestion>()) }
    var suggesting by remember(name) { mutableStateOf(false) }
    var suggestionStatus by remember(name) { mutableStateOf<Int?>(null) }
    var showColorPicker by rememberSaveable { mutableStateOf(false) }
    var visibleLimit by rememberSaveable(query, group) { mutableIntStateOf(40) }
    val visible = remember(query, group, text, icon) {
        val search = query.trim().iconSearchKey()
        val builtIn = (group?.icons ?: CategoryIcon.entries).map { IconChoice(it, text.label(it)) }
        val extra = additionalIconCatalog.filter { (group == null || it.group == group) && it.icon.isRenderable }
            .map { IconChoice(it.icon, text(it.label)) }
        val current = if (group == null && icon is EmojiIcon && extra.none { it.icon == icon }) {
            listOf(IconChoice(icon, text(Strings.string.icon_emoji)))
        } else emptyList()
        (current + builtIn + extra).filter {
            search in it.label.iconSearchKey() || search == it.icon.name.iconSearchKey()
        }
    }

    FormDialog(
        text(Strings.string.copy_icono_y_fondo), onClose,
        { onApply(selectedIcon, selectedColor) },
        fitViewport = true,
    ) {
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
                            .selectable(active, role = Role.RadioButton) {
                                selectedColor = color
                                showColorPicker = false
                            }
                            .semantics { contentDescription = text.label(color) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(32.dp).background(color.swatch, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (active) Icon(
                                    Icons.Default.Check, null,
                                    tint = color.swatch.contrastingInk,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedColor == null,
                    onClick = {
                        selectedColor = null
                        showColorPicker = false
                    },
                    label = { Text(text(Strings.string.copy_color_automatico)) },
                )
                FilterChip(
                    selected = showColorPicker,
                    onClick = { showColorPicker = !showColorPicker },
                    label = { Text(text(Strings.string.icon_custom_color)) },
                )
            }
        }
        if (showColorPicker) {
            key(selectedIcon) {
                IconColorPicker(selectedColor ?: selectedIcon.defaultColor) { selectedColor = it }
            }
        }
        Text(text(Strings.string.copy_icono), style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
            enabled = suggestAppearance != null && name.isNotBlank() && !suggesting,
            onClick = {
                if (suggestAppearance != null && !suggesting) {
                    suggesting = true
                    suggestionStatus = null
                    scope.launch {
                        try {
                            suggestions = suggestAppearance(name.trim()).filter { it.icon.isRenderable }
                            if (suggestions.isEmpty()) suggestionStatus = Strings.string.icon_suggest_empty
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            suggestions = emptyList()
                            suggestionStatus = Strings.string.icon_suggest_failed
                        } finally {
                            suggesting = false
                        }
                    }
                }
            },
        ) {
            Text(text(if (suggesting) Strings.string.icon_suggest_busy else Strings.string.icon_suggest))
        }
        Text(text(when {
            suggestAppearance == null -> Strings.string.icon_suggest_config
            name.isBlank() -> Strings.string.icon_suggest_name
            else -> Strings.string.icon_suggest_prompt
        }), style = MaterialTheme.typography.bodySmall)
        suggestionStatus?.let { Text(text(it), style = MaterialTheme.typography.bodySmall) }
        if (suggestions.isNotEmpty()) {
            Text(text(Strings.string.icon_suggest_results), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                suggestions.forEachIndexed { index, pair ->
                    val active = pair.icon == selectedIcon && pair.background == selectedColor
                    Column(
                        Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .selectable(active, role = Role.RadioButton) {
                                selectedIcon = pair.icon
                                selectedColor = pair.background
                                showColorPicker = false
                            }
                            .semantics {
                                val label = (pair.icon as? CategoryIcon)?.let(text::label)
                                    ?: (pair.icon as? EmojiIcon)?.glyph.orEmpty()
                                contentDescription = text(Strings.string.icon_suggest_option, index + 1, label)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        FinanceIcon(pair.icon, pair.background, size = 42.dp)
                    }
                }
            }
        }
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(),
            label = { Text(text(Strings.string.icon_search)) }, singleLine = true,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(group == null, { group = null }, { Text(text(Strings.string.icon_group_all)) })
            IconGroup.entries.forEach { option ->
                FilterChip(group == option, { group = option }, { Text(text(option.label)) })
            }
        }
        if (visible.isEmpty()) Text(text(Strings.string.icon_empty))
        IconChoices(visible.take(visibleLimit), selectedIcon) { selectedIcon = it }
        if (visible.size > visibleLimit) {
            TextButton(onClick = { visibleLimit += 28 }) { Text(text(Strings.string.icon_show_more)) }
        }
    }
}

internal enum class IconGroup(val label: Int, val icons: List<CategoryIcon>) {
    FINANCE(Strings.string.icon_group_finance, listOf(
        CategoryIcon.BANK, CategoryIcon.CASH, CategoryIcon.CARD, CategoryIcon.SAVINGS, CategoryIcon.MONEY,
        CategoryIcon.WALLET, CategoryIcon.INSURANCE, CategoryIcon.INVESTMENT, CategoryIcon.EMERGENCY,
    )),
    DAILY(Strings.string.icon_group_daily, listOf(
        CategoryIcon.FOOD, CategoryIcon.HOME, CategoryIcon.SHOPPING,
        CategoryIcon.RESTAURANT, CategoryIcon.COFFEE, CategoryIcon.GROCERIES, CategoryIcon.UTILITIES,
        CategoryIcon.SUBSCRIPTION, CategoryIcon.PHONE,
    )),
    HEALTH(Strings.string.icon_group_health, listOf(CategoryIcon.HEALTH, CategoryIcon.PHARMACY)),
    TRAVEL(Strings.string.icon_group_travel, listOf(
        CategoryIcon.TRANSPORT, CategoryIcon.CAR, CategoryIcon.PUBLIC_TRANSIT, CategoryIcon.FUEL, CategoryIcon.TRAVEL,
    )),
    OTHER(Strings.string.icon_group_other, listOf(
        CategoryIcon.GENERAL, CategoryIcon.LEISURE, CategoryIcon.EDUCATION, CategoryIcon.MAINTENANCE, CategoryIcon.WORK,
        CategoryIcon.FAMILY, CategoryIcon.GIFTS,
    )),
}

private val iconSearchMarks = Regex("\\p{M}+")

private fun String.iconSearchKey(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(iconSearchMarks, "").lowercase(Locale.ROOT)

private data class IconChoice(val icon: IconGlyph, val label: String)

@Composable
private fun IconChoices(icons: List<IconChoice>, selected: IconGlyph, onSelect: (IconGlyph) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        icons.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { option ->
                    val active = selected == option.icon
                    Column(Modifier.weight(1f).height(68.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .selectable(active, role = Role.RadioButton) { onSelect(option.icon) }
                        .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        FinanceGlyph(option.icon, MaterialTheme.colorScheme.onSurface, 23.dp)
                        Text(option.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FinanceGlyph(icon: IconGlyph, tint: Color, size: Dp) {
    if (icon is EmojiIcon && remember(icon) { icon.isRenderable }) {
        Text(
            icon.glyph, modifier = Modifier.size(size), textAlign = TextAlign.Center, maxLines = 1,
            fontSize = with(LocalDensity.current) { (size * 0.82f).toSp() },
            lineHeight = with(LocalDensity.current) { size.toSp() },
        )
        return
    }
    val painter = when (icon) {
        CategoryIcon.BANK -> painterResource(Strings.drawable.ic_account_bank)
        CategoryIcon.CASH -> painterResource(Strings.drawable.ic_account_cash)
        CategoryIcon.CARD -> painterResource(Strings.drawable.ic_account_card)
        CategoryIcon.SAVINGS -> painterResource(Strings.drawable.ic_account_savings)
        CategoryIcon.WALLET -> painterResource(Strings.drawable.ic_finance_wallet)
        CategoryIcon.INSURANCE -> painterResource(Strings.drawable.ic_finance_insurance)
        CategoryIcon.INVESTMENT -> painterResource(Strings.drawable.ic_finance_investment)
        CategoryIcon.RESTAURANT -> painterResource(Strings.drawable.ic_finance_restaurant)
        CategoryIcon.COFFEE -> painterResource(Strings.drawable.ic_finance_coffee)
        CategoryIcon.GROCERIES -> painterResource(Strings.drawable.ic_finance_groceries)
        CategoryIcon.UTILITIES -> painterResource(Strings.drawable.ic_finance_utilities)
        CategoryIcon.PHARMACY -> painterResource(Strings.drawable.ic_finance_pharmacy)
        CategoryIcon.EDUCATION -> painterResource(Strings.drawable.ic_finance_education)
        CategoryIcon.CAR -> painterResource(Strings.drawable.ic_finance_car)
        CategoryIcon.PUBLIC_TRANSIT -> painterResource(Strings.drawable.ic_finance_transit)
        CategoryIcon.FUEL -> painterResource(Strings.drawable.ic_finance_fuel)
        CategoryIcon.TRAVEL -> painterResource(Strings.drawable.ic_finance_travel)
        CategoryIcon.GIFTS -> painterResource(Strings.drawable.ic_finance_gift)
        else -> rememberVectorPainter(when (icon) {
            CategoryIcon.FOOD -> Icons.Default.Favorite
            CategoryIcon.HOME -> Icons.Default.Home
            CategoryIcon.SHOPPING -> Icons.Default.ShoppingCart
            CategoryIcon.TRANSPORT -> Icons.Default.Place
            CategoryIcon.HEALTH -> Icons.Default.Add
            CategoryIcon.LEISURE -> Icons.Default.Star
            CategoryIcon.MONEY -> Icons.Default.AccountBox
            CategoryIcon.EMERGENCY -> Icons.Default.Warning
            CategoryIcon.SUBSCRIPTION -> Icons.Default.Refresh
            CategoryIcon.PHONE -> Icons.Default.Phone
            CategoryIcon.MAINTENANCE -> Icons.Default.Build
            CategoryIcon.WORK -> Icons.Default.Create
            CategoryIcon.FAMILY -> Icons.Default.Person
            else -> Icons.AutoMirrored.Filled.List
        })
    }
    Icon(painter, contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

private val emojiPaint = android.graphics.Paint()

private val IconGlyph.isRenderable: Boolean
    get() = this is CategoryIcon || this is EmojiIcon && emojiPaint.hasGlyph(glyph)

private val Color.contrastingInk: Color
    get() = if (luminance() > 0.179f) Color.Black else Color.White

private val IconBackground.swatch: Color
    get() = Color(0xFF000000 or rgb.toLong())

private val IconGlyph.defaultColor: IconColor
    get() = when (this) {
        CategoryIcon.FOOD, CategoryIcon.HEALTH -> IconColor.CORAL
        CategoryIcon.HOME, CategoryIcon.LEISURE -> IconColor.VIOLET
        CategoryIcon.SHOPPING -> IconColor.ROSE
        CategoryIcon.BANK, CategoryIcon.TRANSPORT -> IconColor.BLUE
        CategoryIcon.MONEY, CategoryIcon.SAVINGS -> IconColor.GREEN
        CategoryIcon.CASH -> IconColor.TEAL
        CategoryIcon.GENERAL, CategoryIcon.CARD -> IconColor.SLATE
        CategoryIcon.WALLET, CategoryIcon.INVESTMENT -> IconColor.GREEN
        CategoryIcon.INSURANCE, CategoryIcon.CAR, CategoryIcon.PUBLIC_TRANSIT -> IconColor.BLUE
        CategoryIcon.EMERGENCY, CategoryIcon.PHARMACY, CategoryIcon.RESTAURANT -> IconColor.CORAL
        CategoryIcon.COFFEE, CategoryIcon.UTILITIES, CategoryIcon.FUEL -> IconColor.AMBER
        CategoryIcon.GROCERIES, CategoryIcon.TRAVEL -> IconColor.TEAL
        CategoryIcon.EDUCATION, CategoryIcon.SUBSCRIPTION -> IconColor.VIOLET
        CategoryIcon.FAMILY, CategoryIcon.GIFTS -> IconColor.ROSE
        CategoryIcon.PHONE, CategoryIcon.MAINTENANCE, CategoryIcon.WORK, is EmojiIcon -> IconColor.SLATE
    }
