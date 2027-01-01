package com.saldoclaro.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class MovementView { LIST, CALENDAR }

fun LocalDate.startOfWeek(firstDay: DayOfWeek): LocalDate =
    with(TemporalAdjusters.previousOrSame(firstDay))

fun DateWindow.calendarWeeks(firstDay: DayOfWeek): List<List<LocalDate>> =
    generateSequence(start.startOfWeek(firstDay)) { it.plusWeeks(1) }
        .takeWhile { it < endExclusive }
        .map { week -> List(7) { week.plusDays(it.toLong()) } }
        .toList()
