package com.moriawe.worktimer.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moriawe.worktimer.domain.SaveResult
import com.moriawe.worktimer.domain.TimeTracker
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

/**
 * Drives the add/edit block sheet. Each screen that can edit blocks (Today, Report)
 * gets its own instance and shows [BlockEditorSheet] while [editor] is non-null.
 */
@HiltViewModel
class BlockEditorViewModel @Inject constructor(
    private val tracker: TimeTracker,
    private val blocks: WorkBlockRepository,
    assignments: AssignmentRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _editor = MutableStateFlow<BlockEditorState?>(null)
    val editor: StateFlow<BlockEditorState?> = _editor.asStateFlow()

    val assignments: StateFlow<List<Assignment>> =
        assignments.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun now(): LocalDateTime = LocalDateTime.now(clock)

    fun edit(block: WorkBlock) {
        _editor.value = editorFor(block)
    }

    fun addOn(date: LocalDate) {
        viewModelScope.launch {
            _editor.value = newBlockDefaults(
                date = date,
                dayBlocks = blocks.getBetween(date, date),
                now = now(),
                lastAssignmentId = blocks.getLatest()?.assignmentId,
            )
        }
    }

    fun setAssignment(id: Long) = change { copy(assignmentId = id) }
    fun setDate(date: LocalDate) = change { onDate(date) }
    fun setStart(time: LocalTime) = change { copy(start = start.withClockTime(time)) }
    fun setStop(time: LocalTime) = change { copy(stop = (stop ?: start).withClockTime(time)) }

    private fun change(transform: BlockEditorState.() -> BlockEditorState) =
        _editor.update { it?.transform()?.copy(errors = emptySet()) }

    fun save() {
        val state = _editor.value ?: return
        val block = state.toBlock()
        if (block == null) {
            _editor.update { it?.copy(errors = setOf(EditorError.NoAssignment)) }
            return
        }
        viewModelScope.launch {
            when (val result = tracker.saveBlock(block)) {
                is SaveResult.Saved -> _editor.value = null
                is SaveResult.Invalid ->
                    _editor.update { it?.copy(errors = result.errors.map { e -> e.toEditorError() }.toSet()) }
                SaveResult.UnknownAssignment ->
                    _editor.update { it?.copy(errors = setOf(EditorError.NoAssignment)) }
            }
        }
    }

    fun delete() {
        val id = _editor.value?.editingId ?: return
        viewModelScope.launch {
            tracker.deleteBlock(id)
            _editor.value = null
        }
    }

    fun dismiss() {
        _editor.value = null
    }
}
