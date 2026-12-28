package com.enderman112.course.core.imports

import com.enderman112.course.core.domain.ConflictDetector
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.WeekSpec
import com.enderman112.course.core.model.weekdayLabel

object ImportReviewer {
    fun review(draft: ImportDraft, existing: List<Course>, periodCount: Int): ImportReview {
        val safePeriods = periodCount.coerceIn(1, 30)
        val normalized = MutableList<Course?>(draft.courses.size) { null }
        val errors = MutableList(draft.courses.size) { mutableListOf<String>() }

        draft.courses.forEachIndexed { index, item ->
            val course = item.course
            val name = course.name.trim()
            val day = course.dayOfWeek
            val start = course.startPeriod
            val end = course.endPeriod
            if (name.isEmpty()) errors[index] += "课程名不能为空"
            if (day !in 1..7) errors[index] += "星期无效（应为周一至周日）"
            if (start !in 1..safePeriods) errors[index] += "开始节次应在 1-$safePeriods 之间"
            if (end !in 1..safePeriods) errors[index] += "结束节次应在 1-$safePeriods 之间"
            if (start in 1..safePeriods && end in 1..safePeriods && start > end) {
                errors[index] += "结束节次不能小于开始节次"
            }
            val parsedWeeks = runCatching { WeekSpec.parse(course.weeks) }
                .getOrElse {
                    errors[index] += "周次无法识别：${course.weeks.ifBlank { "（空）" }}"
                    null
                }
            if (errors[index].isEmpty() && parsedWeeks != null) {
                normalized[index] = course.copy(
                    id = course.id,
                    name = name,
                    teacher = course.teacher.trim(),
                    room = course.room.trim(),
                    note = course.note.trim(),
                    dayOfWeek = day,
                    startPeriod = start,
                    endPeriod = end,
                    weeks = parsedWeeks.canonical(),
                )
            }
        }

        val duplicates = List(draft.courses.size) { mutableListOf<String>() }
        val conflicts = List(draft.courses.size) { mutableListOf<String>() }
        val validIndices = normalized.indices.filter { normalized[it] != null }

        fun isSameSlot(a: Course, b: Course): Boolean =
            a.name.trim().equals(b.name.trim(), ignoreCase = true) &&
                a.dayOfWeek == b.dayOfWeek &&
                a.startPeriod == b.startPeriod &&
                a.endPeriod == b.endPeriod &&
                ImportTextFormat.sameWeeks(a.weeks, b.weeks)

        for (i in validIndices) {
            val a = normalized[i] ?: continue
            for (j in validIndices) {
                if (j <= i) continue
                val b = normalized[j] ?: continue
                if (isSameSlot(a, b)) {
                    val ai = draft.courses[i]
                    val bj = draft.courses[j]
                    duplicates[i] += "与草稿第 ${j + 1} 项（${bj.course.name.ifBlank { "未命名" }}）重复"
                    duplicates[j] += "与草稿第 ${i + 1} 项（${ai.course.name.ifBlank { "未命名" }}）重复"
                }
                val pair = ConflictDetector.detectPair(a, b)
                if (pair != null) {
                    val text = ImportTextFormat.conflictText(
                        weekdayLabel(pair.dayOfWeek), pair.dayOfWeek,
                        pair.overlapStartPeriod, pair.overlapEndPeriod, pair.overlapWeeks,
                    )
                    conflicts[i] += "与草稿第 ${j + 1} 项（${b.name}）冲突：$text"
                    conflicts[j] += "与草稿第 ${i + 1} 项（${a.name}）冲突：$text"
                }
            }
        }

        for (i in validIndices) {
            val a = normalized[i] ?: continue
            for (other in existing) {
                val otherName = other.name.ifBlank { "未命名课程" }
                if (isSameSlot(a, other)) {
                    duplicates[i] += "与已有课程《$otherName》重复"
                }
                val pair = ConflictDetector.detectPair(a, other) ?: continue
                val text = ImportTextFormat.conflictText(
                    weekdayLabel(pair.dayOfWeek), pair.dayOfWeek,
                    pair.overlapStartPeriod, pair.overlapEndPeriod, pair.overlapWeeks,
                )
                conflicts[i] += "与已有课程《$otherName》冲突：$text"
            }
        }

        val entries = draft.courses.mapIndexed { index, item ->
            ReviewEntry(
                draftId = item.draftId,
                original = item.course,
                normalized = normalized[index],
                errors = errors[index].toList(),
                duplicates = duplicates[index].distinct(),
                conflicts = conflicts[index].distinct(),
            )
        }
        return ImportReview(entries = entries, issues = draft.issues)
    }
}
