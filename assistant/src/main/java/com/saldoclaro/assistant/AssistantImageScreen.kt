package com.saldoclaro.assistant

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.assistant.AssistantConnection
import com.saldoclaro.domain.assistant.AssistantException
import com.saldoclaro.domain.assistant.AssistantService
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.assistant.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AssistantImageScreen(
    data: FinanceSnapshot, provider: ImageMovementProvider, service: AssistantService, connection: AssistantConnection,
    uri: Uri, configured: Boolean, onBack: () -> Unit, onSettings: () -> Unit,
    onDraft: (ImageMovementDraft, CurrencyCode?) -> Unit,
) {
    val text = uiStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val online by connection.updates.collectAsState(initial = connection.available())
    val currentData by rememberUpdatedState(data)
    var image by remember(uri) { mutableStateOf<AssistantImageInput?>(null) }
    var draft by remember(uri) { mutableStateOf<ImageMovementDraft?>(null) }
    var currency by remember(uri) { mutableStateOf<CurrencyCode?>(null) }
    var status by remember(uri) { mutableStateOf<Int?>(null) }
    var busy by remember(uri) { mutableStateOf(true) }

    LaunchedEffect(uri) {
        try {
            image = withContext(Dispatchers.IO) { loadAssistantImage(context.contentResolver, uri) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            status = Strings.string.assistant_image_read_failed
        } finally {
            busy = false
        }
    }
    Page(text(Strings.string.assistant_image_title), onBack = onBack) {
        if (!configured) TextButton(onClick = onSettings) { Text(text(Strings.string.assistant_configure)) }
        if (!online) Text(text(Strings.string.assistant_offline))
        image?.let { selected ->
            Image(selected.bitmap.asImageBitmap(), text(Strings.string.assistant_image_preview),
                Modifier.fillMaxWidth().height(240.dp), contentScale = ContentScale.Fit)
            Text(text(Strings.string.assistant_image_disclosure, service.label), style = MaterialTheme.typography.bodySmall)
            Button(enabled = online && configured && !busy, onClick = {
                busy = true
                status = null
                draft = null
                scope.launch {
                    try {
                        val fields = provider.inspectExpenseImage(selected.jpeg, text.locale.language)
                        val result = fields?.let { currentData.imageMovementDraft(it, LocalDate.now()) }
                        if (result == null) status = Strings.string.assistant_image_no_context
                        draft = result
                        currency = result?.detectedCurrency
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: AssistantException) {
                        status = failure.reason.message()
                    } catch (_: Exception) {
                        status = Strings.string.assistant_unavailable
                    } finally {
                        busy = false
                    }
                }
            }) { Text(text(Strings.string.assistant_image_send)) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        status?.let { Text(text(it), color = MaterialTheme.colorScheme.error) }
        draft?.let { result ->
            ImageDraftReview(result, currency, data.accounts, { currency = it }) { onDraft(result, currency) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImageDraftReview(
    result: ImageMovementDraft, currency: CurrencyCode?, accounts: List<Account>,
    onCurrency: (CurrencyCode?) -> Unit, onContinue: () -> Unit,
) {
    val text = uiStrings()
    val active = accounts.filterNot(Account::archived)
    val matching = active.any { currency == null || it.currency == currency }
    Panel {
        Text(text(Strings.string.assistant_review_draft), style = MaterialTheme.typography.titleLarge)
        if (result.movement.note.isNotBlank()) Text(result.movement.note)
        if (result.amountKind == null) Text(text(Strings.string.assistant_image_missing_amount))
        else {
            val label = if (result.amountKind == ImageAmountKind.TOTAL) Strings.string.assistant_image_total
                else Strings.string.assistant_image_price
            val amount = currency?.let { money(result.movement.amountMinor, it) }
                ?: LocalMoneyFormat.current.formatNumber(result.movement.amountMinor)
            AmountRow(text(label), amount)
            if (result.amountKind == ImageAmountKind.LISTED_PRICE) Text(text(Strings.string.assistant_image_check_price))
        }
        val date = result.detectedDate
        if (date == null) Text(text(Strings.string.assistant_image_missing_date))
        else Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(text.locale)))
        Text(text(Strings.string.copy_moneda))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(currency == null, { onCurrency(null) },
                { Text(text(Strings.string.assistant_image_account_currency)) })
            CurrencyCode.entries.forEach { choice ->
                FilterChip(currency == choice, { onCurrency(choice) }, { Text(choice.name) })
            }
        }
        if (!matching) Text(text(if (active.isEmpty()) Strings.string.assistant_no_accounts else Strings.string.assistant_account))
        Button(enabled = matching, onClick = onContinue) { Text(text(Strings.string.assistant_image_edit)) }
    }
}
