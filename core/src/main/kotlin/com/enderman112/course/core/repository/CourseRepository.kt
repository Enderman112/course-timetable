package com.enderman112.course.core.repository

import com.enderman112.course.core.imports.ImportStore
import com.enderman112.course.core.model.Course
import kotlinx.coroutines.flow.Flow

/** Course persistence boundary. Android uses Room; iOS can provide another implementation. */
interface CourseRepository : ImportStore {
    val courses: Flow<List<Course>>
    suspend fun getById(id: Long): Course?
    suspend fun add(course: Course): Long
    suspend fun update(course: Course)
    suspend fun delete(id: Long)
}
