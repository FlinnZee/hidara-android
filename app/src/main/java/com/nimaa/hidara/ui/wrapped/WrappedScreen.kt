package com.nimaa.hidara.ui.wrapped

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.components.EmptyState
import com.nimaa.hidara.ui.components.Page
import com.nimaa.hidara.ui.components.PageTitle

@Composable
fun WrappedScreen() {
    Page {
        Spacer(Modifier.height(28.dp))
        PageTitle(stringResource(R.string.title_wrapped))
        Spacer(Modifier.height(32.dp))
        EmptyState(
            heading = stringResource(R.string.wrapped_empty_heading),
            body = stringResource(R.string.wrapped_empty_body),
        )
    }
}
