package com.nimaa.hidara.ui.shell

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.ui.theme.hidara
import kotlin.math.abs

/** Height of the dock itself, without the system bar under it. */
val DockHeight = 64.dp

/**
 * The tab bar as a floating dock: a pill over the page, its selection gliding
 * from tab to tab (stretching a little on the way) and the chosen icon in the
 * accent colour.
 */
@Composable
fun Dock(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val tabs = Tab.entries
    val index = tabs.indexOf(current)
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(DockHeight)
                .clip(shape)
                .background(hidara.bg1.copy(alpha = 0.96f))
                .border(1.dp, hidara.line, shape),
        ) {
            val itemWidth = maxWidth / tabs.size
            val x by animateDpAsState(itemWidth * index, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "dock")
            // Wider while it travels, then settles: how far it still has to go, as a stretch
            val stretch = (abs((x - itemWidth * index).value) / itemWidth.value).coerceAtMost(1f)
            Box(
                Modifier
                    .offset(x = x + 6.dp - (itemWidth * 0.12f * stretch))
                    .padding(vertical = 7.dp)
                    .width(itemWidth - 12.dp + itemWidth * 0.24f * stretch)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
                    .background(hidara.accent.copy(alpha = 0.16f)),
            )
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                tabs.forEach { tab ->
                    val selected = tab == current
                    val lift by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.55f), label = "lift")
                    Column(
                        Modifier
                            .width(itemWidth)
                            .fillMaxHeight()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(tab)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        Icon(
                            painterResource(if (selected) tab.selectedIcon else tab.icon),
                            null,
                            tint = if (selected) hidara.accent else hidara.fg2,
                            modifier = Modifier.size(24.dp).graphicsLayer {
                                val s = 1f + 0.1f * lift
                                scaleX = s
                                scaleY = s
                            },
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            stringResource(tab.label),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) hidara.fg0 else hidara.fg2,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Watches the page's scrolling: down hides the dock, up brings it back.
 * [onShow] gets true or false; small wobbles are ignored.
 */
class DockScroll(private val onShow: (Boolean) -> Unit) : NestedScrollConnection {
    private var travel = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val dy = available.y
        if (dy == 0f) return Offset.Zero
        travel = if ((travel < 0) == (dy < 0)) travel + dy else dy
        when {
            travel < -24f -> onShow(false)
            travel > 24f -> onShow(true)
        }
        return Offset.Zero
    }
}
