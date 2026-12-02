package com.moriawe.worktimer.ui.report

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moriawe.worktimer.R
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.ReportPeriod
import com.moriawe.worktimer.domain.report.toHoursMinutes
import com.moriawe.worktimer.ui.AssignmentTime
import com.moriawe.worktimer.ui.BlockRow
import com.moriawe.worktimer.ui.editor.BlockEditorSheet
import com.moriawe.worktimer.ui.editor.BlockEditorViewModel
import com.moriawe.worktimer.ui.toClockTime
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun ReportScreen(
    modifier: Modifier = Modifier,
    viewModel: ReportViewModel = hiltViewModel(),
    editor: BlockEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    ReportContent(
        state = state,
        onWeeks = viewModel::showWeeks,
        onMonths = viewModel::showMonths,
        onPrevious = viewModel::previous,
        onNext = viewModel::next,
        onToggleDay = viewModel::toggleDay,
        onEditBlock = editor::edit,
        onAddOn = editor::addOn,
        modifier = modifier,
    )

    BlockEditorSheet(editor)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportContent(
    state: ReportUiState,
    onWeeks: () -> Unit,
    onMonths: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleDay: (LocalDate) -> Unit,
    onEditBlock: (WorkBlock) -> Unit,
    onAddOn: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_report)) }) },
    ) { padding ->
        if (state.isLoading) return@Scaffold

        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 24.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "controls") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = state.isWeek,
                            onClick = onWeeks,
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text(stringResource(R.string.week)) }
                        SegmentedButton(
                            selected = !state.isWeek,
                            onClick = onMonths,
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text(stringResource(R.string.month)) }
                    }
                    PeriodHeader(state.period, state.canGoNext, onPrevious, onNext)
                }
            }

            item(key = "totals") {
                TotalsCard(state.total, state.totals)
            }

            if (state.daysNeedingReview > 0) {
                item(key = "review") {
                    Text(
                        stringResource(R.string.review_banner, state.daysNeedingReview),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            items(state.days, key = { it.date.toString() }) { day ->
                DayItem(
                    day = day,
                    expanded = state.expanded == day.date,
                    onToggle = { onToggleDay(day.date) },
                    onEditBlock = onEditBlock,
                    onAdd = { onAddOn(day.date) },
                )
            }
        }
    }
}

@Composable
private fun PeriodHeader(period: ReportPeriod, canGoNext: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(painterResource(R.drawable.chevron_left), contentDescription = stringResource(R.string.previous_period))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(period.title(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (period is ReportPeriod.Week) {
                Text(
                    "${period.first.format(SHORT_DATE)} – ${period.last.format(SHORT_DATE)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(painterResource(R.drawable.chevron_right), contentDescription = stringResource(R.string.next_period))
        }
    }
}

/** The numbers to copy into the time report: one line per assignment, plus the total. */
@Composable
private fun TotalsCard(total: Duration, totals: List<AssignmentTime>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (totals.isEmpty()) {
                Text(stringResource(R.string.no_time_logged))
            }
            totals.forEach { item ->
                Row {
                    Text(item.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.duration.toHoursMinutes(), style = LocalTextStyle.current.merge(Tabular))
                }
            }
            // With one assignment its line already is the total.
            if (totals.size > 1) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.3f))
                Row {
                    Text(stringResource(R.string.period_total), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(total.toHoursMinutes(), style = LocalTextStyle.current.merge(Tabular), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DayItem(
    day: DayRow,
    expanded: Boolean,
    onToggle: () -> Unit,
    onEditBlock: (WorkBlock) -> Unit,
    onAdd: () -> Unit,
) {
    val faded = day.isFuture || day.blocks.isEmpty()
    Column(Modifier.animateContentSize()) {
        ListItem(
            modifier = Modifier.clickable(enabled = !day.isFuture, onClick = onToggle),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    day.date.format(DAY_FORMAT),
                    fontWeight = if (day.isToday) FontWeight.Bold else null,
                    color = if (faded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            },
            supportingContent = when {
                day.needsReview -> {
                    { Text(stringResource(R.string.check) + " · " + day.split.splitText(), color = MaterialTheme.colorScheme.error) }
                }
                day.split.size > 1 -> {
                    { Text(day.split.splitText()) }
                }
                day.split.size == 1 -> {
                    { Text(day.split.single().name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                else -> null
            },
            trailingContent = {
                Text(
                    if (day.blocks.isEmpty()) "–" else day.total.toHoursMinutes(),
                    style = MaterialTheme.typography.bodyLarge.merge(Tabular),
                    color = if (faded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            },
        )
        if (expanded) {
            day.blocks.forEach { row -> BlockLine(row, onClick = { onEditBlock(row.block) }) }
            TextButton(onClick = onAdd, modifier = Modifier.padding(start = 24.dp)) {
                Icon(painterResource(R.drawable.add), contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.add_time))
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun BlockLine(row: BlockRow, onClick: () -> Unit) {
    val block = row.block
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 40.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(row.assignmentName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${block.start.toClockTime()} – ${block.stop?.toClockTime() ?: stringResource(R.string.now)}" +
                    if (block.autoStopped) "  ·  " + stringResource(R.string.needs_review) else "",
                style = MaterialTheme.typography.bodyMedium,
                color = if (block.autoStopped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(row.duration.toHoursMinutes(), style = LocalTextStyle.current.merge(Tabular))
    }
}

private fun List<AssignmentTime>.splitText() = joinToString("  ·  ") { "${it.name} ${it.duration.toHoursMinutes()}" }

/** Digits of equal width, so columns of times line up. */
private val Tabular = TextStyle(fontFeatureSettings = "tnum")

@Composable
private fun ReportPeriod.title(): String = when (this) {
    is ReportPeriod.Week -> stringResource(R.string.week_title, monday.get(WeekFields.ISO.weekOfWeekBasedYear()))
    is ReportPeriod.Month -> yearMonth.format(MONTH_FORMAT).replaceFirstChar { it.titlecase(Locale.getDefault()) }
}

private val DAY_FORMAT = DateTimeFormatter.ofPattern("EEE d MMM")
private val SHORT_DATE = DateTimeFormatter.ofPattern("d MMM")
private val MONTH_FORMAT = DateTimeFormatter.ofPattern("LLLL yyyy")
