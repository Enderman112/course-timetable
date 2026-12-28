package com.enderman112.course.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enderman112.course.AppViewModel
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.PeriodTime
import com.enderman112.course.core.model.ScheduleType
import com.enderman112.course.core.model.WeekCalculator
import com.enderman112.course.core.model.WeekSpec
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.settings.AppSettings
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor

@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    onImport: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Course) -> Unit,
    onSettings: () -> Unit,
) {
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pendingMove by viewModel.pendingMove.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(30_000)
        }
    }
    val today = now.toLocalDate()
    val currentWeek = remember(today, settings.firstWeekStart, settings.weekStart) {
        WeekCalculator.weekForDate(today, settings.firstWeekStart, settings.weekStart).coerceIn(1, 60)
    }
    var viewMode by rememberSaveable { mutableStateOf("week") }
    var selectedWeek by rememberSaveable { mutableStateOf(currentWeek) }
    var selectedDay by rememberSaveable { mutableStateOf(today.dayOfWeek.value) }
    LaunchedEffect(currentWeek) { selectedWeek = currentWeek }

    val weekDates = remember(selectedWeek, settings.firstWeekStart, settings.weekStart) {
        WeekCalculator.weekDates(selectedWeek, settings.firstWeekStart, settings.weekStart)
    }
    val activeCourses = remember(courses, selectedWeek) {
        courses.filter { course -> runCatching { WeekSpec.parse(course.weeks).contains(selectedWeek) }.getOrDefault(false) }
    }
    val orderedDays = remember(settings.weekStart) { WeekCalculator.orderedDays(settings.weekStart) }
    val periodCount = settings.periods.size

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onAdd,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("手动添加")
                    }
                    Button(
                        onClick = onImport,
                        modifier = Modifier
                            .weight(1.3f)
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导入课表")
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("课表", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        settings.semesterName.ifBlank { "我的学期" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "设置")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { selectedWeek -= 1 }, enabled = selectedWeek > 1) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一周")
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("第 $selectedWeek 周", style = MaterialTheme.typography.headlineMedium)
                        if (selectedWeek == currentWeek) {
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                "本周",
                                container = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        formatWeekRange(weekDates),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { selectedWeek += 1 }, enabled = selectedWeek < 60) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下一周")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlineChip("周视图", selected = viewMode == "week", onClick = { viewMode = "week" })
                Spacer(Modifier.width(7.dp))
                OutlineChip("日视图", selected = viewMode == "day", onClick = { viewMode = "day" })
                Spacer(Modifier.weight(1f))
                if (selectedWeek != currentWeek) {
                    TextButton(
                        onClick = {
                            selectedWeek = currentWeek
                            selectedDay = today.dayOfWeek.value
                        },
                    ) { Text("回到本周", style = MaterialTheme.typography.labelMedium) }
                } else if (courses.isNotEmpty()) {
                    Text(
                        "长按课程可拖动",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                when {
                    courses.isEmpty() -> EmptyHome()
                    viewMode == "week" && activeCourses.isEmpty() -> EmptyWeek(selectedWeek)
                    viewMode == "week" -> Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    ) {
                        WeekGrid(
                            courses = activeCourses,
                            settings = settings,
                            orderedDays = orderedDays,
                            weekDates = weekDates,
                            today = today,
                            selectedWeek = selectedWeek,
                            now = now,
                            onEdit = onEdit,
                            onMove = { course, day, start -> viewModel.requestMove(course, day, start) },
                        )
                    }
                    else -> DaySchedule(
                        orderedDays = orderedDays,
                        weekDates = weekDates,
                        selectedDay = selectedDay,
                        onSelectDay = { selectedDay = it },
                        courses = activeCourses,
                        periods = settings.periods,
                        now = now,
                        today = today,
                        onEdit = onEdit,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    pendingMove?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingMove,
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null) },
            title = { Text("这一格已有课") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "把《${pending.target.name}》移到 ${weekdayLabel(pending.target.dayOfWeek)} " +
                            "第${pending.target.startPeriod}-${pending.target.endPeriod}节后，与这些课程时间重叠：",
                    )
                    pending.conflicts.forEach { conflict ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text("· ", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            Text(viewModel.conflictLabel(conflict), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(
                        "仍然移动会保留重叠的课程。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmPendingMove) { Text("仍然移动") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingMove) { Text("取消") }
            },
        )
    }
}

@Composable
private fun EmptyHome() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(54.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "把这一周的课，\n放进课表里",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "几分钟内导入或手动添加。所有导入内容都会先进入校对，确认后才保存。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Text(
            "离线可用 · 本地存储 · 桌面小组件",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun EmptyWeek(week: Int) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.CalendarToday,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(42.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text("第 $week 周没有排课", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "切换周次看看，或回到本周添加课程。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class LaidOutCourse(val course: Course, val lane: Int)
private data class CourseDragState(
    val course: Course,
    val translation: Offset = Offset.Zero,
    val targetDay: Int? = null,
    val targetStart: Int? = null,
)

@Composable
private fun WeekGrid(
    courses: List<Course>,
    settings: AppSettings,
    orderedDays: List<Int>,
    weekDates: List<LocalDate>,
    today: LocalDate,
    selectedWeek: Int,
    now: LocalDateTime,
    onEdit: (Course) -> Unit,
    onMove: (Course, Int, Int) -> Unit,
) {
    val periods = settings.periods
    val periodCount = periods.size
    val density = LocalDensity.current
    val rowHeight = 70.dp
    val axisWidth = 44.dp
    val dayWidth = 128.dp
    val headerHeight = 54.dp
    val rowHeightPx = with(density) { rowHeight.toPx() }
    val totalHeight = rowHeight * periodCount
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val dayBounds = remember { mutableStateMapOf<Int, Rect>() }
    var dragState by remember { mutableStateOf<CourseDragState?>(null) }
    var dragOrigin by remember { mutableStateOf<Offset?>(null) }
    val dateByDay = remember(orderedDays, weekDates) { orderedDays.zip(weekDates).toMap() }

    val laidOutByDay = remember(courses, orderedDays) {
        orderedDays.associateWith { day -> layoutLanes(courses.filter { it.dayOfWeek == day }) }
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val totalWidth = axisWidth + dayWidth * 7

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .horizontalScroll(hScroll),
            ) {
                Box(
                    modifier = Modifier
                        .width(axisWidth)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "节次",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                orderedDays.forEach { day ->
                    val date = dateByDay[day]
                    val isToday = date == today
                    Column(
                        modifier = Modifier
                            .width(dayWidth)
                            .fillMaxHeight()
                            .background(
                                if (isToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else Color.Transparent,
                            )
                            .padding(top = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                weekdayLabel(day),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            if (isToday) {
                                Spacer(Modifier.width(4.dp))
                                StatusPill(
                                    "今天",
                                    container = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                        if (date != null) {
                            Text(
                                "${date.monthValue}月${date.dayOfMonth}日",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surface)
                    .verticalScroll(vScroll)
                    .horizontalScroll(hScroll),
            ) {
                Row(
                    modifier = Modifier
                        .width(totalWidth)
                        .height(totalHeight),
                ) {
                    Column(
                        modifier = Modifier
                            .width(axisWidth)
                            .height(totalHeight),
                    ) {
                        (1..periodCount).forEach { p ->
                            val period = periods.firstOrNull { it.period == p }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    "$p",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (period != null) {
                                    Text(
                                        formatMinute(period.startMinute),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 9.sp,
                                    )
                                }
                            }
                        }
                    }
                    orderedDays.forEach { day ->
                        val date = dateByDay[day]
                        val isToday = date == today
                        val laneCount = laidOutByDay[day]?.second ?: 1
                        val dayCourses = laidOutByDay[day]?.first.orEmpty()
                        Box(
                            modifier = Modifier
                                .width(dayWidth)
                                .height(totalHeight)
                                .background(
                                    if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.035f)
                                    else Color.Transparent,
                                )
                                .onGloballyPositioned { coords ->
                                    dayBounds[day] = coords.boundsInWindow()
                                }
                                .drawBehind {
                                    val stroke = 0.8.dp.toPx()
                                    for (p in 1 until periodCount) {
                                        val y = p * rowHeightPx
                                        drawLine(
                                            color = dividerColor,
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = stroke,
                                        )
                                    }
                                    drawLine(
                                        color = dividerColor,
                                        start = Offset(size.width, 0f),
                                        end = Offset(size.width, size.height),
                                        strokeWidth = stroke,
                                    )
                                },
                        ) {
                            dragState?.let { drag ->
                                if (drag.targetDay == day && drag.targetStart != null) {
                                    val span = (drag.course.endPeriod - drag.course.startPeriod + 1).coerceAtLeast(1)
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 4.dp, y = rowHeight * (drag.targetStart - 1) + 4.dp)
                                            .width(dayWidth - 8.dp)
                                            .height(rowHeight * span - 8.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                            .border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
                                    )
                                }
                            }
                            dayCourses.forEach { item ->
                                val course = item.course
                                val isDragging = dragState?.course?.id == course.id
                                DraggableCourseCard(
                                    course = course,
                                    x = 3.dp + (dayWidth - 6.dp) / laneCount * item.lane,
                                    y = rowHeight * (course.startPeriod - 1) + 3.dp,
                                    width = (dayWidth - 6.dp) / laneCount - 3.dp,
                                    height = rowHeight * (course.endPeriod - course.startPeriod + 1) - 6.dp,
                                    isDark = isDark,
                                    dragging = isDragging,
                                    translation = if (isDragging) dragState?.translation ?: Offset.Zero else Offset.Zero,
                                    onClick = { onEdit(course) },
                                    onDragStart = { windowPos ->
                                        dragOrigin = windowPos
                                        dragState = CourseDragState(course)
                                    },
                                    onDrag = { delta ->
                                        val current = dragState ?: return@DraggableCourseCard
                                        val origin = dragOrigin ?: return@DraggableCourseCard
                                        val pointer = origin + delta
                                        val hit = dayBounds.entries.firstOrNull { (_, rect) ->
                                            pointer.x >= rect.left && pointer.x <= rect.right
                                        }
                                        val target = if (hit != null) {
                                            val rect = hit.value
                                            val span = current.course.endPeriod - current.course.startPeriod
                                            val row = floor((pointer.y - rect.top) / rowHeightPx).toInt() + 1
                                            val maxStart = (periodCount - span).coerceAtLeast(1)
                                            hit.key to row.coerceIn(1, maxStart)
                                        } else {
                                            null
                                        }
                                        dragState = current.copy(
                                            translation = delta,
                                            targetDay = target?.first,
                                            targetStart = target?.second,
                                        )
                                    },
                                    onDragEnd = {
                                        val finished = dragState
                                        dragState = null
                                        dragOrigin = null
                                        if (finished?.targetDay != null && finished.targetStart != null) {
                                            if (finished.targetDay != finished.course.dayOfWeek ||
                                                finished.targetStart != finished.course.startPeriod
                                            ) {
                                                onMove(finished.course, finished.targetDay, finished.targetStart)
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        dragState = null
                                        dragOrigin = null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        dragState?.let { drag ->
            if (drag.targetDay != null && drag.targetStart != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        "松手移到 ${weekdayLabel(drag.targetDay)} 第 ${drag.targetStart} 节",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

private fun layoutLanes(courses: List<Course>): Pair<List<LaidOutCourse>, Int> {
    val sorted = courses.sortedWith(compareBy({ it.startPeriod }, { it.endPeriod }, { it.name }))
    val laneEnds = mutableListOf<Int>()
    val placed = sorted.map { course ->
        var lane = laneEnds.indexOfFirst { it < course.startPeriod }
        if (lane < 0) {
            laneEnds.add(0)
            lane = laneEnds.size - 1
        }
        laneEnds[lane] = course.endPeriod
        LaidOutCourse(course, lane)
    }
    return placed to laneEnds.size.coerceAtLeast(1)
}

@Composable
private fun DraggableCourseCard(
    course: Course,
    x: Dp,
    y: Dp,
    width: Dp,
    height: Dp,
    isDark: Boolean,
    dragging: Boolean,
    translation: Offset,
    onClick: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestStart by rememberUpdatedState(onDragStart)
    val latestDrag by rememberUpdatedState(onDrag)
    val latestEnd by rememberUpdatedState(onDragEnd)
    val latestCancel by rememberUpdatedState(onDragCancel)
    val base = Color(course.colorArgb)
    val surface = MaterialTheme.colorScheme.surface
    val container = base.copy(alpha = if (isDark) 0.30f else 0.16f).compositeOver(surface)
    val span = course.endPeriod - course.startPeriod + 1
    val durationLabel = formatCourseWeeks(course.weeks)

    Surface(
        modifier = Modifier
            .offset(x = x, y = y)
            .width(width)
            .height(height)
            .zIndex(if (dragging) 8f else 0f)
            .graphicsLayer {
                translationX = translation.x
                translationY = translation.y
                alpha = if (dragging) 0.94f else 1f
                shadowElevation = if (dragging) 12.dp.toPx() else 0f
                scaleX = if (dragging) 1.03f else 1f
                scaleY = if (dragging) 1.03f else 1f
            }
            .onGloballyPositioned { coords = it }
            .pointerInput(course.id, course.dayOfWeek, course.startPeriod, course.endPeriod) {
                var startWindow = Offset.Zero
                var accumulated = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = { local ->
                        accumulated = Offset.Zero
                        val c = coords
                        if (c != null) {
                            startWindow = c.localToWindow(local)
                            latestStart(startWindow)
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumulated += dragAmount
                        latestDrag(accumulated)
                    },
                    onDragEnd = { latestEnd() },
                    onDragCancel = { latestCancel() },
                )
            }
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = container,
        border = BorderStroke(1.dp, base.copy(alpha = 0.45f)),
        tonalElevation = 0.dp,
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(base),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Text(
                    course.name.ifBlank { "未命名课程" },
                    style = MaterialTheme.typography.labelMedium.copy(lineHeight = 15.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (span >= 2) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (course.room.isNotBlank()) {
                    Text(
                        "@${course.room}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (span >= 2) {
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (course.scheduleType != ScheduleType.REGULAR) {
                            StatusPill(
                                scheduleTypeShort(course.scheduleType) + "课",
                                container = base.copy(alpha = 0.22f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (durationLabel.isNotBlank()) {
                            Text(
                                durationLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (span >= 3 && course.teacher.isNotBlank()) {
                        Text(
                            course.teacher,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DaySchedule(
    orderedDays: List<Int>,
    weekDates: List<LocalDate>,
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    courses: List<Course>,
    periods: List<PeriodTime>,
    now: LocalDateTime,
    today: LocalDate,
    onEdit: (Course) -> Unit,
) {
    val dateByDay = remember(orderedDays, weekDates) { orderedDays.zip(weekDates).toMap() }
    val selectedDate = dateByDay[selectedDay] ?: today
    val dayCourses = remember(courses, selectedDay) {
        courses.filter { it.dayOfWeek == selectedDay }.sortedWith(compareBy({ it.startPeriod }, { it.name }))
    }
    val courseCountByDay = remember(courses) { courses.groupingBy { it.dayOfWeek }.eachCount() }
    val nowTime = now.toLocalTime()
    val currentCourse = if (selectedDate == today) {
        dayCourses.firstOrNull { course ->
            val range = courseTimeRange(periods, course.startPeriod, course.endPeriod)
            range != null && !nowTime.isBefore(range.first) && nowTime.isBefore(range.second)
        }
    } else {
        null
    }
    val nextCourse = if (selectedDate == today) {
        dayCourses.firstOrNull { course ->
            val range = courseTimeRange(periods, course.startPeriod, course.endPeriod)
            range != null && range.first.isAfter(nowTime)
        }
    } else {
        null
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            orderedDays.forEach { day ->
                val date = dateByDay[day]
                val selected = day == selectedDay
                val isToday = date == today
                val shape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface,
                        )
                        .border(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            shape,
                        )
                        .clickable { onSelectDay(day) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        weekdayLabel(day).removePrefix("周"),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        date?.dayOfMonth?.toString() ?: "–",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    (courseCountByDay[day] ?: 0) == 0 -> Color.Transparent
                                    selected -> MaterialTheme.colorScheme.onPrimary
                                    else -> MaterialTheme.colorScheme.secondary
                                },
                            ),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 10.dp, bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 · ${weekdayLabel(selectedDay)}",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (selectedDate == today) {
                    StatusPill(
                        "今天",
                        container = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            if (dayCourses.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 46.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(38.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("这一天没有课", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "留一点空白，或者回到周视图长按课程调整时间。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                dayCourses.forEach { course ->
                    val range = courseTimeRange(periods, course.startPeriod, course.endPeriod)
                    val isCurrent = currentCourse?.id == course.id
                    val isNext = nextCourse?.id == course.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier
                                .width(62.dp)
                                .padding(top = 3.dp),
                        ) {
                            Text(
                                range?.first?.format(timeFormatter) ?: "—",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                range?.second?.format(timeFormatter) ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "第${course.startPeriod}-${course.endPeriod}节",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val base = Color(course.colorArgb)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onEdit(course) },
                            shape = MaterialTheme.shapes.medium,
                            color = base.copy(alpha = 0.13f).compositeOver(MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                if (isCurrent || isNext) 1.5.dp else 1.dp,
                                if (isCurrent) MaterialTheme.colorScheme.primary else base.copy(alpha = 0.45f),
                            ),
                        ) {
                            Row(Modifier.height(IntrinsicSize.Min)) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .background(base),
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 13.dp, vertical = 11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            course.name.ifBlank { "未命名课程" },
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (isCurrent) StatusPill("当前", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                                        if (isNext) StatusPill("下一节", MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary)
                                    }
                                    val teacherRoom = listOf(course.teacher, course.room).filter { it.isNotBlank() }.joinToString(" · ")
                                    if (teacherRoom.isNotBlank()) {
                                        Text(teacherRoom, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            "第 ${formatCourseWeeks(course.weeks)} 周",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (course.scheduleType != ScheduleType.REGULAR) {
                                            StatusPill(
                                                scheduleTypeLabel(course.scheduleType),
                                                container = base.copy(alpha = 0.20f),
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    if (course.note.isNotBlank()) {
                                        Text(course.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun formatMinute(minute: Int): String = LocalTime.ofSecondOfDay(minute.coerceIn(0, 86399).toLong()).format(timeFormatter)

private fun courseTimeRange(periods: List<PeriodTime>, startPeriod: Int, endPeriod: Int): Pair<LocalTime, LocalTime>? {
    val start = periods.firstOrNull { it.period == startPeriod } ?: return null
    val end = periods.firstOrNull { it.period == endPeriod } ?: return null
    if (!start.valid() || !end.valid()) return null
    return start.start to end.end
}

private fun formatCourseWeeks(raw: String): String = runCatching { WeekSpec.parse(raw).canonical() }.getOrElse { raw }

private fun formatWeekRange(dates: List<LocalDate>): String {
    if (dates.size != 7) return ""
    val start = dates.first()
    val end = dates.last()
    val formatter = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    return if (start.month == end.month) {
        "${start.monthValue}月${start.dayOfMonth}日 – ${end.dayOfMonth}日"
    } else {
        "${start.format(formatter)} – ${end.format(formatter)}"
    }
}
