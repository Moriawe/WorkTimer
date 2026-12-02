package com.moriawe.worktimer.domain.repository

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface AssignmentRepository {
    /** All assignments, archived included, sorted by name. */
    fun observeAll(): Flow<List<Assignment>>
    suspend fun getAll(): List<Assignment>
    suspend fun getById(id: Long): Assignment?
    suspend fun insert(assignment: Assignment): Long
    suspend fun update(assignment: Assignment)
}

interface WorkBlockRepository {
    fun observeRunning(): Flow<WorkBlock?>
    suspend fun getRunning(): WorkBlock?

    /** The block with the latest start, running or not. Used for "resume last assignment". */
    suspend fun getLatest(): WorkBlock?
    fun observeLatest(): Flow<WorkBlock?>
    suspend fun getById(id: Long): WorkBlock?

    /** Blocks whose start date is within [from]..[to], both inclusive, sorted by start. */
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<WorkBlock>>
    suspend fun getBetween(from: LocalDate, to: LocalDate): List<WorkBlock>

    suspend fun insert(block: WorkBlock): Long
    suspend fun update(block: WorkBlock)
    suspend fun delete(id: Long)
}

/**
 * The assignment Start will use: the one you picked last, or the one the timer last ran on.
 * Picking while stopped only changes this; it never starts the timer.
 */
interface SelectedAssignmentStore {
    fun observe(): Flow<Long?>
    suspend fun get(): Long?
    suspend fun set(id: Long)
}

/** Runs several repository calls as one atomic unit (a Room transaction in the real app). */
interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}
