package com.nimaa.hidara.ui.player

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.player.PlayerHub
import com.nimaa.hidara.ui.components.Cover
import com.nimaa.hidara.ui.theme.CoverColors
import com.nimaa.hidara.ui.theme.hidara
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How the cover sits in Now Playing. */
enum class PlayerStyle { Classic, Vinyl }

/**
 * The cover in Now Playing. A soft glow in its own colours sits under it and
 * swells with each bass hit; while music plays the art drifts and zooms very
 * slowly; a new song crossfades in. Swipe sideways to skip, double-tap the left
 * or right half to go back or ahead ten seconds. In the Vinyl style it turns
 * as a record while playing.
 */
@Composable
fun PlayerCover(
    song: Song,
    colors: CoverColors,
    playing: Boolean,
    pulse: Boolean,
    style: PlayerStyle,
    onSwipe: (Int) -> Unit,
    onSeekBy: (Long) -> Unit,
) {
    val beat by PlayerHub.pulse.collectAsState()
    val hit = remember { Animatable(0f) }
    LaunchedEffect(beat, pulse) {
        if (!pulse || SystemClock.elapsedRealtime() - beat > 200) return@LaunchedEffect
        hit.snapTo(1f)
        hit.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
    }
    var drag by remember(song.id) { mutableStateOf(0f) }
    val shown by animateFloatAsState(drag, spring(stiffness = Spring.StiffnessMediumLow), label = "drag")
    val density = LocalDensity.current
    val wake by animateFloatAsState(if (playing) 1f else 0f, tween(900), label = "wake")
    val drift = rememberInfiniteTransition(label = "drift")
    val zoom by drift.animateFloat(1f, 1.06f, infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse), label = "zoom")
    val pan by drift.animateFloat(-1f, 1f, infiniteRepeatable(tween(19_000, easing = LinearEasing), RepeatMode.Reverse), label = "pan")

    // Double-tap feedback: "-10 s" or "+10 s" on the side that was tapped
    var seekHint by remember { mutableIntStateOf(0) }
    var seekKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(seekKey) {
        if (seekKey == 0) return@LaunchedEffect
        delay(650)
        seekHint = 0
    }

    BoxWithConstraints(
        Modifier.padding(horizontal = 28.dp).fillMaxWidth().aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        // The glow: the cover's own colour, a little bigger on each hit. Drawn straight onto the
        // page (no layer, which would clip it) and faded to nothing in its own colour, so no rim shows.
        Canvas(Modifier.fillMaxSize()) {
            val strength = (0.5f + 0.35f * wake + 0.15f * hit.value) * 0.8f
            val radius = size.minDimension * (0.86f + 0.1f * hit.value)
            val center = Offset(size.width / 2, size.height * 0.56f)
            val stops = Array(13) { i ->
                val t = i / 12f
                val fall = (1f - t.pow(2.6f)).let { it * it }
                t to lerp(colors.accent, colors.deep, (t * 1.1f).coerceAtMost(1f)).copy(alpha = strength * fall)
            }
            drawCircle(Brush.radialGradient(*stops, center = center, radius = radius), radius = radius, center = center)
        }

        val round = style == PlayerStyle.Vinyl
        val spin = remember { Animatable(0f) }
        LaunchedEffect(playing, round) {
            if (!playing || !round) return@LaunchedEffect
            while (true) spin.animateTo(spin.value + 360f, tween(9_000, easing = LinearEasing))
        }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val give = 1f + 0.02f * hit.value
                    scaleX = give
                    scaleY = give
                    translationX = shown
                    rotationZ = if (round) spin.value % 360f else shown / 60f
                    alpha = 1f - (abs(shown) / 1200f).coerceAtMost(0.5f)
                }
                .clip(if (round) CircleShape else MaterialTheme.shapes.large)
                .background(hidara.bg2)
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
                        val ahead = at.x > size.width / 2
                        onSeekBy(if (ahead) 10_000 else -10_000)
                        seekHint = if (ahead) 1 else -1
                        seekKey++
                    })
                },
        ) {
            Crossfade(song.thumbnail, animationSpec = tween(450), label = "cover") { url ->
                Cover(
                    url,
                    Modifier.fillMaxSize().graphicsLayer {
                        // A slow drift while playing, still when paused
                        val z = 1f + (zoom - 1f) * wake
                        scaleX = z
                        scaleY = z
                        translationX = pan * 10.dp.toPx() * wake
                    },
                    shape = androidx.compose.ui.graphics.RectangleShape,
                )
            }
            if (round) VinylGrooves()
            if (seekHint != 0) {
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = if (seekHint < 0) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Text(
                        if (seekHint < 0) "−10 s" else "+10 s",
                        style = MaterialTheme.typography.titleMedium,
                        color = hidara.fg0,
                        modifier = Modifier
                            .padding(24.dp)
                            .clip(CircleShape)
                            .background(hidara.bg0.copy(alpha = 0.6f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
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
