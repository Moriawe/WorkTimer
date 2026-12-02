package com.moriawe.worktimer.ui.editor

import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.testing.dt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class BlockEditorStateTest {
    private val today = LocalDate.of(2026, 12, 2)
    private val yesterday = today.minusDays(1)

    private fun block(start: String, stop: String?) =
        WorkBlock(id = 1, assignmentId = 7, start = dt(start), stop = stop?.let(::dt))

    @Test
    fun `empty past day defaults to 0800-0900`() {
        val s = newBlockDefaults(yesterday, emptyList(), dt("2026-12-02 10:00"), lastAssignmentId = 3)
        assertEquals(dt("2026-12-01 08:00"), s.start)
        assertEquals(dt("2026-12-01 09:00"), s.stop)
        assertEquals(3L, s.assignmentId)
        assertNull(s.editingId)
    }

    @Test
    fun `new block starts where the last one ended`() {
        val s = newBlockDefaults(yesterday, listOf(block("2026-12-01 08:00", "2026-12-01 12:00")), dt("2026-12-02 10:00"), null)
        assertEquals(dt("2026-12-01 12:00"), s.start)
        assertEquals(dt("2026-12-01 13:00"), s.stop)
    }

    @Test
    fun `today the stop is capped at now`() {
        val s = newBlockDefaults(today, emptyList(), dt("2026-12-02 08:20:45"), null)
        assertEquals(dt("2026-12-02 08:00"), s.start)
        assertEquals(dt("2026-12-02 08:20"), s.stop)
    }

    @Test
    fun `last block ending after now falls back to the hour before now`() {
        // Early morning: 08:00 default start is still in the future.
        val s = newBlockDefaults(today, emptyList(), dt("2026-12-02 06:30"), null)
        assertEquals(dt("2026-12-02 05:30"), s.start)
        assertEquals(dt("2026-12-02 06:30"), s.stop)
    }

    @Test
    fun `a late last block keeps the default inside the day`() {
        val s = newBlockDefaults(yesterday, listOf(block("2026-12-01 22:00", "2026-12-01 23:30")), dt("2026-12-02 10:00"), null)
        assertEquals(dt("2026-12-01 23:30"), s.start)
        assertEquals(dt("2026-12-01 23:59"), s.stop)
    }

    @Test
    fun `changing the date keeps the clock times`() {
        val s = editorFor(block("2026-12-02 08:15", "2026-12-02 12:00")).onDate(LocalDate.of(2026, 11, 20))
        assertEquals(dt("2026-11-20 08:15"), s.start)
        assertEquals(dt("2026-11-20 12:00"), s.stop)
    }

    @Test
    fun `setting a clock time clears seconds and keeps the date`() {
        assertEquals(dt("2026-12-02 09:45"), dt("2026-12-02 08:15:33").withClockTime(LocalTime.of(9, 45, 12)))
    }

    @Test
    fun `editor round trips a block`() {
        val b = block("2026-12-02 08:15", null)
        val s = editorFor(b)
        assertEquals(true, s.isRunning)
        assertEquals(b, s.toBlock())
    }
}
