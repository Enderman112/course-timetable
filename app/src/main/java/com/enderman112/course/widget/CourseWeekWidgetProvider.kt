package com.enderman112.course.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class CourseWeekWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateAll(context)
        WidgetAlarmScheduler.schedule(context)
    }

    override fun onEnabled(context: Context) {
        WidgetAlarmScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        if (!WidgetUpdater.hasAnyWidgets(context)) WidgetAlarmScheduler.cancel(context)
    }
}
