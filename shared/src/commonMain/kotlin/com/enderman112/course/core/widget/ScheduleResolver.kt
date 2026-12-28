package com.enderman112.course.core.widget

import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.WeekCalculator
import com.enderman112.course.core.model.WeekSpec
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus

data class ScheduledClass(
    val course: Course,
    val date: LocalDate,
    val week: Int,
    val start: LocalDateTime,
    val end: LocalDateTime,
)

data class WidgetScheduleState(
    val current: List<ScheduledClass>,
    val next: List<ScheduledClass>?,
    val week: Int?,
)

/**
 * Pure local resolver used by the home-screen widget. It never touches the network.
 */
object ScheduleResolver {
    fun resolve(snapshot: WidgetSnapshot, now: LocalDateTime): WidgetScheduleState {
        val sessions = sessions(snapshot, now.date)
        val current = sessions
            .filter { now >= it.start && now < it.end }
            .sortedWith(compareBy({ it.start }, { it.course.name }))
        val future = sessions.filter { it.start > now }.sortedWith(compareBy({ it.start }, { it.course.name }))
        val next = future.firstOrNull()?.let { earliest ->
            future.takeWhile { it.start == earliest.start }
        }
        val week = runCatching {
            WeekCalculator.weekForDate(now.date, LocalDate.parse(snapshot.firstWeekStart), snapshot.weekStart)
        }.getOrNull()?.takeIf { it in 1..60 }
        return WidgetScheduleState(current = current, next = next, week = week)
    }

    /**
     * Returns the next instant when the widget's visible state can change:
     * a class starts/ends, or the local day rolls over.
     */
    fun nextUpdateAt(snapshot: WidgetSnapshot, now: LocalDateTime): LocalDateTime? {
        val transitions = sessions(snapshot, now.date, daysAhead = 7)
            .flatMap { listOf(it.start, it.end) }
            .filter { it > now }
        val midnight = now.date.plus(1, DateTimeUnit.DAY).atTime(0, 0)
        return (transitions + midnight).minOrNull()
    }

    private fun sessions(snapshot: WidgetSnapshot, today: LocalDate, daysAhead: Int = 8): List<ScheduledClass> {
        val firstWeekStart: LocalDate = runCatching { LocalDate.parse(snapshot.firstWeekStart) }
            .getOrNull() ?: return emptyList()
        val periods = snapshot.periods.associateBy { it.period }
        val result = mutableListOf<ScheduledClass>()
        for (offset in 0..daysAhead) {
            val date = today.plus(offset, DateTimeUnit.DAY)
            val week = WeekCalculator.weekForDate(date, firstWeekStart, snapshot.weekStart)
            if (week !in 1..60) continue
            val day = date.dayOfWeek.isoDayNumber
            for (course in snapshot.courses) {
                if (course.dayOfWeek != day) continue
                val parsed = runCatching { WeekSpec.parse(course.weeks) }.getOrNull() ?: continue
                if (!parsed.contains(week)) continue
                val startPeriod = periods[course.startPeriod] ?: continue
                val endPeriod = periods[course.endPeriod] ?: continue
                if (!startPeriod.valid() || !endPeriod.valid()) continue
                val start = LocalDateTime(
                    date,
                    LocalTime(startPeriod.startMinute / 60, startPeriod.startMinute % 60),
                )
                val end = LocalDateTime(
                    date,
                    LocalTime(endPeriod.endMinute / 60, endPeriod.endMinute % 60),
                )
                if (end <= start) continue
                result += ScheduledClass(course, date, week, start, end)
            }
        }
        return result
    }
}
