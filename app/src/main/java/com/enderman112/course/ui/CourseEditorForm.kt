package com.enderman112.course.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.enderman112.course.core.domain.ScheduleConflict
import com.enderman112.course.core.imports.ImportTextFormat
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.CoursePalette
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.ScheduleType
import com.enderman112.course.core.model.WeekSpec
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.settings.AppSettings

/**
 * One editor shared by manual add/edit and by the per-item editor in the import review page.
 * The form never persists anything; it only emits a validated Course to [onSubmit].
 */
@Composable
fun CourseEditorForm(
    initial: Course,
    settings: AppSettings,
    submitLabel: String,
    excludeDraftId: String? = null,
    conflictsFor: (Course, String?) -> List<ScheduleConflict>,
    onCancel: () -> Unit,
    onSubmit: (Course) -> Unit,
    modifier: Modifier = Modifier,
) {
    val periodCount = settings.periods.size.coerceAtLeast(1)
    var name by remember(initial) { mutableStateOf(initial.name) }
    var teacher by remember(initial) { mutableStateOf(initial.teacher) }
    var room by remember(initial) { mutableStateOf(initial.room) }
    var note by remember(initial) { mutableStateOf(initial.note) }
    var colorArgb by remember(initial) { mutableStateOf(initial.colorArgb) }
    var dayOfWeek by remember(initial) { mutableStateOf(initial.dayOfWeek.coerceIn(1, 7)) }
    var startPeriod by remember(initial) { mutableStateOf(initial.startPeriod) }
    var endPeriod by remember(initial) { mutableStateOf(initial.endPeriod) }
    var weeks by remember(initial) { mutableStateOf(initial.weeks) }
    var scheduleType by remember(initial) { mutableStateOf(initial.scheduleType) }
    var originWeek by remember(initial) { mutableStateOf(initial.originWeek?.toString().orEmpty()) }
    var originDay by remember(initial) { mutableStateOf(initial.originDayOfWeek ?: 0) }
    var originStart by remember(initial) { mutableStateOf(initial.originStartPeriod ?: 0) }
    var originEnd by remember(initial) { mutableStateOf(initial.originEndPeriod ?: 0) }

    val nameError = if (name.isBlank()) "请填写课程名" else null
    val weeksResult = remember(weeks) { runCatching { WeekSpec.parse(weeks) } }
    val weeksError = when {
        weeks.isBlank() -> "请填写上课周次，例如 1-8,10-16双"
        weeksResult.isFailure -> weeksResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            ?.let { "周次格式无效：$it" } ?: "周次格式无效，例如 1-8,10-16双"
        else -> null
    }
    val weeksSummary = weeksResult.getOrNull()?.let { spec ->
        val count = spec.weeks().size
        if (count > 0) "共 $count 周 · 规范写法 ${spec.canonical()}" else null
    }
    val periodError = when {
        startPeriod !in 1..periodCount || endPeriod !in 1..periodCount ->
            "节次超出当前作息表（共 $periodCount 节），请重新选择"
        startPeriod > endPeriod -> "开始节次不能晚于结束节次"
        else -> null
    }
    val originWeekValue = originWeek.trim().toIntOrNull()
    val originWeekError = when {
        originWeek.isBlank() -> null
        originWeekValue == null || originWeekValue !in 1..60 -> "原课周次应为 1-60 的整数"
        else -> null
    }
    val originError = if (originStart > 0 && originEnd > 0 && originStart > originEnd) {
        "原课开始节次不能晚于结束节次"
    } else {
        null
    }

    val candidate: Course? = if (
        nameError == null && weeksError == null && periodError == null &&
        originWeekError == null && originError == null && weeksResult.isSuccess
    ) {
        val isRegular = scheduleType == ScheduleType.REGULAR
        initial.copy(
            name = name.trim(),
            teacher = teacher.trim(),
            room = room.trim(),
            note = note.trim(),
            colorArgb = colorArgb,
            dayOfWeek = dayOfWeek,
            startPeriod = startPeriod,
            endPeriod = endPeriod,
            weeks = weeks.trim(),
            scheduleType = scheduleType,
            originWeek = if (isRegular) null else originWeekValue,
            originDayOfWeek = if (isRegular) null else originDay.takeIf { it in 1..7 },
            originStartPeriod = if (isRegular) null else originStart.takeIf { it in 1..periodCount },
            originEndPeriod = if (isRegular) null else originEnd.takeIf { it in 1..periodCount },
        )
    } else {
        null
    }
    val conflicts = remember(candidate, excludeDraftId) {
        candidate?.let { conflictsFor(it, excludeDraftId) }.orEmpty()
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("课程名 *") },
            placeholder = { Text("例如：高等数学") },
            singleLine = true,
            isError = nameError != null,
            supportingText = nameError?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = teacher,
                onValueChange = { teacher = it },
                label = { Text("教师") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = room,
                onValueChange = { room = it },
                label = { Text("教室") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("备注") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("课程颜色", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CoursePalette.forEachIndexed { index, value ->
                ColorSwatch(
                    color = value,
                    selected = colorArgb == value,
                    onClick = { colorArgb = value },
                    label = "课程颜色 ${index + 1}",
                )
            }
        }

        Text("时间安排", style = MaterialTheme.typography.titleMedium)
        Text(
            "星期几",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            (1..7).forEach { day ->
                OutlineChip(
                    text = weekdayLabel(day),
                    selected = dayOfWeek == day,
                    onClick = { dayOfWeek = day },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PeriodPicker(
                label = "开始节次",
                selected = startPeriod,
                options = (1..periodCount).toList(),
                valueLabel = { "第 $it 节" },
                onSelect = { picked ->
                    startPeriod = picked
                    if (endPeriod < picked) endPeriod = picked
                },
                modifier = Modifier.weight(1f),
            )
            PeriodPicker(
                label = "结束节次",
                selected = endPeriod,
                options = (startPeriod.coerceIn(1, periodCount)..periodCount).toList(),
                valueLabel = { "第 $it 节" },
                onSelect = { endPeriod = it },
                modifier = Modifier.weight(1f),
            )
        }
        if (periodError != null) {
            Text(
                periodError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            val timeHint = periodRangeHint(settings.periods, startPeriod, endPeriod)
            if (timeHint != null) {
                Text(
                    timeHint,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        OutlinedTextField(
            value = weeks,
            onValueChange = { weeks = it },
            label = { Text("上课周次 *") },
            placeholder = { Text("1-8,10-16双") },
            singleLine = true,
            isError = weeksError != null,
            supportingText = {
                Text(weeksError ?: weeksSummary ?: "支持单周、双周与多段周次")
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "课程类型",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            ScheduleType.entries.forEach { type ->
                OutlineChip(
                    text = scheduleTypeLabel(type),
                    selected = scheduleType == type,
                    onClick = { scheduleType = type },
                )
            }
        }

        if (scheduleType != ScheduleType.REGULAR) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("原课信息（可选）", style = MaterialTheme.typography.titleSmall)
                Text(
                    "记录调课或补课原本对应的周次与时间，方便回看。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = originWeek,
                    onValueChange = { originWeek = it },
                    label = { Text("原课周次") },
                    placeholder = { Text("例如：12") },
                    singleLine = true,
                    isError = originWeekError != null,
                    supportingText = originWeekError?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    OutlineChip(text = "原课星期：未设", selected = originDay == 0, onClick = { originDay = 0 })
                    (1..7).forEach { day ->
                        OutlineChip(
                            text = weekdayLabel(day),
                            selected = originDay == day,
                            onClick = { originDay = day },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PeriodPicker(
                        label = "原课开始节次",
                        selected = originStart,
                        options = listOf(0) + (1..periodCount).toList(),
                        valueLabel = { if (it == 0) "未设置" else "第 $it 节" },
                        onSelect = { originStart = it },
                        modifier = Modifier.weight(1f),
                    )
                    PeriodPicker(
                        label = "原课结束节次",
                        selected = originEnd,
                        options = listOf(0) + (1..periodCount).toList(),
                        valueLabel = { if (it == 0) "未设置" else "第 $it 节" },
                        onSelect = { originEnd = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (originError != null) {
                    Text(originError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (conflicts.isNotEmpty()) {
            InfoBanner(
                text = buildString {
                    append("时间冲突：与以下 ${conflicts.size} 门课程的上课周次、星期和节次重叠。\n")
                    conflicts.forEach { conflict ->
                        append("· ${conflict.otherCourseName.ifBlank { "未命名课程" }} ")
                        append(weekdayLabel(conflict.dayOfWeek))
                        append(" 第${conflict.overlapStartPeriod}-${conflict.overlapEndPeriod}节，第")
                        append(ImportTextFormat.formatWeekList(conflict.overlapWeeks))
                        append("周\n")
                    }
                }.trimEnd(),
                container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }

        Spacer(Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
            ) { Text("取消") }
            Button(
                onClick = { candidate?.let(onSubmit) },
                enabled = candidate != null,
                modifier = Modifier
                    .weight(1.7f)
                    .height(50.dp),
            ) { Text(submitLabel) }
        }
    }
}

@Composable
private fun PeriodPicker(
    label: String,
    selected: Int,
    options: List<Int>,
    valueLabel: (Int) -> String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    if (options.contains(selected)) valueLabel(selected) else "请选择",
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(valueLabel(option)) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

fun scheduleTypeLabel(type: ScheduleType): String = when (type) {
    ScheduleType.REGULAR -> "正常上课"
    ScheduleType.RESCHEDULED -> "调课"
    ScheduleType.MAKEUP -> "补课"
}

fun scheduleTypeShort(type: ScheduleType): String = when (type) {
    ScheduleType.REGULAR -> ""
    ScheduleType.RESCHEDULED -> "调"
    ScheduleType.MAKEUP -> "补"
}

private fun periodRangeHint(periods: List<PeriodTime>, startPeriod: Int, endPeriod: Int): String? {
    val start = periods.firstOrNull { it.period == startPeriod } ?: return null
    val end = periods.firstOrNull { it.period == endPeriod } ?: return null
    return "上课时间 ${start.label().substring(0, 5)}–${end.label().substring(6, 11)} · 共 ${endPeriod - startPeriod + 1} 节"
}

fun periodTimeLabel(periods: List<PeriodTime>, startPeriod: Int, endPeriod: Int): String {
    val start = periods.firstOrNull { it.period == startPeriod } ?: return ""
    val end = periods.firstOrNull { it.period == endPeriod } ?: return ""
    return "${start.label().substring(0, 5)}–${end.label().substring(6, 11)}"
}
