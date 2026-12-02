package com.moriawe.worktimer.domain

import com.moriawe.worktimer.domain.model.WorkBlock

/**
 * Told after every change [TimeTracker] makes, with the block that is running now (or null).
 * Used for things outside the database that must follow the timer: the midnight job,
 * and (step 8) the home-screen widget.
 */
fun interface TimerObserver {
    suspend fun onTimerChanged(running: WorkBlock?)
}
