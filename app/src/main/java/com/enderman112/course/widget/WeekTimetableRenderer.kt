package com.enderman112.course.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.enderman112.course.MainActivity
import com.enderman112.course.R
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.WeekCalculator
import com.enderman112.course.core.model.WeekSpec
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.widget.WidgetSnapshot
import com.enderman112.course.util.toKLocalDate
import kotlinx.datetime.LocalDate as KLocalDate
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Builds the full-week widget as a local RemoteViews grid. Every cell is derived from the
 * same local snapshot as the current/next widget, so the two widgets stay consistent offline.
 */
object WeekTimetableRenderer {
    private const val BACKGROUND_RGB = 0xFFFCF7
    private const val EMPTY_CELL_COLOR = 0xFFF4EFE6.toInt()
    private const val COURSE_COLOR_RATIO = 0.28f
    private val headerIds = intArrayOf(
        R.id.week_day_1,
        R.id.week_day_2,
        R.id.week_day_3,
        R.id.week_day_4,
        R.id.week_day_5,
        R.id.week_day_6,
        R.id.week_day_7,
    )

    fun render(context: Context, snapshot: WidgetSnapshot?, now: LocalDateTime): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_week)
        // AppWidgetHost may reuse the existing view hierarchy when applying an update;
        // clear previously added rows so repeated updates never duplicate the grid.
        views.removeAllViews(R.id.widget_week_body)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        val orderedDays = WeekCalculator.orderedDays(snapshot?.weekStart ?: 1)
        orderedDays.forEachIndexed { index, day ->
            views.setTextViewText(headerIds[index], weekdayLabel(day))
        }
        if (snapshot == null) {
            views.setTextViewText(R.id.widget_week_title, "课表")
            addEmpty(context, views, "打开 App 完成课表同步")
            return views
        }

        val periods = snapshot.periods.sortedBy { it.period }.distinctBy { it.period }
        val periodNumbers = periods.map { it.period }.toSet()
        val week = parseWeek(snapshot, now.toLocalDate())
        val semester = snapshot.semesterName.ifBlank { "我的课表" }
        views.setTextViewText(
            R.id.widget_week_title,
            if (week != null) "$semester · 第${week}周" else semester,
        )
        if (periods.isEmpty()) {
            addEmpty(context, views, "暂无节次，请先在 App 中设置作息")
            return views
        }

        val weekCache = mutableMapOf<String, WeekSpec?>()
        val activeCourses = if (week == null) {
            emptyList()
        } else {
            snapshot.courses.filter { course ->
                val spec = weekCache.getOrPut(course.weeks) {
                    runCatching { WeekSpec.parse(course.weeks) }.getOrNull()
                }
                spec?.contains(week) == true &&
                    course.startPeriod in periodNumbers &&
                    course.endPeriod in periodNumbers &&
                    course.startPeriod <= course.endPeriod
            }
        }
        val coursesByDay = activeCourses.groupBy { it.dayOfWeek }

        periods.forEach { period ->
            val row = RemoteViews(context.packageName, R.layout.widget_week_row)
            row.addView(
                R.id.week_row,
                RemoteViews(context.packageName, R.layout.widget_week_axis_cell).also {
                    it.setTextViewText(R.id.week_axis_cell, period.period.toString())
                },
            )
            orderedDays.forEach { day ->
                val active = coursesByDay[day].orEmpty().filter {
                    period.period in it.startPeriod..it.endPeriod
                }
                val starting = active.filter { it.startPeriod == period.period }
                val colorSource = starting.firstOrNull() ?: active.firstOrNull()
                val cell = RemoteViews(context.packageName, R.layout.widget_week_cell)
                val label = starting
                    .ifEmpty { active }
                    .map { it.name.ifBlank { "未命名" } }
                    .distinct()
                    .joinToString("/")
                cell.setTextViewText(R.id.week_cell, if (starting.isEmpty()) "" else label)
                cell.setInt(
                    R.id.week_cell,
                    "setBackgroundColor",
                    colorSource?.let { courseCellColor(it) } ?: EMPTY_CELL_COLOR,
                )
                row.addView(R.id.week_row, cell)
            }
            views.addView(R.id.widget_week_body, row)
        }
        return views
    }

    private fun addEmpty(context: Context, views: RemoteViews, message: String) {
        val empty = RemoteViews(context.packageName, R.layout.widget_week_empty)
        empty.setTextViewText(R.id.week_empty, message)
        views.addView(R.id.widget_week_body, empty)
    }

    private fun parseWeek(snapshot: WidgetSnapshot, today: LocalDate): Int? =
        runCatching {
            val first = KLocalDate.parse(snapshot.firstWeekStart)
            WeekCalculator.weekForDate(today.toKLocalDate(), first, snapshot.weekStart)
        }.getOrNull()?.takeIf { it in 1..60 }

    private fun courseCellColor(course: Course): Int {
        // Course.colorArgb is stored as Long; use the ARGB int overload so it is not
        // interpreted as an Android packed ColorLong (which produces unrelated colors).
        val base = course.colorArgb.toInt()
        val ratio = COURSE_COLOR_RATIO
        val inverse = 1f - ratio
        return Color.rgb(
            (Color.red(base) * ratio + Color.red(BACKGROUND_RGB) * inverse).toInt(),
            (Color.green(base) * ratio + Color.green(BACKGROUND_RGB) * inverse).toInt(),
            (Color.blue(base) * ratio + Color.blue(BACKGROUND_RGB) * inverse).toInt(),
        )
    }
}
