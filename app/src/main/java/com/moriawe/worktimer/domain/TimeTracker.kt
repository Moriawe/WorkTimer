package com.moriawe.worktimer.domain

import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.repository.AssignmentRepository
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

    /** No assignment to resume (none yet, or the last one is archived): open the picker. */
    data object NeedsAssignment : StartResult
}

sealed interface StopResult {
    data class Stopped(val block: WorkBlock) : StopResult

    /** The block was running past midnight, so it was cut at 23:59 instead and flagged. */
    data class AutoStopped(val block: WorkBlock) : StopResult
    data object NotRunning : StopResult
}

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    data class Invalid(val errors: Set<BlockError>) : SaveResult
    data object UnknownAssignment : SaveResult
}

/**
 * The single place that changes work blocks. The app and the widget both go through it,
 * so the rules in SPEC.md §3–4 hold no matter where a tap comes from.
 *
 * Every public call first applies the midnight auto-stop, then does its work in one transaction.
 */
@Singleton
class TimeTracker @Inject constructor(
    private val blocks: WorkBlockRepository,
    private val assignments: AssignmentRepository,
    private val transaction: TransactionRunner,
    private val clock: Clock,
) {
    /** Resume the last used assignment. */
    suspend fun start(): StartResult = transaction.run {
        val now = now()
        autoStopLocked(now)
        blocks.getRunning()?.let { return@run StartResult.AlreadyRunning(it) }
        val lastAssignmentId = blocks.getLatest()?.assignmentId
            ?: return@run StartResult.NeedsAssignment
        startLocked(lastAssignmentId, now)
    }

    /** Start on [assignmentId]; if another assignment is running, stop it at the same instant. */
    suspend fun switchTo(assignmentId: Long): StartResult = transaction.run {
        val now = now()
        autoStopLocked(now)
        val running = blocks.getRunning()
        if (running != null) {
            if (running.assignmentId == assignmentId) return@run StartResult.AlreadyRunning(running)
            val target = assignments.getById(assignmentId)
            if (target == null || target.isArchived) return@run StartResult.NeedsAssignment
            closeLocked(running, now, autoStopped = false)
        }
        startLocked(assignmentId, now)
    }

    suspend fun stop(): StopResult = transaction.run {
        val now = now()
        autoStopLocked(now)?.let { return@run StopResult.AutoStopped(it) }
        val running = blocks.getRunning() ?: return@run StopResult.NotRunning
        closeLocked(running, now, autoStopped = false)
            ?.let { StopResult.Stopped(it) }
            ?: StopResult.NotRunning
    }

    /** Applies the midnight cut if needed. Call when the app or widget reads the timer state. */
    suspend fun autoStopIfPastMidnight(): WorkBlock? = transaction.run { autoStopLocked(now()) }

    /**
     * Adds (id == 0) or edits a block. Editing clears the auto-stopped flag, since you have
     * now looked at it. A running block (stop == null) can have its start edited.
     */
    suspend fun saveBlock(block: WorkBlock): SaveResult = transaction.run {
        val now = now()
        autoStopLocked(now)
        if (assignments.getById(block.assignmentId) == null) return@run SaveResult.UnknownAssignment

        val existing = if (block.id != 0L) blocks.getById(block.id) else null
        val running = blocks.getRunning()
        val isTheRunningBlock = running != null && running.id == block.id
        if (block.stop == null && !isTheRunningBlock) {
            // Only the block that is actually running may be open-ended.
            return@run SaveResult.Invalid(setOf(BlockError.StopNotAfterStart))
        }

        val sameDay = blocks.getBetween(block.date, block.date)
        val others = (sameDay + listOfNotNull(running)).distinctBy { it.id }.filter { it.id != block.id }
        val errors = validateBlock(block, others, now)
        if (errors.isNotEmpty()) return@run SaveResult.Invalid(errors)

        val toSave = block.copy(autoStopped = false)
        if (existing == null) {
            SaveResult.Saved(blocks.insert(toSave.copy(id = 0)))
        } else {
            blocks.update(toSave)
            SaveResult.Saved(toSave.id)
        }
    }

    suspend fun deleteBlock(id: Long) = transaction.run { blocks.delete(id) }

    // --- internals: only call inside transaction.run ---

    private suspend fun startLocked(assignmentId: Long, now: LocalDateTime): StartResult {
        val assignment = assignments.getById(assignmentId)
        if (assignment == null || assignment.isArchived) return StartResult.NeedsAssignment
        val block = WorkBlock(assignmentId = assignmentId, start = now, stop = null)
        return StartResult.Started(block.copy(id = blocks.insert(block)))
    }

    private suspend fun autoStopLocked(now: LocalDateTime): WorkBlock? {
        val running = blocks.getRunning() ?: return null
        val cut = autoStopTimeFor(running, now) ?: return null
        return closeLocked(running, cut, autoStopped = true)
    }

    /** Closes [running] at [stop]. A zero-length block (stopped in the same second) is discarded. */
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
