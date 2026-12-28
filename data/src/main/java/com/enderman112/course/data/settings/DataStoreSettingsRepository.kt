package com.enderman112.course.data.settings

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.defaultPeriods
import com.enderman112.course.core.settings.ApiPreset
import com.enderman112.course.core.settings.AppSettings
import com.enderman112.course.core.settings.DefaultFirstWeekStart
import com.enderman112.course.core.settings.DefaultSemesterName
import com.enderman112.course.core.settings.PeriodSchedule
import com.enderman112.course.core.settings.SettingsRepository
import com.enderman112.course.core.settings.SettingsVersions
import com.enderman112.course.core.settings.ThemeMode
import com.enderman112.course.core.settings.TimetableProfile
import com.enderman112.course.core.settings.TimetableSpacing
import com.enderman112.course.core.settings.parseTimetableDate
import com.enderman112.course.data.adapter.AdapterConfigSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.datetime.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.courseDataStore by preferencesDataStore(name = "course_settings")

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val adapterConfigSource: AdapterConfigSource,
) : SettingsRepository {
    private val store = context.courseDataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }
    private val defaultFirstWeekStart: LocalDate =
        adapterConfigSource.config?.firstWeekStartDate?.let(::parseTimetableDate)
            ?: DefaultFirstWeekStart

    override val settings: Flow<AppSettings> = store.data.map(::parse)

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun updateSemester(name: String) {
        val cleaned = name.trim()
        require(cleaned.isNotEmpty()) { "学期名称不能为空" }
        store.edit { prefs ->
            val current = parse(prefs)
            val active = current.activeTimetable
            writeTimetables(
                prefs,
                SettingsVersions.updateTimetable(
                    current,
                    id = active.id,
                    name = active.name,
                    semesterName = cleaned,
                    firstWeekStart = current.firstWeekStart,
                    weekStart = current.weekStart,
                ),
            )
        }
    }

    override suspend fun updateFirstWeekStart(date: LocalDate) {
        store.edit { prefs ->
            val current = parse(prefs)
            val active = current.activeTimetable
            writeTimetables(
                prefs,
                SettingsVersions.updateTimetable(
                    current,
                    id = active.id,
                    name = active.name,
                    semesterName = current.semesterName,
                    firstWeekStart = date,
                    weekStart = current.weekStart,
                ),
            )
        }
    }

    override suspend fun updateWeekStart(isoDay: Int) {
        store.edit { prefs ->
            val current = parse(prefs)
            val active = current.activeTimetable
            writeTimetables(
                prefs,
                SettingsVersions.updateTimetable(
                    current,
                    id = active.id,
                    name = active.name,
                    semesterName = current.semesterName,
                    firstWeekStart = current.firstWeekStart,
                    weekStart = isoDay,
                ),
            )
        }
    }

    override suspend fun updateTheme(mode: ThemeMode) {
        store.edit { prefs -> prefs[Keys.THEME] = mode.name }
    }

    override suspend fun updatePeriods(periods: List<PeriodTime>) {
        store.edit { prefs ->
            val current = parse(prefs)
            writePeriodSchedules(prefs, SettingsVersions.updatePeriods(current, periods))
        }
    }

    override suspend fun updateTimetableSpacing(spacing: TimetableSpacing) {
        store.edit { prefs -> prefs[Keys.TIMETABLE_SPACING] = spacing.name }
    }

    override suspend fun updateApiConfig(preset: ApiPreset, baseUrl: String, model: String) {
        store.edit { prefs ->
            prefs[Keys.API_PRESET] = preset.name
            prefs[Keys.API_BASE_URL] = baseUrl.trim().trimEnd('/')
            prefs[Keys.API_MODEL] = model.trim()
        }
    }

    override suspend fun createTimetable(
        name: String,
        semesterName: String,
        firstWeekStart: LocalDate,
        weekStart: Int,
        activate: Boolean,
        schoolName: String,
    ): TimetableProfile {
        var createdId = 0L
        store.edit { prefs ->
            val current = parse(prefs)
            createdId = nextId(current.timetableVersions.map { it.id })
            val next = SettingsVersions.createTimetable(
                current = current,
                id = createdId,
                name = name,
                semesterName = semesterName,
                firstWeekStart = firstWeekStart,
                weekStart = weekStart,
                activate = activate,
                schoolName = schoolName,
            )
            writeTimetables(prefs, next)
        }
        return settings.first().timetableVersions.first { it.id == createdId }
    }

    override suspend fun switchTimetable(id: Long) {
        store.edit { prefs ->
            writeTimetables(prefs, SettingsVersions.switchTimetable(parse(prefs), id))
        }
    }

    override suspend fun updateTimetable(
        id: Long,
        name: String,
        semesterName: String,
        firstWeekStart: LocalDate,
        weekStart: Int,
        schoolName: String?,
    ) {
        store.edit { prefs ->
            writeTimetables(
                prefs,
                SettingsVersions.updateTimetable(
                    parse(prefs),
                    id = id,
                    name = name,
                    semesterName = semesterName,
                    firstWeekStart = firstWeekStart,
                    weekStart = weekStart,
                    schoolName = schoolName,
                ),
            )
        }
    }

    override suspend fun deleteTimetable(id: Long): Long {
        var nextActiveId = 0L
        store.edit { prefs ->
            val next = SettingsVersions.deleteTimetable(parse(prefs), id)
            nextActiveId = next.activeTimetableId
            writeTimetables(prefs, next)
        }
        return nextActiveId
    }

    override suspend fun createPeriodSchedule(
        name: String,
        periods: List<PeriodTime>,
        activate: Boolean,
    ): PeriodSchedule {
        var createdId = 0L
        store.edit { prefs ->
            val current = parse(prefs)
            createdId = nextId(current.periodSchedules.map { it.id })
            writePeriodSchedules(
                prefs,
                SettingsVersions.createPeriodSchedule(
                    current = current,
                    id = createdId,
                    name = name,
                    periods = periods,
                    activate = activate,
                ),
            )
        }
        return settings.first().periodSchedules.first { it.id == createdId }
    }

    override suspend fun updatePeriodSchedule(id: Long, name: String, periods: List<PeriodTime>) {
        store.edit { prefs ->
            writePeriodSchedules(
                prefs,
                SettingsVersions.updatePeriodSchedule(parse(prefs), id, name, periods),
            )
        }
    }

    override suspend fun switchPeriodSchedule(id: Long) {
        store.edit { prefs ->
            writePeriodSchedules(prefs, SettingsVersions.switchPeriodSchedule(parse(prefs), id))
        }
    }

    override suspend fun deletePeriodSchedule(id: Long, replacementId: Long?) {
        store.edit { prefs ->
            writePeriodSchedules(
                prefs,
                SettingsVersions.deletePeriodSchedule(parse(prefs), id, replacementId),
            )
        }
    }

    private fun writeTimetables(prefs: MutablePreferences, state: AppSettings) {
        prefs[Keys.TIMETABLES] = json.encodeToString(state.timetableVersions)
        prefs[Keys.ACTIVE_TIMETABLE_ID] = state.activeTimetableId
    }

    private fun writePeriodSchedules(prefs: MutablePreferences, state: AppSettings) {
        prefs[Keys.PERIOD_SCHEDULES] = json.encodeToString(state.periodSchedules)
        prefs[Keys.ACTIVE_PERIOD_SCHEDULE_ID] = state.activePeriodScheduleId
    }

    private fun parse(prefs: Preferences): AppSettings {
        val storedTimetables = prefs[Keys.TIMETABLES]
            ?.let { raw -> runCatching { json.decodeFromString<List<TimetableProfile>>(raw) }.getOrNull() }
            .orEmpty()
            .filter { it.valid() }
            .distinctBy { it.id }
        val legacyTimetable = TimetableProfile.default(defaultFirstWeekStart).copy(
            semesterName = prefs[Keys.SEMESTER]?.takeIf { it.isNotBlank() } ?: DefaultSemesterName,
            firstWeekStart = prefs[Keys.FIRST_WEEK_START]
                ?.let(::parseTimetableDate)
                ?.toString()
                ?: defaultFirstWeekStart.toString(),
            weekStart = prefs[Keys.WEEK_START]?.toIntOrNull()?.takeIf { it in 1..7 } ?: 1,
        )
        val timetables = storedTimetables.ifEmpty { listOf(legacyTimetable) }
        val activeTimetableId = prefs[Keys.ACTIVE_TIMETABLE_ID]
            ?.takeIf { id -> timetables.any { it.id == id } }
            ?: timetables.first().id

        val legacyPeriods = prefs[Keys.PERIODS]
            ?.let { raw -> runCatching { json.decodeFromString<List<PeriodTime>>(raw) }.getOrNull() }
            ?.takeIf { list -> list.isNotEmpty() && list.all { it.valid() } }
            ?.mapIndexed { index, period -> period.copy(period = index + 1) }
            ?: defaultPeriods()
        val legacySchedule = PeriodSchedule(periods = legacyPeriods)
        val storedSchedules = prefs[Keys.PERIOD_SCHEDULES]
            ?.let { raw -> runCatching { json.decodeFromString<List<PeriodSchedule>>(raw) }.getOrNull() }
            .orEmpty()
            .filter { it.valid() }
            .distinctBy { it.id }
        val schedules = storedSchedules.ifEmpty { listOf(legacySchedule) }
        val activeScheduleId = prefs[Keys.ACTIVE_PERIOD_SCHEDULE_ID]
            ?.takeIf { id -> schedules.any { it.id == id } }
            ?: schedules.first().id

        val defaults = AppSettings()
        return AppSettings(
            timetableVersions = timetables,
            activeTimetableId = activeTimetableId,
            periodSchedules = schedules,
            activePeriodScheduleId = activeScheduleId,
            themeMode = prefs[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: defaults.themeMode,
            apiPreset = prefs[Keys.API_PRESET]?.let { runCatching { ApiPreset.valueOf(it) }.getOrNull() }
                ?: defaults.apiPreset,
            apiBaseUrl = prefs[Keys.API_BASE_URL]?.takeIf { it.isNotBlank() } ?: defaults.apiBaseUrl,
            apiModel = prefs[Keys.API_MODEL]?.takeIf { it.isNotBlank() } ?: defaults.apiModel,
            timetableSpacing = prefs[Keys.TIMETABLE_SPACING]?.let {
                runCatching { TimetableSpacing.valueOf(it) }.getOrNull()
            } ?: defaults.timetableSpacing,
        )
    }

    private fun nextId(used: Collection<Long>): Long {
        var id = maxOf((used.maxOrNull() ?: 0L) + 1L, System.currentTimeMillis())
        while (id in used) id++
        return id
    }

    private object Keys {
        val SEMESTER = stringPreferencesKey("semester_name")
        val FIRST_WEEK_START = stringPreferencesKey("first_week_start")
        val WEEK_START = stringPreferencesKey("week_start")
        val THEME = stringPreferencesKey("theme")
        val PERIODS = stringPreferencesKey("periods")
        val API_PRESET = stringPreferencesKey("api_preset")
        val API_BASE_URL = stringPreferencesKey("api_base_url")
        val API_MODEL = stringPreferencesKey("api_model")
        val TIMETABLE_SPACING = stringPreferencesKey("timetable_spacing")
        val TIMETABLES = stringPreferencesKey("timetable_versions")
        val ACTIVE_TIMETABLE_ID = longPreferencesKey("active_timetable_id")
        val PERIOD_SCHEDULES = stringPreferencesKey("period_schedules")
        val ACTIVE_PERIOD_SCHEDULE_ID = longPreferencesKey("active_period_schedule_id")
    }
}
