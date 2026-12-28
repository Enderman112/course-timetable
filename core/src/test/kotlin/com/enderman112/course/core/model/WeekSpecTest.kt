package com.enderman112.course.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WeekSpecTest {
    @Test
    fun parsesMultipleRangesAndEvenParity() {
        val spec = WeekSpec.parse("1-8,10-16双")
        assertTrue(spec.contains(1))
        assertTrue(spec.contains(8))
        assertFalse(spec.contains(9))
        assertTrue(spec.contains(10))
        assertFalse(spec.contains(11))
        assertTrue(spec.contains(12))
        assertFalse(spec.contains(15))
        assertTrue(spec.contains(16))
        assertEquals("1-8,10-16双", spec.canonical())
    }

    @Test
    fun parsesOddParityAndMixedSuffixes() {
        val spec = WeekSpec.parse("1-3周(单),4-6周")
        assertEquals("1-3单,4-6", spec.canonical())
        assertEquals(listOf(1, 3, 4, 5, 6), spec.weeks())
        assertFalse(spec.contains(2))
        assertTrue(spec.contains(4))
    }

    @Test
    fun parsesSingleWeekAndSectionPrefix() {
        assertEquals("10", WeekSpec.parse("第10周").canonical())
        assertEquals("1-15单", WeekSpec.parse("(1-2节)1-15周(单)").canonical())
        assertEquals(listOf(3), WeekSpec.parse("3单").weeks())
        assertFalse(WeekSpec.parse("3单").contains(1))
    }

    @Test
    fun acceptsChineseSeparatorsAndFullWidthPunctuation() {
        val spec = WeekSpec.parse("1-8，10-12、14-16双")
        assertEquals("1-8,10-12,14-16双", spec.canonical())
        assertTrue(spec.contains(14))
        assertTrue(spec.contains(16))
    }

    @Test
    fun computesOverlap() {
        val first = WeekSpec.parse("1-3单")
        val second = WeekSpec.parse("1-6")
        assertEquals(listOf(1, 3), first.overlap(second))
        assertEquals(emptyList(), WeekSpec.parse("1-3单").overlap(WeekSpec.parse("2-4双")))
    }

    @Test
    fun rejectsInvalidExpressions() {
        assertFailsWith<IllegalArgumentException> { WeekSpec.parse("") }
        assertFailsWith<IllegalArgumentException> { WeekSpec.parse("0-3") }
        assertFailsWith<IllegalArgumentException> { WeekSpec.parse("8-2") }
        assertFailsWith<IllegalArgumentException> { WeekSpec.parse("1-3单双") }
        assertFailsWith<IllegalArgumentException> { WeekSpec.parse("第一周") }
        assertFailsWith<IllegalArgumentException> { WeekSpec.parse("1-") }
    }
}
