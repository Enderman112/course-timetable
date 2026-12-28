package com.enderman112.course.bridge

import com.enderman112.course.core.byo.ByoDefaults
import com.enderman112.course.core.data.CourseBackupCodec
import com.enderman112.course.core.domain.ConflictDetector
import com.enderman112.course.core.domain.ScheduleConflict
import com.enderman112.course.core.imports.DraftCourse
import com.enderman112.course.core.imports.DraftIssue
import com.enderman112.course.core.imports.ImportDraft
import com.enderman112.course.core.imports.ImportReviewer
import com.enderman112.course.core.imports.ImportSource
import com.enderman112.course.core.imports.ImportTextFormat
import com.enderman112.course.core.imports.VisibleTextSanitizer
import com.enderman112.course.core.imports.CourseLineParser
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.WeekCalculator
import com.enderman112.course.core.model.WeekSpec
import com.enderman112.course.core.model.ScheduleType
import com.enderman112.course.core.settings.AppSettings
import com.enderman112.course.core.settings.DefaultFirstWeekStart
import com.enderman112.course.core.settings.PeriodSchedule
import com.enderman112.course.core.settings.SettingsVersions
import com.enderman112.course.core.settings.TimetableProfile
import com.enderman112.course.core.widget.ScheduleResolver
import com.enderman112.course.core.widget.ScheduledClass
import com.enderman112.course.core.widget.WidgetSnapshot
import com.enderman112.course.core.widget.WidgetSnapshotCodec
import com.enderman112.course.core.zf.AdapterCatalog
import com.enderman112.course.core.zf.AdaptationReportBuilder
import com.enderman112.course.core.zf.ZfAdapterConfigLoader
import com.enderman112.course.core.zf.ZfTimetableParser
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * JSON-based API for Swift. Keeping the bridge stringly typed avoids duplicating Kotlin data
 * classes in Swift while all course/week/conflict/import/version rules stay in this module.
 */
object SharedBridge {
    private const val BYO_SYSTEM_PROMPT =
        "你是课表信息抽取器。输入是课表表格的可见文本或一张课表截图。只输出一个 JSON 对象，不要 markdown，不要解释。" +
            "提取每门课程：name 课程名、teacher 教师、room 教室、note 备注、dayOfWeek(周一=1..周日=7)、" +
            "startPeriod 开始节次、endPeriod 结束节次、weeks 周次(保持中文周次语义，如 \"1-8,10-16双\")、" +
            "scheduleType(REGULAR/RESCHEDULED/MAKEUP)。同一时间格内多门课拆成多条；" +
            "不确定或无法读取的字段留空并在 issues 说明，不要编造。输出格式：" +
            "{\"courses\":[{\"name\":\"\",\"teacher\":\"\",\"room\":\"\",\"note\":\"\",\"dayOfWeek\":1," +
            "\"startPeriod\":1,\"endPeriod\":2,\"weeks\":\"1-16\",\"scheduleType\":\"REGULAR\"}]," +
            "\"issues\":[{\"message\":\"\",\"rawText\":\"\"}]}"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    @Serializable
    data class BridgeEntry(
        val draftId: String,
        val original: Course,
        val normalized: Course? = null,
        val errors: List<String> = emptyList(),
        val duplicates: List<String> = emptyList(),
        val conflicts: List<String> = emptyList(),
        val valid: Boolean,
        val hasWarnings: Boolean,
    )

    @Serializable
    data class BridgeReview(
        val entries: List<BridgeEntry> = emptyList(),
        val issues: List<DraftIssue> = emptyList(),
    )

    @Serializable
    data class BridgeConflict(
        val otherCourseId: Long,
        val otherCourseName: String,
        val dayOfWeek: Int,
        val overlapStartPeriod: Int,
        val overlapEndPeriod: Int,
        val overlapWeeks: List<Int>,
    )

    @Serializable
    data class BridgeWidgetClass(
        val course: Course,
        val date: String,
        val week: Int,
        val startTime: String,
        val endTime: String,
    )

    @Serializable
    data class BridgeWidgetState(
        val current: List<BridgeWidgetClass> = emptyList(),
        val next: List<BridgeWidgetClass>? = null,
        val week: Int? = null,
    )

    @Serializable
    data class BridgeByoResult(
        val ok: Boolean,
        val draftJson: String? = null,
        val error: String? = null,
    )

    @Serializable
    private data class ByoPayload(
        val courses: List<ByoCourse> = emptyList(),
        val issues: List<ByoIssue> = emptyList(),
    )

