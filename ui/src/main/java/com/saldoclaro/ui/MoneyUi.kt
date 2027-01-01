package com.saldoclaro.ui

import android.icu.text.DecimalFormat
import android.icu.text.DecimalFormatSymbols
import android.icu.text.NumberFormat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.model.MoneyFormat
import com.saldoclaro.domain.model.MoneySeparators
import com.saldoclaro.domain.model.normalizeInput
import java.util.Locale

val LocalMoneyFormat = compositionLocalOf { MoneyFormat() }

@Composable
fun money(minor: Long, currency: CurrencyCode): String = LocalMoneyFormat.current.format(minor, currency)

fun MoneySeparators.numberSymbols(locale: Locale): DecimalFormatSymbols =
    DecimalFormatSymbols.getInstance(locale).apply {
        decimalSeparator = decimal
        groupingSeparator = grouping
        monetaryDecimalSeparator = decimal
    }

@Composable
fun percentageFormatter(fractionDigits: Int = 1): NumberFormat {
    val locale = uiStrings().locale
    val separators = LocalMoneyFormat.current.separators
    return remember(locale, separators, fractionDigits) {
        NumberFormat.getPercentInstance(locale).apply {
            maximumFractionDigits = fractionDigits
            if (this is DecimalFormat) {
                decimalFormatSymbols = separators.numberSymbols(locale)
                groupingSize = 3
                secondaryGroupingSize = separators.secondaryGroupSize
            }
        }
    }
}

@Composable
fun MoneyField(
    label: String, value: String, onChange: (String) -> Unit, signed: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    modifier: Modifier = Modifier,
) {
    val separators = LocalMoneyFormat.current.separators
    val grouping = remember(separators) { GroupedAmount(separators) }
    OutlinedTextField(
        value = value,
        onValueChange = { input -> separators.normalizeInput(value, input, signed)?.let(onChange) },
        label = { Text(label) }, placeholder = { Text("0") },
        modifier = modifier.fillMaxWidth(), singleLine = true, textStyle = textStyle,
        keyboardOptions = KeyboardOptions(keyboardType = if (signed) KeyboardType.Text else KeyboardType.Decimal),
        visualTransformation = grouping
    )
}

private class GroupedAmount(private val separators: MoneySeparators) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val signLength = if (raw.startsWith('-')) 1 else 0
        val integerLength = raw.substringBefore('.').length - signLength
        val boundaries = separators.groupStarts(integerLength)
        val forward = IntArray(raw.length + 1)
        val reverse = mutableListOf(0)
        val display = buildString {
            raw.forEachIndexed { index, character ->
                if (index - signLength in boundaries) {
                    append(separators.grouping)
                    reverse.add(index)
                }
                forward[index] = length
                append(if (character == '.') separators.decimal else character)
                reverse.add(index + 1)
            }
            forward[raw.length] = length
        }
        return TransformedText(AnnotatedString(display), object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = forward[offset]
            override fun transformedToOriginal(offset: Int): Int = reverse[offset]
        })
    }
}
