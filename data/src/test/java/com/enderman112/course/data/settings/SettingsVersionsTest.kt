package com.enderman112.course.data.settings

import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.defaultPeriods
import com.enderman112.course.core.settings.AppSettings
import com.enderman112.course.core.settings.SettingsVersions
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SettingsVersionsTest {
    private val monday = LocalDate.of(2026, 9, 7)

    @Test
    fun `timetable profiles keep independent settings and switch active id`() {
        val original = AppSettings()
        val created = SettingsVersions.createTimetable(
            current = original,
            id = 101L,
            name = "  大二上  ",
            semesterName = " 2027 春 ",
            firstWeekStart = LocalDate.of(2027, 2, 22),
            weekStart = 7,
            activate = false,
        )
        assertEquals(original.activeTimetableId, created.activeTimetableId)
        assertEquals("大二上", created.timetableVersions.last().name)
        assertEquals("2027-02-22", created.timetableVersions.last().firstWeekStart)
        assertEquals(7, created.timetableVersions.last().weekStart)

        val switched = SettingsVersions.switchTimetable(created, 101L)
        assertEquals(101L, switched.activeTimetableId)
        assertEquals("2027 春", switched.semesterName)

        val edited = SettingsVersions.updateTimetable(
            current = switched,
            id = 101L,
            name = "大二下",
            semesterName = "2027 秋",
            firstWeekStart = LocalDate.of(2027, 9, 6),
            weekStart = 1,
        )
        assertEquals("大二下", edited.activeTimetable.name)
        assertEquals(original.activeTimetable.semesterName, edited.timetableVersions.first().semesterName)
        assertEquals("2026-09-07", edited.timetableVersions.first().firstWeekStart)
    }

    @Test
    fun `deleting active timetable selects adjacent version`() {
        var state = SettingsVersions.createTimetable(AppSettings(), 101L, "A", "春", monday, 1, activate = false)
        state = SettingsVersions.createTimetable(state, 102L, "B", "夏", monday, 1, activate = true)
        state = SettingsVersions.createTimetable(state, 103L, "C", "秋", monday, 1, activate = false)

        assertEquals(103L, SettingsVersions.activeTimetableIdAfterDelete(state, 102L))
        assertEquals(102L, SettingsVersions.activeTimetableIdAfterDelete(state, 103L))

        val deleted = SettingsVersions.deleteTimetable(state, 102L)
        assertEquals(listOf(1L, 101L, 103L), deleted.timetableVersions.map { it.id })
        assertEquals(103L, deleted.activeTimetableId)
        assertEquals("秋", deleted.semesterName)
    }

    @Test
    fun `cannot delete the only timetable`() {
        val error = assertFailsWith<IllegalArgumentException> {
            SettingsVersions.deleteTimetable(AppSettings(), 1L)
        }
        assertTrue(error.message!!.contains("至少保留"))
    }

    @Test
    fun `period schedules normalize numbering and switch without touching the other schedule`() {
        val custom = listOf(
            PeriodTime(7, 8 * 60, 8 * 60 + 40),
            PeriodTime(9, 8 * 60 + 50, 9 * 60 + 30),
        )
        val created = SettingsVersions.createPeriodSchedule(
            current = AppSettings(),
            id = 201L,
            name = " 短课 ",
            periods = custom,
            activate = false,
        )
        val schedule = created.periodSchedules.last()
        assertEquals("短课", schedule.name)
        assertEquals(listOf(1, 2), schedule.periods.map { it.period })
        assertEquals(listOf(480, 530), schedule.periods.map { it.startMinute })

        val switched = SettingsVersions.switchPeriodSchedule(created, 201L)
        assertEquals(201L, switched.activePeriodScheduleId)
        assertEquals(2, switched.periods.size)
        assertEquals(defaultPeriods(), switched.periodSchedules.first().periods)

        val updated = SettingsVersions.updatePeriodSchedule(switched, 201L, "短课", custom.take(1))
        assertEquals(1, updated.periods.size)
        assertEquals(12, updated.periodSchedules.first().periods.size)
    }

    @Test
    fun `deleting active period schedule uses the provided replacement`() {
        var state = SettingsVersions.createPeriodSchedule(AppSettings(), 201L, "A", defaultPeriods(), activate = false)
        state = SettingsVersions.createPeriodSchedule(
            state,
            202L,
            "B",
            listOf(PeriodTime(1, 480, 525), PeriodTime(2, 540, 585)),
            activate = true,
        )
        state = SettingsVersions.createPeriodSchedule(state, 203L, "C", defaultPeriods(), activate = false)

        val deleted = SettingsVersions.deletePeriodSchedule(state, 202L, replacementId = 203L)
        assertEquals(203L, deleted.activePeriodScheduleId)
        assertEquals(listOf(1L, 201L, 203L), deleted.periodSchedules.map { it.id })

        val inactiveDeleted = SettingsVersions.deletePeriodSchedule(deleted, 201L)
        assertEquals(203L, inactiveDeleted.activePeriodScheduleId)
        assertEquals(listOf(1L, 203L), inactiveDeleted.periodSchedules.map { it.id })
    }

    @Test
    fun `invalid periods and duplicate target ids are rejected`() {
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.normalizePeriods(emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.normalizePeriods(listOf(PeriodTime(1, 600, 500)))
        }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.createTimetable(AppSettings(), 1L, "重复", "学期", monday, 1)
        }
        assertFailsWith<IllegalArgumentException> {
            SettingsVersions.createPeriodSchedule(AppSettings(), 1L, "重复", defaultPeriods())
        }
    }

    @Test
    fun `app settings with multiple versions round trip through json`() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val state = SettingsVersions.createPeriodSchedule(
            current = SettingsVersions.createTimetable(
                AppSettings(),
                id = 101L,
                name = "第二版",
                semesterName = "2027 春",
                firstWeekStart = LocalDate.of(2027, 2, 22),
                weekStart = 2,
            ),
            id = 201L,
            name = "短课",
            periods = listOf(PeriodTime(1, 480, 525)),
        )
        val decoded = json.decodeFromString<AppSettings>(json.encodeToString(state))
        assertEquals(state, decoded)
        assertEquals(101L, decoded.activeTimetableId)
        assertEquals(201L, decoded.activePeriodScheduleId)
    }
}
