package com.enderman112.course.core.imports

import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.CoursePalette

/**
 * Plain-text fallback: 课程名|星期|节次|周次|教师|教室|备注
 * Fields after 周次 are optional. Blank lines and lines starting with # are ignored.
 */
object CourseLineParser {
    fun parse(text: String, source: ImportSource = ImportSource.PASTE_TEXT): ImportDraft {
        val courses = mutableListOf<DraftCourse>()
        val issues = mutableListOf<DraftIssue>()
       text.lines().forEachIndexed { index, rawLine ->
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isBlank() || line.startsWith("#")) return@forEachIndexed
            val lineNo = index + 1
            val parts = line.split('|').map { it.trim() }
            if (parts.size < 4) {
                issues += DraftIssue(
                    message = "第 $lineNo 行：至少需要 4 列（课程名|星期|节次|周次）",
                    rawText = rawLine,
                )
                return@forEachIndexed
            }
            val courseName = parts[0]
            val day = parseDay(parts[1])
            val (start, end) = parsePeriods(parts[2])
            val weeks = parts[3]
            val course = Course(
                id = 0,
                name = courseName,
                teacher = parts.getOrNull(4).orEmpty(),
                room = parts.getOrNull(5).orEmpty(),
                note = parts.drop(6).joinToString("|").trim(),
                colorArgb = CoursePalette[courses.size % CoursePalette.size],
                dayOfWeek = day,
                startPeriod = start,
                endPeriod = end,
                weeks = weeks,
            )
            courses += DraftCourse(draftId = "line-$lineNo", course = course, rawText = line)
        }
        return ImportDraft(
            source = source,
            sourceLabel = "文本行",
            courses = courses,
            issues = issues,
        )
    }

    private fun parseDay(raw: String): Int {
        val value = raw.trim()
            .removePrefix("星期").removePrefix("周")
            .removeSuffix("的")
            .trim()
        return when (value) {
            "一" -> 1; "二" -> 2; "三" -> 3; "四" -> 4; "五" -> 5; "六" -> 6; "日", "天" -> 7
            else -> value.toIntOrNull()?.takeIf { it in 1..7 } ?: 0
        }
    }

    private fun parsePeriods(raw: String): Pair<Int, Int> {
        val cleaned = raw.replace("（", "(").replace("）", ")").trim()
        val match = Regex("""(\d+)\s*(?:-\s*(\d+))?\s*节?""").matchEntire(cleaned) ?: return 0 to 0
        val start = match.groupValues[1].toIntOrNull() ?: 0
        val end = match.groupValues.getOrNull(2).takeUnless { it.isNullOrEmpty() }?.toIntOrNull() ?: start
        return start to end
    }
}
