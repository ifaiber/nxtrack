package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {
    @Test fun savedOrderAndHiddenSectionsAreRestored() {
        val layout = HomeLayout.fromStored("BUDGETS,ACCOUNTS,BALANCE,CATEGORIES,CASH_FLOW", "BALANCE,CASH_FLOW")
        assertEquals(listOf(HomeSection.BUDGETS, HomeSection.ACCOUNTS, HomeSection.CATEGORIES), layout.visible)
        assertEquals(5, layout.order.size)
    }

    @Test fun missingAndUnknownSectionsUseTheDefaultOrderWithoutDuplicates() {
        assertEquals(HomeLayout(), HomeLayout.fromStored(null, null))
        val layout = HomeLayout.fromStored("UNKNOWN,BUDGETS,BUDGETS", "UNKNOWN")
        assertEquals(listOf(HomeSection.BUDGETS) + HomeSection.entries.filterNot { it == HomeSection.BUDGETS }, layout.visible)
    }
}
