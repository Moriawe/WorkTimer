package com.moriawe.worktimer.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [AssignmentEntity::class, WorkBlockEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class WorkTimerDatabase : RoomDatabase() {
    abstract fun assignmentDao(): AssignmentDao
    abstract fun workBlockDao(): WorkBlockDao

    companion object {
        const val NAME = "worktimer.db"
    }
}
