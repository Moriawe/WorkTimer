package com.moriawe.worktimer.domain.rules

import com.moriawe.worktimer.domain.model.WorkBlock
import java.time.LocalDateTime
import java.time.LocalTime

enum class BlockError {
    StopNotAfterStart,
    CrossesMidnight,
    InFuture,
    Overlaps,
}

fun validateBlock(
    candidate: WorkBlock,
    others: List<WorkBlock>,
    now: LocalDateTime,
): Set<BlockError> {
    val errors = mutableSetOf<BlockError>()
    val stop = candidate.stop

    if (stop != null && !stop.isAfter(candidate.start)) errors += BlockError.StopNotAfterStart
    if (stop != null && stop.toLocalDate() != candidate.start.toLocalDate()) errors += BlockError.CrossesMidnight
    if (candidate.start.isAfter(now) || (stop != null && stop.isAfter(now))) errors += BlockError.InFuture

    val candidateEnd = candidate.effectiveStop(now)
    val overlaps = others.any { other ->
        other.id != candidate.id &&
            candidate.start.isBefore(other.effectiveStop(now)) &&
            other.start.isBefore(candidateEnd)
    }
    if (overlaps) errors += BlockError.Overlaps

    return errors
}

private val AUTO_STOP_TIME: LocalTime = LocalTime.of(23, 59)
private val LAST_SECOND: LocalTime = LocalTime.of(23, 59, 59)

fun autoStopTimeFor(running: WorkBlock, now: LocalDateTime): LocalDateTime? {
    if (!running.date.isBefore(now.toLocalDate())) return null
    val cut = running.date.atTime(AUTO_STOP_TIME)
    return if (cut.isAfter(running.start)) cut else running.date.atTime(LAST_SECOND)
}
