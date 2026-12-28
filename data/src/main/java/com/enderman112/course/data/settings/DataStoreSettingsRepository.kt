package com.enderman112.course.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.settings.ApiPreset
import com.enderman112.course.core.settings.AppSettings
import com.enderman112.course.core.settings.SettingsRepository
import com.enderman112.course.core.settings.ThemeMode
import com.enderman112.course.core.settings.TimetableSpacing
import com.enderman112.course.data.adapter.AdapterConfigSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.courseDataStore by preferencesDataStore(name = "course_settings")

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val adapterConfigSource: AdapterConfigSource,
) : SettingsRepository {
    private val store = context.courseDataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val defaultFirstWeekStart: LocalDate =
        adapterConfigSource.config?.firstWeekStartDate?.let(::parseDate)
            ?: AppSettings().firstWeekStart

    override val settings: Flow<AppSettings> = store.data.map(::parse)

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun updateSemester(name: String) {
        store.edit { prefs ->
            prefs[Keys.SEMESTER] = name.trim()
        }
    }

    override suspend fun updateFirstWeekStart(date: LocalDate) {
        store.edit { prefs ->
            prefs[Keys.FIRST_WEEK_START] = date.toString()
        }
    }

    override suspend fun updateWeekStart(isoDay: Int) {
        store.edit { prefs ->
            prefs[Keys.WEEK_START] = isoDay.coerceIn(1, 7).toString()
        }
    }

    override suspend fun updateTheme(mode: ThemeMode) {
        store.edit { prefs ->
            prefs[Keys.THEME] = mode.name
        }
    }

    override suspend fun updatePeriods(periods: List<PeriodTime>) {
        store.edit { prefs ->
            prefs[Keys.PERIODS] = json.encodeToString(periods)
        }
    }

    override suspend fun updateTimetableSpacing(spacing: TimetableSpacing) {
        store.edit { prefs ->
            prefs[Keys.TIMETABLE_SPACING] = spacing.name
        }
    }

    override suspend fun updateApiConfig(preset: ApiPreset, baseUrl: String, model: String) {
        store.edit { prefs ->
            prefs[Keys.API_PRESET] = preset.name
            prefs[Keys.API_BASE_URL] = baseUrl.trim().trimEnd('/')
            prefs[Keys.API_MODEL] = model.trim()
        }
    }

    private fun parse(prefs: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            semesterName = prefs[Keys.SEMESTER]?.takeIf { it.isNotBlank() } ?: defaults.semesterName,
            firstWeekStart = prefs[Keys.FIRST_WEEK_START]?.let(::parseDate) ?: defaultFirstWeekStart,
            weekStart = prefs[Keys.WEEK_START]?.toIntOrNull()?.takeIf { it in 1..7 } ?: defaults.weekStart,
            themeMode = prefs[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: defaults.themeMode,
            periods = prefs[Keys.PERIODS]?.let { raw ->
                runCatching { json.decodeFromString<List<PeriodTime>>(raw) }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() && it.all(PeriodTime::valid) }
            } ?: defaults.periods,
            apiPreset = prefs[Keys.API_PRESET]?.let { runCatching { ApiPreset.valueOf(it) }.getOrNull() } ?: defaults.apiPreset,
            apiBaseUrl = prefs[Keys.API_BASE_URL]?.takeIf { it.isNotBlank() } ?: defaults.apiBaseUrl,
            apiModel = prefs[Keys.API_MODEL]?.takeIf { it.isNotBlank() } ?: defaults.apiModel,
            timetableSpacing = prefs[Keys.TIMETABLE_SPACING]?.let {
                runCatching { TimetableSpacing.valueOf(it) }.getOrNull()
            } ?: defaults.timetableSpacing,
        )
    }

    private fun parseDate(raw: String): LocalDate? = try {
        LocalDate.parse(raw)
    } catch (_: DateTimeParseException) {
        null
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
    }
}
