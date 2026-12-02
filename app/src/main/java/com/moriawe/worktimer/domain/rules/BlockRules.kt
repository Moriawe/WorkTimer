package com.moriawe.worktimer.domain.rules

import com.moriawe.worktimer.domain.model.WorkBlock
import java.time.LocalDateTime
import java.time.LocalTime

enum class BlockError {
    /** stop is not after start. */
    StopNotAfterStart,

    /** stop is on a later date than start. Blocks never cross midnight. */
    CrossesMidnight,

    /** start or stop is later than now. Nothing can be logged in the future. */
    InFuture,

    /** Shares time with another block (a running block counts up to now). */
    Overlaps,
}

/**
 * Checks a block against the rules in SPEC.md §3.
 *
 * @param others the other blocks on the same day (the candidate itself excluded), plus the
 *   running block if there is one.
 * @return every rule that is broken; empty means valid.
 */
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

/**
 * If [running] was started on an earlier day than [now], returns when it should be cut:
 * 23:59 on its start day (or 23:59:59 if it was started during the last minute).
 * Returns null if the block is not past midnight yet.
 */
fun autoStopTimeFor(running: WorkBlock, now: LocalDateTime): LocalDateTime? {
    if (!running.date.isBefore(now.toLocalDate())) return null
    val cut = running.date.atTime(AUTO_STOP_TIME)
    return if (cut.isAfter(running.start)) cut else running.date.atTime(LAST_SECOND)
}
