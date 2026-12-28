package com.enderman112.course.core.settings

import com.enderman112.course.core.model.PeriodTime
import kotlinx.datetime.LocalDate

/**
 * 课表版本与作息版本的纯变换逻辑。Android DataStore 只负责读写，不复制这些规则。
 */
object SettingsVersions {
    fun uniqueName(base: String, existing: Collection<String>): String {
        val stem = base.trim().ifEmpty { "未命名" }
        if (existing.none { it == stem }) return stem
        var index = 2
        while ("$stem $index" in existing) index++
        return "$stem $index"
    }

    fun normalizePeriods(periods: List<PeriodTime>): List<PeriodTime> {
        require(periods.isNotEmpty()) { "作息至少需要一节" }
        val normalized = periods.mapIndexed { index, period -> period.copy(period = index + 1) }
        require(normalized.all { it.valid() }) { "每节开始时间必须早于结束时间" }
        return normalized
    }

    fun createTimetable(
        current: AppSettings,
        id: Long,
        name: String,
        semesterName: String,
        firstWeekStart: LocalDate,
        weekStart: Int,
        activate: Boolean = true,
        schoolName: String = "",
    ): AppSettings {
        require(id > 0 && current.timetableVersions.none { it.id == id }) { "课表版本编号无效" }
        validateTimetable(name, semesterName, weekStart)
        val profile = TimetableProfile(
            id = id,
            name = name.trim(),
            schoolName = schoolName.trim(),
            semesterName = semesterName.trim(),
            firstWeekStart = firstWeekStart.toString(),
            weekStart = weekStart.coerceIn(1, 7),
        )
        return current.copy(
            timetableVersions = current.timetableVersions + profile,
            activeTimetableId = if (activate) id else current.activeTimetableId,
        )
    }

    fun updateTimetable(
        current: AppSettings,
        id: Long,
        name: String,
        semesterName: String,
        firstWeekStart: LocalDate,
        weekStart: Int,
        schoolName: String? = null,
    ): AppSettings {
        require(current.timetableVersions.any { it.id == id }) { "课表版本不存在" }
        validateTimetable(name, semesterName, weekStart)
        return current.copy(
            timetableVersions = current.timetableVersions.map { version ->
                if (version.id == id) {
                    version.copy(
                        name = name.trim(),
                        schoolName = (schoolName ?: version.schoolName).trim(),
                        semesterName = semesterName.trim(),
                        firstWeekStart = firstWeekStart.toString(),
                        weekStart = weekStart.coerceIn(1, 7),
                    )
                } else {
                    version
                }
            },
        )
    }

    fun switchTimetable(current: AppSettings, id: Long): AppSettings {
        require(current.timetableVersions.any { it.id == id }) { "课表版本不存在" }
        return current.copy(activeTimetableId = id)
    }

    /** 删除当前课表时按原位置选择下一套，避免总是跳回第一套。 */
    fun activeTimetableIdAfterDelete(current: AppSettings, id: Long): Long {
        require(current.timetableVersions.size > 1) { "至少保留一个课表版本" }
        val index = current.timetableVersions.indexOfFirst { it.id == id }
        require(index >= 0) { "课表版本不存在" }
        if (current.activeTimetableId != id) return current.activeTimetableId
        val remaining = current.timetableVersions.filterNot { it.id == id }
        return remaining[index.coerceAtMost(remaining.lastIndex)].id
    }

    fun deleteTimetable(current: AppSettings, id: Long): AppSettings {
        val nextActiveId = activeTimetableIdAfterDelete(current, id)
        return current.copy(
            timetableVersions = current.timetableVersions.filterNot { it.id == id },
            activeTimetableId = nextActiveId,
        )
    }

    fun createPeriodSchedule(
        current: AppSettings,
        id: Long,
        name: String,
        periods: List<PeriodTime>,
        activate: Boolean = true,
    ): AppSettings {
        require(id > 0 && current.periodSchedules.none { it.id == id }) { "作息版本编号无效" }
        require(name.isNotBlank()) { "作息名称不能为空" }
        val schedule = PeriodSchedule(id = id, name = name.trim(), periods = normalizePeriods(periods))
        return current.copy(
            periodSchedules = current.periodSchedules + schedule,
            activePeriodScheduleId = if (activate) id else current.activePeriodScheduleId,
        )
    }

    fun updatePeriods(current: AppSettings, periods: List<PeriodTime>): AppSettings {
        val normalized = normalizePeriods(periods)
        val activeId = current.activePeriodSchedule.id
        require(current.periodSchedules.any { it.id == activeId }) { "当前作息不存在" }
        return current.copy(
            periodSchedules = current.periodSchedules.map { schedule ->
                if (schedule.id == activeId) schedule.copy(periods = normalized) else schedule
            },
        )
    }

    fun updatePeriodSchedule(
        current: AppSettings,
        id: Long,
        name: String,
        periods: List<PeriodTime>,
    ): AppSettings {
        require(current.periodSchedules.any { it.id == id }) { "作息版本不存在" }
        require(name.isNotBlank()) { "作息名称不能为空" }
        val normalized = normalizePeriods(periods)
        return current.copy(
            periodSchedules = current.periodSchedules.map { schedule ->
                if (schedule.id == id) schedule.copy(name = name.trim(), periods = normalized) else schedule
            },
        )
    }

    fun switchPeriodSchedule(current: AppSettings, id: Long): AppSettings {
        require(current.periodSchedules.any { it.id == id }) { "作息版本不存在" }
        return current.copy(activePeriodScheduleId = id)
    }

    fun deletePeriodSchedule(
        current: AppSettings,
        id: Long,
        replacementId: Long? = null,
    ): AppSettings {
        require(current.periodSchedules.size > 1) { "至少保留一套作息" }
        require(current.periodSchedules.any { it.id == id }) { "作息版本不存在" }
        val remaining = current.periodSchedules.filterNot { it.id == id }
        val nextActiveId = if (current.activePeriodScheduleId == id) {
            val replacement = replacementId ?: remaining.first().id
            require(replacement == remaining.first().id || remaining.any { it.id == replacement }) { "替代作息不存在" }
            replacement
        } else {
            current.activePeriodScheduleId
        }
        return current.copy(periodSchedules = remaining, activePeriodScheduleId = nextActiveId)
    }

    private fun validateTimetable(name: String, semesterName: String, weekStart: Int) {
        require(name.isNotBlank()) { "课表名称不能为空" }
        require(semesterName.isNotBlank()) { "学期名称不能为空" }
        require(weekStart in 1..7) { "每周起始日无效" }
    }
}
