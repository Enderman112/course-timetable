package com.enderman112.course.widget

import android.content.Context
import com.enderman112.course.core.widget.WidgetSnapshot
import com.enderman112.course.core.widget.WidgetSnapshotCodec

/**
 * The widget's only data source. It is an independent, typed snapshot, not a Room query,
 * so a killed app process or an offline device can still render the schedule.
 */
object WidgetSnapshotStore {
    private const val PREFS_NAME = "widget_snapshot"
    private const val KEY_SNAPSHOT = "snapshot"

    fun load(context: Context): WidgetSnapshot? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SNAPSHOT, null)
        return WidgetSnapshotCodec.decode(raw)
    }

    fun save(context: Context, snapshot: WidgetSnapshot) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SNAPSHOT, WidgetSnapshotCodec.encode(snapshot))
            .commit()
    }
}
