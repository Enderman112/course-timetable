package com.enderman112.course.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enderman112.course.AppViewModel
import com.enderman112.course.BuildConfig
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.byo.ByoDefaults
import com.enderman112.course.core.settings.ApiPreset
import com.enderman112.course.core.settings.ThemeMode
import com.enderman112.course.core.settings.TimetableSpacing
import com.enderman112.course.core.settings.normalizeDateInput
import com.enderman112.course.core.settings.parseTimetableDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onPeriods: () -> Unit,
    onPeriodSchedules: () -> Unit,
    onTimetables: () -> Unit,
    onByo: () -> Unit,
    onHelp: () -> Unit,
    onOpenReview: () -> Unit,
    onCheckUpdate: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val importBusy by viewModel.importBusy.collectAsStateWithLifecycle()
    val adapterConfig = viewModel.adapterConfig
    var showSemesterDialog by remember { mutableStateOf(false) }
    var showFirstWeekDialog by remember { mutableStateOf(false) }
    var showWeekStartDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri) { }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importFromFile(uri) {
                if (viewModel.importSession.value != null) onOpenReview()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("设置", onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            if (importBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
            ScreenSectionTitle("学期与周")
            SectionCard(padding = PaddingValues(0.dp)) {
                SettingRow(
                    icon = Icons.Rounded.Layers,
                    title = "课表版本",
                    subtitle = "当前《${settings.activeTimetable.name}》 · 每版独立保存学期、周次和课程",
                    trailingText = "${settings.timetableVersions.size} 版",
                    onClick = onTimetables,
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.Rounded.CalendarMonth,
                    title = "学期名称",
                    subtitle = settings.semesterName,
                    onClick = { showSemesterDialog = true },
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.Rounded.Event,
                    title = "第一周起始日",
                    subtitle = "${settings.firstWeekStart}（第 1 周包含这一天）",
                    onClick = { showFirstWeekDialog = true },
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.Rounded.DateRange,
                    title = "每周起始日",
                    subtitle = "周视图从 ${weekdayLabel(settings.weekStart)} 开始排列",
                    trailingText = "更改",
                    onClick = { showWeekStartDialog = true },
                )
            }

            ScreenSectionTitle("外观")
            SectionCard {
                Text(
                    "主题",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        OutlineChip(
                            text = when (mode) {
                                ThemeMode.SYSTEM -> "跟随系统"
                                ThemeMode.LIGHT -> "浅色"
                                ThemeMode.DARK -> "深色"
                            },
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.updateTheme(mode) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "课表间距",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "周视图始终整屏显示周一到周日，可在这里调整行高、列间距与卡片留白。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TimetableSpacing.entries.forEach { spacing ->
                        OutlineChip(
                            text = timetableSpacingLabel(spacing),
                            selected = settings.timetableSpacing == spacing,
                            onClick = { viewModel.updateTimetableSpacing(spacing) },
                        )
                    }
                }
            }

            ScreenSectionTitle("时间与节次")
            SectionCard(padding = PaddingValues(0.dp)) {
                SettingRow(
                    icon = Icons.Rounded.Layers,
                    title = "作息版本",
                    subtitle = "当前《${settings.activePeriodSchedule.name}》 · 多套节次时间可切换",
                    trailingText = "${settings.periodSchedules.size} 套",
                    onClick = onPeriodSchedules,
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.Rounded.Schedule,
                    title = "编辑当前作息",
                    subtitle = periodsSummary(settings.periods),
                    trailingText = "${settings.periods.size} 节",
                    onClick = onPeriods,
                )
            }

            ScreenSectionTitle("识别、数据与帮助")
            SectionCard(padding = PaddingValues(0.dp)) {
                SettingRow(
                    icon = Icons.Rounded.Key,
                    title = "用户 API 识别",
                    subtitle = "${if (settings.apiPreset == ApiPreset.DEEPSEEK) "DeepSeek" else "自定义兼容服务"} · ${settings.apiModel}",
                    trailingText = if (hasApiKey) "Key 已保存" else "未配置 Key",
                    onClick = onByo,
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.Rounded.UploadFile,
                    title = "导出课表备份",
                    subtitle = "保存为 JSON 文件，可随时再次导入",
                    onClick = {
                        val name = "course-backup-${LocalDate.now()}.json"
                        exportLauncher.launch(name)
                    },
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.Rounded.Download,
                    title = "导入 JSON 备份",
                    subtitle = "同样先进入校对页，确认后才会写入",
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    title = "适配帮助",
                    subtitle = "未适配学校？准备脱敏 HTML 或截图并提交反馈",
                    onClick = onHelp,
                )
            }

            ScreenSectionTitle("关于")
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("课表 · 基础版", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "版本 ${BuildConfig.VERSION_NAME} · 离线优先、本地存储",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (adapterConfig != null) {
                        "已加载教务适配器：${adapterConfig.schoolName} · ${adapterConfig.systemLabel}。入口配置与解析器分离，解析结果一律先校对再入库。"
                    } else {
                        "未加载教务适配器配置。仍可使用文件、粘贴、API 识别或手动添加。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            SectionCard(padding = PaddingValues(0.dp)) {
                SettingRow(
                    icon = Icons.Rounded.Refresh,
                    title = "检查更新",
                    subtitle = "从 GitHub Release 检查新版本，应用内下载并安装",
                    trailingText = "检查",
                    onClick = onCheckUpdate,
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showSemesterDialog) {
        TextEditDialog(
            title = "学期名称",
            initialValue = settings.semesterName,
            label = "学期名称",
            validate = { if (it.isBlank()) "学期名称不能为空" else null },
            onDismiss = { showSemesterDialog = false },
            onConfirm = {
                viewModel.updateSemester(it)
                showSemesterDialog = false
            },
        )
    }
    if (showFirstWeekDialog) {
        TextEditDialog(
            title = "第一周起始日",
            initialValue = settings.firstWeekStart.toString(),
            label = "日期（yyyy-MM-dd）",
            helper = "这一天所在的周会被记为第 1 周；周起始日可在上一项调整。",
            validate = {
                if (it.isBlank()) return@TextEditDialog "日期不能为空"
                if (parseTimetableDate(it) != null) null
                else "日期格式应为 yyyy-MM-dd，例如 2026-09-07"
            },
            onDismiss = { showFirstWeekDialog = false },
            onConfirm = {
                viewModel.updateFirstWeekStart(normalizeDateInput(it))
                showFirstWeekDialog = false
            },
        )
    }
    if (showWeekStartDialog) {
        WeekStartDialog(
            selected = settings.weekStart,
            onDismiss = { showWeekStartDialog = false },
            onConfirm = {
                viewModel.updateWeekStart(it)
                showWeekStartDialog = false
            },
        )
    }
}

@Composable
private fun TextEditDialog(
    title: String,
    initialValue: String,
    label: String,
    helper: String? = null,
    validate: (String) -> String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable(initialValue) { mutableStateOf(initialValue) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        error = null
                    },
                    label = { Text(label) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = (error ?: helper)?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val problem = validate(value)
                    if (problem != null) error = problem else onConfirm(value)
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun WeekStartDialog(
    selected: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var choice by remember { mutableStateOf(selected.coerceIn(1, 7)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("每周起始日") },
        text = {
            Column {
                listOf(1, 2, 3, 4, 5, 6, 7).forEach { day ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = choice == day, onClick = { choice = day })
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == day, onClick = { choice = day })
                        Text(weekdayLabel(day))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(choice) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun periodsSummary(periods: List<PeriodTime>): String {
    if (periods.isEmpty()) return "尚未设置节次时间"
    val first = periods.first()
    val last = periods.last()
    return "共 ${periods.size} 节 · ${formatMinuteOfDay(first.startMinute)}–${formatMinuteOfDay(last.endMinute)}"
}

internal fun formatMinuteOfDay(minute: Int): String =
    "%02d:%02d".format(Locale.US, minute / 60, minute % 60)

// ---------- Period settings ----------

private enum class TimeField { START, END }
private data class PeriodEdit(val index: Int, val field: TimeField)

@Composable
fun PeriodSettingsScreen(viewModel: AppViewModel, onBack: () -> Unit, onSchedules: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    var draft by remember(settings.periods) { mutableStateOf(settings.periods) }
    var editing by remember { mutableStateOf<PeriodEdit?>(null) }
    val invalid = draft.any { it.endMinute <= it.startMinute }
    val maxUsed = courses.maxOfOrNull { it.endPeriod } ?: 0
    val canRemoveLast = draft.size > 1 && draft.size > maxUsed
    val last = draft.lastOrNull()
    val canAdd = draft.size < 20 && last != null && last.endMinute + 46 <= 1439

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = "节次作息",
                onBack = onBack,
                actions = {
                    TextButton(onClick = onSchedules) { Text("版本管理") }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    if (invalid) {
                        Text(
                            "每节的结束时间必须晚于开始时间，请先调整标红的时间。",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Button(
                        onClick = { viewModel.savePeriods(draft) { onBack() } },
                        enabled = draft.isNotEmpty() && !invalid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) { Text("保存当前作息") }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            InfoBanner(
                text = "当前作息《${settings.activePeriodSchedule.name}》。这里的时间用于周/日视图、课时计算和桌面小组件；如需多套时间，可点右上角“版本管理”新建、复制或切换。",
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            draft.forEachIndexed { index, period ->
                val bad = period.endMinute <= period.startMinute
                SectionCard(
                    modifier = Modifier.padding(bottom = 9.dp),
                    padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    borderColor = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${period.period}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        TimeButton(
                            label = "开始",
                            minute = period.startMinute,
                            isError = bad,
                            onClick = { editing = PeriodEdit(index, TimeField.START) },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "至",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        TimeButton(
                            label = "结束",
                            minute = period.endMinute,
                            isError = bad,
                            onClick = { editing = PeriodEdit(index, TimeField.END) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (canAdd) {
                            val start = (last.endMinute + 10).coerceAtMost(1438)
                            val end = (start + 45).coerceAtMost(1439)
                            draft = draft + PeriodTime(draft.size + 1, start, end)
                        }
                    },
                    enabled = canAdd,
                    modifier = Modifier.weight(1f),
                ) { Text("添加一节") }
                OutlinedButton(
                    onClick = { if (canRemoveLast) draft = draft.dropLast(1) },
                    enabled = canRemoveLast,
                    modifier = Modifier.weight(1f),
                ) { Text("删除最后一节") }
            }
            if (!canRemoveLast && draft.size > 1 && draft.size <= maxUsed) {
                Text(
                    "最后一节正被课程使用（最高到第 $maxUsed 节），暂不能删除。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 18.dp),
                )
            } else {
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    editing?.let { edit ->
        val period = draft.getOrNull(edit.index)
        if (period == null) {
            editing = null
        } else {
            val initial = if (edit.field == TimeField.START) period.startMinute else period.endMinute
            TimeEditDialog(
                title = "第 ${period.period} 节 · ${if (edit.field == TimeField.START) "开始" else "结束"}时间",
                initialMinute = initial,
                onDismiss = { editing = null },
                onConfirm = { minute ->
                    draft = draft.mapIndexed { index, item ->
                        if (index == edit.index) {
                            if (edit.field == TimeField.START) item.copy(startMinute = minute)
                            else item.copy(endMinute = minute)
                        } else {
                            item
                        }
                    }
                    editing = null
                },
            )
        }
    }
}

@Composable
internal fun TimeButton(
    label: String,
    minute: Int,
    isError: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        border = BorderStroke(
            1.dp,
            if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(horizontalAlignment = Alignment.Start, modifier = Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatMinuteOfDay(minute),
                style = MaterialTheme.typography.titleMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeEditDialog(
    title: String,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = (initialMinute / 60).coerceIn(0, 23),
        initialMinute = (initialMinute % 60).coerceIn(0, 59),
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

// ---------- BYO API configuration ----------

@Composable
fun ByoConfigScreen(viewModel: AppViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    var presetName by rememberSaveable { mutableStateOf(settings.apiPreset.name) }
    var baseUrl by rememberSaveable {
        mutableStateOf(if (settings.apiPreset == ApiPreset.CUSTOM) settings.apiBaseUrl else "")
    }
    var model by rememberSaveable {
        mutableStateOf(if (settings.apiPreset == ApiPreset.CUSTOM) settings.apiModel else "")
    }
    // Never put the key into SavedState: it is transient input, not persisted settings.
    var keyInput by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val preset = if (presetName == ApiPreset.CUSTOM.name) ApiPreset.CUSTOM else ApiPreset.DEEPSEEK

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("用户 API 识别", onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoBanner(
                text = "这是教务直连失败或学校未适配时的回退路径。识别结果不会直接入库，仍会进入校对页，由你确认后保存。",
                modifier = Modifier.padding(top = 2.dp),
            )
            Text("服务类型", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlineChip(
                    text = "DeepSeek（默认）",
                    selected = preset == ApiPreset.DEEPSEEK,
                    onClick = {
                        presetName = ApiPreset.DEEPSEEK.name
                        localError = null
                    },
                )
                OutlineChip(
                    text = "自定义兼容服务",
                    selected = preset == ApiPreset.CUSTOM,
                    onClick = {
                        presetName = ApiPreset.CUSTOM.name
                        localError = null
                    },
                )
            }

            if (preset == ApiPreset.DEEPSEEK) {
                SectionCard(container = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text("DeepSeek · deepseek-flash", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Base URL：${ByoDefaults.DEEPSEEK_BASE_URL}\nModel：${ByoDefaults.DEEPSEEK_MODEL}\n接口：OpenAI 兼容的 Chat Completions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        localError = null
                    },
                    label = { Text("Base URL *") },
                    placeholder = { Text("https://example.com/v1") },
                    supportingText = { Text("仅支持 https；会自动补全 /chat/completions") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = {
                        model = it
                        localError = null
                    },
                    label = { Text("模型名称 *") },
                    placeholder = { Text("模型 ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = keyInput,
                onValueChange = {
                    keyInput = it
                    localError = null
                },
                label = { Text("API Key") },
                placeholder = {
                    Text(if (hasApiKey) "已加密保存，留空表示不修改" else "请输入 API Key")
                },
                supportingText = {
                    Text(
                        if (hasApiKey) "已通过 Android Keystore 加密保存在本机"
                        else "尚未保存 API Key；没有 Key 时无法调用识别",
                    )
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    if (keyInput.isNotEmpty()) {
                        IconButton(onClick = { keyInput = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空输入")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionCard(container = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Key 与隐私",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            "API Key 只通过 Android Keystore + EncryptedSharedPreferences 加密保存，不进入 Room、导出文件、日志或小组件快照。\n\n识别时只发送脱敏后的课表页可见表格文本，或你明确选择的一张截图；不发送 Cookie、密码、完整 HTML。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            localError?.let { message ->
                InfoBanner(
                    text = message,
                    container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            Button(
                onClick = {
                    saving = true
                    localError = null
                    viewModel.saveApiConfig(
                        preset = preset,
                        baseUrlInput = baseUrl,
                        modelInput = model,
                        newKey = keyInput.trim().takeIf { it.isNotEmpty() },
                        onFinished = { error ->
                            saving = false
                            if (error == null) {
                                keyInput = ""
                                onBack()
                            } else {
                                localError = error
                            }
                        },
                    )
                },
                enabled = !saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("保存配置")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
