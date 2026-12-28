package com.enderman112.course.data.db

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.ScheduleType
import com.enderman112.course.core.settings.DefaultTimetableId

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "1") val timetableId: Long = DefaultTimetableId,
    val name: String,
    val teacher: String,
    val room: String,
    val note: String,
    val colorArgb: Long,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: String,
    val scheduleType: String,
    val originCourseId: Long?,
    val originWeek: Int?,
    val originDayOfWeek: Int?,
    val originStartPeriod: Int?,
    val originEndPeriod: Int?,
)

fun CourseEntity.toDomain(): Course = Course(
    id = id,
    name = name,
    teacher = teacher,
    room = room,
    note = note,
    colorArgb = colorArgb,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    weeks = weeks,
    scheduleType = runCatching { ScheduleType.valueOf(scheduleType) }.getOrDefault(ScheduleType.REGULAR),
    originCourseId = originCourseId,
    originWeek = originWeek,
    originDayOfWeek = originDayOfWeek,
    originStartPeriod = originStartPeriod,
    originEndPeriod = originEndPeriod,
)

fun Course.toEntity(): CourseEntity = CourseEntity(
    id = id,
    name = name,
    teacher = teacher,
    room = room,
    note = note,
    colorArgb = colorArgb,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    weeks = weeks,
    scheduleType = scheduleType.name,
    originCourseId = originCourseId,
    originWeek = originWeek,
    originDayOfWeek = originDayOfWeek,
    originStartPeriod = originStartPeriod,
    originEndPeriod = originEndPeriod,
)
