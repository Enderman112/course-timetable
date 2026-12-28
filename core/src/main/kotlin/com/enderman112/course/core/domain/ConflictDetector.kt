package com.enderman112.course.core.domain

import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.WeekSpec

data class ScheduleConflict(
    val otherCourseId: Long,
    val otherCourseName: String,
    val dayOfWeek: Int,
    val overlapStartPeriod: Int,
    val overlapEndPeriod: Int,
    val overlapWeeks: List<Int>,
)

object ConflictDetector {
    fun detect(candidate: Course, existing: List<Course>): List<ScheduleConflict> =
        existing.asSequence()
            .filter { candidate.id == 0L || it.id != candidate.id }
            .mapNotNull { detectPair(candidate, it) }
            .toList()

    fun detectPair(first: Course, second: Course): ScheduleConflict? {
        if (first.dayOfWeek != second.dayOfWeek) return null
        val start = maxOf(first.startPeriod, second.startPeriod)
        val end = minOf(first.endPeriod, second.endPeriod)
        if (start > end) return null
        val firstWeeks = runCatching { WeekSpec.parse(first.weeks).weeks() }.getOrNull() ?: return null
        val secondWeeks = runCatching { WeekSpec.parse(second.weeks).weeks() }.getOrNull() ?: return null
        val overlap = firstWeeks.intersect(secondWeeks.toSet()).sorted()
        if (overlap.isEmpty()) return null
        return ScheduleConflict(
            otherCourseId = second.id,
            otherCourseName = second.name,
            dayOfWeek = first.dayOfWeek,
            overlapStartPeriod = start,
            overlapEndPeriod = end,
            overlapWeeks = overlap,
        )
    }
}
