package com.enderman112.course

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enderman112.course.core.byo.ByoApiConfig
import com.enderman112.course.core.byo.ByoDefaults
import com.enderman112.course.core.byo.ByoImportFlow
import com.enderman112.course.core.byo.ByoOutcome
import com.enderman112.course.core.byo.ByoRecognizer
import com.enderman112.course.core.data.CourseBackupCodec
import com.enderman112.course.core.domain.ConflictDetector
import com.enderman112.course.core.domain.ScheduleConflict
import com.enderman112.course.core.imports.CourseLineParser
import com.enderman112.course.core.imports.DraftCourse
import com.enderman112.course.core.imports.ImportCommitResult
import com.enderman112.course.core.imports.ImportCoordinator
import com.enderman112.course.core.imports.ImportDraft
import com.enderman112.course.core.imports.ImportSession
import com.enderman112.course.core.imports.ImportSource
import com.enderman112.course.core.imports.ImportTextFormat
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.repository.CourseRepository
import com.enderman112.course.core.security.ApiKeyStore
import com.enderman112.course.core.settings.ApiPreset
import com.enderman112.course.core.settings.AppSettings
import com.enderman112.course.core.settings.SettingsRepository
import com.enderman112.course.core.settings.SettingsVersions
import com.enderman112.course.core.settings.ThemeMode
import com.enderman112.course.core.settings.normalizeDateInput
import com.enderman112.course.core.settings.TimetableSpacing
import com.enderman112.course.core.zf.ZfAdapterConfig
import com.enderman112.course.core.zf.ZfTimetableParser
import com.enderman112.course.core.zf.AdaptationReportBuilder
import com.enderman112.course.core.zf.VisibleTableTextExtractor
import com.enderman112.course.data.adapter.AdapterConfigSource
import com.enderman112.course.data.importing.ImagePreparer
import com.enderman112.course.data.importing.ImportFileReader
import com.enderman112.course.widget.WidgetSnapshotSyncer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject

data class PendingMove(
    val target: Course,
    val conflicts: List<ScheduleConflict>,
)

data class ByoFailure(
    val message: String,
    val canRetry: Boolean = true,
)

