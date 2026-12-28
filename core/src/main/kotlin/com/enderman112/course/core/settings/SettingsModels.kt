package com.enderman112.course.core.settings

import com.enderman112.course.core.byo.ByoDefaults
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.defaultPeriods
import java.time.LocalDate

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ApiPreset { DEEPSEEK, CUSTOM }

/** Week-grid density. Actual dimensions are provided by each UI layer. */
enum class TimetableSpacing { COMPACT, STANDARD, RELAXED }

data class AppSettings(
    val semesterName: String = "2026-2027 学年第 1 学期",
    val firstWeekStart: LocalDate = LocalDate.of(2026, 9, 7),
    val weekStart: Int = 1,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val periods: List<PeriodTime> = defaultPeriods(),
    val apiPreset: ApiPreset = ApiPreset.DEEPSEEK,
    val apiBaseUrl: String = ByoDefaults.DEEPSEEK_BASE_URL,
    val apiModel: String = ByoDefaults.DEEPSEEK_MODEL,
    val timetableSpacing: TimetableSpacing = TimetableSpacing.STANDARD,
)
