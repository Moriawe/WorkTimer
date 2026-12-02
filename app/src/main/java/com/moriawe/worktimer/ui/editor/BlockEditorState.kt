package com.moriawe.worktimer.ui.editor

import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.rules.BlockError
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class BlockEditorState(
    val editingId: Long?,
    val isRunning: Boolean,
    val assignmentId: Long?,
    val start: LocalDateTime,
    val stop: LocalDateTime?,
    val errors: Set<EditorError> = emptySet(),
) {
    val date: LocalDate get() = start.toLocalDate()

    fun duration(now: LocalDateTime): Duration =
        Duration.between(start, stop ?: now).coerceAtLeast(Duration.ZERO)

    fun toBlock(): WorkBlock? = assignmentId?.let {
        WorkBlock(id = editingId ?: 0, assignmentId = it, start = start, stop = stop)
    }
}

enum class EditorError { NoAssignment, StopNotAfterStart, InFuture, Overlaps, CrossesMidnight }

fun BlockError.toEditorError(): EditorError = when (this) {
    BlockError.StopNotAfterStart -> EditorError.StopNotAfterStart
    BlockError.CrossesMidnight -> EditorError.CrossesMidnight
    BlockError.InFuture -> EditorError.InFuture
    BlockError.Overlaps -> EditorError.Overlaps
}

fun editorFor(block: WorkBlock) = BlockEditorState(
    editingId = block.id,
    isRunning = block.isRunning,
    assignmentId = block.assignmentId,
    start = block.start,
    stop = block.stop,
)

private val DEFAULT_START: LocalTime = LocalTime.of(8, 0)
private val DEFAULT_LENGTH: Duration = Duration.ofHours(1)

fun newBlockDefaults(
    date: LocalDate,
    dayBlocks: List<WorkBlock>,
    now: LocalDateTime,
    lastAssignmentId: Long?,
): BlockEditorState {
    val lastStop = dayBlocks.mapNotNull { it.stop }.maxOrNull()
    var start = lastStop ?: date.atTime(DEFAULT_START)
    val endOfDay = date.atTime(23, 59)
    val limit = minOf(endOfDay, now.truncatedTo(ChronoUnit.MINUTES))
    if (!start.isBefore(limit)) {
        start = maxOf(date.atStartOfDay(), limit.minus(DEFAULT_LENGTH))
    }
    val stop = minOf(start.plus(DEFAULT_LENGTH), limit)
    return BlockEditorState(
        editingId = null,
        isRunning = false,
        assignmentId = lastAssignmentId,
        start = start,
        stop = stop,
    )
}

fun LocalDateTime.withClockTime(time: LocalTime): LocalDateTime =
    toLocalDate().atTime(time.truncatedTo(ChronoUnit.MINUTES))

fun BlockEditorState.onDate(date: LocalDate): BlockEditorState = copy(
    start = date.atTime(start.toLocalTime()),
    stop = stop?.let { date.atTime(it.toLocalTime()) },
    errors = emptySet(),
)
