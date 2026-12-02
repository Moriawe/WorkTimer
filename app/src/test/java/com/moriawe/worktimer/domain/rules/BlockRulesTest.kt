package com.moriawe.worktimer.domain.rules

import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.testing.dt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockRulesTest {
    private val now = dt("2026-12-02 17:00")

    private fun block(start: String, stop: String?, id: Long = 0) =
        WorkBlock(id = id, assignmentId = 1, start = dt(start), stop = stop?.let(::dt))

    @Test
    fun `valid block has no errors`() {
        val errors = validateBlock(block("2026-12-02 08:00", "2026-12-02 12:00"), emptyList(), now)
        assertEquals(emptySet<BlockError>(), errors)
    }

    @Test
    fun `stop must be after start`() {
        assertEquals(
            setOf(BlockError.StopNotAfterStart),
            validateBlock(block("2026-12-02 12:00", "2026-12-02 12:00"), emptyList(), now),
        )
        assertEquals(
            setOf(BlockError.StopNotAfterStart),
            validateBlock(block("2026-12-02 12:00", "2026-12-02 11:00"), emptyList(), now),
        )
    }

    @Test
    fun `block may not cross midnight`() {
        val errors = validateBlock(block("2026-12-01 22:00", "2026-12-02 01:00"), emptyList(), now)
        assertEquals(setOf(BlockError.CrossesMidnight), errors)
    }

    @Test
    fun `block may not end in the future`() {
        val errors = validateBlock(block("2026-12-02 16:00", "2026-12-02 18:00"), emptyList(), now)
        assertEquals(setOf(BlockError.InFuture), errors)
    }

    @Test
    fun `touching blocks do not overlap`() {
        val existing = listOf(block("2026-12-02 08:00", "2026-12-02 10:30", id = 1))
        val errors = validateBlock(block("2026-12-02 10:30", "2026-12-02 12:00"), existing, now)
        assertEquals(emptySet<BlockError>(), errors)
    }

    @Test
    fun `partial overlap is rejected`() {
        val existing = listOf(block("2026-12-02 08:00", "2026-12-02 10:30", id = 1))
        val errors = validateBlock(block("2026-12-02 10:00", "2026-12-02 12:00"), existing, now)
        assertEquals(setOf(BlockError.Overlaps), errors)
    }

    @Test
    fun `block inside another is rejected`() {
        val existing = listOf(block("2026-12-02 08:00", "2026-12-02 16:00", id = 1))
        val errors = validateBlock(block("2026-12-02 10:00", "2026-12-02 11:00"), existing, now)
        assertEquals(setOf(BlockError.Overlaps), errors)
    }

    @Test
    fun `running block counts up to now when checking overlap`() {
        val running = listOf(block("2026-12-02 13:00", null, id = 1))
        val errors = validateBlock(block("2026-12-02 14:00", "2026-12-02 15:00"), running, now)
        assertEquals(setOf(BlockError.Overlaps), errors)
    }

    @Test
    fun `editing a block does not overlap with itself`() {
        val existing = listOf(block("2026-12-02 08:00", "2026-12-02 10:00", id = 7))
        val errors = validateBlock(block("2026-12-02 08:30", "2026-12-02 10:00", id = 7), existing, now)
        assertEquals(emptySet<BlockError>(), errors)
    }

    @Test
    fun `auto stop is null on the same day`() {
        assertNull(autoStopTimeFor(block("2026-12-02 08:00", null), now))
    }

    @Test
    fun `auto stop cuts at 2359 on the start day`() {
        val cut = autoStopTimeFor(block("2026-12-01 08:00", null), dt("2026-12-02 07:00"))
        assertEquals(dt("2026-12-01 23:59"), cut)
    }

    @Test
    fun `auto stop for a block started in the last minute cuts at 235959`() {
        val cut = autoStopTimeFor(block("2026-12-01 23:59:30", null), dt("2026-12-02 07:00"))
        assertEquals(dt("2026-12-01 23:59:59"), cut)
    }
}
