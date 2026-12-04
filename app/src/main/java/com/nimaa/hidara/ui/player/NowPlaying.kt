package com.nimaa.hidara.ui.player

import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nimaa.hidara.R
import com.nimaa.hidara.data.db.DownloadState
import com.nimaa.hidara.data.lyrics.Lrc
import com.nimaa.hidara.data.lyrics.Lyrics
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.player.PlayerHub
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.Cover
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.WavySeekBar
import com.nimaa.hidara.ui.components.formatTime
import com.nimaa.hidara.ui.components.setLiked
import com.nimaa.hidara.ui.components.shareSong
import com.nimaa.hidara.ui.theme.CoverColors
import com.nimaa.hidara.ui.theme.hidara
import com.nimaa.hidara.ui.theme.rememberCoverColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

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

/** The floating player above the tabs: tap or swipe up to open, swipe sideways to skip. */
@Composable
fun MiniPlayer(song: Song, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val graph = LocalContext.current.graph
    val player = graph.player
    val playing by player.isPlaying.collectAsState()
    val duration by player.duration.collectAsState()
    val colors = rememberCoverColors(song.thumbnail)
    val position = rememberPosition(500)
    val density = LocalDensity.current
    var drag by remember { mutableStateOf(0f) }
    val shift by animateFloatAsState(drag, spring(stiffness = Spring.StiffnessMediumLow), label = "shift")

    Box(
        modifier
            .padding(horizontal = 10.dp)
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(colors.deep, hidara.bg1)))
            .clickable(onClick = onOpen)
            .pointerInput(song.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val limit = with(density) { 80.dp.toPx() }
                        if (drag < -limit) player.next() else if (drag > limit) player.previous()
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                    onHorizontalDrag = { _, amount -> drag += amount },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, amount -> if (amount < -12) onOpen() }
            },
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 8.dp, end = 4.dp).graphicsLayer { translationX = shift * 0.4f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(song.thumbnail, Modifier.size(48.dp), shape = RoundedCornerShape(12.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = hidara.fg1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = player::toggle) {
                Icon(
                    painterResource(if (playing) R.drawable.ph_pause_fill else R.drawable.ph_play_fill),
                    stringResource(if (playing) R.string.pause else R.string.play),
                    tint = hidara.fg0,
                )
            }
            IconButton(onClick = player::next) {
                Icon(painterResource(R.drawable.ph_skip_forward_fill), stringResource(R.string.next), tint = hidara.fg0)
            }
        }
        // Progress: a thin line along the bottom edge, in the cover's colour
        val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).background(hidara.fg0.copy(alpha = 0.1f)))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(2.dp).background(colors.accent))
    }
}

/**
 * Now Playing, over everything. The cover's colours fill the screen, the cover
 * itself breathes with the bass, and everything else stays out of its way.
 */