    @Serializable
    private data class ByoCourse(
        val name: String = "",
        val teacher: String = "",
        val room: String = "",
        val note: String = "",
        val dayOfWeek: Int = 0,
        val startPeriod: Int = 0,
        val endPeriod: Int = 0,
        val weeks: String = "",
        val scheduleType: String? = null,
        val rawText: String? = null,
    )

    @Serializable
    private data class ByoIssue(
        val message: String = "",
        val rawText: String = "",
    )

    fun defaultSettings(firstWeekStart: String?): String {
        val first = firstWeekStart?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: DefaultFirstWeekStart
        return json.encodeToString(
            AppSettings(timetableVersions = listOf(TimetableProfile.default(first))),
        )
    }

    fun defaultAdapterJson(): String = AdapterCatalog.huzhouZfJson

    fun adapterConfigsJson(): String = json.encodeToString(AdapterCatalog.all)

    fun decodeAdapterConfig(raw: String): String =
        json.encodeToString(ZfAdapterConfigLoader.decode(raw))

    @Throws(Exception::class)
    fun createTimetable(
        settingsJson: String,
        id: Long,
        name: String,
        schoolName: String,
        semesterName: String,
        firstWeekStart: String,
        weekStart: Int,
        activate: Boolean,
    ): String = json.encodeToString(
        SettingsVersions.createTimetable(
            current = decodeSettings(settingsJson),
            id = id,
            name = name,
            semesterName = semesterName,
            firstWeekStart = LocalDate.parse(firstWeekStart),
            weekStart = weekStart,
            activate = activate,
            schoolName = schoolName,
        ),
    )

    @Throws(Exception::class)
    fun updateTimetable(
        settingsJson: String,
        id: Long,
        name: String,
        schoolName: String,
        semesterName: String,
        firstWeekStart: String,
        weekStart: Int,
    ): String = json.encodeToString(
        SettingsVersions.updateTimetable(
            current = decodeSettings(settingsJson),
            id = id,
            name = name,
            semesterName = semesterName,
            firstWeekStart = LocalDate.parse(firstWeekStart),
            weekStart = weekStart,
            schoolName = schoolName,
        ),
    )

    @Throws(Exception::class)
    fun switchTimetable(settingsJson: String, id: Long): String =
        json.encodeToString(SettingsVersions.switchTimetable(decodeSettings(settingsJson), id))

    @Throws(Exception::class)
    fun deleteTimetable(settingsJson: String, id: Long): String =
        json.encodeToString(SettingsVersions.deleteTimetable(decodeSettings(settingsJson), id))

    @Throws(Exception::class)
    fun activeTimetableIdAfterDelete(settingsJson: String, id: Long): Long =
        SettingsVersions.activeTimetableIdAfterDelete(decodeSettings(settingsJson), id)

    @Throws(Exception::class)
    fun createPeriodSchedule(
        settingsJson: String,
        id: Long,
        name: String,
        periodsJson: String,
        activate: Boolean,
    ): String = json.encodeToString(
        SettingsVersions.createPeriodSchedule(
            current = decodeSettings(settingsJson),
            id = id,
            name = name,
            periods = json.decodeFromString(periodsJson),
            activate = activate,
        ),
    )

    @Throws(Exception::class)
    fun updatePeriodSchedule(
        settingsJson: String,
        id: Long,
        name: String,
        periodsJson: String,
    ): String = json.encodeToString(
        SettingsVersions.updatePeriodSchedule(
            current = decodeSettings(settingsJson),
            id = id,
            name = name,
            periods = json.decodeFromString(periodsJson),
        ),
    )

    @Throws(Exception::class)
    fun updatePeriods(settingsJson: String, periodsJson: String): String =
        json.encodeToString(
            SettingsVersions.updatePeriods(decodeSettings(settingsJson), json.decodeFromString(periodsJson)),
        )

    @Throws(Exception::class)
    fun switchPeriodSchedule(settingsJson: String, id: Long): String =
        json.encodeToString(SettingsVersions.switchPeriodSchedule(decodeSettings(settingsJson), id))

    @Throws(Exception::class)
    fun deletePeriodSchedule(settingsJson: String, id: Long, replacementId: Long): String =
        json.encodeToString(
            SettingsVersions.deletePeriodSchedule(
                decodeSettings(settingsJson),
                id,
                replacementId.takeIf { it > 0L },
            ),
        )

    @Throws(Exception::class)
    fun normalizePeriods(periodsJson: String): String =
        json.encodeToString(SettingsVersions.normalizePeriods(json.decodeFromString(periodsJson)))

    fun uniqueName(base: String, existing: List<String>): String =
        SettingsVersions.uniqueName(base, existing)

    fun canonicalWeeks(raw: String): String? = ImportTextFormat.canonicalWeeks(raw)

