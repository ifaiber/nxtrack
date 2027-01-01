package com.saldoclaro.reports

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.rules.ReductionSummary
import com.saldoclaro.ui.Panel
import com.saldoclaro.ui.money
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.delay

@Composable
internal fun ReductionPanel(
    summary: ReductionSummary?, session: ReductionSession,
    configured: Boolean, online: Boolean, onConfigure: () -> Unit,
) {
    val text = uiStrings()
    val language = text.locale.toLanguageTag()
    val key = summary?.let { ReductionKey(it.window, it.currency, language) }
    val entry = key?.let { session[it] }
    val canLoad = configured && online && summary != null && key != null

    val latestSummary by rememberUpdatedState(summary)
    LaunchedEffect(key, canLoad) {
        if (key != null && summary != null && canLoad) {
            delay(650)
            latestSummary?.let { session.load(key, it) }
        }
    }

    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text(Strings.string.reduction_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton(
                onClick = { if (key != null && summary != null) session.load(key, summary, refresh = true) },
                enabled = canLoad && entry?.loading != true,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = text(Strings.string.reduction_refresh))
            }
        }

        if (!configured) {
            Text(text(Strings.string.reduction_needs_assistant))
            TextButton(onClick = onConfigure) { Text(text(Strings.string.assistant_configure)) }
        } else if (!online) {
            Text(text(Strings.string.reduction_offline))
        }
        if (summary == null) Text(text(Strings.string.reduction_no_expenses))
        if (entry?.loading == true || entry == null && canLoad) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        when (val result = entry?.result) {
            is ReductionResult.Failure -> Text(text(result.message), color = MaterialTheme.colorScheme.error)
            is ReductionResult.Success -> {
                if (entry.summary != summary) Text(text(Strings.string.reduction_stale), style = MaterialTheme.typography.bodySmall)
                if (result.advice.isEmpty()) Text(text(Strings.string.reduction_no_actions))
                result.advice.forEachIndexed { index, item ->
                    val category = entry.summary.categories.getOrNull(item.categoryIndex) ?: return@forEachIndexed
                    if (index > 0) HorizontalDivider()
                    Text(category.name.ifBlank { text(Strings.string.reduction_uncategorized) }, style = MaterialTheme.typography.titleMedium)
                    Text(text(Strings.string.reduction_evidence, money(category.spent, entry.summary.currency),
                        money(category.previous, entry.summary.currency)), style = MaterialTheme.typography.bodySmall)
                    Text(item.action)
                }
            }
            null -> Unit
        }
    }
}
