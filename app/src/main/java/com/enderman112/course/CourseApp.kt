package com.enderman112.course

import android.app.Application
import com.enderman112.course.widget.WidgetSnapshotSyncer
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CourseApp : Application() {
    @Inject
    lateinit var widgetSyncer: WidgetSnapshotSyncer

    override fun onCreate() {
        super.onCreate()
        widgetSyncer.start()
    }
}