@OptIn(ExperimentalFoundationApi::class)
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
    val shuffle by player.shuffle.collectAsState()
    val repeat by player.repeat.collectAsState()
    val source by PlayerHub.source.collectAsState()
    val problem by PlayerHub.problem.collectAsState()
    val needsAccount by PlayerHub.problemNeedsAccount.collectAsState()
    val canRetry by PlayerHub.problemCanRetry.collectAsState()
    val sleepAt by PlayerHub.sleepAt.collectAsState()
    val liked by graph.library.likedIds.collectAsState(emptySet())
    val download by graph.downloads.observe(song.id).collectAsState(null)
    val position = rememberPosition()
    val base = rememberCoverColors(song.thumbnail)
    val colors = if (prefs.coverColors) base else CoverColors(hidara.bg1, hidara.accent, hidara.accent)

    var showQueue by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showEffects by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(null) }
    var offset by remember(song.id) { mutableLongStateOf(0L) }
    LaunchedEffect(song.id) {
        val found = runCatching { graph.lyrics.get(song, prefs.lyricsSource) }.getOrNull()
        lyrics = found?.lyrics ?: Lyrics.None()
        offset = found?.offsetMs ?: 0
    }

    BackHandler { if (showLyrics) showLyrics = false else onClose() }
    if (showQueue) QueueSheet { showQueue = false }
    if (showSleep) SleepSheet { showSleep = false }
    if (showEffects) com.nimaa.hidara.ui.settings.EffectsSheet { showEffects = false }
    if (showMenu) SongMenu(song, onDismiss = { showMenu = false })
    if (showSources) {
        LyricsSourceSheet(
            song, offset,
            onLyrics = { lyrics = it },
            onOffset = { value -> offset = value; scope.launch { graph.lyrics.setOffset(song.id, value) } },
            onDismiss = { showSources = false },
        )
    }

    // Pull down anywhere on the top part to close
    var pull by remember { mutableStateOf(0f) }
    val pullShown by animateFloatAsState(pull, spring(stiffness = Spring.StiffnessMediumLow), label = "pull")
    val density = LocalDensity.current

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = pullShown.coerceAtLeast(0f) }
            .background(hidara.bg0),
    ) {
        Backdrop(song, colors)
        if (showLyrics) {
            LyricsScreen(song, lyrics, offset, colors, onClose = { showLyrics = false }, onSources = { showSources = true })
            return@Box
        }
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (pull > with(density) { 120.dp.toPx() }) onClose()
                                pull = 0f
                            },
                            onDragCancel = { pull = 0f },
                            onVerticalDrag = { _, amount -> pull += amount },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ph_caret_down), stringResource(R.string.close_player), tint = hidara.fg0)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.now_playing), style = MaterialTheme.typography.labelMedium, color = hidara.fg2)
                    source?.let {
                        Text(
                            it, style = MaterialTheme.typography.bodySmall, color = hidara.fg1, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { showMenu = true }) {
                    Icon(painterResource(R.drawable.ph_dots_three_vertical), stringResource(R.string.more), tint = hidara.fg0)
                }
            }
            Spacer(Modifier.weight(0.4f))
            PulsingCover(song, playing && prefs.bassPulse, onSwipe = { if (it < 0) player.next() else player.previous() })
            Spacer(Modifier.weight(0.5f))

            // Title, artist, like
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize * 1.15f),
                        color = hidara.fg0,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(),
                    )
                    Text(
                        song.artistLine,
                        style = MaterialTheme.typography.bodyLarge,
                        color = hidara.fg1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = song.artists.any { it.id != null }) {
                            song.artists.firstOrNull { it.id != null }?.id?.let { onClose(); nav.artist(it) }
                        },
                    )
                }
                val isLiked = song.id in liked
                IconButton(onClick = { scope.launch { setLiked(context, song, !isLiked) } }) {
                    Icon(
                        painterResource(if (isLiked) R.drawable.ph_heart_fill else R.drawable.ph_heart),
                        stringResource(if (isLiked) R.string.unlike else R.string.like),
                        tint = if (isLiked) colors.accent else hidara.fg1,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            problem?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = hidara.danger, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
                Row(Modifier.padding(horizontal = 12.dp)) {
                    if (canRetry) {
                        androidx.compose.material3.TextButton(onClick = { player.retry() }) {
                            Text(stringResource(R.string.retry), color = hidara.fg0)
                        }
                    }
                    if (needsAccount) {
                        androidx.compose.material3.TextButton(onClick = { onClose(); nav.signIn() }) {
                            Text(stringResource(R.string.connect_ytm), color = hidara.fg0)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            // Seek
            Column(Modifier.padding(horizontal = 20.dp)) {
                WavySeekBar(
                    progress = if (duration > 0) position.toFloat() / duration else 0f,
                    playing = playing,
                    color = colors.accent,
                    track = hidara.fg0.copy(alpha = 0.16f),
                    onSeek = { player.seekTo((it * duration).toLong()) },
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Text(formatTime(position), style = MaterialTheme.typography.bodySmall, color = hidara.fg2, modifier = Modifier.weight(1f))
                    Text(formatTime(duration), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
                }
            }
            Spacer(Modifier.height(10.dp))

            // Transport: pill buttons, the play pill biggest
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = player::toggleShuffle) {
                    Icon(painterResource(R.drawable.ph_shuffle), stringResource(R.string.shuffle), tint = if (shuffle) colors.accent else hidara.fg2)
                }
                PillButton(R.drawable.ph_skip_back_fill, stringResource(R.string.previous), player::previous, width = 72.dp)
                PillButton(
                    if (playing) R.drawable.ph_pause_fill else R.drawable.ph_play_fill,
                    stringResource(if (playing) R.string.pause else R.string.play),
                    player::toggle,
                    width = 104.dp,
                    filled = true,
                    busy = buffering,
                )
                PillButton(R.drawable.ph_skip_forward_fill, stringResource(R.string.next), player::next, width = 72.dp)
                IconButton(onClick = player::cycleRepeat) {
                    Icon(
                        painterResource(if (repeat == androidx.media3.common.Player.REPEAT_MODE_ONE) R.drawable.ph_repeat_once else R.drawable.ph_repeat),
                        stringResource(R.string.repeat),
                        tint = if (repeat != androidx.media3.common.Player.REPEAT_MODE_OFF) colors.accent else hidara.fg2,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // Action chips
            val sleepLeft = sleepAt?.let { formatTime(it - System.currentTimeMillis()) }
            val chips = buildList {
                add(Chip(R.drawable.ph_microphone_stage, stringResource(R.string.lyrics)) { showLyrics = true })
                add(Chip(R.drawable.ph_queue, stringResource(R.string.queue)) { showQueue = true })
                add(Chip(R.drawable.ph_equalizer, stringResource(R.string.fx_chip), active = prefs.fxOn && prefs.fxPreset != "Flat") { showEffects = true })
                add(Chip(R.drawable.ph_moon, sleepLeft?.let { stringResource(R.string.sleep_in, it) } ?: stringResource(R.string.sleep), active = sleepAt != null) { showSleep = true })
                if (!song.isLocalFile) {
                    val done = download?.state == DownloadState.Done
                    add(Chip(if (done) R.drawable.ph_check_circle else R.drawable.ph_download_simple, stringResource(R.string.download), active = done) {
                        if (!done) scope.launch { graph.downloads.add(listOf(song)) }
                    })
                    add(Chip(R.drawable.ph_share_network, stringResource(R.string.share)) { shareSong(context, song) })
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chips) { chip -> ActionChip(chip, colors.accent) }
            }
            Spacer(Modifier.height(14.dp))
            LyricsPeek(lyrics, offset, onOpen = { showLyrics = true })
            Spacer(Modifier.height(12.dp))
        }
    }
}

private data class Chip(val icon: Int, val label: String, val active: Boolean = false, val onClick: () -> Unit)

@Composable
private fun ActionChip(chip: Chip, accent: Color) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (chip.active) accent.copy(alpha = 0.22f) else hidara.fg0.copy(alpha = 0.08f))
            .clickable(onClick = chip.onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(chip.icon), null, tint = if (chip.active) accent else hidara.fg0, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(chip.label, style = MaterialTheme.typography.labelLarge, color = hidara.fg0)
    }
}

@Composable
private fun PillButton(icon: Int, label: String, onClick: () -> Unit, width: androidx.compose.ui.unit.Dp, filled: Boolean = false, busy: Boolean = false) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .size(width, if (filled) 68.dp else 56.dp)
            .clip(shape)
            .background(if (filled) hidara.fg0 else hidara.fg0.copy(alpha = 0.1f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val alpha by animateFloatAsState(if (busy) 0.45f else 1f, tween(200), label = "busy")
        Icon(
            painterResource(icon), label,
            tint = if (filled) hidara.bg0 else hidara.fg0,
            modifier = Modifier.size(if (filled) 30.dp else 26.dp).graphicsLayer { this.alpha = alpha },
        )
    }
}

/** The cover's own colours behind everything: a blurred copy over a deep wash. */
@Composable
private fun Backdrop(song: Song, colors: CoverColors) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.deep, hidara.bg0))))
    if (Build.VERSION.SDK_INT >= 31 && song.thumbnail != null) {
        AsyncImage(
            song.thumbnail, null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .graphicsLayer {
                    alpha = 0.45f
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                }
                // Fade out at the bottom, so the blurred cover has no hard edge on light covers
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0.5f to Color.Black, 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                }
                .blur(80.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.75f to hidara.bg0.copy(alpha = 0.85f), 1f to hidara.bg0)))
    }
}

