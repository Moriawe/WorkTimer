package com.moriawe.worktimer.ui.today

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.summarizeDay
import com.moriawe.worktimer.ui.AssignmentTime
import com.moriawe.worktimer.ui.BlockRow
import com.moriawe.worktimer.ui.toAssignmentTimes
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

data class TodayUiState(
    val isLoading: Boolean = true,
    val date: LocalDate = LocalDate.MIN,
    val running: WorkBlock? = null,
    /** How long the running block has been going; zero when stopped. */
    val elapsed: Duration = Duration.ZERO,
    /**
     * The running assignment, or else the one Start will use: the chosen one, or the last one used.
     * null when there is none (first use, or it was archived).
     */
    val current: Assignment? = null,
    val total: Duration = Duration.ZERO,
    /** Time per assignment today, largest first. */
    val split: List<AssignmentTime> = emptyList(),
    /** Today's blocks in time order. */
    val blocks: List<BlockRow> = emptyList(),
    /** Assignments the picker offers (not archived). */
    val pickable: List<Assignment> = emptyList(),
    val showPicker: Boolean = false,
    /** The picker was opened by pressing Start, so picking should also start the timer. */
    val startAfterPick: Boolean = false,
) {
    val isRunning: Boolean get() = running != null
}

/**
 * Pure function from data to screen state, so the screen logic is testable
 * without a ViewModel, coroutines or a database.
 */
fun buildTodayState(
    now: LocalDateTime,
    todayBlocks: List<WorkBlock>,
    running: WorkBlock?,
    latest: WorkBlock?,
    selectedId: Long?,
    assignments: List<Assignment>,
    showPicker: Boolean,
    startAfterPick: Boolean = false,
): TodayUiState {
    val byId = assignments.associateBy { it.id }
    fun nameOf(id: Long) = byId[id]?.name ?: "?"

    val current = when {
        running != null -> byId[running.assignmentId]
        else -> listOfNotNull(selectedId, latest?.assignmentId)
            .firstNotNullOfOrNull { id -> byId[id]?.takeUnless { it.isArchived } }
    }

    val summary = summarizeDay(now.toLocalDate(), todayBlocks, now)

    return TodayUiState(
        isLoading = false,
        date = now.toLocalDate(),
        running = running,
        elapsed = running?.duration(now) ?: Duration.ZERO,
        current = current,
        total = summary.total,
        split = summary.byAssignment.toAssignmentTimes(byId.mapValues { it.value.name }),
        blocks = summary.blocks.map { BlockRow(it, nameOf(it.assignmentId), it.duration(now)) },
        pickable = assignments.filterNot { it.isArchived },
        showPicker = showPicker,
        startAfterPick = startAfterPick,
    )
}
