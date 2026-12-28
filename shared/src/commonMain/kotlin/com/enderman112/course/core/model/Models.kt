package com.enderman112.course.core.model

import kotlinx.serialization.Serializable
import kotlinx.datetime.LocalTime

@Serializable
enum class ScheduleType { REGULAR, RESCHEDULED, MAKEUP }

@Serializable
data class Course(
    val id: Long = 0,
    val name: String = "",
    val teacher: String = "",
    val room: String = "",
    val note: String = "",
    val colorArgb: Long = CoursePalette.first(),
    val dayOfWeek: Int = 1,
    val startPeriod: Int = 1,
    val endPeriod: Int = 1,
    val weeks: String = "1-16",
    val scheduleType: ScheduleType = ScheduleType.REGULAR,
    val originCourseId: Long? = null,
    val originWeek: Int? = null,
    val originDayOfWeek: Int? = null,
    val originStartPeriod: Int? = null,
    val originEndPeriod: Int? = null,
)

@Serializable
data class PeriodTime(
    val period: Int,
    val startMinute: Int,
    val endMinute: Int,
) {
    val start: LocalTime
        get() = startMinute.coerceIn(0, 86399).let { LocalTime(it / 60, it % 60) }
    val end: LocalTime
        get() = endMinute.coerceIn(0, 86399).let { LocalTime(it / 60, it % 60) }

    fun label(): String = "${twoDigits(startMinute / 60)}:${twoDigits(startMinute % 60)}-" +
        "${twoDigits(endMinute / 60)}:${twoDigits(endMinute % 60)}"

    private fun twoDigits(value: Int): String = if (value < 10) "0$value" else value.toString()

    fun valid(): Boolean = period > 0 && startMinute in 0..86399 && endMinute in 0..86399 && endMinute > startMinute
}

val CoursePalette: List<Long> = listOf(
    0xFF4F7CAC,
    0xFFD17A5E,
    0xFF5F9E74,
    0xFF8B6FA8,
    0xFFC49A3A,
    0xFF4E9AA5,
    0xFFB8647A,
    0xFF7A8F49,
)

val DefaultPeriods: List<PeriodTime> = listOf(
    PeriodTime(1, 480, 525),
    PeriodTime(2, 535, 580),
    PeriodTime(3, 600, 645),
    PeriodTime(4, 655, 700),
    PeriodTime(5, 810, 855),
    PeriodTime(6, 865, 910),
    PeriodTime(7, 925, 970),
    PeriodTime(8, 980, 1025),
    PeriodTime(9, 1110, 1155),
    PeriodTime(10, 1165, 1210),
    PeriodTime(11, 1220, 1265),
    PeriodTime(12, 1275, 1320),
)

fun defaultPeriods(): List<PeriodTime> = DefaultPeriods

fun weekdayLabel(isoDay: Int): String = when (isoDay) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    7 -> "周日"
    else -> "未知"
}
