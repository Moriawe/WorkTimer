package com.moriawe.worktimer.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moriawe.worktimer.R
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.report.toHoursMinutes
import com.moriawe.worktimer.ui.toClockTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Shows the add/edit sheet whenever [viewModel] has an open editor. */
@Composable
fun BlockEditorSheet(viewModel: BlockEditorViewModel) {
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val assignments by viewModel.assignments.collectAsStateWithLifecycle()
    val state = editor ?: return

    BlockEditorContent(
        state = state,
        assignments = assignments,
        today = viewModel.now().toLocalDate(),
        durationText = state.duration(viewModel.now()).toHoursMinutes(),
        onAssignment = viewModel::setAssignment,
        onDate = viewModel::setDate,
        onStart = viewModel::setStart,
        onStop = viewModel::setStop,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onDismiss = viewModel::dismiss,
    )
}

private enum class OpenPicker { None, Date, Start, Stop }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlockEditorContent(
    state: BlockEditorState,
    assignments: List<Assignment>,
    today: LocalDate,
    durationText: String,
    onAssignment: (Long) -> Unit,
    onDate: (LocalDate) -> Unit,
    onStart: (LocalTime) -> Unit,
    onStop: (LocalTime) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var picker by remember { mutableStateOf(OpenPicker.None) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Open fully: the Save button must be visible without dragging.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (state.editingId == null) R.string.add_time else R.string.edit_block),
                style = MaterialTheme.typography.titleLarge,
            )

            Field(stringResource(R.string.assignment)) {
                AssignmentSelector(state.assignmentId, assignments, onAssignment)
            }

            Field(stringResource(R.string.date)) {
                OutlinedButton(
                    onClick = { picker = OpenPicker.Date },
                    enabled = !state.isRunning, // the running block is always today
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(state.date.format(DATE_FORMAT)) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(stringResource(R.string.start_time), Modifier.weight(1f)) {
                    OutlinedButton(onClick = { picker = OpenPicker.Start }, modifier = Modifier.fillMaxWidth()) {
                        Text(state.start.toClockTime())
                    }
                }
                Field(stringResource(R.string.end_time), Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { picker = OpenPicker.Stop },
                        enabled = !state.isRunning,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(state.stop?.toClockTime() ?: stringResource(R.string.running)) }
                }
            }

            Text(
                stringResource(R.string.duration, durationText),
                style = MaterialTheme.typography.bodyLarge,
            )

            state.errors.forEach { error ->
                Text(stringResource(error.message()), color = MaterialTheme.colorScheme.error)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.editingId != null && !state.isRunning) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.delete)) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Button(onClick = onSave) { Text(stringResource(R.string.save)) }
            }
        }
    }

    when (picker) {
        OpenPicker.None -> Unit
        OpenPicker.Date -> DateDialog(
            initial = state.date,
            latest = today,
            onPick = {
                onDate(it)
                picker = OpenPicker.None
            },
            onDismiss = { picker = OpenPicker.None },
        )
        OpenPicker.Start -> TimeDialog(
            title = stringResource(R.string.start_time),
            initial = state.start.toLocalTime(),
            onPick = {
                onStart(it)
                picker = OpenPicker.None
            },
            onDismiss = { picker = OpenPicker.None },
        )
        OpenPicker.Stop -> TimeDialog(
            title = stringResource(R.string.end_time),
            initial = (state.stop ?: state.start).toLocalTime(),
            onPick = {
                onStop(it)
                picker = OpenPicker.None
            },
            onDismiss = { picker = OpenPicker.None },
        )
    }
}

@Composable
private fun Field(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun AssignmentSelector(selectedId: Long?, assignments: List<Assignment>, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val selected = assignments.find { it.id == selectedId }
    // Active assignments, plus the selected one even if it's archived (editing an old block).
    val options = assignments.filter { !it.isArchived || it.id == selectedId }

    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                selected?.name ?: stringResource(R.string.pick_assignment),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (options.isEmpty()) {
                // An empty menu looks like a broken button; say why instead.
                DropdownMenuItem(text = { Text(stringResource(R.string.no_assignments)) }, onClick = {}, enabled = false)
            }
            options.forEach { assignment ->
                DropdownMenuItem(
                    text = { Text(assignment.name) },
                    onClick = {
                        onSelect(assignment.id)
                        open = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, latest: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // DatePicker works in UTC-midnight milliseconds.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toUtcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !utcTimeMillis.toLocalDate().isAfter(latest)
            override fun isSelectableYear(year: Int) = year <= latest.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(it.toLocalDate()) } ?: onDismiss() }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

/** Typed time entry (HH and MM fields): compact, quick, and readable at large font sizes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = state) },
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

private fun LocalDate.toUtcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

private fun EditorError.message(): Int = when (this) {
    EditorError.NoAssignment -> R.string.error_no_assignment
    EditorError.StopNotAfterStart -> R.string.error_stop_not_after_start
    EditorError.InFuture -> R.string.error_in_future
    EditorError.Overlaps -> R.string.error_overlaps
    EditorError.CrossesMidnight -> R.string.error_crosses_midnight
}
