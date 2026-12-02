package com.moriawe.worktimer.domain

import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.testing.DirectTransactionRunner
import com.moriawe.worktimer.testing.FakeAssignmentRepository
import com.moriawe.worktimer.testing.FakeWorkBlockRepository
import com.moriawe.worktimer.testing.dt
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssignmentManagerTest {
    private val assignments = FakeAssignmentRepository()
    private val blocks = FakeWorkBlockRepository()
    private val manager = AssignmentManager(assignments, blocks, DirectTransactionRunner)

    private suspend fun names() = assignments.getAll().map { it.name }

    @Test
    fun `add trims and collapses whitespace`() = runTest {
        assertTrue(manager.add("  Acme   AB  ") is NameResult.Ok)
        assertEquals(listOf("Acme AB"), names())
    }

    @Test
    fun `blank name is rejected`() = runTest {
        assertEquals(NameResult.Blank, manager.add("   "))
        assertTrue(names().isEmpty())
    }

    @Test
    fun `too long name is rejected`() = runTest {
        assertEquals(NameResult.TooLong, manager.add("x".repeat(AssignmentManager.MAX_NAME_LENGTH + 1)))
        assertTrue(manager.add("x".repeat(AssignmentManager.MAX_NAME_LENGTH)) is NameResult.Ok)
    }

    @Test
    fun `duplicate name is rejected ignoring case`() = runTest {
        manager.add("Acme")
        val result = manager.add("ACME")
        assertTrue(result is NameResult.Duplicate)
        assertEquals("Acme", (result as NameResult.Duplicate).existing.name)
    }

    @Test
    fun `duplicate of an archived assignment is reported as archived`() = runTest {
        val id = (manager.add("Acme") as NameResult.Ok).id
        manager.setArchived(id, true)

        val result = manager.add("acme") as NameResult.Duplicate
        assertTrue(result.existing.isArchived)
    }

    @Test
    fun `rename keeps the id and may change only case`() = runTest {
        val id = (manager.add("acme") as NameResult.Ok).id
        assertEquals(NameResult.Ok(id), manager.rename(id, "Acme"))
        assertEquals(listOf("Acme"), names())
    }

    @Test
    fun `rename to another assignments name is rejected`() = runTest {
        manager.add("Acme")
        val id = (manager.add("Globex") as NameResult.Ok).id
        assertTrue(manager.rename(id, "acme") is NameResult.Duplicate)
        assertEquals(listOf("Acme", "Globex"), names())
    }

    @Test
    fun `archive and restore`() = runTest {
        val id = (manager.add("Acme") as NameResult.Ok).id
        assertEquals(ArchiveResult.Ok, manager.setArchived(id, true))
        assertTrue(assignments.getById(id)!!.isArchived)
        assertEquals(ArchiveResult.Ok, manager.setArchived(id, false))
        assertTrue(!assignments.getById(id)!!.isArchived)
    }

    @Test
    fun `cannot archive the assignment the timer is running on`() = runTest {
        val id = (manager.add("Acme") as NameResult.Ok).id
        blocks.insert(WorkBlock(assignmentId = id, start = dt("2026-12-02 08:00"), stop = null))

        assertEquals(ArchiveResult.IsRunning, manager.setArchived(id, true))
        assertTrue(!assignments.getById(id)!!.isArchived)
    }

    @Test
    fun `can archive an assignment with finished blocks`() = runTest {
        val id = (manager.add("Acme") as NameResult.Ok).id
        blocks.insert(WorkBlock(assignmentId = id, start = dt("2026-12-02 08:00"), stop = dt("2026-12-02 09:00")))
        assertEquals(ArchiveResult.Ok, manager.setArchived(id, true))
    }
}
