package com.enderman112.course.data

import androidx.room.withTransaction
import com.enderman112.course.core.imports.ImportStore
import com.enderman112.course.core.model.Course
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface CourseRepository : ImportStore {
    val courses: Flow<List<Course>>
    suspend fun getById(id: Long): Course?
    suspend fun add(course: Course): Long
    suspend fun update(course: Course)
    suspend fun delete(id: Long)
}

@Singleton
class RoomCourseRepository @Inject constructor(
    private val database: AppDatabase,
) : CourseRepository {
    private val dao = database.courseDao()

    override val courses: Flow<List<Course>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getById(id: Long): Course? = dao.getAll().firstOrNull { it.id == id }?.toDomain()

    override suspend fun add(course: Course): Long = dao.insert(course.toEntity().copy(id = 0))

    override suspend fun update(course: Course) = dao.update(course.toEntity())

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun allCourses(): List<Course> = dao.getAll().map { it.toDomain() }

    override suspend fun saveImported(courses: List<Course>, replaceExisting: Boolean) {
        database.withTransaction {
            if (replaceExisting) dao.clear()
            dao.insertAll(courses.map { it.toEntity().copy(id = 0) })
        }
    }
}
