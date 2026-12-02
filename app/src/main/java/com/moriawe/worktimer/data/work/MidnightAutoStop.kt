package com.moriawe.worktimer.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.moriawe.worktimer.domain.TimeTracker
import com.moriawe.worktimer.domain.TimerObserver
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** A little past midnight, so the date has surely changed when the job runs. */
private val RUN_AT: LocalTime = LocalTime.of(0, 0, 30)

/** How long to wait from [now] until just after the midnight that ends [date]. Never negative. */
fun delayUntilAfterMidnight(now: LocalDateTime, date: LocalDate): Duration =
    Duration.between(now, date.plusDays(1).atTime(RUN_AT)).coerceAtLeast(Duration.ZERO)

/**
 * Keeps one background job pending while the timer runs, set for just after midnight.
 * Stopping the timer cancels it.
 *
 * The data is right without this job: every TimeTracker call applies the cut first.
 * The job is there so the timer doesn't *look* like it's running all night, which matters
 * for the widget (step 8). It may run late if the phone is asleep; the block is cut at
 * 23:59 either way.
 */
@Singleton
class MidnightAutoStopScheduler @Inject constructor(
    private val workManager: WorkManager,
    private val clock: Clock,
) : TimerObserver {

    override suspend fun onTimerChanged(running: WorkBlock?) {
        if (running == null) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val delay = delayUntilAfterMidnight(LocalDateTime.now(clock), running.date)
        val request = OneTimeWorkRequestBuilder<MidnightAutoStopWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        const val WORK_NAME = "midnight-auto-stop"
    }
}

@HiltWorker
class MidnightAutoStopWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tracker: TimeTracker,
    private val blocks: WorkBlockRepository,
    private val scheduler: MidnightAutoStopScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Cutting notifies observers, which cancels this job's name; that's fine, we're done.
        if (tracker.autoStopIfPastMidnight() == null) {
            // Ran early (clock changed?) with the timer still going: try again at the next midnight.
            blocks.getRunning()?.let { scheduler.onTimerChanged(it) }
        }
        return Result.success()
    }
}
