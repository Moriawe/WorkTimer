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
    private val selected: SelectedAssignmentStore,
    private val observers: Set<@JvmSuppressWildcards TimerObserver>,
) {
    suspend fun isRunning(): Boolean = blocks.getRunning() != null

    /** Start on the chosen assignment, or else the last one used. */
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

    /**
     * Choose the assignment the next Start will use. Does not start the timer.
     * Returns false for an unknown or archived assignment.
     */
    suspend fun select(assignmentId: Long): Boolean = change {
        val assignment = assignments.getById(assignmentId)
        if (assignment == null || assignment.isArchived) return@change false
        selected.set(assignmentId)
        true
    }

    /** Start on [assignmentId]; if another assignment is running, stop it at the same instant. */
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

    /** Applies the midnight cut if needed. Call when the app or widget reads the timer state. */
    suspend fun autoStopIfPastMidnight(): WorkBlock? =
        transaction.run { autoStopLocked(now()) }?.also { notifyObservers() }

    /**
     * Adds (id == 0) or edits a block. Editing clears the auto-stopped flag, since you have
     * now looked at it. A running block (stop == null) can have its start edited.
     */
    suspend fun saveBlock(block: WorkBlock): SaveResult = change {
        val now = now()
        autoStopLocked(now)
        if (assignments.getById(block.assignmentId) == null) return@change SaveResult.UnknownAssignment

        val existing = if (block.id != 0L) blocks.getById(block.id) else null
        val running = blocks.getRunning()
        val isTheRunningBlock = running != null && running.id == block.id
        if (block.stop == null && !isTheRunningBlock) {
            // Only the block that is actually running may be open-ended.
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

    /** Runs [block] as one transaction, then tells observers what is running now. */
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

    // --- internals: only call inside transaction.run ---

    private suspend fun startLocked(assignmentId: Long, now: LocalDateTime): StartResult {
        val assignment = assignments.getById(assignmentId)
        if (assignment == null || assignment.isArchived) return StartResult.NeedsAssignment
        val block = WorkBlock(assignmentId = assignmentId, start = now, stop = null)
        val started = StartResult.Started(block.copy(id = blocks.insert(block)))
        // What's running is what Start resumes after a stop.
        selected.set(assignmentId)
        return started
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
