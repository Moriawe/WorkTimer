package com.moriawe.worktimer.ui.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moriawe.worktimer.domain.TimeTracker
import com.moriawe.worktimer.domain.report.ReportPeriod
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportViewModel @Inject constructor(
    private val tracker: TimeTracker,
    blocks: WorkBlockRepository,
    assignments: AssignmentRepository,
    private val clock: Clock,
) : ViewModel() {

    private fun today(): LocalDate = LocalDate.now(clock)

    private val period = MutableStateFlow<ReportPeriod>(ReportPeriod.weekOf(today()))
    private val expanded = MutableStateFlow<LocalDate?>(null)

    /** Once a minute is enough here: totals are shown in hours and minutes. */
    private val now = flow {
        while (true) {
            emit(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS))
            delay(60_000 - clock.millis() % 60_000)
        }
    }

    private val periodBlocks = period.flatMapLatest { blocks.observeBetween(it.first, it.last) }

    val state: StateFlow<ReportUiState> =
        combine(period, periodBlocks, assignments.observeAll(), now, expanded) { p, b, a, n, e ->
            buildReportState(p, b, a, n, e)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportUiState())

    init {
        // A timer forgotten overnight should show up here as a flagged day, even if Today wasn't opened first.
        viewModelScope.launch { tracker.autoStopIfPastMidnight() }
    }

    fun showWeeks() = switchMode { ReportPeriod.weekOf(it) }
    fun showMonths() = switchMode { ReportPeriod.monthOf(it) }

    /** Keep looking at the same stretch of time when switching: today if it's in view, else the period's first day. */
    private fun switchMode(make: (LocalDate) -> ReportPeriod) {
        val current = period.value
        val today = today()
        val anchor = if (today in current.first..current.last) today else current.first
        period.value = make(anchor)
        expanded.value = null
    }

    fun previous() {
        period.update { it.previous() }
        expanded.value = null
    }

    fun next() {
        if (!state.value.canGoNext) return
        period.update { it.next() }
        expanded.value = null
    }

    fun toggleDay(date: LocalDate) {
        expanded.update { if (it == date) null else date }
    }
}
