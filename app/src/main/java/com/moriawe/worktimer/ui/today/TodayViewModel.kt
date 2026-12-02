package com.moriawe.worktimer.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moriawe.worktimer.domain.StartResult
import com.moriawe.worktimer.domain.StopResult
import com.moriawe.worktimer.domain.TimeTracker
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.SelectedAssignmentStore
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

sealed interface TodayMessage {
    /** The timer had been left running and was cut at 23:59 on that day. */
    data class AutoStopped(val block: WorkBlock) : TodayMessage
    data class Deleted(val block: WorkBlock) : TodayMessage
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val tracker: TimeTracker,
    assignments: AssignmentRepository,
    blocks: WorkBlockRepository,
    selected: SelectedAssignmentStore,
    private val clock: Clock,
) : ViewModel() {

    private val _messages = Channel<TodayMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** "Now", once per second, aligned to the start of each second. Only runs while the screen is visible. */
    private val now: Flow<LocalDateTime> = flow {
        while (true) {
            emit(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS))
            delay(1_000 - clock.millis() % 1_000)
        }
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** Today's date. Each time it changes (screen opened, or midnight passed) apply the auto-stop. */
    private val today = now.map { it.toLocalDate() }
        .distinctUntilChanged()
        .onEach { tracker.autoStopIfPastMidnight()?.let { _messages.send(TodayMessage.AutoStopped(it)) } }

    private val todayBlocks = today.flatMapLatest { blocks.observeBetween(it, it) }

    private val showPicker = MutableStateFlow(false)

    /** Set when Start opened the picker: picking then also starts. Opening from the chip only chooses. */
    private val startAfterPick = MutableStateFlow(false)

    val state: StateFlow<TodayUiState> =
        combine(
            combine(now, todayBlocks, blocks.observeRunning(), blocks.observeLatest(), assignments.observeAll()) { now, day, running, latest, all ->
                Inputs(now, day, running, latest, all)
            },
            selected.observe(),
            showPicker,
            startAfterPick,
        ) { inputs, selectedId, picker, startAfter ->
            buildTodayState(inputs.now, inputs.day, inputs.running, inputs.latest, selectedId, inputs.assignments, picker, startAfter)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    private class Inputs(
        val now: LocalDateTime,
        val day: List<WorkBlock>,
        val running: WorkBlock?,
        val latest: WorkBlock?,
        val assignments: List<Assignment>,
    )

    fun onStartStop() {
        viewModelScope.launch {
            if (state.value.isRunning) {
                when (val result = tracker.stop()) {
                    is StopResult.AutoStopped -> _messages.send(TodayMessage.AutoStopped(result.block))
                    is StopResult.Stopped, StopResult.NotRunning -> Unit
                }
            } else {
                when (tracker.start()) {
                    StartResult.NeedsAssignment -> {
                        startAfterPick.value = true
                        showPicker.value = true
                    }
                    is StartResult.Started, is StartResult.AlreadyRunning -> Unit
                }
            }
        }
    }

    fun onOpenPicker() {
        startAfterPick.value = false
        showPicker.value = true
    }

    /** From the widget: Start had nothing to start on, so pick one and start. */
    fun onPickAndStartRequested() {
        startAfterPick.value = true
        showPicker.value = true
    }

    fun onDismissPicker() {
        showPicker.value = false
    }

    /**
     * Running: switch to the picked assignment at once.
     * Stopped: only choose it for the next Start, unless Start is what opened the picker.
     */
    fun onPick(assignmentId: Long) {
        val start = startAfterPick.value
        showPicker.value = false
        startAfterPick.value = false
        viewModelScope.launch {
            when {
                state.value.isRunning -> tracker.switchTo(assignmentId)
                start -> if (tracker.select(assignmentId)) tracker.start()
                else -> tracker.select(assignmentId)
            }
        }
    }

    fun onDelete(block: WorkBlock) {
        if (block.isRunning) return
        viewModelScope.launch {
            tracker.deleteBlock(block.id)
            _messages.send(TodayMessage.Deleted(block))
        }
    }

    fun onUndoDelete(block: WorkBlock) {
        viewModelScope.launch { tracker.saveBlock(block.copy(id = 0)) }
    }
}