/** The cover: swipe it sideways to skip; it gives a little with each bass hit. */
@Composable
private fun PulsingCover(song: Song, pulse: Boolean, onSwipe: (Int) -> Unit) {
    val beat by PlayerHub.pulse.collectAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(beat, pulse) {
        if (!pulse || SystemClock.elapsedRealtime() - beat > 200) return@LaunchedEffect
        scale.snapTo(1.025f)
        scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
    }
    var drag by remember(song.id) { mutableStateOf(0f) }
    val shown by animateFloatAsState(drag, spring(stiffness = Spring.StiffnessMediumLow), label = "drag")
    val density = LocalDensity.current
    Cover(
        song.thumbnail,
        Modifier
            .padding(horizontal = 28.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationX = shown
                rotationZ = shown / 60f
                alpha = 1f - (abs(shown) / 1200f).coerceAtMost(0.5f)
            }
            .pointerInput(song.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val limit = with(density) { 96.dp.toPx() }
                        if (abs(drag) > limit) onSwipe(if (drag < 0) -1 else 1)
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                    onHorizontalDrag = { _, amount -> drag += amount },
                )
            },
        shape = MaterialTheme.shapes.large,
    )
}

/** The current lyric line under the controls; tap for the full lyrics. */
@Composable
private fun LyricsPeek(lyrics: Lyrics?, offset: Long, onOpen: () -> Unit) {
    val synced = lyrics as? Lyrics.Synced ?: return
    val position = rememberPosition(200) + offset
    val index = Lrc.activeLine(synced.lines, position)
    val line = synced.lines.getOrNull(index.coerceAtLeast(0))?.text?.ifBlank { "• • •" } ?: return
    Text(
        line,
        style = MaterialTheme.typography.titleMedium,
        color = hidara.fg1,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onOpen)
            .padding(vertical = 6.dp),
    )
}

/** Full-screen lyrics in the cover's colours. */
@Composable
private fun LyricsScreen(song: Song, lyrics: Lyrics?, offset: Long, colors: CoverColors, onClose: () -> Unit, onSources: () -> Unit) {
    val player = LocalContext.current.graph.player
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ph_caret_down), stringResource(R.string.close_player), tint = hidara.fg0)
            }
            Cover(song.thumbnail, Modifier.size(40.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = hidara.fg1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onSources) {
                Icon(painterResource(R.drawable.ph_dots_three_vertical), stringResource(R.string.lyrics_sources), tint = hidara.fg0)
            }
        }
        LyricsView(
            lyrics = lyrics,
            position = { player.position },
            offsetMs = offset,
            accent = colors.accent,
            onSeek = player::seekTo,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 32.dp),
        )
    }
}
