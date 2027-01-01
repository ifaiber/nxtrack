package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class MovementCalendarTest {
    @Test
    fun padsCalendarToFullWeeksWithoutChangingCustomPeriod() {
        val window = MonthCycle(20).window(YearMonth.of(2026, 11))
        val weeks = window.calendarWeeks(DayOfWeek.MONDAY)

        assertEquals(LocalDate.of(2026, 11, 16), weeks.first().first())
        assertEquals(LocalDate.of(2026, 12, 20), weeks.last().last())
        assertTrue(weeks.all { it.size == 7 && it.first().dayOfWeek == DayOfWeek.MONDAY })
        assertEquals(window.totalDays.toInt(), weeks.flatten().count { it >= window.start && it < window.endExclusive })
    }

    @Test
    fun exactFourWeekMonthDoesNotIncludeAnotherWeek() {
        val weeks = MonthCycle().window(YearMonth.of(2026, 2)).calendarWeeks(DayOfWeek.SUNDAY)
        assertEquals(4, weeks.size)
        assertEquals(LocalDate.of(2026, 2, 28), weeks.last().last())
    }
}
