package com.enderman112.course.core.widget

import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.defaultPeriods
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class WidgetSnapshot(
    val schemaVersion: Int = 1,
    val semesterName: String = "",
    val firstWeekStart: String = "2026-09-07",
    val weekStart: Int = 1,
    val periods: List<PeriodTime> = defaultPeriods(),
    val courses: List<Course> = emptyList(),
    val savedAtEpochMs: Long = 0,
)

object WidgetSnapshotCodec {
    private const val SCHEMA_VERSION = 1
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun encode(snapshot: WidgetSnapshot): String = json.encodeToString(snapshot)

    fun decode(text: String?): WidgetSnapshot? {
        if (text.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<WidgetSnapshot>(text) }
            .getOrNull()
            ?.takeIf { it.schemaVersion == SCHEMA_VERSION }
    }
}
