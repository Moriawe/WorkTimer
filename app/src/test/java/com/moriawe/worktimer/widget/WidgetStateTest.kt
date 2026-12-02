package com.moriawe.worktimer.widget

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.testing.dt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class WidgetStateTest {
    private val acme = Assignment(1, "Acme AB")
    private val hiq = Assignment(2, "HIQ")
    private val old = Assignment(3, "Old", isArchived = true)
    private val all = listOf(acme, hiq, old)
    private val now = dt("2026-12-02 14:00")

    private fun block(a: Assignment, start: String, stop: String?) =
        WorkBlock(id = start.hashCode().toLong(), assignmentId = a.id, start = dt(start), stop = stop?.let(::dt))

    @Test
    fun `running shows the running assignment and its start`() {
        val running = block(hiq, "2026-12-02 13:00", null)
        val s = buildWidgetState(now, running, acme.id, running, all, listOf(running))
        assertTrue(s.isRunning)
        assertEquals("HIQ", s.assignmentName)
        assertEquals(dt("2026-12-02 13:00"), s.since)
    }

    @Test
    fun `stopped shows the chosen assignment and today's total`() {
        val morning = block(acme, "2026-12-02 08:00", "2026-12-02 12:00")
        val s = buildWidgetState(now, null, hiq.id, morning, all, listOf(morning))
        assertFalse(s.isRunning)
        assertEquals("HIQ", s.assignmentName)
        assertNull(s.since)
        assertEquals(Duration.ofHours(4), s.todayTotal)
    }

    @Test
    fun `nothing to start on when the only candidate is archived`() {
        val last = block(old, "2026-12-01 08:00", "2026-12-01 12:00")
        assertNull(buildWidgetState(now, null, old.id, last, all, emptyList()).assignmentName)
    }
}
