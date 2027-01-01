package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ReportLayoutTest {
    @Test fun absentPreferencesShowEverySection() {
        assertEquals(ReportSection.entries, ReportLayout.fromStored(null, null).visible)
    }

    @Test fun restoresOrderAndVisibilityAndAppendsNewSections() {
        val layout = ReportLayout.fromStored("CATEGORIES,UNKNOWN,DAILY_ACTIVITY,CATEGORIES", "DAILY_ACTIVITY,UNKNOWN")
        assertEquals(
            listOf(ReportSection.CATEGORIES, ReportSection.DAILY_AVERAGE, ReportSection.MONTHLY_COMPARISON,
                ReportSection.SAVINGS_RATE, ReportSection.EXPENSE_MIX, ReportSection.INSIGHTS),
            layout.visible,
        )
    }

    @Test fun ignoresASectionThatNoLongerExistsAndKeepsTheRemainingOrder() {
        val layout = ReportLayout.fromStored("SPENDING_REDUCTION,CATEGORIES,DAILY_ACTIVITY", "SPENDING_REDUCTION")
        assertEquals(listOf(ReportSection.CATEGORIES, ReportSection.DAILY_ACTIVITY), layout.visible.take(2))
        assertEquals(ReportSection.entries.size, layout.visible.size)
    }

    @Test fun supportsHidingAllSections() {
        val layout = ReportLayout.fromStored(null, ReportSection.entries.joinToString(",") { it.name })
        assertEquals(emptyList<ReportSection>(), layout.visible)
    }
}
