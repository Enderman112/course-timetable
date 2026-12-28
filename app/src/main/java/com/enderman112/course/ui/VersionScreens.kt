package com.enderman112.course.ui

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enderman112.course.AppViewModel
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.defaultPeriods
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.settings.PeriodSchedule
import com.enderman112.course.core.settings.TimetableProfile
import com.enderman112.course.core.settings.normalizeDateInput
import com.enderman112.course.core.settings.parseTimetableDate
import java.time.LocalDate

@Composable
fun TimetableVersionsScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onCreate: (copyFromId: Long?) -> Unit,
    onEdit: (Long) -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val counts by viewModel.courseCounts.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<TimetableProfile?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("课表版本", onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            InfoBanner(
                text = "每个课表版本独立保存学校名称、年级学期、周起始日、第一周起始日和全部课程。学校导入成功会自动回填学校名称，也可点“编辑”自行修改或留空。切换版本不会互相覆盖。",
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Button(
                onClick = { onCreate(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("新建空白课表")
            }
            Spacer(Modifier.height(12.dp))
            settings.timetableVersions.forEach { profile ->
                val active = profile.id == settings.activeTimetableId
                SectionCard(
                    modifier = Modifier.padding(bottom = 10.dp),
                    padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    profile.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (active) {
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill("当前")
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            if (profile.schoolName.isNotBlank()) {
                                Text(
                                    "学校：${profile.schoolName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                profile.semesterName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "第一周 ${profile.firstWeekStart} · 每周从${weekdayLabel(profile.weekStart)}开始",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            "${counts[profile.id] ?: 0} 门课",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (!active) {
                            TextButton(
                                onClick = { viewModel.switchTimetable(profile.id) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            ) { Text("使用") }
                        }
                        OutlinedButton(
                            onClick = { onCreate(profile.id) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) { Text("复制") }
                        OutlinedButton(
                            onClick = { onEdit(profile.id) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) { Text("编辑") }
                        TextButton(
                            onClick = { pendingDelete = profile },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text("删除") }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    pendingDelete?.let { target ->
        val active = target.id == settings.activeTimetableId
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除《${target.name}》？") },
            text = {
                Text(
                    "该课表版本及其 ${counts[target.id] ?: 0} 门课程会被删除，此操作不可恢复。"
                        + if (active) " 删除后会自动切换到下一版课表；建议先用“复制”保留一份副本。" else "",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        viewModel.deleteTimetable(target.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

@Composable
fun TimetableEditorScreen(
    viewModel: AppViewModel,
    timetableId: Long?,
    copyFromId: Long?,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val counts by viewModel.courseCounts.collectAsStateWithLifecycle()
    val existing = timetableId?.let { id -> settings.timetableVersions.firstOrNull { it.id == id } }
    val copySource = copyFromId?.let { id -> settings.timetableVersions.firstOrNull { it.id == id } }
    val base = existing ?: copySource ?: settings.activeTimetable
    val isNew = timetableId == null
    val usedNames = settings.timetableVersions.map { it.name }
    var name by rememberSaveable(timetableId, copyFromId) {
        mutableStateOf(
            when {
                existing != null -> existing.name
                copySource != null -> uniqueVersionName("${copySource.name} 副本", usedNames)
                else -> uniqueVersionName("新课表", usedNames)
            },
        )
    }
    var schoolName by rememberSaveable(timetableId, copyFromId) {
        mutableStateOf(
            when {
                existing != null -> existing.schoolName
                copySource != null -> copySource.schoolName
                else -> ""
            },
        )
    }
    var semesterName by rememberSaveable(timetableId, copyFromId) {
        mutableStateOf(if (copySource != null) copySource.semesterName else base.semesterName)
    }
    var firstWeekStartRaw by rememberSaveable(timetableId, copyFromId) {
        mutableStateOf(if (copySource != null) copySource.firstWeekStart else base.firstWeekStart)
    }
    var weekStart by rememberSaveable(timetableId, copyFromId) {
        mutableStateOf(if (copySource != null) copySource.weekStart else base.weekStart)
    }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    val parsedDate = parseTimetableDate(firstWeekStartRaw)
    val dateInvalid = parsedDate == null
    val active = existing != null && existing.id == settings.activeTimetableId

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = when {
                    existing != null -> "编辑课表版本"
                    copySource != null -> "复制课表版本"
                    else -> "新建课表版本"
                },
                onBack = onBack,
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
                    if (formError != null) {
                        Text(
                            formError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Button(
                        onClick = {
                            formError = null
                            if (timetableId == null) {
                                viewModel.createTimetable(
                                    name = name,
                                    semesterName = semesterName,
                                    firstWeekStartRaw = firstWeekStartRaw,
                                    weekStart = weekStart,
                                    copyFromId = copyFromId,
                                    schoolName = schoolName,
                                ) { error ->
                                    if (error == null) onBack() else formError = error
                                }
                            } else {
                                viewModel.updateTimetable(
                                    id = timetableId,
                                    name = name,
                                    semesterName = semesterName,
                                    firstWeekStartRaw = firstWeekStartRaw,
                                    weekStart = weekStart,
                                    schoolName = schoolName,
                                ) { error ->
                                    if (error == null) onBack() else formError = error
                                }
                            }
                        },
                        enabled = name.isNotBlank() && semesterName.isNotBlank() && !dateInvalid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text(
                            when {
                                existing != null -> "保存修改"
                                copySource != null -> "创建副本并启用"
                                else -> "新建并启用"
                            },
                        )
                    }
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
                text = when {
                    copySource != null ->
                        "将从《${copySource.name}》复制 ${counts[copySource.id] ?: 0} 门课程，保存后立即切换为当前课表；原课表保持不变。"
                    existing != null ->
                        "正在编辑《${existing.name}》。" +
                            if (active) "修改第一周起始日或每周起始日会立即影响周次计算和桌面小组件。" else "该版本不是当前课表，切换后才会显示新设置。"
                    else ->
                        "将新建一份空白课表并切换为当前课表；现有课表的课程和设置都不会被修改。"
                },
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; formError = null },
                label = { Text("课表名称 *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = schoolName,
                onValueChange = { schoolName = it; formError = null },
                label = { Text("学校名称") },
                supportingText = { Text("显示在首页“课表”标题前；学校导入成功会自动填入，留空则只显示“课表”") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = semesterName,
                onValueChange = { semesterName = it; formError = null },
                label = { Text("学期名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = firstWeekStartRaw,
                onValueChange = { firstWeekStartRaw = normalizeDateInput(it); formError = null },
                label = { Text("第一周起始日") },
                singleLine = true,
                isError = dateInvalid,
                supportingText = {
                    Text(
                        if (dateInvalid) "格式应为 yyyy-MM-dd" else "第 1 周包含这一天，格式：yyyy-MM-dd",
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "每周起始日",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                (1..7).forEach { day ->
                    FilterChip(
                        selected = weekStart == day,
                        onClick = { weekStart = day; formError = null },
                        label = { Text(weekdayLabel(day)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun PeriodSchedulesScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onCreate: (copyFromId: Long?) -> Unit,
    onEdit: (Long) -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<PeriodSchedule?>(null) }
    val maxUsed = courses.maxOfOrNull { it.endPeriod } ?: 0

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("作息版本", onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            InfoBanner(
                text = "每套作息独立保存各节开始/结束时间，切换后周视图、日视图、编辑课程和桌面小组件会立即使用新时间。当前课表最高用到第 $maxUsed 节，可启用的作息至少需要 $maxUsed 节。",
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Button(
                onClick = { onCreate(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("新建作息")
            }
            Spacer(Modifier.height(12.dp))
            settings.periodSchedules.forEach { schedule ->
                val active = schedule.id == settings.activePeriodScheduleId
                val first = schedule.periods.firstOrNull()
                val last = schedule.periods.lastOrNull()
                SectionCard(
                    modifier = Modifier.padding(bottom = 10.dp),
                    padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    schedule.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (active) {
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill("当前")
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (first != null && last != null) {
                                    "${schedule.periods.size} 节 · ${formatMinuteOfDay(first.startMinute)}–${formatMinuteOfDay(last.endMinute)}"
                                } else {
                                    "${schedule.periods.size} 节"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (schedule.periods.size < maxUsed) {
                            Text(
                                "节数不足",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (!active) {
                            TextButton(
                                onClick = { viewModel.switchPeriodSchedule(schedule.id) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            ) { Text("使用") }
                        }
                        OutlinedButton(
                            onClick = { onCreate(schedule.id) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) { Text("复制") }
                        OutlinedButton(
                            onClick = { onEdit(schedule.id) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) { Text("编辑") }
                        TextButton(
                            onClick = { pendingDelete = schedule },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text("删除") }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    pendingDelete?.let { target ->
        val active = target.id == settings.activePeriodScheduleId
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除作息《${target.name}》？") },
            text = {
                Text(
                    if (active) {
                        "这是当前正在使用的作息。删除后将自动切换到其他能容纳当前课表的作息；若没有合适的替代作息，删除会被阻止。"
                    } else {
                        "删除后不可恢复；需要时可重新新建相同时间的作息。"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        viewModel.deletePeriodSchedule(target.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

private data class PeriodTimeEdit(val index: Int, val isStart: Boolean)

@Composable
fun PeriodScheduleEditorScreen(
    viewModel: AppViewModel,
    scheduleId: Long?,
    copyFromId: Long?,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    val existing = scheduleId?.let { id -> settings.periodSchedules.firstOrNull { it.id == id } }
    val copySource = copyFromId?.let { id -> settings.periodSchedules.firstOrNull { it.id == id } }
    val isNew = scheduleId == null
    val usedNames = settings.periodSchedules.map { it.name }
    var name by rememberSaveable(scheduleId, copyFromId) {
        mutableStateOf(
            when {
                existing != null -> existing.name
                copySource != null -> uniqueVersionName("${copySource.name} 副本", usedNames)
                else -> uniqueVersionName("新作息", usedNames)
            },
        )
    }
    var draft by remember(scheduleId, copyFromId) {
        mutableStateOf(
            when {
                existing != null -> existing.periods
                copySource != null -> copySource.periods
                else -> defaultPeriods()
            },
        )
    }
    var editing by remember { mutableStateOf<PeriodTimeEdit?>(null) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    val invalid = draft.any { it.endMinute <= it.startMinute }
    val requiredPeriods = (courses.maxOfOrNull { it.endPeriod } ?: 1).coerceAtLeast(1)
    val willBeActive = isNew || existing?.id == settings.activePeriodScheduleId
    val canRemoveLast = draft.size > 1 && (!willBeActive || draft.size > requiredPeriods)
    val last = draft.lastOrNull()
    val canAdd = draft.size < 20 && last != null && last.endMinute + 46 <= 1439

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = when {
                    existing != null -> "编辑作息"
                    copySource != null -> "复制作息"
                    else -> "新建作息"
                },
                onBack = onBack,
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
                    if (formError != null) {
                        Text(
                            formError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    if (invalid) {
                        Text(
                            "每节的结束时间必须晚于开始时间，请先调整标红的时间。",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Button(
                        onClick = {
                            formError = null
                            if (scheduleId == null) {
                                viewModel.createPeriodSchedule(name = name, periods = draft) { error ->
                                    if (error == null) onBack() else formError = error
                                }
                            } else {
                                viewModel.savePeriodSchedule(id = scheduleId, name = name, periods = draft) { error ->
                                    if (error == null) onBack() else formError = error
                                }
                            }
                        },
                        enabled = name.isNotBlank() && draft.isNotEmpty() && !invalid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text(
                            when {
                                existing != null -> "保存修改"
                                copySource != null -> "保存副本并启用"
                                else -> "保存并启用"
                            },
                        )
                    }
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
                text = when {
                    copySource != null ->
                        "将复制《${copySource.name}》的 ${copySource.periods.size} 节时间，保存后立即启用。"
                    existing != null ->
                        "正在编辑《${existing.name}》。" +
                            if (willBeActive) "这是当前作息，保存后立即生效；至少保留 $requiredPeriods 节。" else "该作息不是当前作息，保存后不会自动启用。"
                    else ->
                        "新作息从默认 12 节开始编辑，保存后立即启用。当前课表最高用到第 $requiredPeriods 节，至少保留 $requiredPeriods 节。"
                },
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; formError = null },
                label = { Text("作息名称 *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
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
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        TimeButton(
                            label = "开始",
                            minute = period.startMinute,
                            isError = bad,
                            onClick = { editing = PeriodTimeEdit(index, true) },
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
                            onClick = { editing = PeriodTimeEdit(index, false) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 10.dp),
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
            if (!canRemoveLast && draft.size > 1 && willBeActive && draft.size <= requiredPeriods) {
                Text(
                    "当前课表最高用到第 $requiredPeriods 节，启用中的作息不能再减少节数。",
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
            val initial = if (edit.isStart) period.startMinute else period.endMinute
            TimeEditDialog(
                title = "第 ${period.period} 节 · ${if (edit.isStart) "开始" else "结束"}时间",
                initialMinute = initial,
                onDismiss = { editing = null },
                onConfirm = { minute ->
                    val list = draft.toMutableList()
                    list[edit.index] = if (edit.isStart) {
                        period.copy(startMinute = minute)
                    } else {
                        period.copy(endMinute = minute)
                    }
                    draft = list
                    formError = null
                    editing = null
                },
            )
        }
    }
}

private fun uniqueVersionName(base: String, used: Collection<String>): String {
    if (base !in used) return base
    var index = 2
    while ("$base $index" in used) index++
    return "$base $index"
}
