package com.enderman112.course.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Existing courses belong to the built-in first timetable after upgrading.
 * New installs receive the same default through CourseEntity.timetableId.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE courses ADD COLUMN timetableId INTEGER NOT NULL DEFAULT 1")
    }
}
