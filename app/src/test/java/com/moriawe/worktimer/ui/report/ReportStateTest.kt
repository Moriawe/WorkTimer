package com.moriawe.worktimer.ui.report

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.ReportPeriod
import com.moriawe.worktimer.testing.dt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

class ReportStateTest {
    private val acme = Assignment(1, "Acme AB")
    private val initech = Assignment(2, "Initech", isArchived = true)
    private val all = listOf(acme, initech)
    private val now = dt("2026-12-02 17:00") // a Wednesday

    private fun block(a: Assignment, start: String, stop: String, auto: Boolean = false) =
        WorkBlock(assignmentId = a.id, start = dt(start), stop = dt(stop), autoStopped = auto)

    private val week = ReportPeriod.weekOf(LocalDate.of(2026, 12, 2))

    @Test
    fun `week has seven days with today and future marked`() {
        val s = buildReportState(week, emptyList(), all, now, null)
        assertEquals(7, s.days.size)
        assertEquals(LocalDate.of(2026, 11, 30), s.days.first().date)
        assertTrue(s.days[2].isToday)
        assertTrue(s.days[3].isFuture)
        assertFalse(s.days[1].isFuture)
    }

    @Test
    fun `cannot go to next period from the current one, can from earlier ones`() {
        assertFalse(buildReportState(week, emptyList(), all, now, null).canGoNext)
        assertTrue(buildReportState(week.previous(), emptyList(), all, now, null).canGoNext)
        assertFalse(buildReportState(ReportPeriod.Month(YearMonth.of(2026, 12)), emptyList(), all, now, null).canGoNext)
    }

    @Test
    fun `archived assignments keep their name and totals`() {
        val blocks = listOf(
            block(acme, "2026-11-30 08:00", "2026-11-30 12:00"),
            block(initech, "2026-11-30 13:00", "2026-11-30 14:30"),
        )
        val s = buildReportState(week, blocks, all, now, null)
        assertEquals(listOf("Acme AB" to Duration.ofHours(4), "Initech" to Duration.ofMinutes(90)), s.totals.map { it.name to it.duration })
        assertEquals(Duration.ofMinutes(330), s.total)
    }

    @Test
    fun `days needing review are counted`() {
        val blocks = listOf(
            block(acme, "2026-11-30 08:00", "2026-11-30 23:59", auto = true),
            block(acme, "2026-12-01 08:00", "2026-12-01 16:00"),
        )
        val s = buildReportState(week, blocks, all, now, null)
        assertEquals(1, s.daysNeedingReview)
        assertTrue(s.days[0].needsReview)
        assertFalse(s.days[1].needsReview)
    }

    @Test
    fun `day rows carry their blocks for editing`() {
        val blocks = listOf(block(acme, "2026-12-01 08:00", "2026-12-01 16:00"))
        val s = buildReportState(week, blocks, all, now, LocalDate.of(2026, 12, 1))
        assertEquals(LocalDate.of(2026, 12, 1), s.expanded)
        assertEquals("Acme AB", s.days[1].blocks.single().assignmentName)
    }

    @Test
    fun `assignment with no time, or under a minute, does not show`() {
        val globex = Assignment(3, "Globex")
        val blocks = listOf(
            block(acme, "2026-12-01 08:00", "2026-12-01 16:00"),
            block(globex, "2026-12-01 16:00", "2026-12-01 16:00:40"), // 40 seconds
        )
        val s = buildReportState(week, blocks, all + globex, now, null)
        assertEquals(listOf("Acme AB"), s.totals.map { it.name })
        assertEquals(listOf("Acme AB"), s.days[1].split.map { it.name })
        assertTrue(s.days[0].split.isEmpty()) // Monday: nothing logged, nothing listed
    }
}
