package com.moriawe.worktimer.ui

import com.moriawe.worktimer.domain.model.WorkBlock
import java.time.Duration

data class AssignmentTime(val assignmentId: Long, val name: String, val duration: Duration)

data class BlockRow(val block: WorkBlock, val assignmentName: String, val duration: Duration)

fun Map<Long, Duration>.toAssignmentTimes(names: Map<Long, String>): List<AssignmentTime> =
    filterValues { it.toMinutes() >= 1 }
        .map { (id, duration) -> AssignmentTime(id, names[id] ?: "?", duration) }
        .sortedByDescending { it.duration }
