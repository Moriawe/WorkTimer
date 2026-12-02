package com.moriawe.worktimer.data.work

import com.moriawe.worktimer.testing.dt
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class MidnightDelayTest {
    private val day = LocalDate.of(2026, 12, 2)

    @Test
    fun `runs thirty seconds after the midnight that ends the block's day`() {
        assertEquals(Duration.ofHours(16).plusSeconds(30), delayUntilAfterMidnight(dt("2026-12-02 08:00"), day))
    }

    @Test
    fun `late evening start waits only until just after midnight`() {
        assertEquals(Duration.ofMinutes(1).plusSeconds(30), delayUntilAfterMidnight(dt("2026-12-02 23:59"), day))
    }

    @Test
    fun `already past midnight runs right away`() {
        assertEquals(Duration.ZERO, delayUntilAfterMidnight(dt("2026-12-03 07:00"), day))
    }
}