@HiltViewModel
class AppViewModel @Inject constructor(
    private val courseRepository: CourseRepository,
    private val settingsRepository: SettingsRepository,
    private val apiKeyStore: ApiKeyStore,
    private val importFileReader: ImportFileReader,
    private val imagePreparer: ImagePreparer,
    private val widgetSyncer: WidgetSnapshotSyncer,
    private val byoRecognizer: ByoRecognizer,
    private val adapterConfigSource: AdapterConfigSource,
) : ViewModel() {
    private val coordinator = ImportCoordinator(courseRepository)
    private val byoFlow = ByoImportFlow(byoRecognizer)

    val adapterConfigs: List<ZfAdapterConfig> by lazy { adapterConfigSource.configs }
    val adapterConfig: ZfAdapterConfig? get() = adapterConfigs.firstOrNull()
    fun adapterById(id: String?): ZfAdapterConfig? = adapterConfigs.firstOrNull { it.id == id }

    val courses: StateFlow<List<Course>> = courseRepository.courses
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val courseCounts: StateFlow<Map<Long, Int>> = courseRepository.courseCounts
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _hasApiKey = MutableStateFlow(false)
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _importSession = MutableStateFlow<ImportSession?>(null)
    val importSession: StateFlow<ImportSession?> = _importSession.asStateFlow()

    private val _importBusy = MutableStateFlow(false)
    val importBusy: StateFlow<Boolean> = _importBusy.asStateFlow()

    private val _pendingMove = MutableStateFlow<PendingMove?>(null)
    val pendingMove: StateFlow<PendingMove?> = _pendingMove.asStateFlow()

    private val _byoBusy = MutableStateFlow(false)
    val byoBusy: StateFlow<Boolean> = _byoBusy.asStateFlow()

    private val _byoError = MutableStateFlow<ByoFailure?>(null)
    val byoError: StateFlow<ByoFailure?> = _byoError.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            _hasApiKey.value = withContext(Dispatchers.IO) {
                runCatching { !apiKeyStore.load().isNullOrBlank() }.getOrDefault(false)
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    // ---------- Course editing ----------

    fun findConflicts(candidate: Course, excludeDraftId: String? = null): List<ScheduleConflict> {
        val existing = courses.value
        // Only the review screen (excludeDraftId != null) should see other import drafts.
        // Manual course editing must compare against the real, persisted timetable only.
        val otherDrafts = if (excludeDraftId == null) {
            emptyList()
        } else {
            importSession.value?.draft?.courses
                ?.filter { it.draftId != excludeDraftId }
                ?.map { it.course }
                .orEmpty()
        }
        return ConflictDetector.detect(candidate, existing + otherDrafts)
    }

    fun saveManualCourse(course: Course, onSaved: () -> Unit) {
        viewModelScope.launch {
            runCatching {
                if (course.id == 0L) courseRepository.add(course) else courseRepository.update(course)
                refreshWidgetQuietly()
            }.onSuccess {
                _message.value = "已保存"
                onSaved()
            }.onFailure {
                _message.value = "保存失败，请重试"
            }
        }
    }

    fun deleteCourse(courseId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            runCatching {
                courseRepository.delete(courseId)
                refreshWidgetQuietly()
            }.onSuccess {
                _message.value = "已删除"
                onDeleted()
            }.onFailure {
                _message.value = "删除失败，请重试"
            }
        }
    }

    fun requestMove(course: Course, targetDay: Int, targetStart: Int) {
        val duration = course.endPeriod - course.startPeriod
        val periodCount = settings.value.periods.size
        val start = targetStart.coerceIn(1, (periodCount - duration).coerceAtLeast(1))
        val target = course.copy(
            dayOfWeek = targetDay.coerceIn(1, 7),
            startPeriod = start,
            endPeriod = start + duration,
        )
        val conflicts = ConflictDetector.detect(target, courses.value)
        if (conflicts.isEmpty()) {
            viewModelScope.launch {
                runCatching {
                    courseRepository.update(target)
                    refreshWidgetQuietly()
                }.onFailure { _message.value = "移动失败，请重试" }
            }
        } else {
            _pendingMove.value = PendingMove(target, conflicts)
        }
    }

    fun confirmPendingMove() {
        val pending = _pendingMove.value ?: return
        _pendingMove.value = null
        viewModelScope.launch {
            runCatching {
                courseRepository.update(pending.target)
                refreshWidgetQuietly()
            }.onFailure { _message.value = "移动失败，请重试" }
        }
    }

    fun dismissPendingMove() {
        _pendingMove.value = null
    }

    fun conflictLabel(conflict: ScheduleConflict): String =
        "《${conflict.otherCourseName.ifBlank { "未命名课程" }}》 " +
            "${weekdayLabel(conflict.dayOfWeek)} 第${conflict.overlapStartPeriod}-${conflict.overlapEndPeriod}节，" +
            "第${ImportTextFormat.formatWeekList(conflict.overlapWeeks)}周"

    // ---------- Import: every source funnels into ImportCoordinator.prepare -> review -> commit ----------

    fun importZhengHtml(html: String, onReady: () -> Unit) {
        viewModelScope.launch {
            val config = adapterConfig
            if (config == null) {
                _message.value = "教务适配配置加载失败"
                return@launch
            }
            val draft = withContext(Dispatchers.Default) {
                ZfTimetableParser.parse(html, config).copy(
                    source = ImportSource.DIRECT_ZHENG,
                    sourceLabel = "教务直连 · ${config.systemLabel}",
                )
            }
            if (presentDraft(draft)) onReady()
        }
    }

    fun importPastedText(raw: String, onReady: () -> Unit) {
        if (raw.isBlank()) {
            _message.value = "请先粘贴课表文本"
            return
        }
        viewModelScope.launch {
            val draft = withContext(Dispatchers.Default) {
                val looksLikeHtml = Regex("""(?i)<(table|html|div|tr|td)\b""").containsMatchIn(raw)
                if (looksLikeHtml) {
                    val config = adapterConfig
                    if (config == null) {
                        null
                    } else {
                        ZfTimetableParser.parse(raw, config).copy(
                            source = ImportSource.PASTE_TEXT,
                            sourceLabel = "粘贴文本 · ${config.systemLabel}",
                        )
                    }
                } else {
                    CourseLineParser.parse(raw, ImportSource.PASTE_TEXT).copy(sourceLabel = "粘贴文本")
                }
            }
            if (draft == null) {
                _message.value = "教务适配配置加载失败"
            } else if (presentDraft(draft)) {
                onReady()
            }
        }
    }

    fun importFromFile(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            _importBusy.value = true
            try {
                val file = withContext(Dispatchers.IO) { importFileReader.readText(uri) }
                    .getOrElse {
                        _message.value = it.message ?: "文件读取失败"
                        return@launch
                    }
                val draft = withContext(Dispatchers.Default) { draftFromFile(file.name, file.text) }
                if (presentDraft(draft)) onReady()
            } catch (e: IllegalArgumentException) {
                _message.value = e.message ?: "文件内容无法解析"
            } catch (_: Exception) {
                _message.value = "文件导入失败，请检查文件后重试"
            } finally {
                _importBusy.value = false
            }
        }
    }

    private fun draftFromFile(name: String, text: String): ImportDraft {
        val lower = name.lowercase()
        val trimmed = text.trimStart()
        return when {
            lower.endsWith(".json") || lower.endsWith(".course.json") || trimmed.startsWith("{") -> {
                val courses = runCatching { CourseBackupCodec.decode(trimmed) }.getOrElse {
                    throw IllegalArgumentException("JSON 备份文件无法解析，请确认由本 App 导出")
                }
                ImportDraft(
                    source = ImportSource.JSON_BACKUP,
                    sourceLabel = "JSON 备份 · $name",
                    courses = courses.mapIndexed { index, course ->
                        DraftCourse("json-${index + 1}", course.copy(id = 0))
                    },
                )
            }
            lower.endsWith(".html") || lower.endsWith(".htm") || Regex("""(?i)<(table|html|tr|td)\b""").containsMatchIn(text) -> {
                val config = adapterConfig ?: throw IllegalArgumentException("教务适配配置加载失败")
                ZfTimetableParser.parse(text, config).copy(
                    source = ImportSource.FILE_HTML,
                    sourceLabel = "文件导入 · ${config.systemLabel} · $name",
                )
            }
            else -> CourseLineParser.parse(text, ImportSource.PASTE_TEXT).copy(
                sourceLabel = "文本文件 · $name",
            )
        }
    }

    fun importBackupJson(text: String, onReady: () -> Unit) {
        viewModelScope.launch {
            try {
                val draft = withContext(Dispatchers.Default) { draftFromFile("备份.json", text) }
                if (presentDraft(draft)) onReady()
            } catch (e: IllegalArgumentException) {
                _message.value = e.message ?: "JSON 备份文件无法解析"
            }
        }
    }

    private suspend fun presentDraft(draft: ImportDraft): Boolean = try {
        val periodCount = settingsRepository.current().periods.size
        val session = withContext(Dispatchers.Default) { coordinator.prepare(draft, periodCount) }
        _importSession.value = session
        true
    } catch (_: Exception) {
        _message.value = "生成校对预览失败，请重试"
        false
    }

    fun replaceImportDraft(draft: ImportDraft) {
        val session = _importSession.value ?: return
        _importSession.value = coordinator.revise(session, draft)
    }

    fun updateImportCourse(draftId: String, course: Course) {
        val session = _importSession.value ?: return
        val draft = session.draft.copy(
            courses = session.draft.courses.map { entry ->
                if (entry.draftId == draftId) entry.copy(course = course) else entry
            },
        )
        _importSession.value = coordinator.revise(session, draft)
    }

    fun removeImportCourse(draftId: String) {
        val session = _importSession.value ?: return
        val draft = session.draft.copy(
            courses = session.draft.courses.filterNot { it.draftId == draftId },
            issues = session.draft.issues.filterNot { it.draftId == draftId },
        )
        _importSession.value = coordinator.revise(session, draft)
    }

    fun removeImportIssue(index: Int) {
        val session = _importSession.value ?: return
        val issues = session.draft.issues.toMutableList()
        if (index !in issues.indices) return
        issues.removeAt(index)
        _importSession.value = coordinator.revise(session, session.draft.copy(issues = issues))
    }

    fun confirmImport(
        selectedDraftIds: Set<String>? = null,
        replaceExisting: Boolean,
        onDone: (ImportCommitResult) -> Unit,
    ) {
        val session = _importSession.value ?: return
        if (_importBusy.value) return
        viewModelScope.launch {
            _importBusy.value = true
            try {
                val periodCount = settingsRepository.current().periods.size
                val result = withContext(Dispatchers.Default) {
                    coordinator.commit(
                        session = session.copy(periodCount = periodCount),
                        selectedDraftIds = selectedDraftIds,
                        replaceExisting = replaceExisting,
                    )
                }
                val institution = session.draft.institutionName.trim()
                if (institution.isNotEmpty()) {
                    // Courses are already saved; a school-name refresh failure must not make
                    // the import look failed. The user can still edit the name per timetable.
                    try {
                        val current = settingsRepository.current()
                        val active = current.activeTimetable
                        if (active.schoolName != institution) {
                            settingsRepository.updateTimetable(
                                id = active.id,
                                name = active.name,
                                semesterName = active.semesterName,
                                firstWeekStart = active.firstWeekStartDate,
                                weekStart = active.weekStart,
                                schoolName = institution,
                            )
                        }
                    } catch (_: Exception) {
                        // Keep the import successful; the user can edit the school name later.
                    }
                }
                refreshWidgetQuietly()
                _importSession.value = null
                val skipped = if (result.skippedCount > 0) "，跳过 ${result.skippedCount} 项无效/未选课程" else ""
                _message.value = "已导入 ${result.savedCount} 门课程$skipped"
                _importBusy.value = false
                onDone(result)
            } catch (e: IllegalArgumentException) {
                _message.value = e.message ?: "没有可导入的有效课程"
            } catch (_: Exception) {
                _message.value = "导入保存失败，课程未写入，请重试"
            } finally {
                _importBusy.value = false
            }
        }
    }

    fun discardImport() {
        _importSession.value = null
        _byoError.value = null
    }

    // ---------- BYO API ----------

    fun recognizeByoText(text: String, onReady: () -> Unit) {
        viewModelScope.launch {
            _byoBusy.value = true
            _byoError.value = null
            try {
                val config = readByoConfig()
                when (val outcome = byoFlow.recognizeText(text, config)) {
                    is ByoOutcome.Ready -> {
                        if (presentDraft(outcome.draft)) onReady() else _byoError.value = ByoFailure("生成校对预览失败，请重试")
                    }
                    is ByoOutcome.NeedsManualFallback -> _byoError.value = ByoFailure(outcome.message, outcome.canRetry)
                }
            } finally {
                _byoBusy.value = false
            }
        }
    }

    /**
     * Extracts only the timetable table's visible text on device, then sends that text
     * (never the raw HTML, page URL or any cookie) through the BYO recognizer.
     */
    fun recognizeByoFromHtml(
        html: String,
        onReady: () -> Unit,
        onNeedsFallback: () -> Unit,
    ) {
        viewModelScope.launch {
            _byoBusy.value = true
            _byoError.value = null
            try {
                val text = withContext(Dispatchers.Default) {
                    adapterConfig?.let { VisibleTableTextExtractor.extract(html, it) }.orEmpty()
                }
                if (text.isBlank()) {
                    _byoError.value = ByoFailure(
                        "当前页没有读取到课表表格。请进入个人课表页并确认表格已经显示，再重试；也可以改为手动编辑。",
                        canRetry = false,
                    )
                    onNeedsFallback()
                    return@launch
                }
                when (val outcome = byoFlow.recognizeText(text, readByoConfig())) {
                    is ByoOutcome.Ready -> {
                        if (presentDraft(outcome.draft)) {
                            onReady()
                        } else {
                            _byoError.value = ByoFailure("生成校对预览失败，请重试")
                            onNeedsFallback()
                        }
                    }
                    is ByoOutcome.NeedsManualFallback -> {
                        _byoError.value = ByoFailure(outcome.message, outcome.canRetry)
                        onNeedsFallback()
                    }
                }
            } finally {
                _byoBusy.value = false
            }
        }
    }

    fun recognizeByoImage(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            _byoBusy.value = true
            _byoError.value = null
            try {
                val bytes = withContext(Dispatchers.IO) { imagePreparer.prepare(uri) }.getOrElse {
                    _byoError.value = ByoFailure(it.message ?: "无法读取所选截图，请重试")
                    return@launch
                }
                val config = readByoConfig()
                when (val outcome = byoFlow.recognizeImage(bytes, config)) {
                    is ByoOutcome.Ready -> {
                        if (presentDraft(outcome.draft)) onReady() else _byoError.value = ByoFailure("生成校对预览失败，请重试")
                    }
                    is ByoOutcome.NeedsManualFallback -> _byoError.value = ByoFailure(outcome.message, outcome.canRetry)
                }
            } finally {
                _byoBusy.value = false
            }
        }
    }

    fun clearByoError() {
        _byoError.value = null
    }

    private suspend fun readByoConfig(): ByoApiConfig {
        val current = settingsRepository.current()
        val key = withContext(Dispatchers.IO) { apiKeyStore.load() }.orEmpty()
        return ByoApiConfig(baseUrl = current.apiBaseUrl, apiKey = key, model = current.apiModel)
    }

    // ---------- Settings ----------

    fun updateSemester(name: String) {
        if (name.isBlank()) {
            _message.value = "学期名称不能为空"
            return
        }
        viewModelScope.launch {
            runCatching { settingsRepository.updateSemester(name) }
                .onSuccess { _message.value = "学期名称已保存" }
                .onFailure { _message.value = "保存失败，请重试" }
        }
    }

    fun updateFirstWeekStart(raw: String) {
        val date = try {
            LocalDate.parse(normalizeDateInput(raw))
        } catch (_: DateTimeParseException) {
            _message.value = "第一周起始日格式应为 yyyy-MM-dd"
            return
        }
        viewModelScope.launch {
            runCatching { settingsRepository.updateFirstWeekStart(date) }
                .onSuccess { _message.value = "第一周起始日已保存" }
                .onFailure { _message.value = "保存失败，请重试" }
        }
    }

    fun updateWeekStart(isoDay: Int) {
        viewModelScope.launch {
            runCatching { settingsRepository.updateWeekStart(isoDay) }
                .onFailure { _message.value = "保存失败，请重试" }
        }
    }

    fun updateTheme(mode: ThemeMode) {
        viewModelScope.launch {
            runCatching { settingsRepository.updateTheme(mode) }
                .onFailure { _message.value = "保存失败，请重试" }
        }
    }

    fun updateTimetableSpacing(spacing: TimetableSpacing) {
        viewModelScope.launch {
            runCatching { settingsRepository.updateTimetableSpacing(spacing) }
                .onFailure { _message.value = "保存失败，请重试" }
        }
    }

    fun savePeriods(periods: List<PeriodTime>, onSaved: () -> Unit) {
        viewModelScope.launch {
            val current = settingsRepository.current()
            val active = current.activePeriodSchedule
            val error = persistPeriodSchedule(active.id, active.name, periods)
            if (error == null) {
                _message.value = "节次作息已保存"
                onSaved()
            } else {
                _message.value = error
            }
        }
    }

    fun savePeriodSchedule(
        id: Long,
        name: String,
        periods: List<PeriodTime>,
        onFinished: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val error = persistPeriodSchedule(id, name, periods)
            _message.value = if (error == null) "作息已保存" else error
            onFinished(error)
        }
    }

    private suspend fun persistPeriodSchedule(
        id: Long,
        name: String,
        periods: List<PeriodTime>,
    ): String? = try {
        val normalized = SettingsVersions.normalizePeriods(periods)
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "作息名称不能为空" }
        val current = settingsRepository.current()
        require(current.periodSchedules.none { it.id != id && it.name == trimmed }) {
            "已存在同名作息，请换一个名称"
        }
        require(current.periodSchedules.any { it.id == id }) { "作息版本不存在" }
        if (id == current.activePeriodScheduleId) {
            requireCoursesFit(courseRepository.allCourses(), normalized.size)
        }
        settingsRepository.updatePeriodSchedule(id, trimmed, normalized)
        if (id == current.activePeriodScheduleId) refreshWidgetQuietly()
        null
    } catch (e: IllegalArgumentException) {
        e.message ?: "保存失败，请检查输入"
    } catch (_: Exception) {
        "保存失败，请重试"
    }

    fun createPeriodSchedule(
        name: String,
        periods: List<PeriodTime>,
        activate: Boolean = true,
        onFinished: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val error = try {
                val normalized = SettingsVersions.normalizePeriods(periods)
                val trimmed = name.trim()
                require(trimmed.isNotEmpty()) { "作息名称不能为空" }
                val current = settingsRepository.current()
                require(current.periodSchedules.none { it.name == trimmed }) {
                    "已存在同名作息，请换一个名称"
                }
                if (activate) requireCoursesFit(courseRepository.allCourses(), normalized.size)
                settingsRepository.createPeriodSchedule(trimmed, normalized, activate)
                if (activate) {
                    clearVersionTransientState()
                    refreshWidgetQuietly()
                }
                null
            } catch (e: IllegalArgumentException) {
                e.message ?: "保存失败，请检查输入"
            } catch (_: Exception) {
                "保存失败，请重试"
            }
            _message.value = if (error == null) "作息已保存" else error
            onFinished(error)
        }
    }

    fun switchPeriodSchedule(id: Long) {
        viewModelScope.launch {
            try {
                val current = settingsRepository.current()
                val target = current.periodSchedules.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("作息版本不存在")
                if (current.activePeriodScheduleId == id) {
                    _message.value = "正在使用作息《${target.name}》"
                    return@launch
                }
                requireCoursesFit(courseRepository.allCourses(), target.periods.size)
                settingsRepository.switchPeriodSchedule(id)
                clearVersionTransientState()
                refreshWidgetQuietly()
                _message.value = "已切换到作息《${target.name}》"
            } catch (e: IllegalArgumentException) {
                _message.value = e.message ?: "切换失败"
            } catch (_: Exception) {
                _message.value = "切换失败，请重试"
            }
        }
    }

    fun deletePeriodSchedule(id: Long) {
        viewModelScope.launch {
            try {
                val current = settingsRepository.current()
                require(current.periodSchedules.size > 1) { "至少保留一套作息" }
                val target = current.periodSchedules.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("作息版本不存在")
                if (current.activePeriodScheduleId == id) {
                    val courses = courseRepository.allCourses()
                    val index = current.periodSchedules.indexOfFirst { it.id == id }
                    val remaining = current.periodSchedules.filterNot { it.id == id }
                    val cutoff = index.coerceAtMost(remaining.size)
                    val ordered = remaining.drop(cutoff) + remaining.take(cutoff)
                    val replacement = ordered.firstOrNull { schedule ->
                        courses.none { it.endPeriod > schedule.periods.size }
                    } ?: throw IllegalArgumentException(
                        "没有其他作息能容纳当前课表的全部节次；请先新建或调大作息，或调整课程",
                    )
                    settingsRepository.deletePeriodSchedule(id, replacement.id)
                    clearVersionTransientState()
                    refreshWidgetQuietly()
                    _message.value = "已删除当前作息，切换到《${replacement.name}》"
                } else {
                    settingsRepository.deletePeriodSchedule(id, null)
                    _message.value = "已删除作息《${target.name}》"
                }
            } catch (e: IllegalArgumentException) {
                _message.value = e.message ?: "删除失败"
            } catch (_: Exception) {
                _message.value = "删除失败，请重试"
            }
        }
    }

    // ---------- Timetable versions ----------

    fun createTimetable(
        name: String,
        semesterName: String,
        firstWeekStartRaw: String,
        weekStart: Int,
        copyFromId: Long?,
        schoolName: String = "",
        onFinished: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val error = try {
                val first = parseDateOrThrow(firstWeekStartRaw)
                val trimmedName = name.trim()
                val semester = semesterName.trim()
                require(trimmedName.isNotEmpty()) { "课表名称不能为空" }
                require(semester.isNotEmpty()) { "学期名称不能为空" }
                require(weekStart in 1..7) { "每周起始日无效" }
                val current = settingsRepository.current()
                require(current.timetableVersions.none { it.name == trimmedName }) {
                    "已存在同名课表，请换一个名称"
                }
                val source = copyFromId?.let { id ->
                    current.timetableVersions.firstOrNull { it.id == id }
                        ?: throw IllegalArgumentException("要复制的课表不存在")
                }
                val sourceCourses = source?.let { courseRepository.allCoursesFor(it.id) }.orEmpty()
                if (source != null) requireCoursesFit(sourceCourses, current.periods.size)
                val created = settingsRepository.createTimetable(
                    name = trimmedName,
                    semesterName = semester,
                    firstWeekStart = first,
                    weekStart = weekStart,
                    activate = false,
                    schoolName = schoolName.trim(),
                )
                try {
                    if (source != null) courseRepository.copyCourses(source.id, created.id)
                    switchTimetableInternal(created.id)
                } catch (e: Exception) {
                    runCatching { courseRepository.deleteCoursesForTimetable(created.id) }
                    runCatching { settingsRepository.deleteTimetable(created.id) }
                    throw e
                }
                _message.value = if (source != null) {
                    "已复制并切换到《${created.name}》，共 ${sourceCourses.size} 门课程"
                } else {
                    "已新建并切换到《${created.name}》"
                }
                null
            } catch (e: IllegalArgumentException) {
                e.message ?: "保存失败，请检查输入"
            } catch (_: Exception) {
                "保存失败，请重试"
            }
            if (error != null) _message.value = error
            onFinished(error)
        }
    }

    fun updateTimetable(
        id: Long,
        name: String,
        semesterName: String,
        firstWeekStartRaw: String,
        weekStart: Int,
        schoolName: String,
        onFinished: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val error = try {
                val first = parseDateOrThrow(firstWeekStartRaw)
                val trimmedName = name.trim()
                val semester = semesterName.trim()
                require(trimmedName.isNotEmpty()) { "课表名称不能为空" }
                require(semester.isNotEmpty()) { "学期名称不能为空" }
                require(weekStart in 1..7) { "每周起始日无效" }
                val current = settingsRepository.current()
                require(current.timetableVersions.any { it.id == id }) { "课表版本不存在" }
                require(current.timetableVersions.none { it.id != id && it.name == trimmedName }) {
                    "已存在同名课表，请换一个名称"
                }
                settingsRepository.updateTimetable(
                    id = id,
                    name = trimmedName,
                    semesterName = semester,
                    firstWeekStart = first,
                    weekStart = weekStart,
                    schoolName = schoolName.trim(),
                )
                refreshWidgetQuietly()
                _message.value = "课表信息已保存"
                null
            } catch (e: IllegalArgumentException) {
                e.message ?: "保存失败，请检查输入"
            } catch (_: Exception) {
                "保存失败，请重试"
            }
            if (error != null) _message.value = error
            onFinished(error)
        }
    }

    fun switchTimetable(id: Long) {
        viewModelScope.launch {
            try {
                val current = settingsRepository.current()
                val target = current.timetableVersions.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("课表版本不存在")
                if (current.activeTimetableId == id) {
                    _message.value = "正在使用《${target.name}》"
                    return@launch
                }
                switchTimetableInternal(id)
                _message.value = "已切换到《${target.name}》"
            } catch (e: IllegalArgumentException) {
                _message.value = e.message ?: "切换失败"
            } catch (_: Exception) {
                _message.value = "切换失败，请重试"
            }
        }
    }

    fun deleteTimetable(id: Long) {
        viewModelScope.launch {
            try {
                val current = settingsRepository.current()
                require(current.timetableVersions.size > 1) { "至少保留一个课表版本" }
                val target = current.timetableVersions.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("课表版本不存在")
                val wasActive = current.activeTimetableId == id
                val nextId = if (wasActive) SettingsVersions.activeTimetableIdAfterDelete(current, id) else current.activeTimetableId
                if (wasActive) requireCoursesFit(courseRepository.allCoursesFor(nextId), current.periods.size)
                courseRepository.deleteCoursesForTimetable(id)
                settingsRepository.deleteTimetable(id)
                if (wasActive) {
                    clearVersionTransientState()
                    refreshWidgetQuietly()
                    val nextName = settingsRepository.current().activeTimetable.name
                    _message.value = "已删除《${target.name}》，切换到《$nextName》"
                } else {
                    _message.value = "已删除课表《${target.name}》"
                }
            } catch (e: IllegalArgumentException) {
                _message.value = e.message ?: "删除失败"
            } catch (_: Exception) {
                _message.value = "删除失败，请重试"
            }
        }
    }

    private suspend fun switchTimetableInternal(id: Long) {
        val current = settingsRepository.current()
        require(current.timetableVersions.any { it.id == id }) { "课表版本不存在" }
        if (current.activeTimetableId == id) return
        requireCoursesFit(courseRepository.allCoursesFor(id), current.periods.size)
        settingsRepository.switchTimetable(id)
        clearVersionTransientState()
        refreshWidgetQuietly()
    }

    private fun parseDateOrThrow(raw: String): LocalDate = try {
        LocalDate.parse(normalizeDateInput(raw))
    } catch (_: DateTimeParseException) {
        throw IllegalArgumentException("第一周起始日格式应为 yyyy-MM-dd")
    }

    private fun requireCoursesFit(courses: List<Course>, periodCount: Int) {
        val tooLong = courses.filter { it.endPeriod > periodCount }.maxByOrNull { it.endPeriod } ?: return
        throw IllegalArgumentException(
            "《${tooLong.name.ifBlank { "未命名课程" }}》上到第 ${tooLong.endPeriod} 节，" +
                "而目标作息只有 $periodCount 节。请先切换到节数足够的作息，或调整课程。",
        )
    }

    private fun clearVersionTransientState() {
        _importSession.value = null
        _pendingMove.value = null
        _byoError.value = null
    }

    fun saveApiConfig(
        preset: ApiPreset,
        baseUrlInput: String,
        modelInput: String,
        newKey: String?,
        onFinished: (String?) -> Unit,
    ) {
        val baseUrl = if (preset == ApiPreset.DEEPSEEK) ByoDefaults.DEEPSEEK_BASE_URL else baseUrlInput.trim().trimEnd('/')
        val model = if (preset == ApiPreset.DEEPSEEK) ByoDefaults.DEEPSEEK_MODEL else modelInput.trim()
        val error = when {
            !baseUrl.startsWith("https://", ignoreCase = true) -> "Base URL 必须以 https:// 开头"
            Uri.parse(baseUrl).host.isNullOrBlank() -> "Base URL 格式无效"
            model.isBlank() -> "模型名称不能为空"
            else -> null
        }
        if (error != null) {
            _message.value = error
            onFinished(error)
            return
        }
        viewModelScope.launch {
            try {
                val key = newKey?.trim().orEmpty()
                val configError = withContext(Dispatchers.IO) {
                    val current = settingsRepository.current()
                    val existingKey = apiKeyStore.load()
                    val endpointChanged = current.apiBaseUrl.trimEnd('/') != baseUrl
                    when {
                        key.isEmpty() && !existingKey.isNullOrBlank() && endpointChanged ->
                            "更换识别服务地址时请重新输入 API Key，避免把旧 Key 发送到新地址"
                        else -> {
                            if (key.isNotEmpty()) apiKeyStore.save(key)
                            settingsRepository.updateApiConfig(preset, baseUrl, model)
                            null
                        }
                    }
                }
                _hasApiKey.value = withContext(Dispatchers.IO) {
                    runCatching { !apiKeyStore.load().isNullOrBlank() }.getOrDefault(false)
                }
                if (configError != null) {
                    _message.value = configError
                    onFinished(configError)
                    return@launch
                }
                _message.value = if (_hasApiKey.value) "API 配置已保存" else "API 配置已保存，尚未填写 Key"
                onFinished(null)
            } catch (_: Exception) {
                val message = "API 配置保存失败，请重试"
                _message.value = message
                onFinished(message)
            }
        }
    }

    fun exportBackup(uri: Uri, onFinished: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    val all = courseRepository.allCourses()
                    CourseBackupCodec.encode(all, System.currentTimeMillis()) to all.size
                }
                withContext(Dispatchers.IO) { importFileReader.writeText(uri, text.first) }
                    .onSuccess {
                        _message.value = "已导出 ${text.second} 门课程"
                        onFinished(null)
                    }
                    .onFailure {
                        val error = "导出失败，请重试"
                        _message.value = error
                        onFinished(error)
                    }
            } catch (_: Exception) {
                val error = "导出失败，请重试"
                _message.value = error
                onFinished(error)
            }
        }
    }

    // ---------- Adapter help: sanitized, user-submitted feedback only ----------

    fun readAdapterHelpHtml(uri: Uri, onLoaded: (html: String?, error: String?) -> Unit) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { importFileReader.readText(uri) }
            file.fold(
                onSuccess = { onLoaded(it.text, null) },
                onFailure = { onLoaded(null, it.message ?: "文件读取失败") },
            )
        }
    }

    fun buildAdapterHelpReport(
        systemType: String,
        description: String,
        html: String?,
        screenshotIncluded: Boolean,
        onReady: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val nowText = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            val report = withContext(Dispatchers.Default) {
                AdaptationReportBuilder.build(
                    systemType = systemType,
                    description = description,
                    html = html,
                    screenshotIncluded = screenshotIncluded,
                    appVersion = BuildConfig.VERSION_NAME,
                    nowText = nowText,
                )
            }
            onReady(report)
        }
    }

    private suspend fun refreshWidgetQuietly() {
        try {
            widgetSyncer.syncNow()
        } catch (_: Exception) {
            // Widget refresh is best-effort; a failure must not block schedule edits.
        }
    }

}
