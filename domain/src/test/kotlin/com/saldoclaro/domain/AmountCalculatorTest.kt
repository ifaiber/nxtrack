package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountCalculatorTest {
    @Test fun computesWithPrecedenceWithoutRoundingIntermediateValues() {
        assertEquals(1600L, calculateAmount("10+2×3"))
        assertEquals(0L, calculateAmount("1÷3×3−1"))
        assertEquals(-800L, calculateAmount("2−5×2"))
        assertEquals(33L, calculateAmount("1÷3"))
        assertEquals(101L, calculateAmount("2.01÷2"))
    }

    @Test fun rejectsIncompleteAndOutOfRangeResults() {
        assertNull(calculateAmount("2÷0"))
        assertNull(calculateAmount("100+"))
        assertNull(calculateAmount("10×-"))
        assertNull(calculateAmount("1000000000000×2"))
        assertNull(calculateAmount(""))
    }

    @Test fun editsTheCurrentOperandAndFormatsItWithConfiguredSeparators() {
        assertEquals("5+0.", editAmountExpression("5+", '.'))
        assertEquals("5×", editAmountExpression("5+", '×'))
        assertEquals("5+-2", editAmountExpression("5+2", '±'))
        assertEquals("5+2", editAmountExpression("5+-2", '±'))
        assertEquals("5+2.12", editAmountExpression("5+2.12", '3'))
        assertEquals("1.234,5+1.100", MoneyFormat().formatAmountExpression("1234.5+1100"))
    }
}
