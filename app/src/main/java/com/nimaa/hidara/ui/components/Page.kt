package com.nimaa.hidara.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.ui.theme.Motion
import com.nimaa.hidara.ui.theme.WordmarkStyle
import com.nimaa.hidara.ui.theme.hidara

/** Left edge shared by titles and content on every page. */
val PageGutter = 20.dp

/** Lets a row (chips, shelves) run past the page gutter to the screen edges. */
fun Modifier.bleedGutter(): Modifier = layout { measurable, constraints ->
    val gutter = PageGutter.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(maxWidth = constraints.maxWidth + gutter * 2, minWidth = constraints.minWidth + gutter * 2),
    )
    layout(placeable.width - gutter * 2, placeable.height) { placeable.place(-gutter, 0) }
}

/** A page: status bar clearance, the gutter, then the content. */
@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = PageGutter),
        content = content,
    )
}

/**
 * The page title rises out from behind its own bottom edge each time the page
 * is shown, which is what confirms the page changed: the app's one
 * orchestrated motion, as on desktop. Pulled left a little so the first glyph
 * lines up optically with the text under it.
 */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) {
    val rise = remember { Animatable(1f) }
    LaunchedEffect(Unit) { rise.animateTo(0f, tween(Motion.LONG, easing = Motion.easeOut)) }
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall,
        color = hidara.fg0,
        modifier = modifier
            .offset(x = (-2).dp)
            .clipToBounds()
            .graphicsLayer { translationY = size.height * rise.value },
    )
}

@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Text(text = "hidara", style = WordmarkStyle, color = hidara.fg0, modifier = modifier)
}
