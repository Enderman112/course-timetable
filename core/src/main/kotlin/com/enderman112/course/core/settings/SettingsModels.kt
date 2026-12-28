package com.enderman112.course.core.settings

import com.enderman112.course.core.byo.ByoDefaults
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.defaultPeriods
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeParseException

const val DefaultTimetableId: Long = 1L
const val DefaultPeriodScheduleId: Long = 1L
const val DefaultTimetableName: String = "默认课表"
const val DefaultPeriodScheduleName: String = "默认作息"
const val DefaultSemesterName: String = "2026-2027 学年第 1 学期"
val DefaultFirstWeekStart: LocalDate = LocalDate.of(2026, 9, 7)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ApiPreset { DEEPSEEK, CUSTOM }

/** Week-grid density. Actual dimensions are provided by each UI layer. */
enum class TimetableSpacing { COMPACT, STANDARD, RELAXED }

/** 把中文输入法可能输入的全角连字符统一成 ISO 日期分隔符。 */
fun normalizeDateInput(raw: String): String = raw.trim()
    .map { ch -> if (ch in charArrayOf('－', '—', '–', '−', '‐')) '-' else ch }
    .joinToString("")

fun parseTimetableDate(raw: String): LocalDate? = try {
    LocalDate.parse(normalizeDateInput(raw))
} catch (_: DateTimeParseException) {
    null
}

/**
 * 一套课表的元信息。课程本身仍保存在 Room，并通过 timetableId 归属到该版本。
 */
@Serializable
data class TimetableProfile(
    val id: Long = DefaultTimetableId,
    val name: String = DefaultTimetableName,
    /** 首页标题前展示的学校名称；学校导入成功后自动回填，也可手动修改或留空。 */
    val schoolName: String = "",
    val semesterName: String = DefaultSemesterName,
    /** ISO yyyy-MM-dd；存储为字符串以保持 DataStore JSON 与 KMP 边界简单。 */
    val firstWeekStart: String = DefaultFirstWeekStart.toString(),
    val weekStart: Int = 1,
) {
    val firstWeekStartDate: LocalDate
        get() = parseTimetableDate(firstWeekStart) ?: DefaultFirstWeekStart

    fun valid(): Boolean =
        id > 0 &&
            name.isNotBlank() &&
            semesterName.isNotBlank() &&
            parseTimetableDate(firstWeekStart) != null &&
            weekStart in 1..7

    companion object {
        fun default(firstWeekStart: LocalDate = DefaultFirstWeekStart): TimetableProfile =
            TimetableProfile(firstWeekStart = firstWeekStart.toString())
    }
}

/** 一套可复用的节次作息，例如默认作息 / 冬季作息。 */
@Serializable
data class PeriodSchedule(
    val id: Long = DefaultPeriodScheduleId,
    val name: String = DefaultPeriodScheduleName,
    val periods: List<PeriodTime> = defaultPeriods(),
) {
    fun valid(): Boolean = id > 0 && name.isNotBlank() && periods.isNotEmpty() && periods.all { it.valid() }
}

/**
 * AppSettings 同时是当前生效设置的聚合视图：
 * `semesterName`、`firstWeekStart`、`weekStart` 和 `periods` 均来自当前选中的版本。
 */
@Serializable
data class AppSettings(
    val timetableVersions: List<TimetableProfile> = listOf(TimetableProfile()),
    val activeTimetableId: Long = DefaultTimetableId,
    val periodSchedules: List<PeriodSchedule> = listOf(PeriodSchedule()),
    val activePeriodScheduleId: Long = DefaultPeriodScheduleId,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val apiPreset: ApiPreset = ApiPreset.DEEPSEEK,
    val apiBaseUrl: String = ByoDefaults.DEEPSEEK_BASE_URL,
    val apiModel: String = ByoDefaults.DEEPSEEK_MODEL,
    val timetableSpacing: TimetableSpacing = TimetableSpacing.STANDARD,
) {
    val activeTimetable: TimetableProfile
        get() = timetableVersions.firstOrNull { it.id == activeTimetableId }
            ?: timetableVersions.firstOrNull()
            ?: TimetableProfile()

    val activePeriodSchedule: PeriodSchedule
        get() = periodSchedules.firstOrNull { it.id == activePeriodScheduleId }
            ?: periodSchedules.firstOrNull()
            ?: PeriodSchedule()

    val semesterName: String get() = activeTimetable.semesterName
    val firstWeekStart: LocalDate get() = activeTimetable.firstWeekStartDate
    val weekStart: Int get() = activeTimetable.weekStart
    val periods: List<PeriodTime> get() = activePeriodSchedule.periods
}
