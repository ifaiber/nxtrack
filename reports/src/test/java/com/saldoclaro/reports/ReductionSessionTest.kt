package com.saldoclaro.reports

import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.model.DateWindow
import com.saldoclaro.domain.rules.ReductionSummary
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ReductionSessionTest {
    private val date = LocalDate.of(2026, 11, 1)
    private val window = DateWindow(date, date.plusMonths(1))
    private val summary = ReductionSummary(window, date, DateWindow(date.minusMonths(1), date),
        CurrencyCode.COP, 200_00, 100_00, 0, emptyList(), emptyList())

    @Test fun reusesTheResultAndDeduplicatesRequestsUntilManualRefresh() = runBlocking {
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val session = ReductionSession(this) { _, _ ->
            calls++
            release.await()
            ReductionResult.Success(emptyList())
        }
        val key = ReductionKey(window, CurrencyCode.COP, "es-CO")

        session.load(key, summary)
        session.load(key, summary, refresh = true)
        yield()
        assertEquals(1, calls)

        release.complete(Unit)
        yield()
        assertFalse(requireNotNull(session[key]).loading)
        session.load(key, summary.copy(expense = 120_00))
        yield()
        assertEquals(1, calls)
        assertEquals(100_00L, session[key]?.summary?.expense)

        session.load(key, summary.copy(expense = 120_00), refresh = true)
        yield()
        assertEquals(2, calls)
        assertEquals(120_00L, session[key]?.summary?.expense)

        val usdKey = key.copy(currency = CurrencyCode.USD)
        session.load(usdKey, summary.copy(currency = CurrencyCode.USD))
        yield()
        assertEquals(3, calls)
        assertEquals(CurrencyCode.USD, session[usdKey]?.summary?.currency)
    }
}
