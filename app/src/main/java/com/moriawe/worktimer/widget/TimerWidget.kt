package com.moriawe.worktimer.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.layout.height
import androidx.glance.layout.fillMaxWidth
import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalSize
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartActivity as actionStartActivityIntent
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.moriawe.worktimer.MainActivity
import com.moriawe.worktimer.R
import com.moriawe.worktimer.domain.StartResult
import com.moriawe.worktimer.domain.TimeTracker
import com.moriawe.worktimer.domain.TimerObserver
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.report.toHoursMinutes
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.SelectedAssignmentStore
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import com.moriawe.worktimer.ui.toClockTime
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.combine
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Glance widgets aren't built by Hilt, so they fetch what they need through this. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun tracker(): TimeTracker
    fun blocks(): WorkBlockRepository
    fun assignments(): AssignmentRepository
    fun selected(): SelectedAssignmentStore
    fun clock(): Clock
}

private fun Context.widgetDeps() = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/**
 * Small home-screen widget: the assignment, "Since 08:12" or today's total, and one Start/Stop button.
 * It doesn't tick every second; it redraws whenever the timer changes (see [WidgetUpdater]).
 */
class TimerWidget : GlanceAppWidget() {

    /** Lay out for the actual size: one row when short, stacked when there's room. */
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(110.dp, 40.dp), DpSize(110.dp, STACKED_MIN_HEIGHT)),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = context.widgetDeps()
        val today = LocalDate.now(deps.clock())
        // Live while the widget session is open; a fresh session reloads everything.
        val states = combine(
            deps.blocks().observeRunning(),
            deps.selected().observe(),
            deps.blocks().observeLatest(),
            deps.assignments().observeAll(),
            deps.blocks().observeBetween(today, today),
        ) { running, selectedId, latest, assignments, todayBlocks ->
            buildWidgetState(LocalDateTime.now(deps.clock()), running, selectedId, latest, assignments, todayBlocks)
        }
        val first = buildWidgetState(LocalDateTime.now(deps.clock()), null, null, null, emptyList(), emptyList())

        provideContent {
            val state by states.collectAsState(first)
            GlanceTheme { WidgetContent(state) }
        }
    }
}

/**
 * From this height there's room for the name on its own line above the status and button,
 * which a normal one-row (2x1) widget has on most launchers. Below it, everything shares one line.
 */
private val STACKED_MIN_HEIGHT = 70.dp

@Composable
private fun WidgetContent(state: WidgetState) {
    val context = LocalContext.current
    val status = when {
        state.since != null -> context.getString(R.string.widget_since, state.since.toClockTime())
        else -> context.getString(R.string.widget_today, state.todayTotal.toHoursMinutes())
    }
    val stacked = LocalSize.current.height >= STACKED_MIN_HEIGHT
    val background = GlanceModifier
        .fillMaxSize()
        .background(GlanceTheme.colors.widgetBackground)
        .cornerRadius(16.dp)
        .padding(horizontal = 12.dp, vertical = 6.dp)
    // Tapping the text opens the app (that's where you switch assignment).
    val openApp = actionStartActivity<MainActivity>()

    if (stacked) {
        // Name gets the full width on top; status and button share the line below.
        Column(modifier = background, verticalAlignment = Alignment.CenterVertically) {
            NameText(state, GlanceModifier.fillMaxWidth().clickable(openApp))
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatusText(status, GlanceModifier.defaultWeight().clickable(openApp))
                ToggleButton(state, GlanceModifier)
            }
        }
    } else {
        // Very short: everything on one line.
        Row(modifier = background, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight().clickable(openApp)) {
                NameText(state, GlanceModifier)
                StatusText(status, GlanceModifier)
            }
            Spacer(GlanceModifier.width(8.dp))
            ToggleButton(state, GlanceModifier)
        }
    }
}

@Composable
private fun NameText(state: WidgetState, modifier: GlanceModifier) {
    Text(
        state.assignmentName ?: LocalContext.current.getString(R.string.pick_assignment),
        maxLines = 1,
        modifier = modifier,
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium),
    )
}

@Composable
private fun StatusText(status: String, modifier: GlanceModifier) {
    Text(
        status,
        maxLines = 1,
        modifier = modifier,
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
    )
}

@Composable
private fun ToggleButton(state: WidgetState, modifier: GlanceModifier) {
    val context = LocalContext.current
    Button(
        text = context.getString(if (state.isRunning) R.string.stop else R.string.start),
        onClick = if (!state.isRunning && state.assignmentName == null) {
            // Nothing to start on: open the app's picker directly (picking there starts the timer).
            actionStartActivityIntent(pickAndStartIntent(context))
        } else {
            actionRunCallback<ToggleTimerAction>()
        },
        colors = if (state.isRunning) {
            ButtonDefaults.buttonColors(
                backgroundColor = GlanceTheme.colors.error,
                contentColor = GlanceTheme.colors.onError,
            )
        } else {
            ButtonDefaults.buttonColors()
        },
        modifier = modifier,
    )
}

/** Start/Stop from the home screen, without opening the app. */
class ToggleTimerAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val tracker = context.widgetDeps().tracker()
        if (tracker.isRunning()) {
            tracker.stop()
        } else if (tracker.start() == StartResult.NeedsAssignment) {
            // Rare: the widget showed an assignment that was archived meanwhile. Open the picker.
            // (The common case, nothing chosen at all, opens the app straight from the button.)
            context.startActivity(pickAndStartIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        // No explicit redraw needed: TimeTracker tells WidgetUpdater about the change.
    }
}

private fun pickAndStartIntent(context: Context) =
    Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_PICK_AND_START, true)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

class TimerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimerWidget()
}

/** Redraws every placed widget whenever the timer changes, wherever the change came from. */
@Singleton
class WidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
) : TimerObserver {
    override suspend fun onTimerChanged(running: WorkBlock?) {
        TimerWidget().updateAll(context)
    }
}
