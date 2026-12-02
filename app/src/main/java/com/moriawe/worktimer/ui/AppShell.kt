package com.moriawe.worktimer.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.moriawe.worktimer.R
import com.moriawe.worktimer.ui.assignments.AssignmentsScreen
import com.moriawe.worktimer.ui.report.ReportScreen
import com.moriawe.worktimer.ui.today.TodayScreen

enum class Tab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    Today(R.string.tab_today, R.drawable.timer),
    Report(R.string.tab_report, R.drawable.calendar),
    Assignments(R.string.tab_assignments, R.drawable.work),
}

/**
 * Three top-level screens behind a bottom bar. There is no deeper navigation (editors are
 * dialogs), so a saved tab enum is all the "navigation" the app needs.
 */
@Composable
fun AppShell(
    pickAndStart: Boolean = false,
    onPickAndStartHandled: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Today) }
    // The widget asked to pick an assignment: that happens on Today.
    LaunchedEffect(pickAndStart) {
        if (pickAndStart) tab = Tab.Today
    }

    Scaffold(
        // Each screen draws its own top bar, so only the bottom bar's space is reserved here.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(painterResource(item.icon), contentDescription = null) },
                        // One line even at large font sizes; a wrapped label looks broken.
                        label = { Text(stringResource(item.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding).consumeWindowInsets(padding)
        when (tab) {
            Tab.Today -> TodayScreen(
                onManageAssignments = { tab = Tab.Assignments },
                pickAndStart = pickAndStart,
                onPickAndStartHandled = onPickAndStartHandled,
                modifier = modifier,
            )
            Tab.Report -> ReportScreen(modifier)
            Tab.Assignments -> AssignmentsScreen(modifier)
        }
    }
}
