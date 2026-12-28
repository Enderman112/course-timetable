package com.enderman112.course.data.repository

import androidx.room.withTransaction
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.repository.CourseRepository
import com.enderman112.course.core.settings.SettingsRepository
import com.enderman112.course.data.db.AppDatabase
import com.enderman112.course.data.db.toDomain
import com.enderman112.course.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomCourseRepository @Inject constructor(
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
) : CourseRepository {
    private val dao = database.courseDao()

    override val courses: Flow<List<Course>> = settingsRepository.settings
        .map { it.activeTimetableId }
        .distinctUntilChanged()
        .flatMapLatest { timetableId ->
            dao.observeByTimetable(timetableId).map { rows -> rows.map { it.toDomain() } }
        }

    override val courseCounts: Flow<Map<Long, Int>> = dao.observeCounts().map { rows ->
        rows.associate { it.timetableId to it.count }
    }

    override suspend fun getById(id: Long): Course? = dao.getById(id)?.toDomain()

    override suspend fun add(course: Course): Long {
        val timetableId = settingsRepository.current().activeTimetableId
        return dao.insert(course.toEntity().copy(id = 0, timetableId = timetableId))
    }

    override suspend fun update(course: Course) {
        val existing = dao.getById(course.id) ?: return
        dao.update(course.toEntity().copy(timetableId = existing.timetableId))
    }

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun allCourses(): List<Course> {
        val timetableId = settingsRepository.current().activeTimetableId
        return dao.getByTimetable(timetableId).map { it.toDomain() }
    }

    override suspend fun saveImported(courses: List<Course>, replaceExisting: Boolean) {
        val timetableId = settingsRepository.current().activeTimetableId
        database.withTransaction {
            if (replaceExisting) dao.deleteByTimetable(timetableId)
            dao.insertAll(courses.map { it.toEntity().copy(id = 0, timetableId = timetableId) })
        }
    }

    override suspend fun allCoursesFor(timetableId: Long): List<Course> =
        dao.getByTimetable(timetableId).map { it.toDomain() }

    override suspend fun copyCourses(fromTimetableId: Long, toTimetableId: Long): Int {
        val copies = dao.getByTimetable(fromTimetableId).map {
            it.copy(id = 0, timetableId = toTimetableId)
        }
        if (copies.isNotEmpty()) {
            database.withTransaction { dao.insertAll(copies) }
        }
        return copies.size
    }

    override suspend fun deleteCoursesForTimetable(timetableId: Long) = dao.deleteByTimetable(timetableId)
}
