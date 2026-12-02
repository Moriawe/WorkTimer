package com.moriawe.worktimer.domain.report

import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.testing.dt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

class ReportsTest {
    private val now = dt("2026-12-02 17:00")

    private fun block(assignment: Long, start: String, stop: String?, auto: Boolean = false) =
        WorkBlock(assignmentId = assignment, start = dt(start), stop = stop?.let(::dt), autoStopped = auto)

    private fun minutes(m: Long) = Duration.ofMinutes(m)

    @Test
    fun `day total adds up assignments and skips the lunch gap`() {
        val blocks = listOf(
            block(1, "2026-12-02 08:00", "2026-12-02 10:30"), // A 2:30
            block(2, "2026-12-02 10:30", "2026-12-02 12:00"), // B 1:30
            // lunch 12:00-12:45, not logged
            block(1, "2026-12-02 12:45", "2026-12-02 16:00"), // A 3:15
        )
        val day = summarizeDay(LocalDate.of(2026, 12, 2), blocks, now)

        assertEquals(minutes(7 * 60 + 15), day.total)
        assertEquals(minutes(5 * 60 + 45), day.byAssignment[1])
        assertEquals(minutes(90), day.byAssignment[2])
        assertFalse(day.needsReview)
    }

    @Test
    fun `running block counts up to now`() {
        val day = summarizeDay(LocalDate.of(2026, 12, 2), listOf(block(1, "2026-12-02 16:00", null)), now)
        assertEquals(minutes(60), day.total)
    }

    @Test
    fun `day with an auto stopped block needs review`() {
        val day = summarizeDay(
            LocalDate.of(2026, 12, 1),
            listOf(block(1, "2026-12-01 08:00", "2026-12-01 23:59", auto = true)),
            now,
        )
        assertTrue(day.needsReview)
    }

    @Test
    fun `week of any day starts on monday`() {
        assertEquals(LocalDate.of(2026, 11, 30), ReportPeriod.weekOf(LocalDate.of(2026, 12, 2)).first)
        assertEquals(LocalDate.of(2026, 11, 30), ReportPeriod.weekOf(LocalDate.of(2026, 11, 30)).first)
        assertEquals(LocalDate.of(2026, 11, 30), ReportPeriod.weekOf(LocalDate.of(2026, 12, 6)).first)
    }

    @Test
    fun `week spanning two months shows the full week, month shows only its own days`() {
        // Week Mon 28 Dec 2026 - Sun 3 Jan 2027
        val blocks = listOf(
            block(1, "2026-12-30 08:00", "2026-12-30 16:00"), // 8:00 in December
            block(1, "2027-01-02 08:00", "2027-01-02 12:00"), // 4:00 in January
        )
        val farFuture = dt("2027-02-01 00:00")

        val week = buildReport(ReportPeriod.weekOf(LocalDate.of(2026, 12, 30)), blocks, farFuture)
        assertEquals(7, week.days.size)
        assertEquals(minutes(12 * 60), week.total)

        val december = buildReport(ReportPeriod.Month(YearMonth.of(2026, 12)), blocks, farFuture)
        assertEquals(31, december.days.size)
        assertEquals(minutes(8 * 60), december.total)

        val january = buildReport(ReportPeriod.Month(YearMonth.of(2027, 1)), blocks, farFuture)
        assertEquals(minutes(4 * 60), january.total)
    }

    @Test
    fun `report totals per assignment`() {
        val blocks = listOf(
            block(1, "2026-11-30 08:00", "2026-11-30 12:00"),
            block(2, "2026-11-30 13:00", "2026-11-30 15:30"),
            block(1, "2026-12-01 08:00", "2026-12-01 09:00"),
        )
        val week = buildReport(ReportPeriod.weekOf(LocalDate.of(2026, 12, 1)), blocks, now)

        assertEquals(minutes(5 * 60), week.byAssignment[1])
        assertEquals(minutes(150), week.byAssignment[2])
        assertEquals(minutes(7 * 60 + 30), week.total)
    }

    @Test
    fun `sums use exact seconds before formatting`() {
        // Three blocks of 20m40s = 62 minutes. Rounding each block down first would give 60.
        val blocks = listOf(
            block(1, "2026-12-02 08:00:00", "2026-12-02 08:20:40"),
            block(1, "2026-12-02 09:00:00", "2026-12-02 09:20:40"),
            block(1, "2026-12-02 10:00:00", "2026-12-02 10:20:40"),
        )
        val day = summarizeDay(LocalDate.of(2026, 12, 2), blocks, now)
        assertEquals("1:02", day.total.toHoursMinutes())
    }

    @Test
    fun `formats hours and minutes`() {
        assertEquals("0:00", Duration.ZERO.toHoursMinutes())
        assertEquals("0:59", Duration.ofSeconds(59 * 60 + 59).toHoursMinutes())
        assertEquals("7:05", minutes(7 * 60 + 5).toHoursMinutes())
        assertEquals("38:15", minutes(38 * 60 + 15).toHoursMinutes())
    }

    @Test
    fun `period navigation`() {
        val week = ReportPeriod.weekOf(LocalDate.of(2026, 12, 2))
        assertEquals(LocalDate.of(2026, 12, 7), week.next().first)
        assertEquals(LocalDate.of(2026, 11, 23), week.previous().first)

        val month = ReportPeriod.Month(YearMonth.of(2026, 12))
        assertEquals(YearMonth.of(2027, 1), month.next().yearMonth)
    }

    // Regression: the old app grouped by "December" / "02 Dec" without the year,
    // so the same date a year apart was merged into one.
    @Test
    fun `same date a year apart stays separate`() {
        val blocks = listOf(
            block(1, "2025-12-02 08:00", "2025-12-02 16:00"), // 8:00 last year
            block(1, "2026-12-02 08:00", "2026-12-02 10:00"), // 2:00 this year
        )
        val farFuture = dt("2027-06-01 00:00")
        assertEquals(minutes(120), buildReport(ReportPeriod.Month(YearMonth.of(2026, 12)), blocks, farFuture).total)
        assertEquals(minutes(480), buildReport(ReportPeriod.Month(YearMonth.of(2025, 12)), blocks, farFuture).total)
        assertEquals(minutes(120), buildReport(ReportPeriod.weekOf(LocalDate.of(2026, 12, 2)), blocks, farFuture).total)
        assertEquals(minutes(120), summarizeDay(LocalDate.of(2026, 12, 2), blocks, farFuture).total)
    }
}
