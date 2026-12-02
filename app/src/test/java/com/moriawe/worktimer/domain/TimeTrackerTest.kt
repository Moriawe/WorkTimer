package com.moriawe.worktimer.domain

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.rules.BlockError
import com.moriawe.worktimer.testing.DirectTransactionRunner
import com.moriawe.worktimer.testing.FakeAssignmentRepository
import com.moriawe.worktimer.testing.FakeSelectedAssignmentStore
import com.moriawe.worktimer.testing.FakeWorkBlockRepository
import com.moriawe.worktimer.testing.TestClock
import com.moriawe.worktimer.testing.dt
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TimeTrackerTest {
    private val clock = TestClock(dt("2026-12-02 08:00"))
    private val assignments = FakeAssignmentRepository()
    private val blocks = FakeWorkBlockRepository()
    /** Every "running" value observers were told about, in order. */
    private val notified = mutableListOf<WorkBlock?>()
    private val selected = FakeSelectedAssignmentStore()
    private val tracker = TimeTracker(blocks, assignments, DirectTransactionRunner, clock, selected, setOf(TimerObserver { notified += it }))

    private var customerA = 0L
    private var customerB = 0L

    @Before
    fun setUp() = runTest {
        customerA = assignments.insert(Assignment(name = "Customer A"))
        customerB = assignments.insert(Assignment(name = "Customer B"))
    }

    private val all get() = blocks.items.value.sortedBy { it.start }

    // --- start ---

    @Test
    fun `first start ever needs an assignment`() = runTest {
        assertEquals(StartResult.NeedsAssignment, tracker.start())
        assertTrue(all.isEmpty())
    }

    @Test
    fun `start after lunch resumes the last assignment`() = runTest {
        tracker.switchTo(customerB)
        clock.now = dt("2026-12-02 12:00")
        tracker.stop()

        clock.now = dt("2026-12-02 12:45")
        val result = tracker.start()

        assertTrue(result is StartResult.Started)
        assertEquals(customerB, (result as StartResult.Started).block.assignmentId)
        assertEquals(dt("2026-12-02 12:45"), result.block.start)
    }

    @Test
    fun `start while running does nothing`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 09:00")
        val result = tracker.start()

        assertTrue(result is StartResult.AlreadyRunning)
        assertEquals(1, all.size)
    }

    @Test
    fun `start when last assignment is archived needs an assignment`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 09:00")
        tracker.stop()
        assignments.update(Assignment(id = customerA, name = "Customer A", isArchived = true))

        assertEquals(StartResult.NeedsAssignment, tracker.start())
    }

    // --- switch ---

    @Test
    fun `switch closes the current block and opens the next at the same instant`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 10:30")
        tracker.switchTo(customerB)

        val (a, b) = all
        assertEquals(customerA, a.assignmentId)
        assertEquals(dt("2026-12-02 10:30"), a.stop)
        assertEquals(customerB, b.assignmentId)
        assertEquals(dt("2026-12-02 10:30"), b.start)
        assertTrue(b.isRunning)
    }

    @Test
    fun `switch to the running assignment does nothing`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 10:30")
        assertTrue(tracker.switchTo(customerA) is StartResult.AlreadyRunning)
        assertEquals(1, all.size)
    }

    @Test
    fun `switch to an archived assignment keeps the current block running`() = runTest {
        tracker.switchTo(customerA)
        assignments.update(Assignment(id = customerB, name = "Customer B", isArchived = true))
        clock.now = dt("2026-12-02 10:30")

        assertEquals(StartResult.NeedsAssignment, tracker.switchTo(customerB))
        assertTrue(all.single().isRunning)
    }

    // --- stop ---

    @Test
    fun `stop closes the running block at now`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 12:00")
        val result = tracker.stop()

        assertTrue(result is StopResult.Stopped)
        assertEquals(dt("2026-12-02 12:00"), all.single().stop)
    }

    @Test
    fun `stop with nothing running does nothing`() = runTest {
        assertEquals(StopResult.NotRunning, tracker.stop())
    }

    @Test
    fun `stopping in the same second discards the empty block`() = runTest {
        tracker.switchTo(customerA)
        assertEquals(StopResult.NotRunning, tracker.stop())
        assertTrue(all.isEmpty())
    }

    // --- midnight ---

    @Test
    fun `forgotten timer is cut at 2359 and flagged`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-03 07:30")
        val result = tracker.stop()

        assertTrue(result is StopResult.AutoStopped)
        val block = all.single()
        assertEquals(dt("2026-12-02 23:59"), block.stop)
        assertTrue(block.autoStopped)
    }

    @Test
    fun `start the morning after a forgotten timer cuts yesterday and starts fresh`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-03 08:00")
        val result = tracker.start()

        assertTrue(result is StartResult.Started)
        val (yesterday, today) = all
        assertEquals(dt("2026-12-02 23:59"), yesterday.stop)
        assertTrue(yesterday.autoStopped)
        assertEquals(dt("2026-12-03 08:00"), today.start)
        assertTrue(today.isRunning)
    }

    @Test
    fun `auto stop check does nothing before midnight`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 23:58")
        assertNull(tracker.autoStopIfPastMidnight())
        assertTrue(all.single().isRunning)
    }

    // --- save / edit ---

    @Test
    fun `add a block on a past day`() = runTest {
        val result = tracker.saveBlock(
            WorkBlock(assignmentId = customerA, start = dt("2026-11-28 08:00"), stop = dt("2026-11-28 16:00")),
        )
        assertTrue(result is SaveResult.Saved)
        assertEquals(1, all.size)
    }

    @Test
    fun `overlapping block is rejected`() = runTest {
        tracker.saveBlock(WorkBlock(assignmentId = customerA, start = dt("2026-11-28 08:00"), stop = dt("2026-11-28 12:00")))
        val result = tracker.saveBlock(
            WorkBlock(assignmentId = customerB, start = dt("2026-11-28 11:00"), stop = dt("2026-11-28 13:00")),
        )
        assertEquals(SaveResult.Invalid(setOf(BlockError.Overlaps)), result)
        assertEquals(1, all.size)
    }

    @Test
    fun `manual block may not overlap the running block`() = runTest {
        clock.now = dt("2026-12-02 13:00")
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 15:00")

        val result = tracker.saveBlock(
            WorkBlock(assignmentId = customerB, start = dt("2026-12-02 14:00"), stop = dt("2026-12-02 14:30")),
        )
        assertEquals(SaveResult.Invalid(setOf(BlockError.Overlaps)), result)
    }

    @Test
    fun `editing an auto stopped block clears the flag`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-03 07:30")
        tracker.stop()
        val cut = all.single()

        val result = tracker.saveBlock(cut.copy(stop = dt("2026-12-02 17:00")))

        assertEquals(SaveResult.Saved(cut.id), result)
        assertEquals(dt("2026-12-02 17:00"), all.single().stop)
        assertFalse(all.single().autoStopped)
    }

    @Test
    fun `fixing a forgotten switch by editing the times`() = runTest {
        // Forgot to switch to B at 10:30; noticed at 14:00.
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 14:00")
        tracker.switchTo(customerB)
        val (a, b) = all

        assertTrue(tracker.saveBlock(a.copy(stop = dt("2026-12-02 10:30"))) is SaveResult.Saved)
        assertTrue(tracker.saveBlock(b.copy(start = dt("2026-12-02 10:30"))) is SaveResult.Saved)

        val (a2, b2) = all
        assertEquals(dt("2026-12-02 10:30"), a2.stop)
        assertEquals(dt("2026-12-02 10:30"), b2.start)
        assertTrue(b2.isRunning)
    }

    @Test
    fun `a new block cannot be open-ended`() = runTest {
        val result = tracker.saveBlock(WorkBlock(assignmentId = customerA, start = dt("2026-12-02 07:00"), stop = null))
        assertTrue(result is SaveResult.Invalid)
    }

    @Test
    fun `block for an unknown assignment is rejected`() = runTest {
        val result = tracker.saveBlock(
            WorkBlock(assignmentId = 999, start = dt("2026-12-01 08:00"), stop = dt("2026-12-01 09:00")),
        )
        assertEquals(SaveResult.UnknownAssignment, result)
    }

    @Test
    fun `delete removes a block`() = runTest {
        tracker.saveBlock(WorkBlock(assignmentId = customerA, start = dt("2026-12-01 08:00"), stop = dt("2026-12-01 09:00")))
        tracker.deleteBlock(all.single().id)
        assertTrue(all.isEmpty())
    }

    // --- observers ---

    @Test
    fun `observers hear about start, switch and stop`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 10:00")
        tracker.switchTo(customerB)
        clock.now = dt("2026-12-02 12:00")
        tracker.stop()

        assertEquals(listOf(customerA, customerB, null), notified.map { it?.assignmentId })
    }

    @Test
    fun `observers hear about a midnight cut but not about a check that changes nothing`() = runTest {
        tracker.switchTo(customerA)
        notified.clear()

        assertNull(tracker.autoStopIfPastMidnight())
        assertTrue(notified.isEmpty())

        clock.now = dt("2026-12-03 06:00")
        tracker.autoStopIfPastMidnight()
        assertEquals(listOf<WorkBlock?>(null), notified)
    }

    @Test
    fun `observers hear about edits and deletes`() = runTest {
        tracker.saveBlock(WorkBlock(assignmentId = customerA, start = dt("2026-12-01 08:00"), stop = dt("2026-12-01 09:00")))
        tracker.deleteBlock(all.single().id)
        assertEquals(2, notified.size)
    }

    // Regression: registering time on the same date a year later must not replace the old one.
    @Test
    fun `same date a year apart are two separate blocks`() = runTest {
        clock.now = dt("2027-12-02 18:00")
        tracker.saveBlock(WorkBlock(assignmentId = customerA, start = dt("2026-12-02 08:00"), stop = dt("2026-12-02 16:00")))
        tracker.saveBlock(WorkBlock(assignmentId = customerA, start = dt("2027-12-02 08:00"), stop = dt("2027-12-02 12:00")))

        assertEquals(listOf(dt("2026-12-02 16:00"), dt("2027-12-02 12:00")), all.map { it.stop })
    }

    // --- choosing without starting ---

    @Test
    fun `choosing an assignment while stopped does not start the timer`() = runTest {
        assertTrue(tracker.select(customerB))
        assertTrue(all.isEmpty())
        assertEquals(customerB, selected.value.value)
    }

    @Test
    fun `start uses the chosen assignment over the last one used`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 12:00")
        tracker.stop()
        tracker.select(customerB) // decided at lunch: Globex after lunch

        clock.now = dt("2026-12-02 13:00")
        val result = tracker.start() as StartResult.Started
        assertEquals(customerB, result.block.assignmentId)
    }

    @Test
    fun `cannot choose an archived assignment`() = runTest {
        assignments.update(Assignment(id = customerB, name = "Customer B", isArchived = true))
        assertFalse(tracker.select(customerB))
    }

    @Test
    fun `an archived choice falls back to the last one used`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 12:00")
        tracker.stop()
        tracker.select(customerB)
        assignments.update(Assignment(id = customerB, name = "Customer B", isArchived = true))

        clock.now = dt("2026-12-02 13:00")
        assertEquals(customerA, (tracker.start() as StartResult.Started).block.assignmentId)
    }

    @Test
    fun `switching while running also becomes the choice for the next start`() = runTest {
        tracker.switchTo(customerA)
        clock.now = dt("2026-12-02 10:00")
        tracker.switchTo(customerB)
        assertEquals(customerB, selected.value.value)
    }
}
