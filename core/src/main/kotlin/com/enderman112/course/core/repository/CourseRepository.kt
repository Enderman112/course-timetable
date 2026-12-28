package com.enderman112.course.core.repository

import com.enderman112.course.core.imports.ImportStore
import com.enderman112.course.core.model.Course
import kotlinx.coroutines.flow.Flow

/** Course persistence boundary. Android uses Room; iOS can provide another implementation. */
interface CourseRepository : ImportStore {
    val courses: Flow<List<Course>>
    val courseCounts: Flow<Map<Long, Int>>
    suspend fun getById(id: Long): Course?
    suspend fun add(course: Course): Long
    suspend fun update(course: Course)
    suspend fun delete(id: Long)

    /** 直接按版本读取，用于切换版本前的节次校验。 */
    suspend fun allCoursesFor(timetableId: Long): List<Course>

    /** 将一套课表的课程深拷贝到另一套课表，返回复制数量。 */
    suspend fun copyCourses(fromTimetableId: Long, toTimetableId: Long): Int

    suspend fun deleteCoursesForTimetable(timetableId: Long)
}
