package com.moriawe.worktimer.ui

import com.moriawe.worktimer.domain.model.WorkBlock
import java.time.Duration

/** Time spent on one assignment, with its name resolved. Shared by Today and Report. */
data class AssignmentTime(val assignmentId: Long, val name: String, val duration: Duration)

/** One block with its assignment name and duration resolved. Shared by Today and Report. */
data class BlockRow(val block: WorkBlock, val assignmentName: String, val duration: Duration)

/**
 * Per-assignment times, largest first, with names looked up (archived included).
 * An assignment only shows when it has at least a minute: anything less would read "0:00".
 */
fun Map<Long, Duration>.toAssignmentTimes(names: Map<Long, String>): List<AssignmentTime> =
    filterValues { it.toMinutes() >= 1 }
        .map { (id, duration) -> AssignmentTime(id, names[id] ?: "?", duration) }
        .sortedByDescending { it.duration }