    fun courseInWeek(weeks: String, week: Int): Boolean =
        runCatching { WeekSpec.parse(weeks).contains(week) }.getOrDefault(false)

    fun weekRangesOverlap(firstRaw: String, secondRaw: String): Boolean =
        ImportTextFormat.weekRangesOverlap(firstRaw, secondRaw)

    fun weekOfDate(firstWeekStart: String, weekStart: Int, dateIso: String): Int =
        runCatching {
            WeekCalculator.weekForDate(LocalDate.parse(dateIso), LocalDate.parse(firstWeekStart), weekStart)
        }.getOrDefault(0)

    fun weekDates(week: Int, firstWeekStart: String, weekStart: Int): String =
        json.encodeToString(
            WeekCalculator.weekDates(week, LocalDate.parse(firstWeekStart), weekStart).map { it.toString() },
        )

    fun orderedDays(weekStart: Int): String =
        json.encodeToString(WeekCalculator.orderedDays(weekStart))

    fun parsePastedText(text: String): String =
        json.encodeToString(CourseLineParser.parse(text, ImportSource.PASTE_TEXT))

    fun prepareByoText(raw: String): String = VisibleTextSanitizer.forByoApi(raw)

    fun byoSystemPrompt(): String = BYO_SYSTEM_PROMPT

    fun defaultByoBaseUrl(): String = ByoDefaults.DEEPSEEK_BASE_URL

    fun defaultByoModel(): String = ByoDefaults.DEEPSEEK_MODEL

    fun buildAdaptationReport(
        systemType: String,
        description: String,
        html: String?,
        screenshotIncluded: Boolean,
        appVersion: String,
        nowText: String,
    ): String = AdaptationReportBuilder.build(
        systemType = systemType,
        description = description,
        html = html,
        screenshotIncluded = screenshotIncluded,
        appVersion = appVersion,
        nowText = nowText,
    )

    fun sanitizeTimetableHtml(rawHtml: String): String? =
        AdaptationReportBuilder.sanitizeTimetableHtml(rawHtml)

    @Throws(Exception::class)
    fun parseZfHtml(html: String, configJson: String): String {
        val config = ZfAdapterConfigLoader.decode(configJson)
        return json.encodeToString(ZfTimetableParser.parse(html, config))
    }

    @Throws(Exception::class)
    fun reviewDraft(draftJson: String, existingCoursesJson: String, periodCount: Int): String {
        val draft = json.decodeFromString<ImportDraft>(draftJson)
        val existing = json.decodeFromString<List<Course>>(existingCoursesJson)
        val review = ImportReviewer.review(draft, existing, periodCount)
        val result = BridgeReview(
            entries = review.entries.map { entry ->
                BridgeEntry(
                    draftId = entry.draftId,
                    original = entry.original,
                    normalized = entry.normalized,
                    errors = entry.errors,
                    duplicates = entry.duplicates,
                    conflicts = entry.conflicts,
                    valid = entry.valid,
                    hasWarnings = entry.hasWarnings,
                )
            },
            issues = review.issues,
        )
        return json.encodeToString(result)
    }

    fun findConflicts(coursesJson: String, candidateJson: String): String {
        val existing = runCatching { json.decodeFromString<List<Course>>(coursesJson) }.getOrDefault(emptyList())
        val candidate = runCatching { json.decodeFromString<Course>(candidateJson) }.getOrNull()
            ?: return "[]"
        val conflicts = ConflictDetector.detect(candidate, existing)
        return json.encodeToString(conflicts.map { it.toBridge() })
    }

    fun encodeCourses(coursesJson: String): String {
        val courses = runCatching { json.decodeFromString<List<Course>>(coursesJson) }.getOrDefault(emptyList())
        return json.encodeToString(courses)
    }

    fun encodeBackup(coursesJson: String, exportedAtEpochMs: Long): String {
        val courses = json.decodeFromString<List<Course>>(coursesJson)
        return CourseBackupCodec.encode(courses, exportedAtEpochMs)
    }

    @Throws(Exception::class)
    fun decodeBackup(text: String): String = json.encodeToString(CourseBackupCodec.decode(text))

    @Throws(Exception::class)
    fun encodeWidgetSnapshot(settingsJson: String, coursesJson: String, savedAtEpochMs: Long): String {
        val settings = decodeSettings(settingsJson)
        val courses = json.decodeFromString<List<Course>>(coursesJson)
        val snapshot = WidgetSnapshot(
            semesterName = settings.semesterName,
            firstWeekStart = settings.activeTimetable.firstWeekStart,
            weekStart = settings.weekStart,
            periods = settings.periods,
            courses = courses,
            savedAtEpochMs = savedAtEpochMs,
        )
        return WidgetSnapshotCodec.encode(snapshot)
    }

