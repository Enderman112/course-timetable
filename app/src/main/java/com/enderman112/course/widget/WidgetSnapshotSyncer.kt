package com.enderman112.course.widget

import android.content.Context
import android.util.Log
import com.enderman112.course.core.repository.CourseRepository
import com.enderman112.course.core.settings.AppSettings
import com.enderman112.course.core.settings.SettingsRepository
import com.enderman112.course.core.widget.WidgetSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WidgetSnapshotSyncer @Inject constructor(
    private val courseRepository: CourseRepository,
    private val settingsRepository: SettingsRepository,
    @param:ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean(false)

    @OptIn(FlowPreview::class)
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            combine(courseRepository.courses, settingsRepository.settings) { courses, settings ->
                courses to settings
            }
                .debounce(150)
                .collectLatest { (courses, settings) ->
                    runCatching { writeSnapshot(courses, settings) }
                        .onFailure { Log.w(TAG, "Unable to refresh widget snapshot") }
                }
        }
    }

    /** Called after explicit user mutations so the widget is fresh even if the app is swiped away immediately. */
    suspend fun syncNow() {
        val courses = withContext(Dispatchers.IO) { courseRepository.allCourses() }
        val settings = settingsRepository.current()
        writeSnapshot(courses, settings)
    }

    private suspend fun writeSnapshot(courses: List<com.enderman112.course.core.model.Course>, settings: AppSettings) {
        val snapshot = WidgetSnapshot(
            schemaVersion = 1,
            semesterName = settings.semesterName,
            firstWeekStart = settings.firstWeekStart.toString(),
            weekStart = settings.weekStart,
            periods = settings.periods,
            courses = courses,
            savedAtEpochMs = System.currentTimeMillis(),
        )
        withContext(Dispatchers.IO) { WidgetSnapshotStore.save(context, snapshot) }
        withContext(Dispatchers.Main.immediate) {
            WidgetUpdater.updateAll(context)
            WidgetAlarmScheduler.schedule(context)
        }
    }

    private companion object {
        const val TAG = "WidgetSync"
    }
}
