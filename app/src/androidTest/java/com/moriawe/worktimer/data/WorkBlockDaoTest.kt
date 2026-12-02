package com.moriawe.worktimer.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.moriawe.worktimer.data.local.WorkTimerDatabase
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

/** Checks the real SQL queries against an in-memory database. */
@RunWith(AndroidJUnit4::class)
class WorkBlockDaoTest {
    private lateinit var db: WorkTimerDatabase
    private lateinit var assignments: RoomAssignmentRepository
    private lateinit var blocks: RoomWorkBlockRepository

    private fun dt(text: String) = LocalDateTime.parse(text.replace(' ', 'T'))

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WorkTimerDatabase::class.java,
        ).build()
        assignments = RoomAssignmentRepository(db.assignmentDao())
        blocks = RoomWorkBlockRepository(db.workBlockDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun timesRoundTripToTheSecond() = runTest {
        val a = assignments.insert(Assignment(name = "A"))
        val id = blocks.insert(WorkBlock(assignmentId = a, start = dt("2026-12-02 08:15:42"), stop = dt("2026-12-02 12:00:07")))

        val loaded = blocks.getById(id)!!
        assertEquals(dt("2026-12-02 08:15:42"), loaded.start)
        assertEquals(dt("2026-12-02 12:00:07"), loaded.stop)
    }

    @Test
    fun betweenIncludesBothEndDaysAndIsSorted() = runTest {
        val a = assignments.insert(Assignment(name = "A"))
        listOf(
            "2026-11-29 23:59", // day before: out
            "2026-12-01 13:00",
            "2026-11-30 00:00", // first day, midnight: in
            "2026-12-06 23:00", // last day: in
            "2026-12-07 00:00", // day after: out
        ).forEach { blocks.insert(WorkBlock(assignmentId = a, start = dt(it), stop = dt(it).plusMinutes(1))) }

        val week = blocks.getBetween(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6))
        assertEquals(
            listOf(dt("2026-11-30 00:00"), dt("2026-12-01 13:00"), dt("2026-12-06 23:00")),
            week.map { it.start },
        )
        assertEquals(week, blocks.observeBetween(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6)).first())
    }

    @Test
    fun runningAndLatest() = runTest {
        val a = assignments.insert(Assignment(name = "A"))
        val b = assignments.insert(Assignment(name = "B"))
        assertNull(blocks.getRunning())

        blocks.insert(WorkBlock(assignmentId = a, start = dt("2026-12-02 08:00"), stop = dt("2026-12-02 10:00")))
        val runningId = blocks.insert(WorkBlock(assignmentId = b, start = dt("2026-12-02 10:00"), stop = null))

        assertEquals(runningId, blocks.getRunning()?.id)
        assertEquals(runningId, blocks.observeRunning().first()?.id)
        assertEquals(b, blocks.getLatest()?.assignmentId)
        assertEquals(b, blocks.observeLatest().first()?.assignmentId)
    }

    @Test
    fun assignmentsSortedByNameIgnoringCase() = runTest {
        assignments.insert(Assignment(name = "beta"))
        assignments.insert(Assignment(name = "Alpha"))
        assignments.insert(Assignment(name = "Gamma", isArchived = true))

        assertEquals(listOf("Alpha", "beta", "Gamma"), assignments.observeAll().first().map { it.name })
    }

    @Test
    fun blockMustReferenceAnExistingAssignment() = runTest {
        try {
            blocks.insert(WorkBlock(assignmentId = 42, start = dt("2026-12-02 08:00"), stop = null))
            fail("Expected a foreign key error")
        } catch (_: SQLiteConstraintException) {
        }
    }
}