    fun resolveWidget(snapshotJson: String, nowIso: String): String {
        val snapshot = WidgetSnapshotCodec.decode(snapshotJson)
            ?: return json.encodeToString(BridgeWidgetState())
        val now = runCatching { LocalDateTime.parse(nowIso) }.getOrNull()
            ?: return json.encodeToString(BridgeWidgetState())
        val state = ScheduleResolver.resolve(snapshot, now)
        return json.encodeToString(
            BridgeWidgetState(
                current = state.current.map { it.toBridge() },
                next = state.next?.map { it.toBridge() },
                week = state.week,
            ),
        )
    }

    fun nextWidgetUpdateLocal(snapshotJson: String, nowIso: String): String? {
        val snapshot = WidgetSnapshotCodec.decode(snapshotJson) ?: return null
        val now = runCatching { LocalDateTime.parse(nowIso) }.getOrNull() ?: return null
        return runCatching { ScheduleResolver.nextUpdateAt(snapshot, now)?.toString() }.getOrNull()
    }

    fun parseByoResponse(body: String, imageSource: Boolean): String {
        fun fail(message: String): String =
            json.encodeToString(BridgeByoResult(ok = false, error = message))
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return fail("API 响应格式不是 JSON")
        val content = runCatching {
            root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return fail("API 响应中没有可读的识别结果")
        val unwrapped = content.trim()
            .removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```").trim()
        val start = unwrapped.indexOf('{')
        val end = unwrapped.lastIndexOf('}')
        if (start < 0 || end <= start) return fail("API 未返回课表 JSON，请更换模型后重试")
        val payload = runCatching {
            json.decodeFromString<ByoPayload>(unwrapped.substring(start, end + 1))
        }.getOrNull() ?: return fail("API 返回的课表结构不符合约定，请手动添加或重试")
        val source = if (imageSource) ImportSource.BYO_IMAGE else ImportSource.BYO_TEXT
        val label = if (imageSource) "用户 API 识别 · 截图" else "用户 API 识别 · 表格文本"
        val prefix = if (imageSource) "byo-image" else "byo-text"
        val palette = listOf(
            0xFF4F7CAC, 0xFFD17A5E, 0xFF5F9E74, 0xFF8B6FA8,
            0xFFC49A3A, 0xFF4E9AA5, 0xFFB8647A, 0xFF7A8F49,
        )
        val drafts = payload.courses.mapIndexed { index, item ->
            DraftCourse(
                draftId = "$prefix-${index + 1}",
                course = Course(
                    id = 0,
                    name = item.name.trim(),
                    teacher = item.teacher.trim(),
                    room = item.room.trim(),
                    note = item.note.trim(),
                    colorArgb = palette[index % palette.size],
                    dayOfWeek = item.dayOfWeek,
                    startPeriod = item.startPeriod,
                    endPeriod = item.endPeriod,
                    weeks = item.weeks.trim(),
                    scheduleType = when (item.scheduleType?.trim()?.uppercase()) {
                        "RESCHEDULED", "调课" -> ScheduleType.RESCHEDULED
                        "MAKEUP", "补课" -> ScheduleType.MAKEUP
                        else -> ScheduleType.REGULAR
                    },
                ),
                rawText = item.rawText.orEmpty(),
            )
        }
        val issues = payload.issues.map {
            DraftIssue(message = it.message.ifBlank { "AI 识别提示" }, rawText = it.rawText)
        }
        val draft = ImportDraft(
            source = source,
            sourceLabel = label,
            courses = drafts,
            issues = issues,
        )
        return json.encodeToString(BridgeByoResult(ok = true, draftJson = json.encodeToString(draft)))
    }

    private fun decodeSettings(settingsJson: String): AppSettings =
        json.decodeFromString(settingsJson)

    private fun ScheduleConflict.toBridge() = BridgeConflict(
        otherCourseId = otherCourseId,
        otherCourseName = otherCourseName,
        dayOfWeek = dayOfWeek,
        overlapStartPeriod = overlapStartPeriod,
        overlapEndPeriod = overlapEndPeriod,
        overlapWeeks = overlapWeeks,
    )

    private fun ScheduledClass.toBridge() = BridgeWidgetClass(
        course = course,
        date = date.toString(),
        week = week,
        startTime = "${pad2(start.hour)}:${pad2(start.minute)}",
        endTime = "${pad2(end.hour)}:${pad2(end.minute)}",
    )

    private fun pad2(value: Int): String = if (value < 10) "0$value" else value.toString()
}
