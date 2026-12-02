package com.moriawe.worktimer.ui.today

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.testing.dt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class TodayStateTest {
    private val acme = Assignment(1, "Acme AB")
    private val globex = Assignment(2, "Globex")
    private val initech = Assignment(3, "Initech", isArchived = true)
    private val all = listOf(acme, globex, initech)

    private fun block(id: Long, assignment: Assignment, start: String, stop: String?) =
        WorkBlock(id = id, assignmentId = assignment.id, start = dt(start), stop = stop?.let(::dt))

    @Test
    fun `first use has nothing to resume`() {
        val state = buildTodayState(dt("2026-12-02 08:00"), emptyList(), null, null, null, all, false)
        assertNull(state.current)
        assertFalse(state.isRunning)
        assertEquals(Duration.ZERO, state.total)
        assertEquals(listOf(acme, globex), state.pickable)
    }

    @Test
    fun `running block drives elapsed, current and total`() {
        val done = block(1, acme, "2026-12-02 08:00", "2026-12-02 10:30")
        val running = block(2, globex, "2026-12-02 10:30", null)
        val state = buildTodayState(dt("2026-12-02 11:00:15"), listOf(done, running), running, running, null, all, false)

        assertTrue(state.isRunning)
        assertEquals(globex, state.current)
        assertEquals(Duration.ofSeconds(30 * 60 + 15), state.elapsed)
        assertEquals(Duration.ofSeconds(3 * 3600 + 15), state.total)
        // Largest first
        assertEquals(listOf("Acme AB", "Globex"), state.split.map { it.name })
        assertEquals(listOf("Acme AB", "Globex"), state.blocks.map { it.assignmentName })
    }

    @Test
    fun `when stopped, current is the last used assignment, even from an earlier day`() {
        val yesterday = block(1, globex, "2026-12-01 08:00", "2026-12-01 16:00")
        val state = buildTodayState(dt("2026-12-02 07:00"), emptyList(), null, yesterday, null, all, false)
        assertEquals(globex, state.current)
        assertTrue(state.blocks.isEmpty())
    }

    @Test
    fun `archived last assignment is not offered for resume`() {
        val last = block(1, initech, "2026-12-01 08:00", "2026-12-01 16:00")
        val state = buildTodayState(dt("2026-12-02 07:00"), emptyList(), null, last, null, all, false)
        assertNull(state.current)
    }

    @Test
    fun `chosen assignment shows when stopped, over the last one used`() {
        val yesterday = block(1, acme, "2026-12-01 08:00", "2026-12-01 16:00")
        val state = buildTodayState(dt("2026-12-02 07:00"), emptyList(), null, yesterday, globex.id, all, false)
        assertEquals(globex, state.current)
        assertFalse(state.isRunning)
    }

    @Test
    fun `archived choice falls back to the last one used`() {
        val yesterday = block(1, acme, "2026-12-01 08:00", "2026-12-01 16:00")
        val state = buildTodayState(dt("2026-12-02 07:00"), emptyList(), null, yesterday, initech.id, all, false)
        assertEquals(acme, state.current)
    }
}
