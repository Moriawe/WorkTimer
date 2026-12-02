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
    val elapsed: Duration = Duration.ZERO,
    val current: Assignment? = null,
    val total: Duration = Duration.ZERO,
    val split: List<AssignmentTime> = emptyList(),
    val blocks: List<BlockRow> = emptyList(),
    val pickable: List<Assignment> = emptyList(),
    val showPicker: Boolean = false,
    val startAfterPick: Boolean = false,
) {
    val isRunning: Boolean get() = running != null
}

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
