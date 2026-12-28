package com.enderman112.course.core.settings

import com.enderman112.course.core.model.defaultPeriods
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsVersionsTest {
    @Test
    fun defaultSettingsExposeDefaultVersions() {
        val settings = AppSettings()

        assertEquals(1, settings.timetableVersions.size)
        assertEquals(1, settings.periodSchedules.size)
        assertEquals(DefaultTimetableId, settings.activeTimetableId)
        assertEquals(DefaultPeriodScheduleId, settings.activePeriodScheduleId)
        assertEquals(DefaultSemesterName, settings.semesterName)
        assertEquals(DefaultFirstWeekStart, settings.firstWeekStart)
        assertEquals(1, settings.weekStart)
        assertEquals(12, settings.periods.size)
        assertTrue(settings.periods.all { it.valid() })
    }

    @Test
    fun uniqueNameAddsIncrementingSuffix() {
        assertEquals("新课表", SettingsVersions.uniqueName(" 新课表 ", emptyList()))
        assertEquals("新课表 2", SettingsVersions.uniqueName("新课表", listOf("新课表")))
        assertEquals("新课表 3", SettingsVersions.uniqueName("新课表", listOf("新课表", "新课表 2")))
        assertEquals("未命名", SettingsVersions.uniqueName("   ", emptyList()))
    }

    @Test
    fun dateNormalizationAcceptsFullWidthSeparators() {
        assertEquals("2027-02-22", normalizeDateInput(" 2027－02－22 "))
        assertEquals("2027-02-22", normalizeDateInput("2027—02—22"))
        assertEquals(LocalDate.of(2027, 2, 22), parseTimetableDate("2027–02–22"))
        assertNull(parseTimetableDate("2027-13-40"))
        assertNull(parseTimetableDate("not a date"))
    }

    @Test
    fun normalizePeriodsRenumbersAndRejectsInvalidPeriods() {
        val input = defaultPeriods().take(3).map { it.copy(period = 99) }
        val normalized = SettingsVersions.normalizePeriods(input)

        assertEquals(listOf(1, 2, 3), normalized.map { it.period })
        assertEquals(input.map { it.startMinute }, normalized.map { it.startMinute })
        assertFailsWith<IllegalArgumentException> { SettingsVersions.normalizePeriods(emptyList()) }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.normalizePeriods(listOf(input.first().copy(startMinute = 600, endMinute = 600)))
        }
    }

    @Test
    fun timetableVersionsCanBeCreatedEditedSwitchedAndDeleted() {
        val base = AppSettings()
        val created = SettingsVersions.createTimetable(
            current = base,
            id = 10L,
            name = " Evening Plan ",
            semesterName = " 2027 Spring ",
            firstWeekStart = LocalDate.of(2027, 2, 22),
            weekStart = 7,
            activate = false,
            schoolName = " 湖州师范大学 ",
        )

        assertEquals(listOf(1L, 10L), created.timetableVersions.map { it.id })
        assertEquals(1L, created.activeTimetableId)
        val plan = created.timetableVersions.last()
        assertEquals("Evening Plan", plan.name)
        assertEquals("湖州师范大学", plan.schoolName)
        assertEquals("2027 Spring", plan.semesterName)
        assertEquals(LocalDate.of(2027, 2, 22), plan.firstWeekStartDate)
        assertEquals(7, plan.weekStart)
        assertTrue(plan.valid())
        assertFalse(base.timetableVersions.any { it.id == 10L })

        val switched = SettingsVersions.switchTimetable(created, 10L)
        assertEquals("Evening Plan", switched.activeTimetable.name)
        assertEquals("2027 Spring", switched.semesterName)
        assertEquals(LocalDate.of(2027, 2, 22), switched.firstWeekStart)
        assertEquals(7, switched.weekStart)

        val edited = SettingsVersions.updateTimetable(
            current = switched,
            id = 10L,
            name = "Night Plan",
            semesterName = "2027 Autumn",
            firstWeekStart = LocalDate.of(2027, 9, 6),
            weekStart = 1,
            schoolName = "自定义学校",
        )
        assertEquals("Night Plan", edited.activeTimetable.name)
        assertEquals("自定义学校", edited.activeTimetable.schoolName)
        assertEquals("2027 Autumn", edited.semesterName)
        assertEquals(LocalDate.of(2027, 9, 6), edited.firstWeekStart)
        assertEquals(1, edited.weekStart)
        assertEquals("Evening Plan", created.timetableVersions.last().name)
        assertEquals("湖州师范大学", created.timetableVersions.last().schoolName)

        val renamedWithoutSchoolName = SettingsVersions.updateTimetable(
            current = edited,
            id = 10L,
            name = "Night Plan 2",
            semesterName = "2027 Autumn",
            firstWeekStart = LocalDate.of(2027, 9, 6),
            weekStart = 1,
        )
        assertEquals("Night Plan 2", renamedWithoutSchoolName.activeTimetable.name)
        assertEquals("自定义学校", renamedWithoutSchoolName.activeTimetable.schoolName)

        val clearedSchoolName = SettingsVersions.updateTimetable(
            current = renamedWithoutSchoolName,
            id = 10L,
            name = "Night Plan 2",
            semesterName = "2027 Autumn",
            firstWeekStart = LocalDate.of(2027, 9, 6),
            weekStart = 1,
            schoolName = "   ",
        )
        assertEquals("", clearedSchoolName.activeTimetable.schoolName)

        val withThird = SettingsVersions.createTimetable(
            current = edited,
            id = 11L,
            name = "Weekend",
            semesterName = "2027 Autumn",
            firstWeekStart = LocalDate.of(2027, 9, 6),
            weekStart = 1,
        )
        assertEquals(11L, withThird.activeTimetableId)
        val deletedThird = SettingsVersions.deleteTimetable(withThird, 11L)
        assertEquals(listOf(1L, 10L), deletedThird.timetableVersions.map { it.id })
        assertEquals(10L, deletedThird.activeTimetableId)

        val onlyOne = SettingsVersions.deleteTimetable(
            SettingsVersions.switchTimetable(deletedThird, 1L),
            10L,
        )
        assertEquals(1L, onlyOne.activeTimetableId)
        assertFailsWith<IllegalArgumentException> { SettingsVersions.deleteTimetable(onlyOne, 1L) }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.createTimetable(
                current = base,
                id = 1L,
                name = "Duplicate",
                semesterName = "x",
                firstWeekStart = LocalDate.of(2027, 2, 22),
                weekStart = 1,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.updateTimetable(
                current = base,
                id = 999L,
                name = "Missing",
                semesterName = "x",
                firstWeekStart = LocalDate.of(2027, 2, 22),
                weekStart = 1,
            )
        }
    }

    @Test
    fun periodSchedulesAreIndependentAndDeleteRequiresWorkingReplacement() {
        val base = AppSettings()
        val winterPeriods = defaultPeriods().take(10).mapIndexed { index, period ->
            period.copy(
                period = index + 10,
                startMinute = period.startMinute + 60,
                endMinute = period.endMinute + 60,
            )
        }
        val created = SettingsVersions.createPeriodSchedule(
            current = base,
            id = 20L,
            name = " Winter ",
            periods = winterPeriods,
            activate = false,
        )

        assertEquals(1L, created.activePeriodScheduleId)
        assertEquals(12, created.periods.size)
        val winter = created.periodSchedules.last()
        assertEquals("Winter", winter.name)
        assertEquals(10, winter.periods.size)
        assertEquals((1..10).toList(), winter.periods.map { it.period })
        assertEquals(winterPeriods.first().startMinute, winter.periods.first().startMinute)

        val switched = SettingsVersions.switchPeriodSchedule(created, 20L)
        assertEquals(20L, switched.activePeriodScheduleId)
        assertEquals(10, switched.periods.size)
        assertEquals(winterPeriods.first().startMinute, switched.periods.first().startMinute)
        assertEquals(12, switched.periodSchedules.first().periods.size)

        val edited = SettingsVersions.updatePeriodSchedule(
            current = switched,
            id = 20L,
            name = "Winter 2027",
            periods = defaultPeriods(),
        )
        assertEquals("Winter 2027", edited.activePeriodSchedule.name)
        assertEquals(12, edited.periods.size)
        assertNotEquals(
            winterPeriods.first().startMinute,
            edited.periodSchedules.first().periods.first().startMinute,
        )

        val replacement = SettingsVersions.deletePeriodSchedule(edited, 20L)
        assertEquals(1L, replacement.activePeriodScheduleId)
        assertEquals(listOf(1L), replacement.periodSchedules.map { it.id })
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.deletePeriodSchedule(replacement, 1L)
        }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.createPeriodSchedule(base, 1L, "Duplicate id", defaultPeriods())
        }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.updatePeriodSchedule(base, 999L, "Missing", defaultPeriods())
        }
    }
}
