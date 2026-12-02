package com.moriawe.worktimer.widget

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.summarizeDay
import java.time.Duration
import java.time.LocalDateTime

/** What the small widget shows. */
data class WidgetState(
    val isRunning: Boolean,
    /** Running assignment, or the one Start will use. null = nothing to start on yet. */
    val assignmentName: String?,
    /** When the running block started; null when stopped. */
    val since: LocalDateTime?,
    /** Today's total so far, shown when stopped. */
    val todayTotal: Duration,
)

/**
 * Same "current assignment" rule as the Today screen: the running one, else the chosen one,
 * else the last one used, skipping archived ones. Kept as a pure function so it's testable.
 */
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
