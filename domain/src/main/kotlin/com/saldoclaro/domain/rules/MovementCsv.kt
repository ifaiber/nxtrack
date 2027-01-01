package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

/**
 * Localized texts of the CSV file. [headers] follow the column order: date, time, type, account, currency, amount,
 * category, subcategory, destination, received amount, received currency, note and installments.
 */
data class MovementCsvLabels(val headers: List<String>, val type: (MovementType) -> String)

private const val CSV_LINE_END = "\r\n"
private const val FORMULA_STARTS = "=+-@\t\r"

/**
 * The whole movement history, oldest first, as RFC 4180 CSV. Reconciliations are not movements and are left out.
 * Amounts are signed as seen by the account: income is positive, expenses and transfers are negative.
 */
fun FinanceSnapshot.movementsCsv(labels: MovementCsvLabels, decimal: Char): String {
    // A spreadsheet that reads the comma as decimal mark expects semicolons between columns.
    val separator = if (decimal == ',') ';' else ','

    fun quoted(field: String): String =
        if (field.any { it == separator || it == '"' || it == '\r' || it == '\n' }) {
            "\"" + field.replace("\"", "\"\"") + "\""
        } else field

    // Spreadsheets run text that starts like a formula; the apostrophe keeps it as text.
    fun text(value: String?): String = when {
        value.isNullOrEmpty() -> ""
        value.first() in FORMULA_STARTS -> "'$value"
        else -> value
    }

    fun amount(minor: Long): String = BigDecimal.valueOf(minor, 2).toPlainString().replace('.', decimal)

    fun line(fields: List<String>): String =
        fields.joinToString(separator.toString(), transform = ::quoted) + CSV_LINE_END

    val csv = StringBuilder(line(labels.headers))
    movements.sortedWith(compareBy<Movement> { it.day }.thenBy { it.minuteOfDay }.thenBy { it.id }).forEach { movement ->
        val account = accountById[movement.accountId]
        val destination = movement.destinationId?.let(accountById::get)
        val path = categoryPath(movement.subcategory)
        csv.append(line(listOf(
            LocalDate.ofEpochDay(movement.day).toString(),
            movement.minuteOfDay?.let { "%02d:%02d".format(Locale.ROOT, it / 60, it % 60) }.orEmpty(),
            text(labels.type(movement.type)),
            text(account?.name),
            account?.currency?.name.orEmpty(),
            amount(if (movement.type == MovementType.INCOME) movement.amountMinor else -movement.amountMinor),
            text(movement.category?.let { categoryById[it]?.name }),
            // The path starts at the category, which already has its own column.
            text(path.filter { it.id != movement.category }.joinToString(" › ", transform = Category::name)),
            text(destination?.name ?: movement.externalRecipient),
            movement.receivedMinor?.let(::amount).orEmpty(),
            destination?.takeIf { movement.receivedMinor != null }?.currency?.name.orEmpty(),
            text(movement.note),
            movement.installments?.toString().orEmpty(),
        )))
    }
    return csv.toString()
}
