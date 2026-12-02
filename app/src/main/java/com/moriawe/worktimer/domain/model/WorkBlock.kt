package com.moriawe.worktimer.domain.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * One continuous stretch of work on one assignment.
 *
 * The interval is half-open: [start, stop). So a block ending 10:30 and one starting 10:30
 * touch but do not overlap. A block belongs to the date of its [start] and never crosses midnight.
 */
data class WorkBlock(
    val id: Long = 0,
    val assignmentId: Long,
    val start: LocalDateTime,
    /** null = the timer is running on this block. */
    val stop: LocalDateTime?,
    /** true = was cut at midnight because the timer was left running. Cleared when edited. */
    val autoStopped: Boolean = false,
) {
    val isRunning: Boolean get() = stop == null
    val date: LocalDate get() = start.toLocalDate()

    /** The end used for overlap checks and sums: a running block counts up to [now]. */
    fun effectiveStop(now: LocalDateTime): LocalDateTime = stop ?: now

    fun duration(now: LocalDateTime): Duration =
        Duration.between(start, effectiveStop(now)).coerceAtLeast(Duration.ZERO)
}
