package com.moriawe.worktimer.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moriawe.worktimer.R
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.toHoursMinutes
import com.moriawe.worktimer.ui.BlockRow
import com.moriawe.worktimer.ui.editor.BlockEditorSheet
import com.moriawe.worktimer.ui.editor.BlockEditorViewModel
import com.moriawe.worktimer.ui.theme.WorkTimerTheme
import com.moriawe.worktimer.ui.toClockTime
import com.moriawe.worktimer.ui.toDayTitle
import com.moriawe.worktimer.ui.toHoursMinutesSeconds

@Composable
fun TodayScreen(
    onManageAssignments: () -> Unit,
    modifier: Modifier = Modifier,
    pickAndStart: Boolean = false,
    onPickAndStartHandled: () -> Unit = {},
    viewModel: TodayViewModel = hiltViewModel(),
    editor: BlockEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(pickAndStart) {
        if (pickAndStart) {
            viewModel.onPickAndStartRequested()
            onPickAndStartHandled()
        }
    }

    val autoStoppedText = stringResource(R.string.auto_stopped_message)
    val deletedText = stringResource(R.string.block_deleted)
    val undoText = stringResource(R.string.undo)
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            when (message) {
                is TodayMessage.AutoStopped ->
                    snackbar.showSnackbar(
                        autoStoppedText.format(message.block.date.toDayTitle()),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                is TodayMessage.Deleted -> {
                    val result = snackbar.showSnackbar(deletedText, actionLabel = undoText)
                    if (result == SnackbarResult.ActionPerformed) viewModel.onUndoDelete(message.block)
                }
            }
        }
    }

    TodayContent(
        state = state,
        snackbar = snackbar,
        onStartStop = viewModel::onStartStop,
        onOpenPicker = viewModel::onOpenPicker,
        onDelete = viewModel::onDelete,
        onEdit = editor::edit,
        onAdd = { editor.addOn(state.date) },
        modifier = modifier,
    )

    BlockEditorSheet(editor)

    if (state.showPicker) {
        AssignmentPicker(
            assignments = state.pickable,
            currentId = state.current?.id,
            isRunning = state.isRunning,
            startsTimer = state.startAfterPick,
            onPick = viewModel::onPick,
            onManage = {
                viewModel.onDismissPicker()
                onManageAssignments()
            },
            onDismiss = viewModel::onDismissPicker,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayContent(
    state: TodayUiState,
    snackbar: SnackbarHostState,
    onStartStop: () -> Unit,
    onOpenPicker: () -> Unit,
    onDelete: (WorkBlock) -> Unit,
    onEdit: (WorkBlock) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.isLoading) stringResource(R.string.tab_today) else state.date.toDayTitle(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.isLoading) return@Scaffold

        // One scrolling list for everything, so it still works with very large fonts.
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 24.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "timer") {
                TimerSection(state, onStartStop, onOpenPicker)
            }

            item(key = "total") {
                HorizontalDivider(Modifier.padding(top = 24.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.today_total), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(state.total.toHoursMinutes(), style = MaterialTheme.typography.titleMedium.tabular())
                }
            }

            if (state.split.size > 1) {
                items(state.split, key = { "split-${it.assignmentId}" }) { item ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(item.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.duration.toHoursMinutes(), style = MaterialTheme.typography.bodyLarge.tabular())
                    }
                }
            }

            item(key = "blocks-header") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.blocks),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onAdd) {
                        Icon(painterResource(R.drawable.add), contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.add_time))
                    }
                }
            }
            items(state.blocks, key = { "block-${it.block.id}" }) { row ->
                if (row.block.isRunning) {
                    BlockItem(row, onClick = { onEdit(row.block) })
                } else {
                    SwipeToDelete(onDelete = { onDelete(row.block) }) { BlockItem(row, onClick = { onEdit(row.block) }) }
                }
            }
        }
    }
}

@Composable
private fun TimerSection(state: TodayUiState, onStartStop: () -> Unit, onOpenPicker: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FilterChip(
            selected = state.isRunning,
            onClick = onOpenPicker,
            label = {
                Text(
                    state.current?.name ?: stringResource(R.string.pick_assignment),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = { Icon(painterResource(R.drawable.work), contentDescription = null, Modifier.size(18.dp)) },
        )

        Spacer(Modifier.height(16.dp))
        Text(
            if (state.isRunning) state.elapsed.toHoursMinutesSeconds() else stringResource(R.string.stopped),
            style = MaterialTheme.typography.displayMedium.tabular(),
            fontWeight = FontWeight.Light,
        )
        state.running?.let {
            Text(
                stringResource(R.string.running_since, it.start.toClockTime()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onStartStop,
            shape = CircleShape,
            colors = if (state.isRunning) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
            modifier = Modifier.size(160.dp),
        ) {
            Text(
                stringResource(if (state.isRunning) R.string.stop else R.string.start),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BlockItem(row: BlockRow, onClick: () -> Unit) {
    val block = row.block
    val end = block.stop?.toClockTime() ?: stringResource(R.string.now)
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(row.assignmentName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                buildString {
                    append(block.start.toClockTime()).append(" – ").append(end)
                    if (block.autoStopped) append("  ·  ").append(stringResource(R.string.needs_review))
                },
                color = if (block.autoStopped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { Text(row.duration.toHoursMinutes(), style = MaterialTheme.typography.bodyLarge.tabular()) },
    )
}

@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { value -> if (value == SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignmentPicker(
    assignments: List<Assignment>,
    currentId: Long?,
    isRunning: Boolean,
    startsTimer: Boolean,
    onPick: (Long) -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(
                    when {
                        isRunning -> R.string.switch_to
                        startsTimer -> R.string.start_on
                        else -> R.string.choose_assignment
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (assignments.isEmpty()) {
                Text(
                    stringResource(R.string.no_assignments),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
            assignments.forEach { assignment ->
                val isCurrent = assignment.id == currentId
                ListItem(
                    headlineContent = {
                        Text(
                            assignment.name,
                            fontWeight = if (isCurrent) FontWeight.Bold else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = if (isCurrent) {
                        { Text(stringResource(if (isRunning) R.string.running_now else R.string.chosen)) }
                    } else {
                        null
                    },
                    // Transparent so rows match the sheet instead of drawing a darker band.
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onPick(assignment.id) },
                )
            }
            TextButton(onClick = onManage, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(if (assignments.isEmpty()) R.string.add_assignment else R.string.manage_assignments))
            }
        }
    }
}

/** Digits of equal width, so a ticking counter doesn't jiggle. */
private fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun TodayPreview() {
    WorkTimerTheme {
        TodayContent(
            state = previewState(),
            snackbar = remember { SnackbarHostState() },
            onStartStop = {}, onOpenPicker = {}, onDelete = {}, onEdit = {}, onAdd = {},
        )
    }
}

private fun previewState(): TodayUiState {
    val acme = Assignment(1, "Acme AB")
    val globex = Assignment(2, "Globex")
    val t = { text: String -> java.time.LocalDateTime.parse("2026-12-02T$text") }
    val done = WorkBlock(1, acme.id, t("08:00"), t("10:30"))
    val running = WorkBlock(2, globex.id, t("10:30"), null)
    return buildTodayState(t("11:42:07"), listOf(done, running), running, running, null, listOf(acme, globex), false)
}
