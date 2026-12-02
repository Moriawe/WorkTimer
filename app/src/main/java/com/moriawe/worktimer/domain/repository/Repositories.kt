package com.moriawe.worktimer.domain.repository

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface AssignmentRepository {
    fun observeAll(): Flow<List<Assignment>>
    suspend fun getAll(): List<Assignment>
    suspend fun getById(id: Long): Assignment?
    suspend fun insert(assignment: Assignment): Long
    suspend fun update(assignment: Assignment)
}

interface WorkBlockRepository {
    fun observeRunning(): Flow<WorkBlock?>
    suspend fun getRunning(): WorkBlock?

    suspend fun getLatest(): WorkBlock?
    fun observeLatest(): Flow<WorkBlock?>
    suspend fun getById(id: Long): WorkBlock?

    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<WorkBlock>>
    suspend fun getBetween(from: LocalDate, to: LocalDate): List<WorkBlock>

    suspend fun insert(block: WorkBlock): Long
    suspend fun update(block: WorkBlock)
    suspend fun delete(id: Long)
}

interface SelectedAssignmentStore {
    fun observe(): Flow<Long?>
    suspend fun get(): Long?
    suspend fun set(id: Long)
}

interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}
