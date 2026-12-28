package com.enderman112.course.core.settings

import com.enderman112.course.core.model.PeriodTime
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.flow.Flow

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

    suspend fun createTimetable(
        name: String,
        semesterName: String,
        firstWeekStart: LocalDate,
        weekStart: Int,
        activate: Boolean = true,
        schoolName: String = "",
    ): TimetableProfile

    suspend fun switchTimetable(id: Long)
    suspend fun updateTimetable(
        id: Long,
        name: String,
        semesterName: String,
        firstWeekStart: LocalDate,
        weekStart: Int,
        schoolName: String? = null,
    )

    /** 返回删除后实际生效的课表版本 id。 */
    suspend fun deleteTimetable(id: Long): Long

    suspend fun createPeriodSchedule(
        name: String,
        periods: List<PeriodTime>,
        activate: Boolean = true,
    ): PeriodSchedule

    suspend fun updatePeriodSchedule(id: Long, name: String, periods: List<PeriodTime>)
    suspend fun switchPeriodSchedule(id: Long)

    /** replacementId 仅在删除当前作息时使用。 */
    suspend fun deletePeriodSchedule(id: Long, replacementId: Long? = null)
}
