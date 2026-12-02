package com.moriawe.worktimer

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Also tells WorkManager to build workers through Hilt, so background jobs get the same
 * TimeTracker as the app. The manifest turns off WorkManager's default startup for this.
 */
@HiltAndroidApp
class WorkTimerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
