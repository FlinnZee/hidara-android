package com.nimaa.hidara.ui.player

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.player.PlayerHub
import com.nimaa.hidara.ui.components.Cover
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How the cover sits in Now Playing. */
enum class PlayerStyle { Classic, Vinyl }

/**
 * The cover in Now Playing. Full size while the music plays; paused, it sinks
 * back a little on a spring, so the state is felt rather than read. It gives
 * a touch on each bass hit (when that's on), crossfades into the next song,
 * skips on a sideways swipe, and a double-tap on either half goes back or
 * ahead ten seconds. In the Vinyl style it turns as a record.
 *
 * [size] is its side; [full] false is the small cover in the lyrics and queue
 * header, which doesn't sink, pulse or take gestures.
 */
@Composable
fun PlayerArt(
    song: Song,
    playing: Boolean,
    pulse: Boolean,
    style: PlayerStyle,
    size: Dp,
    full: Boolean,
    onSwipe: (Int) -> Unit,
    onSeekBy: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val beat by PlayerHub.pulse.collectAsState()
    val hit = remember { Animatable(0f) }
    LaunchedEffect(beat, pulse) {
        if (!pulse || !full || SystemClock.elapsedRealtime() - beat > 200) return@LaunchedEffect
        hit.snapTo(1f)
        hit.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
    }
    val rest by animateFloatAsState(
        if (playing || !full) 1f else 0.82f,
        spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessLow),
        label = "rest",
    )
    var drag by remember(song.id) { mutableFloatStateOf(0f) }
    val shown by animateFloatAsState(drag, spring(stiffness = Spring.StiffnessMediumLow), label = "drag")
    val density = LocalDensity.current

    // Double-tap feedback: "-10 s" or "+10 s" on the side that was tapped
    var seekHint by remember { mutableIntStateOf(0) }
    var seekKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(seekKey) {
        if (seekKey == 0) return@LaunchedEffect
        delay(650)
        seekHint = 0
    }

    val round = style == PlayerStyle.Vinyl && full
    val spin = remember { Animatable(0f) }
    LaunchedEffect(playing, round) {
        if (!playing || !round) return@LaunchedEffect
        while (true) spin.animateTo(spin.value + 360f, tween(9_000, easing = LinearEasing))
    }
    val shape = if (round) CircleShape else RoundedCornerShape(if (full) 12.dp else 8.dp)

    Box(
        modifier
            .size(size)
            .graphicsLayer {
                val s = rest * (1f + 0.025f * hit.value)
                scaleX = s
                scaleY = s
                translationX = shown
                rotationZ = if (round) spin.value % 360f else shown / 60f
                alpha = 1f - (abs(shown) / 1200f).coerceAtMost(0.5f)
            }
            .shadow(if (full) (30 * rest).dp else 6.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Color(0xFF2C2C2E))
            .then(
                if (!full) Modifier else Modifier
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
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { at ->
                            val ahead = at.x > this.size.width / 2
                            onSeekBy(if (ahead) 10_000 else -10_000)
                            seekHint = if (ahead) 1 else -1
                            seekKey++
                        })
                    },
            ),
    ) {
        Crossfade(song.thumbnail, animationSpec = tween(450), label = "cover") { url ->
            Cover(url, Modifier.fillMaxSize(), shape = RectangleShape)
        }
        if (round) VinylGrooves()
        if (seekHint != 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = if (seekHint < 0) Alignment.CenterStart else Alignment.CenterEnd) {
                Text(
                    if (seekHint < 0) "−10 s" else "+10 s",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier
                        .padding(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** The record's grooves and label hole, over the cover. */
@Composable
private fun VinylGrooves() {
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Color.Black.copy(alpha = 0.28f), radius = r, center = c)
        var ring = r * 0.96f
        while (ring > r * 0.36f) {
            drawCircle(Color.Black.copy(alpha = 0.18f), radius = ring, center = c, style = Stroke(width = 1.2f))
            ring -= r * 0.035f
        }
        drawCircle(Color.Black.copy(alpha = 0.55f), radius = r * 0.08f, center = c)
        drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.34f, center = c, style = Stroke(width = 2f))
    }
}

/** Little hearts that fly up from the like button each time [trigger] changes to a new value. */
@Composable
fun HeartBurst(trigger: Int, tint: Color, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    val hearts = remember(trigger) {
        List(8) { Triple(Random.nextFloat() * 120f - 150f, 60f + Random.nextFloat() * 70f, 0.6f + Random.nextFloat() * 0.6f) }
    }
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) {
        launch { progress.animateTo(1f, tween(900)) }
    }
    if (progress.value >= 1f) return
    Box(modifier, contentAlignment = Alignment.Center) {
        val p = progress.value
        for ((angle, reach, scale) in hearts) {
            val rad = Math.toRadians(angle.toDouble())
            Icon(
                painterResource(R.drawable.ph_heart_fill),
                null,
                tint = tint,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        translationX = (cos(rad) * reach * p).toFloat() * density
                        translationY = (sin(rad) * reach * p).toFloat() * density
                        scaleX = scale * (1f - p * 0.3f)
                        scaleY = scale * (1f - p * 0.3f)
                        alpha = 1f - p
                    },
            )
        }
    }
}
