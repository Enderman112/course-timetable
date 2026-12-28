package com.enderman112.course.core.domain

import com.enderman112.course.core.model.Course
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConflictDetectorTest {
    private fun course(
        id: Long = 0,
        name: String = "高等数学",
        day: Int = 1,
        start: Int = 1,
        end: Int = 2,
        weeks: String = "1-16",
    ) = Course(id = id, name = name, dayOfWeek = day, startPeriod = start, endPeriod = end, weeks = weeks)

    @Test
    fun detectsPeriodOverlapAndReturnsExactWeeks() {
        val candidate = course(weeks = "1-8,10-16双")
        val existing = course(id = 7, name = "大学英语", start = 2, end = 3, weeks = "1-16")
        val conflicts = ConflictDetector.detect(candidate, listOf(existing))
        assertEquals(1, conflicts.size)
        assertEquals(7, conflicts.first().otherCourseId)
        assertEquals(2, conflicts.first().overlapStartPeriod)
        assertEquals(2, conflicts.first().overlapEndPeriod)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 14, 16), conflicts.first().overlapWeeks)
    }

    @Test
    fun ignoresDifferentDayDifferentWeeksOrAdjacentPeriods() {
        val candidate = course(weeks = "1-8")
        assertTrue(ConflictDetector.detect(candidate, listOf(course(id = 1, day = 2))).isEmpty())
        assertTrue(ConflictDetector.detect(candidate, listOf(course(id = 1, weeks = "9-16"))).isEmpty())
        assertTrue(ConflictDetector.detect(candidate, listOf(course(id = 1, start = 3, end = 4))).isEmpty())
    }

    @Test
    fun sameCourseNameIsStillConflict() {
        val conflicts = ConflictDetector.detect(course(), listOf(course(id = 1, name = "高等数学")))
        assertEquals(1, conflicts.size)
        assertNotNull(ConflictDetector.detectPair(course(), course()))
    }

    @Test
    fun excludesItselfWhenEditing() {
        val candidate = course(id = 5)
        val conflicts = ConflictDetector.detect(candidate, listOf(course(id = 5), course(id = 6)))
        assertEquals(1, conflicts.size)
        assertEquals(6, conflicts.single().otherCourseId)
    }

    @Test
    fun multipleCoursesInOneSlotAreDetectedPairwise() {
        val a = course(name = "A")
        val b = course(name = "B")
        val c = course(name = "C")
        assertNotNull(ConflictDetector.detectPair(a, b))
        assertNotNull(ConflictDetector.detectPair(b, c))
        assertNull(ConflictDetector.detectPair(course(day = 1), course(day = 3)))
    }
}
