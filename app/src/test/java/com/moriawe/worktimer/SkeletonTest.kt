package com.moriawe.worktimer

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields

/** Proves the unit-test pipeline works; real domain tests arrive in step 2. */
class SkeletonTest {
    @Test
    fun isoWeeksStartOnMonday() {
        assertEquals(DayOfWeek.MONDAY, WeekFields.ISO.firstDayOfWeek)
        // Wed 31 Dec 2025 and Thu 1 Jan 2026 are in the same ISO week.
        val week = WeekFields.ISO.weekOfWeekBasedYear()
        assertEquals(LocalDate.of(2025, 12, 31).get(week), LocalDate.of(2026, 1, 1).get(week))
    }
}
