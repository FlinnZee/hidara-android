package com.nimaa.hidara.ui.player

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.components.formatTime
import com.nimaa.hidara.ui.theme.CoverColors
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/** White at the strengths the player uses for text and tracks. */
internal object Ink {
    val full = Color.White
    val soft = Color.White.copy(alpha = 0.62f)
    val faint = Color.White.copy(alpha = 0.25f)
    val ghost = Color.White.copy(alpha = 0.12f)
}

/**
 * Behind Now Playing: the cover's colours as a slow mesh (four soft blobs
 * drifting on their own clocks), with the cover itself blurred into it for
 * texture, darkened toward the bottom so the controls always read.
 */
@Composable
fun MeshBackdrop(colors: CoverColors, cover: String?, modifier: Modifier = Modifier) {
    val drift = rememberInfiniteTransition(label = "mesh")
    val a by drift.animateFloat(0f, 6.283f, infiniteRepeatable(tween(19_000, easing = LinearEasing)), label = "a")
    val b by drift.animateFloat(0f, 6.283f, infiniteRepeatable(tween(27_000, easing = LinearEasing)), label = "b")
    val c by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(13_000), RepeatMode.Reverse), label = "c")
    val deep = colors.deep
    val glow = lerp(colors.accent, deep, 0.45f)
    val dark = lerp(deep, Color.Black, 0.55f)
    Box(modifier.fillMaxSize().background(dark)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun blob(color: Color, x: Float, y: Float, r: Float, alpha: Float) = drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), center = Offset(x, y), radius = r),
                radius = r, center = Offset(x, y),
            )
            blob(glow, w * (0.25f + 0.18f * cos(a)), h * (0.18f + 0.08f * sin(a)), w * 0.95f, 0.85f)
            blob(deep, w * (0.85f + 0.12f * sin(b)), h * (0.4f + 0.1f * cos(b)), w * 1.0f, 0.9f)
            blob(colors.accent, w * (0.6f + 0.2f * cos(b + 1f)), h * (0.7f + 0.06f * c), w * 0.8f, 0.45f)
            blob(dark, w * (0.15f + 0.1f * c), h * (0.95f - 0.05f * sin(a)), w * 1.1f, 0.9f)
        }
        if (Build.VERSION.SDK_INT >= 31 && cover != null) {
            AsyncImage(
                cover, null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.38f; scaleX = 1.5f; scaleY = 1.5f }
                    .blur(100.dp, BlurredEdgeTreatment.Rectangle),
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.12f), 0.5f to Color.Black.copy(alpha = 0.18f), 1f to Color.Black.copy(alpha = 0.55f))))
    }
}

/**
 * The thin seek bar: a hairline that thickens under the finger, the elapsed
 * time under its start and the time left under its end. [middle] sits
 * between the two (a problem, the source).
 */
@Composable
fun ThinSlider(
    progress: Float,
    onSeek: (Float) -> Unit,
    left: String,
    right: String,
    modifier: Modifier = Modifier,
    middle: (@Composable () -> Unit)? = null,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragAt by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragAt else progress
    val thick by animateDpAsState(if (dragging) 10.dp else 5.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium), label = "thick")
    val haptics = LocalHapticFeedback.current
    Column(modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { at ->
                            dragging = true
                            dragAt = (at.x / size.width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            onSeek(dragAt)
                            haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            dragging = false
                        },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, _ -> dragAt = (change.position.x / size.width).coerceIn(0f, 1f) },
                    )
                }
                .pointerInput(Unit) { detectTapGestures { at -> onSeek((at.x / size.width).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.CenterStart,
        ) {
            val grow by animateFloatAsState(if (dragging) 1.02f else 1f, label = "grow")
            Box(
                Modifier.fillMaxWidth().height(thick).graphicsLayer { scaleX = grow }.clip(CircleShape).background(Ink.faint),
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceIn(0f, 1f)).background(if (dragging) Ink.full else Ink.full.copy(alpha = 0.85f)))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(left, style = MaterialTheme.typography.labelMedium, color = if (dragging) Ink.full else Ink.soft, modifier = Modifier.width(56.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { middle?.invoke() }
            Text(right, style = MaterialTheme.typography.labelMedium, color = if (dragging) Ink.full else Ink.soft, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
        }
    }
}

/** "1:12" and "-2:31": time gone, and time left. */
fun times(position: Long, duration: Long): Pair<String, String> =
    formatTime(position) to "-" + formatTime((duration - position).coerceAtLeast(0))

/**
 * A transport button: the glyph alone, no fill. Pressed, it shrinks and a
 * faint disc swells behind it, the way the controls answer on iOS.
 */
@Composable
fun TransportButton(icon: ImageVector, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.84f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "s")
    val disc by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 380), label = "disc")
    Box(
        modifier.size(size * 2f).clickable(interaction, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size * 1.9f).graphicsLayer { scaleX = 0.6f + 0.4f * disc; scaleY = 0.6f + 0.4f * disc; this.alpha = disc }.clip(CircleShape).background(Ink.ghost))
        Icon(icon, label, tint = Ink.full, modifier = Modifier.size(size).graphicsLayer { scaleX = s; scaleY = s; this.alpha = alpha })
    }
}

/** The phone's media volume, between a quiet and a loud speaker; follows the volume keys too. */
@Composable
fun VolumeRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var level by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging) level = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
            delay(400)
        }
    }
    fun set(f: Float) {
        level = f
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (f * max).toInt().coerceIn(0, max), 0)
    }
    val thick by animateDpAsState(if (dragging) 10.dp else 5.dp, label = "vthick")
    Row(modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ph_speaker_low_fill), null, tint = Ink.soft, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true; set((it.x / size.width).coerceIn(0f, 1f)) },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, _ -> set((change.position.x / size.width).coerceIn(0f, 1f)) },
                    )
                }
                .pointerInput(Unit) { detectTapGestures { set((it.x / size.width).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(thick).clip(CircleShape).background(Ink.faint)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(level.coerceIn(0f, 1f)).background(if (dragging) Ink.full else Ink.full.copy(alpha = 0.85f)))
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(painterResource(R.drawable.ph_speaker_high_fill), null, tint = Ink.soft, modifier = Modifier.size(18.dp))
    }
}

/** A round toggle for the bottom row and the queue: white disc and dark glyph when on. */
@Composable
fun PlayerToggle(icon: Int, label: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val fill by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "fill")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.5f), label = "s")
    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = s; scaleY = s }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.92f * fill))
            .clickable(interaction, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), label, tint = lerp(Ink.soft, Color.Black, fill), modifier = Modifier.size(size * 0.52f))
    }
}
