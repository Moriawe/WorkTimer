package com.moriawe.worktimer.data

import androidx.room.withTransaction
import com.moriawe.worktimer.data.local.AssignmentDao
import com.moriawe.worktimer.data.local.WorkBlockDao
import com.moriawe.worktimer.data.local.WorkTimerDatabase
import com.moriawe.worktimer.data.local.toDomain
import com.moriawe.worktimer.data.local.toEntity
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.TransactionRunner
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class RoomAssignmentRepository @Inject constructor(
    private val dao: AssignmentDao,
) : AssignmentRepository {
    override fun observeAll(): Flow<List<Assignment>> = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override suspend fun getAll(): List<Assignment> = dao.getAll().map { it.toDomain() }
    override suspend fun getById(id: Long): Assignment? = dao.getById(id)?.toDomain()
    override suspend fun insert(assignment: Assignment): Long = dao.insert(assignment.toEntity())
    override suspend fun update(assignment: Assignment) = dao.update(assignment.toEntity())
}

class RoomWorkBlockRepository @Inject constructor(
    private val dao: WorkBlockDao,
) : WorkBlockRepository {
    override fun observeRunning(): Flow<WorkBlock?> = dao.observeRunning().map { it?.toDomain() }
    override suspend fun getRunning(): WorkBlock? = dao.getRunning()?.toDomain()
    override suspend fun getLatest(): WorkBlock? = dao.getLatest()?.toDomain()
    override fun observeLatest(): Flow<WorkBlock?> = dao.observeLatest().map { it?.toDomain() }
    override suspend fun getById(id: Long): WorkBlock? = dao.getById(id)?.toDomain()

    override fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<WorkBlock>> =
        dao.observeStartingBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay())
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getBetween(from: LocalDate, to: LocalDate): List<WorkBlock> =
        dao.getStartingBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay()).map { it.toDomain() }

    override suspend fun insert(block: WorkBlock): Long = dao.insert(block.toEntity())
    override suspend fun update(block: WorkBlock) = dao.update(block.toEntity())
    override suspend fun delete(id: Long) = dao.delete(id)
}

class RoomTransactionRunner @Inject constructor(
    private val db: WorkTimerDatabase,
) : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T = db.withTransaction { block() }
}
