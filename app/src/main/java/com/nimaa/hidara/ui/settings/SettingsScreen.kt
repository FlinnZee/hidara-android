package com.nimaa.hidara.ui.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.BuildConfig
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.components.Page
import com.nimaa.hidara.ui.components.PageTitle
import com.nimaa.hidara.ui.components.PhosphorButton
import com.nimaa.hidara.ui.components.Wordmark
import com.nimaa.hidara.ui.theme.hidara

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    Page {
        PhosphorButton(
            icon = R.drawable.ph_caret_left,
            label = stringResource(R.string.back),
            onClick = onBack,
            modifier = Modifier.padding(top = 4.dp).offset(x = (-12).dp),
        )
        Spacer(Modifier.height(8.dp))
        PageTitle(stringResource(R.string.title_settings))
        Spacer(Modifier.height(32.dp))
        Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium, color = hidara.fg1)
        Spacer(Modifier.height(12.dp))
        AboutCard()
    }
}

/** The credit, as on desktop: NiMAA, and the alias while it's held. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AboutCard() {
    var alias by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(hidara.bg1, MaterialTheme.shapes.medium)
            .padding(20.dp),
    ) {
        Wordmark()
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = hidara.fg2,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.about_made_by, if (alias) "dr.v0id" else "NiMAA"),
            style = MaterialTheme.typography.titleMedium,
            color = hidara.fg0,
            modifier = Modifier.combinedClickable(
                onClick = {},
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    alias = !alias
                },
            ),
        )
        Text(stringResource(R.string.about_for), style = MaterialTheme.typography.bodySmall, color = hidara.fg1)
    }
}
