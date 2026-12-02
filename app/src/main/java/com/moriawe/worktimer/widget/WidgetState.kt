package com.moriawe.worktimer.widget

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.summarizeDay
import java.time.Duration
import java.time.LocalDateTime

data class WidgetState(
    val isRunning: Boolean,
    val assignmentName: String?,
    val since: LocalDateTime?,
    val todayTotal: Duration,
)

fun buildWidgetState(
    now: LocalDateTime,
    running: WorkBlock?,
    selectedId: Long?,
    latest: WorkBlock?,
    assignments: List<Assignment>,
    todayBlocks: List<WorkBlock>,
): WidgetState {
    val byId = assignments.associateBy { it.id }
    val current = if (running != null) {
        byId[running.assignmentId]
    } else {
        listOfNotNull(selectedId, latest?.assignmentId)
            .firstNotNullOfOrNull { id -> byId[id]?.takeUnless { it.isArchived } }
    }
    return WidgetState(
        isRunning = running != null,
        assignmentName = current?.name,
        since = running?.start,
        todayTotal = summarizeDay(now.toLocalDate(), todayBlocks, now).total,
    )
}
