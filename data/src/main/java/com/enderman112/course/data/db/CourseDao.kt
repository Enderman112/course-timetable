package com.enderman112.course.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses WHERE timetableId = :timetableId ORDER BY dayOfWeek, startPeriod, name")
    fun observeByTimetable(timetableId: Long): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY dayOfWeek, startPeriod, name")
    suspend fun getAll(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE timetableId = :timetableId ORDER BY dayOfWeek, startPeriod, name")
    suspend fun getByTimetable(timetableId: Long): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun getById(id: Long): CourseEntity?

    @Query("SELECT timetableId, COUNT(*) AS count FROM courses GROUP BY timetableId")
    fun observeCounts(): Flow<List<TimetableCourseCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(course: CourseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(courses: List<CourseEntity>)

    @Update
    suspend fun update(course: CourseEntity)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM courses WHERE timetableId = :timetableId")
    suspend fun deleteByTimetable(timetableId: Long)

    @Query("DELETE FROM courses")
    suspend fun clear()
}

data class TimetableCourseCount(val timetableId: Long, val count: Int)
