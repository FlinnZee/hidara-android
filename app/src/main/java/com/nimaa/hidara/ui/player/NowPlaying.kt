package com.nimaa.hidara.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.lyrics.Lrc
import com.nimaa.hidara.data.lyrics.Lyrics
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.player.PlayerHub
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.ExplicitBadge
import com.nimaa.hidara.ui.components.Glyphs
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.bounceClick
import com.nimaa.hidara.ui.components.setLiked
import com.nimaa.hidara.ui.theme.CoverColors
import com.nimaa.hidara.ui.theme.hidara
import com.nimaa.hidara.ui.theme.rememberCoverColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The playing position, refreshed a few times a second for bars and times. */
@Composable
fun rememberPosition(intervalMs: Long = 250): Long {
    val player = LocalContext.current.graph.player
    var position by remember { mutableLongStateOf(player.position) }
    LaunchedEffect(Unit) {
        while (true) {
            position = player.position
            delay(intervalMs)
        }
    }
    return position
}

/** What fills Now Playing's middle: the cover, the lyrics, or the queue. */
enum class PlayerMode { Cover, Lyrics, Queue }

/**
 * Now Playing, as a sheet over everything. The cover's colours move slowly
 * behind it; the cover sits big at the top and sinks back when paused. Under
 * it: the song, a line of the lyrics, the thin seek bar, the transport, the
 * volume, and a row of toggles. Lyrics and the queue open in place: the
 * cover shrinks into the corner of a header and they take its room. Pull the
 * sheet down to close it.
 */
