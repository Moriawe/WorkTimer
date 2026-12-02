package com.moriawe.worktimer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moriawe.worktimer.ui.AppShell
import com.moriawe.worktimer.ui.theme.WorkTimerTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** Set when the widget's Start had nothing to start on: show the picker, and start on pick. */
    private var pickAndStart by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh launch; after rotation the request was already handled.
        if (savedInstanceState == null) pickAndStart = intent.wantsPickAndStart()
        setContent {
            WorkTimerTheme {
                AppShell(
                    pickAndStart = pickAndStart,
                    onPickAndStartHandled = { pickAndStart = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.wantsPickAndStart()) pickAndStart = true
    }

    private fun Intent.wantsPickAndStart() = getBooleanExtra(EXTRA_PICK_AND_START, false)

    companion object {
        const val EXTRA_PICK_AND_START = "pick_and_start"
    }
}
