package com.saldoclaro.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.rules.CardPaymentStatus
import com.saldoclaro.domain.rules.CreditCardStatement
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun CreditCardSummary(statement: CreditCardStatement, currency: CurrencyCode) {
    val text = uiStrings()
    val format = remember(text.locale) { DateTimeFormatter.ofPattern("d MMM yyyy", text.locale) }
    fun date(day: Long) = format.format(LocalDate.ofEpochDay(day))
    val overdue = statement.status == CardPaymentStatus.OVERDUE
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AmountRow(text(Strings.string.card_due_amount), money(statement.dueMinor, currency),
            if (overdue) MaterialTheme.expenseColor else MaterialTheme.colorScheme.onSurface)
        Text(
            when (statement.status) {
                CardPaymentStatus.PAID -> text(Strings.string.card_paid, date(statement.closeDay))
                CardPaymentStatus.DUE -> text(Strings.string.card_due_date, date(statement.dueDay))
                CardPaymentStatus.OVERDUE -> text(Strings.string.card_overdue_date, date(statement.dueDay))
            },
            color = if (overdue) MaterialTheme.expenseColor else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        AmountRow(text(Strings.string.card_unbilled), money(statement.unbilledMinor, currency))
        Text(text(Strings.string.card_next_close, date(statement.nextCloseDay)), style = MaterialTheme.typography.bodySmall)
        Text(text(Strings.string.card_estimate_note), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
    }
}
