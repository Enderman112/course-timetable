package com.enderman112.course.core.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

object WeekCalculator {
    /**
     * The date of the first day of the week containing [date].
     * weekStart uses ISO numbering (1 = Monday ... 7 = Sunday).
     */
    fun weekStartOf(date: LocalDate, weekStart: Int = 1): LocalDate {
        val start = weekStart.coerceIn(1, 7)
        val shift = floorMod(date.dayOfWeek.isoDayNumber - start, 7)
        return date.minus(shift, DateTimeUnit.DAY)
    }

    fun weekForDate(date: LocalDate, firstWeekStart: LocalDate, weekStart: Int = 1): Int {
        val first = weekStartOf(firstWeekStart, weekStart)
        val days = date.toEpochDays() - first.toEpochDays()
        return floorDiv(days, 7L).toInt() + 1
    }

    fun dateFor(dayOfWeek: Int, week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): LocalDate {
        require(dayOfWeek in 1..7) { "dayOfWeek must be in 1..7" }
        val first = weekStartOf(firstWeekStart, weekStart)
        val offset = floorMod(dayOfWeek - weekStart.coerceIn(1, 7), 7)
        return first.plus((week - 1) * 7 + offset, DateTimeUnit.DAY)
    }

    fun weekDates(week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): List<LocalDate> {
        val first = weekStartOf(firstWeekStart, weekStart)
        return (0..6).map { first.plus((week - 1) * 7 + it, DateTimeUnit.DAY) }
    }

    fun orderedDays(weekStart: Int): List<Int> {
        val start = weekStart.coerceIn(1, 7)
        return (0..6).map { floorMod(start - 1 + it, 7) + 1 }
    }

    fun weekdayLabel(dayOfWeek: DayOfWeek): String = weekdayLabel(dayOfWeek.isoDayNumber)

    private fun floorDiv(value: Long, divisor: Long): Long {
        var result = value / divisor
        if ((value xor divisor) < 0 && result * divisor != value) result--
        return result
    }

    private fun floorMod(value: Int, divisor: Int): Int {
        val result = value % divisor
        return if (result < 0) result + divisor else result
    }
}
