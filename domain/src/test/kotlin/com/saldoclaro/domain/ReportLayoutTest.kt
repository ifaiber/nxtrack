package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ReportLayoutTest {
    @Test fun absentPreferencesKeepExistingSectionsVisibleAndHideReduction() {
        assertEquals(ReportSection.entries - ReportSection.SPENDING_REDUCTION, ReportLayout.fromStored(null, null).visible)
    }

    @Test fun restoresOrderAndVisibilityAndAppendsNewSections() {
        val layout = ReportLayout.fromStored("CATEGORIES,UNKNOWN,DAILY_ACTIVITY,CATEGORIES", "DAILY_ACTIVITY,UNKNOWN")
        assertEquals(
            listOf(ReportSection.CATEGORIES, ReportSection.DAILY_AVERAGE, ReportSection.MONTHLY_COMPARISON,
                ReportSection.SAVINGS_RATE, ReportSection.EXPENSE_MIX, ReportSection.INSIGHTS),
            layout.visible,
        )
    }

    @Test fun keepsReductionVisibleWhenTheUserEnablesIt() {
        val layout = ReportLayout.fromStored("SPENDING_REDUCTION,CATEGORIES", "")
        assertEquals(ReportSection.SPENDING_REDUCTION, layout.visible.first())
    }

    @Test fun supportsHidingAllSections() {
        val layout = ReportLayout.fromStored(null, ReportSection.entries.joinToString(",") { it.name })
        assertEquals(emptyList<ReportSection>(), layout.visible)
    }
}
