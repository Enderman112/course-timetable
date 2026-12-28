package com.enderman112.course.core.imports

import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.WeekParity
import com.enderman112.course.core.model.WeekRange
import com.enderman112.course.core.model.WeekSpec
import kotlinx.serialization.Serializable

@Serializable
enum class ImportSource {
    MANUAL,
    DIRECT_ZHENG,
    FILE_HTML,
    PASTE_TEXT,
    BYO_TEXT,
    BYO_IMAGE,
    JSON_BACKUP,
}

@Serializable
data class DraftIssue(
    val message: String,
    val rawText: String = "",
    val draftId: String? = null,
)

@Serializable
data class DraftCourse(
    val draftId: String,
    val course: Course,
    val rawText: String = "",
)

@Serializable
data class ImportDraft(
    val source: ImportSource = ImportSource.MANUAL,
    val sourceLabel: String = "",
    /** 学校适配器解析出的学校名称；普通文本/API/备份导入为空。 */
    val institutionName: String = "",
    val courses: List<DraftCourse> = emptyList(),
    val issues: List<DraftIssue> = emptyList(),
) {
    val isEmpty: Boolean get() = courses.isEmpty() && issues.isEmpty()
}

data class ReviewEntry(
    val draftId: String,
    val original: Course,
    val normalized: Course?,
    val errors: List<String> = emptyList(),
    val duplicates: List<String> = emptyList(),
    val conflicts: List<String> = emptyList(),
) {
    val valid: Boolean get() = normalized != null && errors.isEmpty()
    val hasWarnings: Boolean get() = duplicates.isNotEmpty() || conflicts.isNotEmpty()
}

data class ImportReview(
    val entries: List<ReviewEntry>,
    val issues: List<DraftIssue>,
) {
    val validEntries: List<ReviewEntry> get() = entries.filter { it.valid }
    val errorCount: Int get() = entries.count { !it.valid } + issues.size
    val duplicateCount: Int get() = entries.count { it.duplicates.isNotEmpty() }
    val conflictCount: Int get() = entries.count { it.conflicts.isNotEmpty() }
    val hasWarnings: Boolean get() = duplicateCount > 0 || conflictCount > 0
}

data class ImportSession(
    val draft: ImportDraft,
    val review: ImportReview,
    val existing: List<Course>,
    val periodCount: Int,
)

data class ImportCommitResult(
    val savedCount: Int,
    val skippedCount: Int,
    val duplicateCount: Int,
    val conflictCount: Int,
)

interface ImportStore {
    suspend fun allCourses(): List<Course>
    suspend fun saveImported(courses: List<Course>, replaceExisting: Boolean)
}

object ImportTextFormat {
    fun formatWeekList(weeks: List<Int>): String {
        if (weeks.isEmpty()) return ""
        val sorted = weeks.distinct().sorted()
        val parts = mutableListOf<String>()
        var start = sorted.first()
        var previous = start
        for (week in sorted.drop(1)) {
            if (week == previous + 1) {
                previous = week
            } else {
                parts += if (start == previous) "$start" else "$start-$previous"
                start = week
                previous = week
            }
        }
        parts += if (start == previous) "$start" else "$start-$previous"
        return parts.joinToString(",")
    }

    fun conflictText(dayLabel: String, dayOfWeek: Int, periodStart: Int, periodEnd: Int, weeks: List<Int>): String =
        "$dayLabel 第$periodStart-${periodEnd}节，第${formatWeekList(weeks)}周"

    fun canonicalWeeks(raw: String): String? = runCatching { WeekSpec.parse(raw).canonical() }.getOrNull()

    fun weekRangesOverlap(firstRaw: String, secondRaw: String): Boolean = runCatching {
        val first = WeekSpec.parse(firstRaw)
        val second = WeekSpec.parse(secondRaw)
        first.overlap(second).isNotEmpty()
    }.getOrDefault(false)

    fun sameWeeks(firstRaw: String, secondRaw: String): Boolean = runCatching {
        WeekSpec.parse(firstRaw).weeks() == WeekSpec.parse(secondRaw).weeks()
    }.getOrDefault(false)

    /** Kept small; used by tests and future adapters. */
    fun parseWeeks(raw: String): WeekSpec = WeekSpec.parse(raw)

    val sampleRanges: List<WeekRange> = listOf(
        WeekRange(1, 8, WeekParity.ALL),
        WeekRange(10, 16, WeekParity.EVEN),
    )
}
