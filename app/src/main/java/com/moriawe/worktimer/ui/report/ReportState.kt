package com.moriawe.worktimer.ui.report

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.ReportPeriod
import com.moriawe.worktimer.domain.report.buildReport
import com.moriawe.worktimer.ui.AssignmentTime
import com.moriawe.worktimer.ui.BlockRow
import com.moriawe.worktimer.ui.toAssignmentTimes
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

data class ReportUiState(
    val isLoading: Boolean = true,
    val period: ReportPeriod = ReportPeriod.weekOf(LocalDate.MIN.plusDays(7)),
    val total: Duration = Duration.ZERO,
    /** Period total per assignment, largest first. This is what goes into the time report. */
    val totals: List<AssignmentTime> = emptyList(),
    val days: List<DayRow> = emptyList(),
    /** The day whose blocks are shown, if any. */
    val expanded: LocalDate? = null,
    /** False when the next period starts after today; there is nothing to report there yet. */
    val canGoNext: Boolean = false,
    /** Number of days with an auto-stopped block to check. */
    val daysNeedingReview: Int = 0,
) {
    val isWeek: Boolean get() = period is ReportPeriod.Week
}

data class DayRow(
    val date: LocalDate,
    val total: Duration,
    val split: List<AssignmentTime>,
    val blocks: List<BlockRow>,
    val needsReview: Boolean,
    val isToday: Boolean,
    val isFuture: Boolean,
)

fun buildReportState(
    period: ReportPeriod,
    blocks: List<WorkBlock>,
    assignments: List<Assignment>,
    now: LocalDateTime,
    expanded: LocalDate?,
): ReportUiState {
    val names = assignments.associate { it.id to it.name }
    val today = now.toLocalDate()
    val report = buildReport(period, blocks, now)

    val days = report.days.map { day ->
        DayRow(
            date = day.date,
            total = day.total,
            split = day.byAssignment.toAssignmentTimes(names),
            blocks = day.blocks.map { BlockRow(it, names[it.assignmentId] ?: "?", it.duration(now)) },
            needsReview = day.needsReview,
            isToday = day.date == today,
            isFuture = day.date.isAfter(today),
        )
    }

    return ReportUiState(
        isLoading = false,
        period = period,
        total = report.total,
        totals = report.byAssignment.toAssignmentTimes(names),
        days = days,
        expanded = expanded,
        canGoNext = !period.next().first.isAfter(today),
        daysNeedingReview = days.count { it.needsReview },
    )
}