@Composable
fun NowPlaying(song: Song, onClose: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val nav = LocalNav.current
    val player = graph.player
    val scope = rememberCoroutineScope()
    val prefs by graph.settings.prefs.collectAsState()
    val playing by player.isPlaying.collectAsState()
    val buffering by player.buffering.collectAsState()
    val duration by player.duration.collectAsState()
    val problem by PlayerHub.problem.collectAsState()
    val needsAccount by PlayerHub.problemNeedsAccount.collectAsState()
    val canRetry by PlayerHub.problemCanRetry.collectAsState()
    val sleepAt by PlayerHub.sleepAt.collectAsState()
    val sleepAtEnd by PlayerHub.sleepAtSongEnd.collectAsState()
    val liked by graph.library.likedIds.collectAsState(emptySet())
    val position = rememberPosition()
    val base = rememberCoverColors(song.thumbnail)
    val colors = if (prefs.coverColors) base else CoverColors(Color(0xFF1C1C1E), hidara.accent, hidara.accent)
    val style = PlayerStyle.entries.firstOrNull { it.name == prefs.playerStyle } ?: PlayerStyle.Classic

    var mode by rememberSaveable { mutableStateOf(PlayerMode.Cover) }
    val sub by animateFloatAsState(if (mode == PlayerMode.Cover) 0f else 1f, spring(dampingRatio = 0.86f, stiffness = 340f), label = "sub")
    var showSleep by remember { mutableStateOf(false) }
    var showEffects by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(null) }
    var offset by remember(song.id) { mutableLongStateOf(0L) }
    LaunchedEffect(song.id) {
        val found = runCatching { graph.lyrics.get(song, prefs.lyricsSource) }.getOrNull()
        lyrics = found?.lyrics ?: Lyrics.None()
        offset = found?.offsetMs ?: 0
    }

    // In the lyrics the controls step aside after a few seconds; a tap brings them back
    var touched by remember { mutableIntStateOf(0) }
    var controlsShown by remember { mutableStateOf(true) }
    LaunchedEffect(mode, touched) {
        controlsShown = true
        if (mode == PlayerMode.Lyrics && lyrics is Lyrics.Synced) {
            delay(4_000)
            controlsShown = false
        }
    }
    val controlsAlpha by animateFloatAsState(if (controlsShown) 1f else 0f, tween(if (controlsShown) 220 else 600), label = "controls")

    BackHandler { if (mode != PlayerMode.Cover) mode = PlayerMode.Cover else onClose() }
    if (showSleep) SleepSheet { showSleep = false }
    if (showEffects) com.nimaa.hidara.ui.settings.EffectsSheet { showEffects = false }
    if (showMenu) SongMenu(song, onDismiss = { showMenu = false })
    if (showSources) {
        LyricsSourceSheet(
            song, lyrics?.source, offset,
            onLyrics = { lyrics = it },
            onOffset = { value -> offset = value; scope.launch { graph.lyrics.setOffset(song.id, value) } },
            onDismiss = { showSources = false },
        )
    }

    // Pull the sheet down to close it
    val density = LocalDensity.current
    val pull = remember { Animatable(0f) }
    val tracker = remember { VelocityTracker() }
    val pullShape = RoundedCornerShape(((pull.value / with(density) { 200.dp.toPx() }).coerceIn(0f, 1f) * 30).dp)

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = pull.value
                shape = pullShape
                clip = true
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onVerticalDrag = { change, amount ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch { pull.snapTo((pull.value + amount).coerceAtLeast(0f)) }
                    },
                    onDragEnd = {
                        val speed = tracker.calculateVelocity().y
                        if (pull.value > 140.dp.toPx() || speed > 1800f) {
                            onClose()
                        } else {
                            scope.launch { pull.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) }
                        }
                    },
                    onDragCancel = { scope.launch { pull.animateTo(0f) } },
                )
            },
    ) {
        MeshBackdrop(colors, song.thumbnail)
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            val width = maxWidth
            val height = maxHeight
            val gutter = 26.dp
            val top = 28.dp
            // The cover-mode controls' real height, once measured, decides how big the cover can be
            var coverControls by remember { mutableStateOf(360.dp) }
            val big = minOf(width - gutter * 2, height - coverControls - top - 18.dp).coerceAtLeast(150.dp)
            val small = 58.dp
            val bigY = top + ((height - coverControls - top - big) / 2).coerceAtLeast(6.dp)
            val bigX = (width - big) / 2
            val artSize = big + (small - big) * sub
            val artX = bigX + (20.dp - bigX) * sub
            val artY = bigY + (top + 4.dp - bigY) * sub
            var controlsHeight by remember { mutableIntStateOf(0) }
            val controlsDp = with(density) { controlsHeight.toDp() }
            val panelTop = top + small + 20.dp

            // The grabber
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.size(38.dp, 5.dp).clip(CircleShape).background(Ink.faint).clickable { onClose() })
            }

            // Lyrics or the queue, under the header
            if (sub > 0.01f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = panelTop, bottom = if (mode == PlayerMode.Queue) controlsDp else 0.dp)
                        .graphicsLayer { alpha = sub; translationY = (1f - sub) * 40.dp.toPx() },
                ) {
                    when (mode) {
                        PlayerMode.Lyrics -> Box(
                            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { touched++ },
                        ) {
                            // Lines fade out under the header, and above the controls while they're up
                            val fadeBottom = with(density) { (controlsDp * controlsAlpha).toPx() }
                            LyricsView(
                                lyrics = lyrics,
                                position = { player.position },
                                offsetMs = offset,
                                accent = colors.accent,
                                onSeek = { player.seekTo(it); touched++ },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        val h = size.height
                                        val top = 28.dp.toPx() / h
                                        val end = ((h - fadeBottom) / h).coerceIn(0.3f, 1f)
                                        drawRect(
                                            Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                top to Color.Black,
                                                (end - 0.12f).coerceAtLeast(top) to Color.Black,
                                                end to Color.Transparent,
                                                1f to Color.Transparent,
                                            ),
                                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                                        )
                                    },
                                contentPadding = PaddingValues(bottom = controlsDp + 24.dp),
                            )
                        }
                        PlayerMode.Queue -> QueuePanel(Modifier.fillMaxSize())
                        PlayerMode.Cover -> Unit
                    }
                }
            }

            // The header beside the small cover (lyrics and queue)
            if (sub > 0.01f) {
                Row(
                    Modifier
                        .padding(top = top + 4.dp, start = 20.dp + small + 14.dp, end = 16.dp)
                        .height(small)
                        .graphicsLayer { alpha = ((sub - 0.4f) / 0.6f).coerceIn(0f, 1f) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleSmall, color = Ink.full, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    LikeButton(song, song.id in liked, colors)
                    Spacer(Modifier.width(8.dp))
                    if (mode == PlayerMode.Lyrics) {
                        CircleButton(R.drawable.ph_quotes_fill, stringResource(R.string.lyrics_sources)) { showSources = true }
                        Spacer(Modifier.width(8.dp))
                    }
                    CircleButton(R.drawable.ph_dots_three_fill, stringResource(R.string.more)) { showMenu = true }
                }
            }

            // The cover, moving between its two places
            PlayerArt(
                song = song,
                playing = playing,
                pulse = playing && prefs.bassPulse,
                style = style,
                size = artSize,
                full = mode == PlayerMode.Cover && sub < 0.5f,
                onSwipe = { if (it < 0) player.next() else player.previous() },
                onSeekBy = { by -> player.seekTo((player.position + by).coerceAtLeast(0)) },
                modifier = Modifier
                    .offset(x = artX, y = artY)
                    .then(if (mode != PlayerMode.Cover) Modifier.clickable { mode = PlayerMode.Cover } else Modifier),
            )

            // The controls, at the bottom
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged {
                        controlsHeight = it.height
                        if (mode == PlayerMode.Cover && sub == 0f) coverControls = with(density) { it.height.toDp() }
                    }
                    .graphicsLayer {
                        alpha = if (mode == PlayerMode.Lyrics) controlsAlpha else 1f
                        translationY = if (mode == PlayerMode.Lyrics) (1f - controlsAlpha) * 30.dp.toPx() else 0f
                    }
                    .padding(horizontal = gutter),
            ) {
                AnimatedVisibility(
                    visible = mode == PlayerMode.Cover,
                    enter = fadeIn(tween(260, delayMillis = 120)) + expandVertically(tween(320)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(320)),
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        song.title,
                                        style = MaterialTheme.typography.titleLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize * 1.08f),
                                        color = Ink.full,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f, fill = false).basicMarquee(),
                                    )
                                    if (song.explicit) ExplicitBadge(Modifier.padding(start = 6.dp))
                                }
                                Text(
                                    song.artistLine,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(500)),
                                    color = Ink.soft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(enabled = song.artists.any { it.id != null }) {
                                        song.artists.firstOrNull { it.id != null }?.id?.let { onClose(); nav.artist(it) }
                                    },
                                )
                            }
                            LikeButton(song, song.id in liked, colors)
                            Spacer(Modifier.width(10.dp))
                            CircleButton(R.drawable.ph_dots_three_fill, stringResource(R.string.more)) { showMenu = true }
                        }
                        LyricsPeek(lyrics, offset, onOpen = { mode = PlayerMode.Lyrics })
                        problem?.let { text ->
                            Text(text, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF8A80), maxLines = 3, modifier = Modifier.padding(top = 8.dp))
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canRetry) Pill(stringResource(R.string.retry)) { player.retry() }
                                if (needsAccount) Pill(stringResource(R.string.connect_ytm)) { onClose(); nav.signIn() }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
                val (left, right) = times(position, duration)
                ThinSlider(
                    progress = if (duration > 0) position.toFloat() / duration else 0f,
                    onSeek = { player.seekTo((it * duration).toLong()) },
                    left = left,
                    right = right,
                    middle = {
                        val label = when {
                            sleepAt != null -> stringResource(R.string.sleep_in, com.nimaa.hidara.ui.components.formatTime(sleepAt!! - System.currentTimeMillis()))
                            sleepAtEnd -> stringResource(R.string.sleep_end_of_song)
                            else -> null
                        }
                        label?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Ink.soft, maxLines = 1) }
                    },
                )
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TransportButton(Glyphs.Backward, stringResource(R.string.previous), 34.dp, player::previous)
                    TransportButton(
                        if (playing) Glyphs.Pause else Glyphs.Play,
                        stringResource(if (playing) R.string.pause else R.string.play),
                        44.dp,
                        player::toggle,
                        alpha = if (buffering) 0.5f else 1f,
                    )
                    TransportButton(Glyphs.Forward, stringResource(R.string.next), 34.dp, player::next)
                }
                VolumeRow(Modifier.padding(horizontal = 4.dp))
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp, start = 10.dp, end = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerToggle(R.drawable.ph_quotes_fill, stringResource(R.string.lyrics), mode == PlayerMode.Lyrics, {
                        mode = if (mode == PlayerMode.Lyrics) PlayerMode.Cover else PlayerMode.Lyrics
                    })
                    PlayerToggle(R.drawable.ph_equalizer_fill, stringResource(R.string.fx_chip), false, { showEffects = true })
                    PlayerToggle(R.drawable.ph_moon_fill, stringResource(R.string.sleep), false, { showSleep = true })
                    PlayerToggle(R.drawable.ph_list_bullets, stringResource(R.string.queue), mode == PlayerMode.Queue, {
                        mode = if (mode == PlayerMode.Queue) PlayerMode.Cover else PlayerMode.Queue
                    })
                }
            }
        }
    }
}

