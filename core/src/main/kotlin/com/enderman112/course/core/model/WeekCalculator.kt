package com.enderman112.course.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object WeekCalculator {
    /**
     * The date of the first day of the week containing [date].
     * weekStart uses ISO numbering (1 = Monday ... 7 = Sunday).
     */
    fun weekStartOf(date: LocalDate, weekStart: Int = 1): LocalDate {
        val start = weekStart.coerceIn(1, 7)
        val shift = Math.floorMod(date.dayOfWeek.value - start, 7)
        return date.minusDays(shift.toLong())
    }

    fun weekForDate(date: LocalDate, firstWeekStart: LocalDate, weekStart: Int = 1): Int {
        val first = weekStartOf(firstWeekStart, weekStart)
        val days = ChronoUnit.DAYS.between(first, date)
        return Math.floorDiv(days, 7L).toInt() + 1
    }

    fun dateFor(dayOfWeek: Int, week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): LocalDate {
        require(dayOfWeek in 1..7) { "dayOfWeek must be in 1..7" }
        val first = weekStartOf(firstWeekStart, weekStart)
        val offset = Math.floorMod(dayOfWeek - weekStart.coerceIn(1, 7), 7)
        return first.plusWeeks((week - 1).toLong()).plusDays(offset.toLong())
    }

    fun weekDates(week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): List<LocalDate> {
        val first = weekStartOf(firstWeekStart, weekStart)
        return (0L..6L).map { first.plusWeeks((week - 1).toLong()).plusDays(it) }
    }

    fun orderedDays(weekStart: Int): List<Int> {
        val start = weekStart.coerceIn(1, 7)
        return (0..6).map { Math.floorMod(start - 1 + it, 7) + 1 }
    }

    fun weekdayLabel(dayOfWeek: DayOfWeek): String = weekdayLabel(dayOfWeek.value)
}
