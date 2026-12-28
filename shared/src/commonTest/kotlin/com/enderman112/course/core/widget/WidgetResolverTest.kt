package com.enderman112.course.core.widget

import com.enderman112.course.core.data.CourseBackupCodec
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.defaultPeriods
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetResolverTest {
    private val firstMonday = "2026-09-07"
    private val math = Course(
        id = 1, name = "高等数学", dayOfWeek = 1, startPeriod = 1, endPeriod = 1,
        weeks = "1-16", teacher = "张老师", room = "A101",
    )
    private val english = Course(
        id = 2, name = "大学英语", dayOfWeek = 1, startPeriod = 2, endPeriod = 2, weeks = "1-16",
    )
    private val evenOnly = Course(
        id = 3, name = "双周实验", dayOfWeek = 1, startPeriod = 3, endPeriod = 3, weeks = "1-16双",
    )
    private val snapshot = WidgetSnapshot(
        semesterName = "测试学期", firstWeekStart = firstMonday, weekStart = 1,
        periods = defaultPeriods(), courses = listOf(math, english, evenOnly), savedAtEpochMs = 12345L,
    )
    private fun at(day: Int, hour: Int, minute: Int = 0, week: Int = 1): LocalDateTime =
        LocalDate(2026, 9, 7).plus((week - 1) * 7 + day - 1, DateTimeUnit.DAY).atTime(hour, minute)

    private fun dateTime(year: Int, month: Int, day: Int, hour: Int, minute: Int): LocalDateTime =
        LocalDate(year, month, day).atTime(hour, minute)

    @Test
    fun showsCurrentAndNextDuringClass() {
        val state = ScheduleResolver.resolve(snapshot, at(1, 8, 10))
        assertEquals(listOf("高等数学"), state.current.map { it.course.name })
        assertEquals(listOf("大学英语"), state.next?.map { it.course.name })
        assertEquals(1, state.week)
        assertEquals(dateTime(2026, 9, 7, 8, 45), ScheduleResolver.nextUpdateAt(snapshot, at(1, 8, 10)))
    }

    @Test
    fun betweenClassesShowsOnlyNext() {
        val state = ScheduleResolver.resolve(snapshot, at(1, 8, 50))
        assertTrue(state.current.isEmpty())
        assertEquals(listOf("大学英语"), state.next?.map { it.course.name })
        assertEquals(dateTime(2026, 9, 7, 8, 55), ScheduleResolver.nextUpdateAt(snapshot, at(1, 8, 50)))
    }

    @Test
    fun afterEveningClassesShowsNextWeeksClassAndRefreshesAtMidnight() {
        val state = ScheduleResolver.resolve(snapshot, at(1, 23, 0))
        assertTrue(state.current.isEmpty())
        assertEquals("高等数学", state.next?.firstOrNull()?.course?.name)
        assertEquals(dateTime(2026, 9, 14, 8, 0), state.next?.firstOrNull()?.start)
        assertEquals(dateTime(2026, 9, 8, 0, 0), ScheduleResolver.nextUpdateAt(snapshot, at(1, 23, 0)))
    }

    @Test
    fun oddWeekSkipsEvenOnlyCourseAndEvenWeekShowsIt() {
        val oddState = ScheduleResolver.resolve(snapshot, at(1, 10, 20, week = 1))
        assertTrue(oddState.current.isEmpty())
        assertEquals("高等数学", oddState.next?.firstOrNull()?.course?.name)
        assertEquals(2, oddState.next?.firstOrNull()?.week)
        val evenState = ScheduleResolver.resolve(snapshot, at(1, 10, 20, week = 2))
        assertEquals(listOf("双周实验"), evenState.current.map { it.course.name })
        assertEquals(2, evenState.week)
    }

    @Test
    fun beforeSchoolFirstTransitionIsFirstClassStart() {
        assertEquals(dateTime(2026, 9, 7, 8, 0), ScheduleResolver.nextUpdateAt(snapshot, at(1, 7, 0)))
        val state = ScheduleResolver.resolve(snapshot, at(1, 7, 0))
        assertEquals(listOf("高等数学"), state.next?.map { it.course.name })
    }

    @Test
    fun usesLastPeriodEndTimeAsNextTransition() {
        val state = ScheduleResolver.resolve(snapshot, at(1, 10, 35, week = 2))
        assertEquals(listOf("双周实验"), state.current.map { it.course.name })
        assertEquals(dateTime(2026, 9, 14, 10, 45), ScheduleResolver.nextUpdateAt(snapshot, at(1, 10, 35, week = 2)))
    }

    @Test
    fun resolvesMultipleCoursesInSameSlotWithStableOrder() {
        val sameSlot = snapshot.copy(courses = listOf(math, math.copy(id = 4, name = "安全工程"), english))
        val state = ScheduleResolver.resolve(sameSlot, at(1, 8, 10))
        assertEquals(listOf("安全工程", "高等数学"), state.current.map { it.course.name })
        assertEquals(1, state.next?.size ?: 0)
    }

    @Test
    fun snapshotRoundTripKeepsDataAndRejectsCorruption() {
        val encoded = WidgetSnapshotCodec.encode(snapshot)
        val decoded = WidgetSnapshotCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(snapshot, decoded)
        assertEquals("高等数学", ScheduleResolver.resolve(decoded, at(1, 8, 10)).current.first().course.name)
        assertNull(WidgetSnapshotCodec.decode("not-json"))
        assertNull(WidgetSnapshotCodec.decode(encoded.replace("\"schemaVersion\":1", "\"schemaVersion\":99")))
        assertNull(WidgetSnapshotCodec.decode(null))
    }

    @Test
    fun backupRoundTripContainsOnlyCourses() {
        val json = CourseBackupCodec.encode(listOf(math, english), exportedAtEpochMs = 999L)
        val decoded = CourseBackupCodec.decode(json)
        assertEquals(2, decoded.size)
        assertEquals(math, decoded[0])
        assertTrue(json.contains("schemaVersion"))
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            CourseBackupCodec.decode(json.replace("\"schemaVersion\":1", "\"schemaVersion\":2"))
        }
    }
}
