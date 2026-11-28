package com.nimaa.hidara.ui.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.components.EmptyState
import com.nimaa.hidara.ui.components.Page
import com.nimaa.hidara.ui.components.PhosphorButton
import com.nimaa.hidara.ui.components.PrimaryPill
import com.nimaa.hidara.ui.components.Wordmark

@Composable
fun HomeScreen(onSearch: () -> Unit, onSettings: () -> Unit) {
    Page {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark(Modifier.weight(1f))
            PhosphorButton(R.drawable.ph_gear_six, stringResource(R.string.open_settings), onSettings)
        }
        Spacer(Modifier.height(56.dp))
        EmptyState(
            heading = stringResource(R.string.home_empty_heading),
            body = stringResource(R.string.home_empty_body),
        ) {
            PrimaryPill(stringResource(R.string.home_empty_action), onSearch)
        }
    }
}
