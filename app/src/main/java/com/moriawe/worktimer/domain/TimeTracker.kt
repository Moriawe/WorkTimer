package com.moriawe.worktimer.domain

import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.SelectedAssignmentStore
import com.moriawe.worktimer.domain.repository.TransactionRunner
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import com.moriawe.worktimer.domain.rules.BlockError
import com.moriawe.worktimer.domain.rules.autoStopTimeFor
import com.moriawe.worktimer.domain.rules.validateBlock
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface StartResult {
    data class Started(val block: WorkBlock) : StartResult
    data class AlreadyRunning(val block: WorkBlock) : StartResult
    data object NeedsAssignment : StartResult
}

sealed interface StopResult {
    data class Stopped(val block: WorkBlock) : StopResult
    data class AutoStopped(val block: WorkBlock) : StopResult
    data object NotRunning : StopResult
}

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    data class Invalid(val errors: Set<BlockError>) : SaveResult
    data object UnknownAssignment : SaveResult
}

@Singleton
class TimeTracker @Inject constructor(
    private val blocks: WorkBlockRepository,
    private val assignments: AssignmentRepository,
    private val transaction: TransactionRunner,
    private val clock: Clock,
    private val selected: SelectedAssignmentStore,
    private val observers: Set<@JvmSuppressWildcards TimerObserver>,
) {
    suspend fun isRunning(): Boolean = blocks.getRunning() != null

    suspend fun start(): StartResult = change {
        val now = now()
        autoStopLocked(now)
        blocks.getRunning()?.let { return@change StartResult.AlreadyRunning(it) }
        val chosen = selected.get()?.let { assignments.getById(it) }?.takeUnless { it.isArchived }?.id
        val assignmentId = chosen
            ?: blocks.getLatest()?.assignmentId
            ?: return@change StartResult.NeedsAssignment
        startLocked(assignmentId, now)
    }

    suspend fun select(assignmentId: Long): Boolean = change {
        val assignment = assignments.getById(assignmentId)
        if (assignment == null || assignment.isArchived) return@change false
        selected.set(assignmentId)
        true
    }

    suspend fun switchTo(assignmentId: Long): StartResult = change {
        val now = now()
        autoStopLocked(now)
        val running = blocks.getRunning()
        if (running != null) {
            if (running.assignmentId == assignmentId) return@change StartResult.AlreadyRunning(running)
            val target = assignments.getById(assignmentId)
            if (target == null || target.isArchived) return@change StartResult.NeedsAssignment
            closeLocked(running, now, autoStopped = false)
        }
        startLocked(assignmentId, now)
    }

    suspend fun stop(): StopResult = change {
        val now = now()
        autoStopLocked(now)?.let { return@change StopResult.AutoStopped(it) }
        val running = blocks.getRunning() ?: return@change StopResult.NotRunning
        closeLocked(running, now, autoStopped = false)
            ?.let { StopResult.Stopped(it) }
            ?: StopResult.NotRunning
    }

    suspend fun autoStopIfPastMidnight(): WorkBlock? =
        transaction.run { autoStopLocked(now()) }?.also { notifyObservers() }

    suspend fun saveBlock(block: WorkBlock): SaveResult = change {
        val now = now()
        autoStopLocked(now)
        if (assignments.getById(block.assignmentId) == null) return@change SaveResult.UnknownAssignment

        val existing = if (block.id != 0L) blocks.getById(block.id) else null
        val running = blocks.getRunning()
        val isTheRunningBlock = running != null && running.id == block.id
        if (block.stop == null && !isTheRunningBlock) {
            return@change SaveResult.Invalid(setOf(BlockError.StopNotAfterStart))
        }

        val sameDay = blocks.getBetween(block.date, block.date)
        val others = (sameDay + listOfNotNull(running)).distinctBy { it.id }.filter { it.id != block.id }
        val errors = validateBlock(block, others, now)
        if (errors.isNotEmpty()) return@change SaveResult.Invalid(errors)

        val toSave = block.copy(autoStopped = false)
        if (existing == null) {
            SaveResult.Saved(blocks.insert(toSave.copy(id = 0)))
        } else {
            blocks.update(toSave)
            SaveResult.Saved(toSave.id)
        }
    }

    suspend fun deleteBlock(id: Long) = change { blocks.delete(id) }

    private suspend fun <T> change(block: suspend () -> T): T {
        val result = transaction.run(block)
        notifyObservers()
        return result
    }

    private suspend fun notifyObservers() {
        if (observers.isEmpty()) return
        val running = blocks.getRunning()
        observers.forEach { it.onTimerChanged(running) }
    }

    private suspend fun startLocked(assignmentId: Long, now: LocalDateTime): StartResult {
        val assignment = assignments.getById(assignmentId)
        if (assignment == null || assignment.isArchived) return StartResult.NeedsAssignment
        val block = WorkBlock(assignmentId = assignmentId, start = now, stop = null)
        val started = StartResult.Started(block.copy(id = blocks.insert(block)))
        selected.set(assignmentId)
        return started
    }

    private suspend fun autoStopLocked(now: LocalDateTime): WorkBlock? {
        val running = blocks.getRunning() ?: return null
        val cut = autoStopTimeFor(running, now) ?: return null
        return closeLocked(running, cut, autoStopped = true)
    }

    private suspend fun closeLocked(running: WorkBlock, stop: LocalDateTime, autoStopped: Boolean): WorkBlock? {
        if (!stop.isAfter(running.start)) {
            blocks.delete(running.id)
            return null
        }
        val closed = running.copy(stop = stop, autoStopped = autoStopped)
        blocks.update(closed)
        return closed
    }

    private fun now(): LocalDateTime = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)
}
