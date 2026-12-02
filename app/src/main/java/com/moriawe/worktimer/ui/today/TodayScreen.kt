package com.moriawe.worktimer.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.moriawe.worktimer.R
import com.moriawe.worktimer.ui.theme.WorkTimerTheme

/** Placeholder until step 4 (Today screen) wires it to real data. */
@Composable
fun TodayScreen() {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.today))
            Button(onClick = {}, enabled = false) {
                Text(stringResource(R.string.start))
            }
        }
    }
}

@Preview
@Composable
private fun TodayScreenPreview() {
    WorkTimerTheme { TodayScreen() }
}
