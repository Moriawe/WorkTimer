package com.moriawe.worktimer.domain

import com.moriawe.worktimer.domain.model.WorkBlock

fun interface TimerObserver {
    suspend fun onTimerChanged(running: WorkBlock?)
}
