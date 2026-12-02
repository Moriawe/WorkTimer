package com.moriawe.worktimer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

@Dao
interface AssignmentDao {
    @Query("SELECT * FROM assignment ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<AssignmentEntity>>

    @Query("SELECT * FROM assignment ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<AssignmentEntity>

    @Query("SELECT * FROM assignment WHERE id = :id")
    suspend fun getById(id: Long): AssignmentEntity?

    @Insert
    suspend fun insert(entity: AssignmentEntity): Long

    @Update
    suspend fun update(entity: AssignmentEntity)
}

@Dao
interface WorkBlockDao {
    @Query("SELECT * FROM work_block WHERE stop_time IS NULL LIMIT 1")
    fun observeRunning(): Flow<WorkBlockEntity?>

    @Query("SELECT * FROM work_block WHERE stop_time IS NULL LIMIT 1")
    suspend fun getRunning(): WorkBlockEntity?

    @Query("SELECT * FROM work_block ORDER BY start_time DESC LIMIT 1")
    suspend fun getLatest(): WorkBlockEntity?

    @Query("SELECT * FROM work_block ORDER BY start_time DESC LIMIT 1")
    fun observeLatest(): Flow<WorkBlockEntity?>

    @Query("SELECT * FROM work_block WHERE id = :id")
    suspend fun getById(id: Long): WorkBlockEntity?

    /** [from] inclusive, [until] exclusive. */
    @Query("SELECT * FROM work_block WHERE start_time >= :from AND start_time < :until ORDER BY start_time")
    fun observeStartingBetween(from: LocalDateTime, until: LocalDateTime): Flow<List<WorkBlockEntity>>

    @Query("SELECT * FROM work_block WHERE start_time >= :from AND start_time < :until ORDER BY start_time")
    suspend fun getStartingBetween(from: LocalDateTime, until: LocalDateTime): List<WorkBlockEntity>

    @Insert
    suspend fun insert(entity: WorkBlockEntity): Long

    @Update
    suspend fun update(entity: WorkBlockEntity)

    @Query("DELETE FROM work_block WHERE id = :id")
    suspend fun delete(id: Long)
}
