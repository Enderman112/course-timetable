package com.enderman112.course.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_REFRESH) return
        WidgetUpdater.updateAll(context)
        WidgetAlarmScheduler.schedule(context)
    }

    companion object {
        const val ACTION_REFRESH = "com.enderman112.course.action.REFRESH_WIDGET"
    }
}
