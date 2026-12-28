package com.enderman112.course.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.enderman112.course.MainActivity
import com.enderman112.course.R
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.widget.ScheduledClass
import com.enderman112.course.core.widget.ScheduleResolver
import com.enderman112.course.core.widget.WidgetSnapshot
import com.enderman112.course.util.toJavaLocalDateTime
import com.enderman112.course.util.toKLocalDateTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object WidgetUpdater {
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val providerClasses = listOf(CourseWidgetProvider::class.java, CourseWeekWidgetProvider::class.java)

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val snapshot = WidgetSnapshotStore.load(context)
        val now = LocalDateTime.now()
        providerClasses.forEach { providerClass ->
            val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
            ids.forEach { widgetId ->
                val views = if (providerClass == CourseWeekWidgetProvider::class.java) {
                    WeekTimetableRenderer.render(context, snapshot, now)
                } else {
                    buildNowNext(context, snapshot, now)
                }
                manager.updateAppWidget(widgetId, views)
            }
        }
    }

    fun hasAnyWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return providerClasses.any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    }

    private fun buildNowNext(context: Context, snapshot: WidgetSnapshot?, now: LocalDateTime): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_course)
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, openApp)

        if (snapshot == null) {
            views.setTextViewText(R.id.widget_header, "课表")
            views.setTextViewText(R.id.widget_current, "暂无课程")
            views.setTextViewText(R.id.widget_next, "打开 App 完成课表同步")
        } else {
            val nowK = now.toKLocalDateTime()
            val state = ScheduleResolver.resolve(snapshot, nowK)
            val semester = snapshot.semesterName.ifBlank { "我的课表" }
            views.setTextViewText(
                R.id.widget_header,
                if (state.week != null) "$semester · 第${state.week}周" else semester,
            )
            views.setTextViewText(R.id.widget_current, formatCurrent(state.current, nowK.date))
            views.setTextViewText(R.id.widget_next, formatNext(state.next, nowK.date))
        }
        return views
    }

    private fun formatCurrent(current: List<ScheduledClass>, today: kotlinx.datetime.LocalDate): String {
        if (current.isEmpty()) return "暂无课程"
        val first = current.first()
        val suffix = if (current.size > 1) " 等${current.size}门" else ""
        val room = first.course.room.trim()
        return buildString {
            append(first.course.name)
            append(suffix)
            append("  ")
            append(timeRange(first))
            if (room.isNotEmpty()) {
                append("\n")
                append(room)
            }
        }
    }

    private fun formatNext(next: List<ScheduledClass>?, today: kotlinx.datetime.LocalDate): String {
        if (next.isNullOrEmpty()) return "暂无后续课程"
        val first = next.first()
        val names = next.joinToString(" / ") { it.course.name }
        val rooms = next.map { it.course.room.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
        return buildString {
            append(names)
            append("  ")
            append(dayPrefix(first.date, today))
            append(" ")
            append(timeRange(first))
            if (rooms.isNotEmpty()) {
                append("\n")
                append(rooms)
            }
        }
    }

    private fun timeRange(item: ScheduledClass): String =
        "${item.start.toJavaLocalDateTime().format(timeFormatter)}–${item.end.toJavaLocalDateTime().format(timeFormatter)}"

    private fun dayPrefix(date: kotlinx.datetime.LocalDate, today: kotlinx.datetime.LocalDate): String = when (date) {
        today -> "今天"
        today.plus(1, DateTimeUnit.DAY) -> "明天"
        else -> weekdayLabel(date.dayOfWeek.isoDayNumber)
    }
}
