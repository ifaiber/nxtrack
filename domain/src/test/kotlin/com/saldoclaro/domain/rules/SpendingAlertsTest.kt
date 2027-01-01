package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendingAlertsTest {
    private val today = LocalDate.of(2026, 11, 20)
    private val cycle = MonthCycle()
    private val bank = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
    private val card = Account(2, "Tarjeta", AccountType.CREDIT, CurrencyCode.COP, -500, statementDay = 15, paymentDay = 25)
    private val budget = Budget(7, "Casa", CurrencyCode.COP, 1_000)
    private val november = LocalDate.of(2026, 11, 1).toEpochDay()

    private fun spent(minor: Long, day: LocalDate = today) = FinanceSnapshot(
        accounts = listOf(bank), budgets = listOf(budget),
        movements = listOf(Movement(1, MovementType.EXPENSE, 1, minor, day = day.toEpochDay())),
    )

    private fun FinanceSnapshot.plan(
        notified: Set<String>?, on: LocalDate = today, budgets: Boolean = true, cards: Boolean = true,
    ) = spendingAlertPlan(on, cycle, budgets, cards, notified)

    private fun SpendingAlertPlan.keys() = fresh.map { it.key }

    @Test fun levelsStartAtEightyAndOneHundredPercent() {
        assertEquals(listOf<Int>(), spent(799).budgetAlerts(today, cycle).map { it.percent })
        listOf(800L to 80, 990L to 80, 1_000L to 100, 1_010L to 100).forEach { (minor, percent) ->
            assertEquals(listOf(percent), spent(minor).budgetAlerts(today, cycle).map { it.percent })
        }
    }

    @Test fun onlyWhatWasSpentInAStartedPeriodCounts() {
        assertTrue(spent(1_000, today.plusDays(1)).budgetAlerts(today, cycle).isEmpty())
        val later = spent(1_000).copy(budgets = listOf(budget.copy(startDay = today.plusDays(5).toEpochDay())))
        assertTrue(later.budgetAlerts(today, cycle).isEmpty())
    }

    @Test fun eachLevelIsAnnouncedOnceAndNeverGoesBack() {
        val near = spent(800).plan(emptySet())
        assertEquals(listOf("budget:7:$november:80"), near.keys())
        assertTrue(spent(900).plan(near.notified).fresh.isEmpty())
        val reached = spent(1_000).plan(near.notified)
        assertEquals(listOf("budget:7:$november:100"), reached.keys())
        // Dropping under 80 % and crossing again is not news either.
        val lower = spent(100).plan(reached.notified)
        assertTrue(lower.current.isEmpty())
        assertTrue(spent(850).plan(lower.notified).fresh.isEmpty())
        assertTrue(spent(1_000).plan(lower.notified).fresh.isEmpty())
        // Reaching 100 % at once also settles 80 %.
        assertTrue(spent(800).plan(spent(1_000).plan(emptySet()).notified).fresh.isEmpty())
    }

    @Test fun aNewPeriodHasNewKeysAndForgetsTheOldOnes() {
        val old = spent(800).plan(emptySet()).notified
        val next = LocalDate.of(2026, 12, 3)
        val plan = spent(800, next).plan(old, on = next)
        assertEquals(listOf("budget:7:${LocalDate.of(2026, 12, 1).toEpochDay()}:80"), plan.keys())
        assertEquals(plan.keys().toSet(), plan.notified)
    }

    @Test fun theFirstRunSilencesPastBudgetsButNotCards() {
        val data = spent(1_000).copy(accounts = listOf(bank, card))
        val day = LocalDate.of(2026, 11, 23)
        val first = data.plan(null, on = day)
        assertEquals(listOf("card:2:${LocalDate.of(2026, 11, 25).toEpochDay()}"), first.keys())
        assertTrue(data.plan(first.notified, on = day).fresh.isEmpty())
        // Also when the first run happens with the alerts switched off.
        val off = data.plan(null, on = day, budgets = false, cards = false)
        assertTrue(off.current.isEmpty())
        assertEquals(first.keys(), data.plan(off.notified, on = day).keys())
    }

    @Test fun aSwitchedOffKindAnnouncesNothingAndRemembersWhatItSaid() {
        val said = spent(800).plan(emptySet()).notified
        val off = spent(1_000).plan(said, budgets = false)
        assertTrue(off.current.isEmpty())
        assertEquals(said, off.notified)
        assertTrue(spent(800).plan(off.notified).fresh.isEmpty())
    }

    @Test fun cardsAreAnnouncedFromThreeDaysBeforeUntilPaid() {
        val data = FinanceSnapshot(accounts = listOf(bank, card))
        fun count(date: Int, source: FinanceSnapshot = data) =
            source.cardPaymentAlerts(LocalDate.of(2026, 11, date)).size
        assertEquals(listOf(0, 1, 1, 1), listOf(21, 22, 25, 26).map { count(it) })
        val paid = data.copy(movements = listOf(Movement(1, MovementType.TRANSFER, 1, 500, destinationId = 2,
            receivedMinor = 500, day = today.toEpochDay())))
        assertEquals(0, count(22, paid))
        assertEquals(0, count(22, data.copy(accounts = listOf(bank, card.copy(statementDay = null, paymentDay = null)))))
        assertEquals(0, count(22, data.copy(accounts = listOf(bank, card.copy(archived = true)))))
        // Becoming overdue keeps the key, so it is not announced again.
        val before = data.plan(emptySet(), on = LocalDate.of(2026, 11, 22))
        assertTrue(data.plan(before.notified, on = LocalDate.of(2026, 11, 26)).fresh.isEmpty())
    }
}
