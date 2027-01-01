package com.saldoclaro.movements

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.Account
import com.saldoclaro.domain.model.Category
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.model.MovementType
import com.saldoclaro.domain.model.defaultIcon
import com.saldoclaro.ui.ClockGlyph
import com.saldoclaro.ui.FinanceIcon
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.label
import com.saldoclaro.ui.money
import com.saldoclaro.ui.uiStrings
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MovementTypeSelector(selected: MovementType, onSelect: (MovementType) -> Unit) {
    val text = uiStrings()
    val types = MovementType.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        types.forEachIndexed { index, type ->
            SegmentedButton(
                selected = selected == type,
                onClick = { onSelect(type) },
                shape = SegmentedButtonDefaults.itemShape(index, types.size, RoundedCornerShape(12.dp)),
                icon = {},
            ) {
                Text(text.label(type), style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun EditorDateTime(
    day: Long?, minute: Int?, onChooseDate: () -> Unit, onChooseTime: () -> Unit, onStepDay: (Long) -> Unit,
) {
    val text = uiStrings()
    val date = day?.let(LocalDate::ofEpochDay)
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    val timeLabel = minute?.let {
        LocalTime.of(it / 60, it % 60).format(DateTimeFormatter.ofPattern(pattern, text.locale))
    } ?: text(Strings.string.copy_anadir_hora)
    val timeDescription = if (minute == null) timeLabel else "${text(Strings.string.copy_hora_del_movimiento)}, $timeLabel"

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (date != null) {
            IconButton(onClick = { onStepDay(-1) }, enabled = date > LocalDate.of(1, 1, 1)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, text(Strings.string.movement_previous_day))
            }
            val label = date.format(DateTimeFormatter.ofPattern("d MMM uuuu", text.locale))
            TextButton(
                onClick = onChooseDate,
                modifier = Modifier.weight(1.2f).semantics {
                    contentDescription = "${text(Strings.string.copy_fecha_del_movimiento)}, $label"
                },
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                Icon(Icons.Default.DateRange, null, Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        TextButton(
            onClick = onChooseTime,
            modifier = (if (date != null) Modifier.weight(1f) else Modifier)
                .semantics { contentDescription = timeDescription },
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            ClockGlyph(Modifier.size(19.dp))
            Spacer(Modifier.width(4.dp))
            Text(timeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (date != null) {
            IconButton(onClick = { onStepDay(1) }, enabled = date < LocalDate.of(9999, 12, 31)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, text(Strings.string.movement_next_day))
            }
        }
    }
}

@Composable
internal fun AccountChoices(
    label: String, accounts: List<Account>, selected: Long?, data: FinanceSnapshot,
    externalSelected: Boolean = false, onSelectExternal: (() -> Unit)? = null, selectionRevision: Int = 0,
    onSelect: (Long) -> Unit,
) {
    val text = uiStrings()
    val selectedIndex = accounts.indexOfFirst { it.id == selected } + if (onSelectExternal == null) 0 else 1
    val state = key(selectionRevision) { rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0)) }
    LazyRow(
        state = state,
        modifier = Modifier.selectableGroup().semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onSelectExternal != null) item(key = "external") {
            EditorChoice(
                selected = externalSelected, onClick = onSelectExternal,
                title = text(Strings.string.transfer_external_destination),
                icon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null, Modifier.size(24.dp)) },
            )
        }
        items(accounts, key = Account::id) { account ->
            EditorChoice(
                selected = selected == account.id, onClick = { onSelect(account.id) },
                title = account.name, subtitle = money(data.balance(account), account.currency),
                icon = { FinanceIcon(account.icon ?: account.type.defaultIcon, account.iconColor, size = 28.dp) },
            )
        }
    }
}

@Composable
internal fun CategoryChoices(options: List<Category>, selectedId: String?, selectionRevision: Int = 0, onSelect: (String) -> Unit) {
    val state = key(selectionRevision) {
        rememberLazyListState(initialFirstVisibleItemIndex = (options.indexOfFirst { it.id == selectedId } - 1).coerceAtLeast(0))
    }
    val label = uiStrings()(Strings.string.copy_categoria)
    LazyRow(
        state = state,
        modifier = Modifier.selectableGroup().semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = Category::id) { option ->
            EditorChoice(
                selected = selectedId == option.id, onClick = { onSelect(option.id) }, title = option.name,
                icon = { FinanceIcon(option.icon, option.iconColor, size = 24.dp) },
            )
        }
    }
}

@Composable
private fun EditorChoice(
    selected: Boolean, onClick: () -> Unit, title: String, subtitle: String? = null, icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected, onClick = onClick, shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        border = BorderStroke(1.dp, if (selected) colors.secondary else colors.outlineVariant),
        modifier = Modifier.widthIn(max = 250.dp),
    ) {
        Row(
            Modifier.heightIn(min = 46.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Column {
                Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
