package com.nimaa.hidara.ui.search

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.components.Page
import com.nimaa.hidara.ui.components.PageTitle
import com.nimaa.hidara.ui.theme.hidara

@Composable
fun SearchScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    Page {
        Spacer(Modifier.height(28.dp))
        PageTitle(stringResource(R.string.title_search))
        Spacer(Modifier.height(20.dp))
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = CircleShape,
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = { Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge) },
            leadingIcon = { Icon(painterResource(R.drawable.ph_magnifying_glass), contentDescription = null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = hidara.bg2,
                unfocusedContainerColor = hidara.bg2,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = hidara.fg0,
                focusedTextColor = hidara.fg0,
                unfocusedTextColor = hidara.fg0,
                focusedPlaceholderColor = hidara.fg2,
                unfocusedPlaceholderColor = hidara.fg2,
                focusedLeadingIconColor = hidara.fg0,
                unfocusedLeadingIconColor = hidara.fg2,
            ),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.search_no_engine),
            style = MaterialTheme.typography.bodySmall,
            color = hidara.fg2,
        )
    }
}
