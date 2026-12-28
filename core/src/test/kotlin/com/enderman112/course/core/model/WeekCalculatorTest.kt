package com.enderman112.course.core.model

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class WeekCalculatorTest {
    private val firstMonday = LocalDate.of(2026, 9, 7)

    @Test
    fun mondayBasedWeekarithmetic() {
        assertEquals(1, WeekCalculator.weekForDate(LocalDate.of(2026, 9, 7), firstMonday))
        assertEquals(1, WeekCalculator.weekForDate(LocalDate.of(2026, 9, 13), firstMonday))
        assertEquals(2, WeekCalculator.weekForDate(LocalDate.of(2026, 9, 14), firstMonday))
        assertEquals(0, WeekCalculator.weekForDate(LocalDate.of(2026, 9, 6), firstMonday))
        assertEquals(LocalDate.of(2026, 9, 9), WeekCalculator.dateFor(3, 1, firstMonday))
        assertEquals(LocalDate.of(2026, 9, 16), WeekCalculator.dateFor(3, 2, firstMonday))
    }

    @Test
    fun sundayWeekStartChangesWeekBoundary() {
        assertEquals(LocalDate.of(2026, 9, 6), WeekCalculator.weekStartOf(firstMonday, 7))
        assertEquals(1, WeekCalculator.weekForDate(LocalDate.of(2026, 9, 6), firstMonday, 7))
        assertEquals(1, WeekCalculator.weekForDate(LocalDate.of(2026, 9, 12), firstMonday, 7))
        assertEquals(2, WeekCalculator.weekForDate(LocalDate.of(2026, 9, 13), firstMonday, 7))
        assertEquals(listOf(7, 1, 2, 3, 4, 5, 6), WeekCalculator.orderedDays(7))
        assertEquals(listOf(3, 4, 5, 6, 7, 1, 2), WeekCalculator.orderedDays(3))
        assertEquals(LocalDate.of(2026, 9, 6), WeekCalculator.dateFor(7, 1, firstMonday, 7))
    }

    @Test
    fun weekDatesAreSevenConsecutiveDays() {
        val dates = WeekCalculator.weekDates(2, firstMonday)
        assertEquals(7, dates.size)
        assertEquals(LocalDate.of(2026, 9, 14), dates.first())
        assertEquals(LocalDate.of(2026, 9, 20), dates.last())
    }
}
