package com.enderman112.course.util

import kotlinx.datetime.LocalDate as KLocalDate
import kotlinx.datetime.LocalDateTime as KLocalDateTime
import kotlinx.datetime.LocalTime as KLocalTime
import kotlinx.datetime.number

/**
 * Android UI/widget layers still use java.time formatters, while the shared KMP layer exposes
 * kotlinx-datetime types. Keep the conversion at that boundary in one place.
 */
fun KLocalDate.toJavaLocalDate(): java.time.LocalDate =
    java.time.LocalDate.of(year, month.number, day)

fun java.time.LocalDate.toKLocalDate(): KLocalDate =
    KLocalDate(year, monthValue, dayOfMonth)

fun KLocalTime.toJavaLocalTime(): java.time.LocalTime =
    java.time.LocalTime.of(hour, minute, second, nanosecond)

fun KLocalDateTime.toJavaLocalDateTime(): java.time.LocalDateTime =
    java.time.LocalDateTime.of(
        year, month.number, day, hour, minute, second, nanosecond,
    )

fun java.time.LocalDateTime.toKLocalDateTime(): KLocalDateTime =
    KLocalDateTime(
        date = toLocalDate().toKLocalDate(),
        time = KLocalTime(hour, minute, second, nano),
    )
