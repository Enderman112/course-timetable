package com.enderman112.course.core.widget

import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.WeekCalculator
import com.enderman112.course.core.model.WeekSpec
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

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
        val sessions = sessions(snapshot, now.toLocalDate())
        val current = sessions
            .filter { !now.isBefore(it.start) && now.isBefore(it.end) }
            .sortedWith(compareBy({ it.start }, { it.course.name }))
        val future = sessions.filter { it.start.isAfter(now) }.sortedWith(compareBy({ it.start }, { it.course.name }))
        val next = future.firstOrNull()?.let { earliest ->
            future.takeWhile { it.start == earliest.start }
        }
        val week = runCatching {
            WeekCalculator.weekForDate(now.toLocalDate(), LocalDate.parse(snapshot.firstWeekStart), snapshot.weekStart)
        }.getOrNull()?.takeIf { it in 1..60 }
        return WidgetScheduleState(current = current, next = next, week = week)
    }

    /**
     * Returns the next instant when the widget's visible state can change:
     * a class starts/ends, or the local day rolls over.
     */
    fun nextUpdateAt(snapshot: WidgetSnapshot, now: LocalDateTime): LocalDateTime? {
        val transitions = sessions(snapshot, now.toLocalDate(), daysAhead = 7)
            .flatMap { listOf(it.start, it.end) }
            .filter { it.isAfter(now) }
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
        return (transitions + midnight).minOrNull()
    }

    private fun sessions(snapshot: WidgetSnapshot, today: LocalDate, daysAhead: Int = 8): List<ScheduledClass> {
        val firstWeekStart: LocalDate = try {
            LocalDate.parse(snapshot.firstWeekStart)
        } catch (_: DateTimeParseException) {
            return emptyList()
        }
        val periods = snapshot.periods.associateBy { it.period }
        val result = mutableListOf<ScheduledClass>()
        for (offset in 0..daysAhead) {
            val date = today.plusDays(offset.toLong())
            val week = WeekCalculator.weekForDate(date, firstWeekStart, snapshot.weekStart)
            if (week !in 1..60) continue
            val day = date.dayOfWeek.value
            for (course in snapshot.courses) {
                if (course.dayOfWeek != day) continue
                val parsed = runCatching { WeekSpec.parse(course.weeks) }.getOrNull() ?: continue
                if (!parsed.contains(week)) continue
                val startPeriod = periods[course.startPeriod] ?: continue
                val endPeriod = periods[course.endPeriod] ?: continue
                if (!startPeriod.valid() || !endPeriod.valid()) continue
                val start = date.atStartOfDay().plusMinutes(startPeriod.startMinute.toLong())
                val end = date.atStartOfDay().plusMinutes(endPeriod.endMinute.toLong())
                if (!end.isAfter(start)) continue
                result += ScheduledClass(course, date, week, start, end)
            }
        }
        return result
    }
}
