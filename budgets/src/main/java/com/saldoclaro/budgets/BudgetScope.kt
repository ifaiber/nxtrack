package com.saldoclaro.budgets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings

@Composable
internal fun BudgetAccountSheet(
    data: FinanceSnapshot, currency: CurrencyCode, initial: List<String>,
    onClose: () -> Unit, onApply: (ArrayList<String>) -> Unit,
) {
    val text = uiStrings()
    val options = remember(data.accounts, currency) { data.accounts.filter { it.currency == currency } }
    var all by rememberSaveable { mutableStateOf(initial.isEmpty()) }
    var selected by rememberSaveable { mutableStateOf(ArrayList(initial)) }
    BudgetScopeSheet(text(Strings.string.budget_accounts_title), onClose, all || selected.isNotEmpty(), {
        onApply(if (all) arrayListOf() else selected)
    }) {
        item {
            ScopeRow(text(Strings.string.all_accounts_currency, currency.name), all, onToggle = {
                all = !all
                if (all) selected = arrayListOf()
            }, icon = { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(40.dp).padding(8.dp)) })
            HorizontalDivider()
        }
        if (options.isEmpty()) item {
            Text(text(Strings.string.no_accounts_currency, currency.name), Modifier.padding(16.dp))
        }
        items(options, key = Account::id) { account ->
            val id = account.id.toString()
            ScopeRow(
                account.name + if (account.archived) text(Strings.string.archived_suffix) else "",
                !all && id in selected, subtitle = money(data.balance(account), account.currency),
                onToggle = {
                    all = false
                    selected = ArrayList(if (id in selected) selected - id else selected + id)
                },
                icon = { FinanceIcon(account.icon ?: account.type.defaultIcon, account.iconColor) },
            )
        }
    }
}

private data class CategoryRow(val category: Category, val depth: Int, val direct: Boolean = false) {
    val key get() = (if (direct) "direct:" else "branch:") + category.id
}

@Composable
internal fun BudgetCategorySheet(
    data: FinanceSnapshot, initial: List<String>, initialDirect: List<String>,
    onClose: () -> Unit, onApply: (ArrayList<String>, ArrayList<String>) -> Unit,
) {
    val text = uiStrings()
    val children = remember(data.categories) {
        data.categories.filter { it.type == MovementType.EXPENSE }.groupBy(Category::parentId)
            .mapValues { (_, options) -> options.sortedBy(Category::name) }
    }
    var branches by rememberSaveable { mutableStateOf(ArrayList(initial)) }
    var direct by rememberSaveable { mutableStateOf(ArrayList(initialDirect)) }
    var expanded by rememberSaveable {
        mutableStateOf(ArrayList((initial + initialDirect).flatMap {
            data.categoryPath(it).dropLast(1).map(Category::id)
        }.distinct()))
    }
    val rows = remember(children, expanded) {
        buildList {
            fun addChildren(parent: String?, depth: Int) {
                children[parent].orEmpty().forEach { category ->
                    add(CategoryRow(category, depth))
                    if (category.id in expanded && !children[category.id].isNullOrEmpty()) {
                        addChildren(category.id, depth + 1)
                        add(CategoryRow(category, depth + 1, direct = true))
                    }
                }
            }
            addChildren(null, 0)
        }
    }
    val paths = remember(data.categories) { data.categories.associate { it.id to data.categoryPath(it.id).map(Category::id) } }
    val branchSet = remember(branches) { branches.toSet() }
    val directSet = remember(direct) { direct.toSet() }
    val partial = remember(branchSet, directSet, paths) {
        ((branchSet + directSet).flatMap { paths[it].orEmpty().dropLast(1) } + directSet).toSet()
    }

    fun toggle(row: CategoryRow, isCovered: Boolean) {
        val id = row.category.id
        val path = paths[id].orEmpty()
        val nextBranches = branchSet.toMutableSet()
        val nextDirect = directSet.toMutableSet()
        val inherited = path.indexOfFirst { it in branchSet }
        if (isCovered && inherited >= 0) {
            nextBranches.remove(path[inherited])
            path.drop(inherited).zipWithNext().forEach { (parent, child) ->
                nextDirect.add(parent)
                children[parent].orEmpty().filter { it.id != child }.forEach { nextBranches.add(it.id) }
            }
        }
        if (row.direct) {
            if (isCovered) {
                nextDirect.remove(id)
                if (inherited >= 0) children[id].orEmpty().forEach { nextBranches.add(it.id) }
            } else nextDirect.add(id)
        } else {
            nextBranches.removeAll { id in paths[it].orEmpty() }
            nextDirect.removeAll { id in paths[it].orEmpty() }
            if (!isCovered) nextBranches.add(id)
        }
        branches = ArrayList(nextBranches)
        direct = ArrayList(nextDirect)
    }

    BudgetScopeSheet(text(Strings.string.budget_categories_title), onClose, branches.isNotEmpty() || direct.isNotEmpty(), {
        onApply(branches, direct)
    }) {
        if (rows.isEmpty()) item { Text(text(Strings.string.budget_no_expense_categories), Modifier.padding(16.dp)) }
        items(rows, key = CategoryRow::key) { row ->
            val category = row.category
            val covered = paths[category.id].orEmpty().any { it in branchSet } || row.direct && category.id in directSet
            val open = category.id in expanded
            val name = category.name
            val label = if (row.direct) text(Strings.string.budget_without_subcategory)
                else name + if (category.archived) text(Strings.string.archived_suffix) else ""
            ScopeRow(
                label, covered, partial = !row.direct && category.id in partial,
                modifier = Modifier.padding(start = (row.depth.coerceAtMost(5) * 14).dp),
                onToggle = { toggle(row, covered) },
                icon = {
                    if (row.direct) Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(32.dp).padding(6.dp))
                    else FinanceIcon(category.icon, category.iconColor, size = if (row.depth == 0) 40.dp else 32.dp)
                },
                expand = if (row.direct || children[category.id].isNullOrEmpty()) null else {
                    {
                        IconButton(onClick = {
                            expanded = ArrayList(if (open) expanded - category.id else expanded + category.id)
                        }) {
                            Icon(Icons.Default.ArrowDropDown,
                                contentDescription = text(if (open) Strings.string.budget_collapse_category else Strings.string.budget_expand_category, name),
                                modifier = Modifier.rotate(if (open) 180f else 0f))
                        }
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetScopeSheet(
    title: String, onClose: () -> Unit, enabled: Boolean, onApply: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val text = uiStrings()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        FormHeader(title, onClose, backLabel = text(Strings.string.copy_cancelar))
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), content = content)
        Button(onClick = onApply, enabled = enabled,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth()) {
            Text(text(Strings.string.budget_scope_done))
        }
    }
}

@Composable
private fun ScopeRow(
    label: String, checked: Boolean, onToggle: () -> Unit, icon: @Composable () -> Unit,
    subtitle: String? = null, partial: Boolean = false, modifier: Modifier = Modifier,
    expand: (@Composable () -> Unit)? = null,
) {
    val state = when {
        checked -> ToggleableState.On
        partial -> ToggleableState.Indeterminate
        else -> ToggleableState.Off
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .triStateToggleable(state, role = Role.Checkbox, onClick = onToggle)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            icon()
            Column {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        expand?.invoke()
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            TriStateCheckbox(state, onClick = null)
        }
    }
}
