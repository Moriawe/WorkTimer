package com.moriawe.worktimer.ui.assignments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moriawe.worktimer.domain.ArchiveResult
import com.moriawe.worktimer.domain.AssignmentManager
import com.moriawe.worktimer.domain.NameResult
import com.moriawe.worktimer.domain.model.Assignment
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AssignmentsUiState(
    val isLoading: Boolean = true,
    val active: List<Assignment> = emptyList(),
    val archived: List<Assignment> = emptyList(),
    val showArchived: Boolean = false,
    /** Non-null while the add/rename dialog is open. */
    val nameDialog: NameDialogState? = null,
)

data class NameDialogState(
    /** null = adding a new assignment. */
    val editingId: Long?,
    val text: String,
    val error: NameError? = null,
)

enum class NameError { Blank, TooLong, Duplicate, DuplicateArchived }

/** One-off messages shown in a snackbar. */
sealed interface AssignmentsMessage {
    data class Archived(val id: Long, val name: String) : AssignmentsMessage
    data object CannotArchiveRunning : AssignmentsMessage
}

@HiltViewModel
class AssignmentsViewModel @Inject constructor(
    private val manager: AssignmentManager,
) : ViewModel() {

    /** UI-only state; the lists come straight from the database. */
    private val local = MutableStateFlow(AssignmentsUiState())

    val state: StateFlow<AssignmentsUiState> =
        combine(manager.observeAll(), local) { all, ui ->
            ui.copy(
                isLoading = false,
                active = all.filterNot { it.isArchived },
                archived = all.filter { it.isArchived },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssignmentsUiState())

    private val _messages = Channel<AssignmentsMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun onAddClick() = local.update { it.copy(nameDialog = NameDialogState(editingId = null, text = "")) }

    fun onRenameClick(assignment: Assignment) =
        local.update { it.copy(nameDialog = NameDialogState(editingId = assignment.id, text = assignment.name)) }

    fun onNameChange(text: String) =
        local.update { it.copy(nameDialog = it.nameDialog?.copy(text = text, error = null)) }

    fun onDialogDismiss() = local.update { it.copy(nameDialog = null) }

    fun onDialogConfirm() {
        val dialog = local.value.nameDialog ?: return
        viewModelScope.launch {
            val result = if (dialog.editingId == null) {
                manager.add(dialog.text)
            } else {
                manager.rename(dialog.editingId, dialog.text)
            }
            val error = when (result) {
                is NameResult.Ok -> null
                NameResult.Blank -> NameError.Blank
                NameResult.TooLong -> NameError.TooLong
                is NameResult.Duplicate ->
                    if (result.existing.isArchived) NameError.DuplicateArchived else NameError.Duplicate
            }
            local.update { it.copy(nameDialog = if (error == null) null else it.nameDialog?.copy(error = error)) }
        }
    }

    fun onArchive(assignment: Assignment) {
        viewModelScope.launch {
            when (manager.setArchived(assignment.id, archived = true)) {
                ArchiveResult.Ok -> _messages.send(AssignmentsMessage.Archived(assignment.id, assignment.name))
                ArchiveResult.IsRunning -> _messages.send(AssignmentsMessage.CannotArchiveRunning)
                ArchiveResult.NotFound -> Unit
            }
        }
    }

    fun onRestore(id: Long) {
        viewModelScope.launch { manager.setArchived(id, archived = false) }
    }

    fun onToggleArchived() = local.update { it.copy(showArchived = !it.showArchived) }
}
