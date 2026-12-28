package com.enderman112.course.core.data

import com.enderman112.course.core.model.Course
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupDocument(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long = 0,
    val courses: List<Course> = emptyList(),
)

object CourseBackupCodec {
    private const val SCHEMA_VERSION = 1
    private const val MAX_COURSES = 1000
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }

    fun encode(courses: List<Course>, exportedAtEpochMs: Long): String =
        json.encodeToString(BackupDocument(SCHEMA_VERSION, exportedAtEpochMs, courses))

    fun decode(text: String): List<Course> {
        val document = json.decodeFromString<BackupDocument>(text.trim())
        require(document.schemaVersion == SCHEMA_VERSION) { "不支持的备份版本：${document.schemaVersion}" }
        require(document.courses.size <= MAX_COURSES) { "备份中的课程数量超过 $MAX_COURSES" }
        return document.courses
    }
}
