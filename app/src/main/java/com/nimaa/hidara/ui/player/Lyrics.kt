package com.nimaa.hidara.ui.player

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.lyrics.Lrc
import com.nimaa.hidara.data.lyrics.LyricLine
import com.nimaa.hidara.data.lyrics.Lyrics
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.theme.Figtree
import com.nimaa.hidara.ui.theme.hidara
import kotlin.math.abs
import kotlinx.coroutines.delay

private val LineStyle = TextStyle(
    fontFamily = Figtree,
    fontWeight = FontWeight(800),
    fontSize = 30.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.02).em,
)

/** The playing position, read every frame while lyrics are on screen. */
@Composable
fun rememberFramePosition(read: () -> Long): Long {
    var position by remember { mutableLongStateOf(read()) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { position = read() }
    }
    return position
}

/**
 * Apple Music-style lyrics: big bold lines, left aligned. The sung line is
 * full white and fills word by word; lines ahead wait at a third, lines behind
 * dim and blur with distance. When the line changes the list moves up with a
 * small stagger, a wave down the page. Tap a line to jump there. Scrolling by
 * hand stops the follow for a few seconds.
 */
@Composable
fun LyricsView(
    lyrics: Lyrics?,
    position: () -> Long,
    offsetMs: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    when (lyrics) {
        null -> Message(stringResource(R.string.lyrics_loading), modifier)
        is Lyrics.None -> Message(stringResource(R.string.lyrics_none), modifier)
        is Lyrics.Plain -> Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal = PageGutter),
        ) {
            Text(lyrics.text, style = LineStyle.copy(fontSize = 24.sp, lineHeight = 32.sp), color = hidara.fg0)
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.lyrics_source, sourceName(lyrics.source)), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
        }
        is Lyrics.Synced -> Synced(lyrics, position, offsetMs, accent, onSeek, modifier, contentPadding)
    }
}

@Composable
private fun Message(text: String, modifier: Modifier) {
    Box(modifier.fillMaxSize().padding(horizontal = PageGutter), contentAlignment = Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.headlineSmall, color = hidara.fg1)
    }
}

@Composable
fun sourceName(source: String): String = when (source) {
    "lrclib" -> stringResource(R.string.lyrics_lrclib)
    "youtube" -> stringResource(R.string.lyrics_youtube)
    else -> source
}

@Composable
private fun Synced(
    lyrics: Lyrics.Synced,
    position: () -> Long,
    offsetMs: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
) {
    val lines = lyrics.lines
    val now = rememberFramePosition(position) + offsetMs
    val active = Lrc.activeLine(lines, now)
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var pausedUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) { if (dragged) pausedUntil = System.currentTimeMillis() + 4_000 }
    val following = System.currentTimeMillis() > pausedUntil && !dragged
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxSize()) {
        val anchor = with(density) { (maxHeight * 0.28f).roundToPx() }
        LaunchedEffect(active, following) {
            if (!following || active < 0) return@LaunchedEffect
            val info = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == active }
            if (info != null) {
                list.animateScrollBy((info.offset - anchor).toFloat(), spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow))
            } else {
                list.animateScrollToItem(active.coerceAtLeast(0), -anchor)
            }
        }
        LazyColumn(state = list, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item { Spacer(Modifier.height(maxHeight * 0.25f)) }
            itemsIndexed(lines, key = { i, _ -> i }) { i, line ->
                Line(line, i, active, now, accent, onClick = { onSeek((line.start - offsetMs).coerceAtLeast(0)) })
            }
            item {
                Text(
                    stringResource(R.string.lyrics_source, sourceName(lyrics.source)),
                    style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 24.dp),
                )
                Spacer(Modifier.height(maxHeight * 0.4f))
            }
        }
        if (!following && active >= 0) {
            Text(
                stringResource(R.string.lyrics_follow),
                style = MaterialTheme.typography.labelLarge,
                color = hidara.bg0,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .clip(CircleShape)
                    .background(hidara.fg0)
                    .clickable { pausedUntil = 0 }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Line(line: LyricLine, index: Int, active: Int, now: Long, accent: Color, onClick: () -> Unit) {
    val distance = if (active < 0) index + 1 else index - active
    val isActive = distance == 0
    val alpha by animateFloatAsState(
        when {
            isActive -> 1f
            distance > 0 -> if (distance == 1) 0.38f else 0.28f
            else -> 0.22f
        },
        tween(320),
        label = "alpha",
    )
    // The wave: lines below the sung one settle in a little after each other
    val lift = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (distance in 0..6) {
            lift.snapTo(14f)
            delay(distance * 40L)
            lift.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val blur = if (Build.VERSION.SDK_INT >= 31 && !isActive) (abs(distance) * 1.2f).coerceAtMost(4f) else 0f
    val text = line.text
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PageGutter)
            .graphicsLayer {
                this.alpha = alpha
                translationY = lift.value * density
            }
            .then(if (blur > 0f) Modifier.blur(blur.dp) else Modifier),
    ) {
        if (text.isBlank()) {
            Dots(line, now, isActive)
            return@Box
        }
        val styled = buildAnnotatedString {
            line.words.forEachIndexed { w, word ->
                if (w > 0) append(' ')
                val color = when {
                    !isActive -> hidara.fg0
                    now >= word.end -> hidara.fg0
                    now < word.start -> hidara.fg0.copy(alpha = 0.35f)
                    else -> {
                        val p = ((now - word.start).toFloat() / (word.end - word.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                        hidara.fg0.copy(alpha = 0.35f + 0.65f * p)
                    }
                }
                // A long held note glows while it's sung
                val held = isActive && word.end - word.start > 1_100 && now in word.start..word.end
                withStyle(SpanStyle(color = color, shadow = if (held) Shadow(accent.copy(alpha = 0.8f), blurRadius = 24f) else null)) {
                    append(word.text)
                }
            }
        }
        Text(styled, style = LineStyle)
    }
}

/** An instrumental gap: three dots that fill as it passes. */
@Composable
private fun Dots(line: LyricLine, now: Long, active: Boolean) {
    val progress = if (active) ((now - line.start).toFloat() / (line.end - line.start).coerceAtLeast(1)).coerceIn(0f, 1f) else 0f
    Row(Modifier.height(36.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val lit = ((progress * 3) - i).coerceIn(0f, 1f)
            Box(
                Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        scaleX = 0.8f + 0.3f * lit
                        scaleY = 0.8f + 0.3f * lit
                    }
                    .clip(CircleShape)
                    .background(hidara.fg0.copy(alpha = 0.3f + 0.7f * lit)),
            )
        }
    }
}
