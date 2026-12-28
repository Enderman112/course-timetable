package com.enderman112.course.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.enderman112.course.core.widget.ScheduleResolver
import com.enderman112.course.util.toJavaLocalDateTime
import com.enderman112.course.util.toKLocalDateTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import java.time.ZoneId

object WidgetAlarmScheduler {
    private const val REQUEST_CODE = 1001

    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val snapshot = WidgetSnapshotStore.load(context)
        val now = java.time.LocalDateTime.now().toKLocalDateTime()
        val next = snapshot?.let { ScheduleResolver.nextUpdateAt(it, now) }
            ?: now.date.plus(1, DateTimeUnit.DAY).atTime(0, 0)
        var triggerAt = next.toJavaLocalDateTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (triggerAt <= System.currentTimeMillis()) triggerAt += 1_000L

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, WidgetRefreshReceiver::class.java).setAction(WidgetRefreshReceiver.ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        // The widget itself is always rendered from the local snapshot. A failed alarm
        // permission check must never prevent that snapshot from being shown or saved.
        try {
            if (exactAllowed) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                // Still refreshes at class boundaries when the OS permits; the 30-minute widget
                // update period is the offline, no-special-permission fallback.
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (_: RuntimeException) {
            try {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } catch (_: RuntimeException) {
                // Best effort: the widget still renders from the local snapshot.
            }
        }
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, WidgetRefreshReceiver::class.java).setAction(WidgetRefreshReceiver.ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.cancel(pendingIntent)
    }
}
