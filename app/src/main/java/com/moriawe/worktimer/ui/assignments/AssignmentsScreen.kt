package com.moriawe.worktimer.ui.assignments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moriawe.worktimer.R
import com.moriawe.worktimer.domain.AssignmentManager
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.ui.theme.WorkTimerTheme

@Composable
fun AssignmentsScreen(
    modifier: Modifier = Modifier,
    viewModel: AssignmentsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val archivedText = stringResource(R.string.assignment_archived)
    val undoText = stringResource(R.string.undo)
    val cannotArchiveText = stringResource(R.string.cannot_archive_running)
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            when (message) {
                is AssignmentsMessage.Archived -> {
                    val result = snackbar.showSnackbar(archivedText.format(message.name), actionLabel = undoText)
                    if (result == SnackbarResult.ActionPerformed) viewModel.onRestore(message.id)
                }
                AssignmentsMessage.CannotArchiveRunning -> snackbar.showSnackbar(cannotArchiveText)
            }
        }
    }

    AssignmentsContent(
        state = state,
        snackbar = snackbar,
        onAdd = viewModel::onAddClick,
        onRename = viewModel::onRenameClick,
        onArchive = viewModel::onArchive,
        onRestore = { viewModel.onRestore(it.id) },
        onToggleArchived = viewModel::onToggleArchived,
        modifier = modifier,
    )

    state.nameDialog?.let { dialog ->
        NameDialog(
            state = dialog,
            onTextChange = viewModel::onNameChange,
            onConfirm = viewModel::onDialogConfirm,
            onDismiss = viewModel::onDialogDismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignmentsContent(
    state: AssignmentsUiState,
    snackbar: SnackbarHostState,
    onAdd: () -> Unit,
    onRename: (Assignment) -> Unit,
    onArchive: (Assignment) -> Unit,
    onRestore: (Assignment) -> Unit,
    onToggleArchived: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_assignments)) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(painterResource(R.drawable.add), contentDescription = null) },
                text = { Text(stringResource(R.string.add_assignment)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!state.isLoading && state.active.isEmpty() && state.archived.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.no_assignments),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            return@Scaffold
        }

        LazyColumn(
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 88.dp, // keep the last row clear of the FAB
            ),
        ) {
            items(state.active, key = { it.id }) { assignment ->
                AssignmentRow(
                    assignment = assignment,
                    onClick = { onRename(assignment) },
                    menu = listOf(
                        R.string.rename to { onRename(assignment) },
                        R.string.archive to { onArchive(assignment) },
                    ),
                )
            }

            if (state.archived.isNotEmpty()) {
                item(key = "archived-header") {
                    HorizontalDivider()
                    TextButton(onClick = onToggleArchived, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            stringResource(
                                if (state.showArchived) R.string.hide_archived else R.string.show_archived,
                                state.archived.size,
                            ),
                        )
                    }
                }
                if (state.showArchived) {
                    items(state.archived, key = { it.id }) { assignment ->
                        AssignmentRow(
                            assignment = assignment,
                            onClick = { onRename(assignment) },
                            menu = listOf(
                                R.string.rename to { onRename(assignment) },
                                R.string.restore to { onRestore(assignment) },
                            ),
                            dimmed = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssignmentRow(
    assignment: Assignment,
    onClick: () -> Unit,
    menu: List<Pair<Int, () -> Unit>>,
    dimmed: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = {
            Text(
                assignment.name,
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.more_vert), contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    menu.forEach { (label, action) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            onClick = {
                                menuOpen = false
                                action()
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun NameDialog(
    state: NameDialogState,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (state.editingId == null) R.string.add_assignment else R.string.rename_assignment))
        },
        text = {
            OutlinedTextField(
                value = state.text,
                onValueChange = onTextChange,
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
                isError = state.error != null,
                supportingText = state.error?.let { error -> { Text(stringResource(error.message(), AssignmentManager.MAX_NAME_LENGTH)) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun NameError.message(): Int = when (this) {
    NameError.Blank -> R.string.error_name_blank
    NameError.TooLong -> R.string.error_name_too_long
    NameError.Duplicate -> R.string.error_name_duplicate
    NameError.DuplicateArchived -> R.string.error_name_duplicate_archived
}

@Preview(showBackground = true)
@Composable
private fun AssignmentsPreview() {
    WorkTimerTheme {
        AssignmentsContent(
            state = AssignmentsUiState(
                isLoading = false,
                active = listOf(Assignment(1, "Acme AB"), Assignment(2, "Globex")),
                archived = listOf(Assignment(3, "Initech", isArchived = true)),
                showArchived = true,
            ),
            snackbar = remember { SnackbarHostState() },
            onAdd = {}, onRename = {}, onArchive = {}, onRestore = {}, onToggleArchived = {},
        )
    }
}