/** Like, with a burst of hearts when it's switched on. */
@Composable
private fun LikeButton(song: Song, isLiked: Boolean, colors: CoverColors) {
    val context = LocalContext.current
    val graph = context.graph
    var burst by remember { mutableIntStateOf(0) }
    Box(contentAlignment = Alignment.Center) {
        HeartBurst(burst, colors.accent)
        CircleButton(
            if (isLiked) R.drawable.ph_heart_fill else R.drawable.ph_heart,
            stringResource(if (isLiked) R.string.unlike else R.string.like),
            tint = if (isLiked) Color.White else Ink.full,
            filled = isLiked,
        ) {
            if (!isLiked) burst++
            graph.scope.launch { setLiked(context, song, !isLiked) }
        }
    }
}

/** A small round translucent button on the player. */
@Composable
private fun CircleButton(icon: Int, label: String, tint: Color = Ink.full, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(if (filled) Color.White.copy(alpha = 0.28f) else Ink.ghost).bounceClick(scale = 0.86f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), label, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = Color.Black,
        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.9f)).bounceClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

/** The line being sung, under the song's name; tap for the full lyrics. */
@Composable
private fun LyricsPeek(lyrics: Lyrics?, offset: Long, onOpen: () -> Unit) {
    val synced = lyrics as? Lyrics.Synced ?: return
    val position = rememberPosition(200) + offset
    val index = Lrc.activeLine(synced.lines, position)
    val line = synced.lines.getOrNull(index.coerceAtLeast(0))?.text?.ifBlank { "• • •" } ?: return
    Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            line, style = MaterialTheme.typography.titleSmall, color = Ink.full.copy(alpha = 0.85f),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        Icon(painterResource(R.drawable.ph_caret_right), null, tint = Ink.soft, modifier = Modifier.padding(start = 4.dp).size(14.dp))
    }
}
