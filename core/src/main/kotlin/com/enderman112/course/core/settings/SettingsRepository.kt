package com.enderman112.course.core.settings

import com.enderman112.course.core.model.PeriodTime
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Persistent app settings boundary, independent of Android DataStore. */
interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun updateSemester(name: String)
    suspend fun updateFirstWeekStart(date: LocalDate)
    suspend fun updateWeekStart(isoDay: Int)
    suspend fun updateTheme(mode: ThemeMode)
    suspend fun updateTimetableSpacing(spacing: TimetableSpacing)
    suspend fun updatePeriods(periods: List<PeriodTime>)
    suspend fun updateApiConfig(preset: ApiPreset, baseUrl: String, model: String)
}
