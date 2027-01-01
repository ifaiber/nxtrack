package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyFormatTest {
    @Test fun optionsUseTheirOwnGroupingAndDecimalRules() {
        val hundredths = 123456789L
        val examples = mapOf(
            MoneySeparators.POINT_THOUSANDS to "1.234.567,89",
            MoneySeparators.COMMA_THOUSANDS to "1,234,567.89",
            MoneySeparators.SPACE_COMMA to "1 234 567,89",
            MoneySeparators.SPACE_POINT to "1 234 567.89",
            MoneySeparators.INDIAN to "12,34,567.89",
        )
        examples.forEach { (format, expected) ->
            assertEquals("COP $expected", MoneyFormat(format).format(hundredths, CurrencyCode.COP))
            assertEquals("1234567.89", format.normalizeInput("", expected))
        }
    }

    @Test fun currencyPositionAndZerosAreIndependent() {
        assertEquals("-1.200,00 USD", MoneyFormat(currencyFirst = false, showZeros = true).format(-120000, CurrencyCode.USD))
        assertEquals("-COP 1.200", MoneyFormat().format(-120000, CurrencyCode.COP))
        assertEquals("COP 1.200,10", MoneyFormat().format(120010, CurrencyCode.COP))
    }

    @Test fun receiptAndEditableAmountFollowTheSameSeparators() {
        val format = MoneyFormat(MoneySeparators.COMMA_THOUSANDS, currencyFirst = false, showZeros = true)
        assertEquals("1,200.00", format.formatNumber(120000))
        assertEquals("-1,200. USD", format.formatEditableAmount("-1200.", CurrencyCode.USD))
        assertEquals("COP 1.200,5", MoneyFormat().formatEditableAmount("1200.5", CurrencyCode.COP))
    }

    @Test fun entryUsesExactHundredthsAndDoesNotTreatBadGroupingAsAnAmount() {
        val separators = MoneySeparators.POINT_THOUSANDS
        assertEquals("1000000.25", separators.normalizeInput("", "1.000.000,25"))
        assertEquals("1000000.25", separators.normalizeInput("1000000.2", "1000000.25"))
        assertEquals("1234.56", separators.normalizeInput("", "1234.56"))
        assertEquals("1000.", separators.normalizeInput("1000", "1000,"))
        assertEquals("1000.", separators.normalizeInput("1000", "1000."))
        assertEquals("1.000,", MoneyFormat().formatInput("1000."))
        assertEquals(100000025L, parseMinor("1000000.25"))
        assertNull(separators.normalizeInput("", "10.00.000,25"))
        assertNull(separators.normalizeInput("1000.25", "1000.255"))
        assertNull(separators.normalizeInput("", "-1.000,00"))
    }
}
