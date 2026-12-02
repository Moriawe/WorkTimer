package com.moriawe.worktimer.domain.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

data class WorkBlock(
    val id: Long = 0,
    val assignmentId: Long,
    val start: LocalDateTime,
    val stop: LocalDateTime?,
    val autoStopped: Boolean = false,
) {
    val isRunning: Boolean get() = stop == null
    val date: LocalDate get() = start.toLocalDate()

    fun effectiveStop(now: LocalDateTime): LocalDateTime = stop ?: now

    fun duration(now: LocalDateTime): Duration =
        Duration.between(start, effectiveStop(now)).coerceAtLeast(Duration.ZERO)
}
