package com.nimaa.hidara.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Frosted glass, as in iOS: a bar or button that shows what scrolls under it,
 * blurred, brightened in colour and tinted dark, with a thin bright rim.
 *
 * The page under the glass draws itself into a [GlassBackdrop] once
 * ([glassSource]); each glass surface ([glass]) then draws that same recording
 * again, shifted to where the surface sits, through a blur. The recording is
 * drawn by reference, so as the page scrolls the glass follows on the render
 * thread without anything recomposing. A surface must never sit inside the
 * source it samples, or it would sample itself.
 *
 * Blur needs Android 12. Before that the glass is a plain, more opaque tint.
 */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var recorded by mutableStateOf(false)
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** The app's page area, which the tab bar and mini player sample. */
val LocalGlass = staticCompositionLocalOf<GlassBackdrop?> { null }

val GlassSupported: Boolean get() = Build.VERSION.SDK_INT >= 31

/** Record this content for the glass above it, and draw it as usual. */
fun Modifier.glassSource(backdrop: GlassBackdrop?): Modifier =
    if (backdrop == null || !GlassSupported) this
    else this
        .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            backdrop.recorded = true
            drawLayer(backdrop.layer)
        }

/** How a glass surface looks. */
data class GlassStyle(
    /** Laid over the blur; mostly what decides how dark the glass is. */
    val tint: Color,
    /** Used instead when there's no blur to show (before Android 12). */
    val fallback: Color,
    val blur: Dp = 24.dp,
    /** Colour boost of what shows through; iOS glass is livelier than what's under it. */
    val saturation: Float = 1.7f,
    val rim: Boolean = true,
) {
    companion object {
        /** Bars and the tab pill. */
        val Bar = GlassStyle(tint = Color(0xFF161618).copy(alpha = 0.62f), fallback = Color(0xF21C1C1E))
        /** Round buttons floating over artwork: lighter, so they read on dark covers too. */
        val Button = GlassStyle(tint = Color(0xFF3A3A3C).copy(alpha = 0.42f), fallback = Color(0xCC3A3A3C), blur = 18.dp)
        /** The top bar once a page scrolls under it. */
        val TopBar = GlassStyle(tint = Color(0xFF000000).copy(alpha = 0.55f), fallback = Color(0xF20A0A0A), blur = 30.dp, rim = false)
    }
}

fun Modifier.glass(backdrop: GlassBackdrop?, shape: Shape, style: GlassStyle = GlassStyle.Bar, alpha: () -> Float = { 1f }): Modifier = composed {
    val blurLayer = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    val blurs = backdrop != null && GlassSupported
    this
        .onGloballyPositioned { at = it.positionInRoot() }
        .drawBehind {
            val a = alpha().coerceIn(0f, 1f)
            if (a <= 0f) return@drawBehind
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            clipPath(path) {
                if (blurs && backdrop!!.recorded) {
                    val radius = style.blur.toPx()
                    if (Build.VERSION.SDK_INT >= 31) blurLayer.renderEffect = frost(radius, style.saturation)
                    blurLayer.alpha = a
                    blurLayer.record {
                        translate(backdrop.origin.x - at.x, backdrop.origin.y - at.y) { drawLayer(backdrop.layer) }
                    }
                    drawLayer(blurLayer)
                    drawRect(style.tint, alpha = a)
                } else {
                    drawRect(style.fallback, alpha = a)
                }
            }
            if (style.rim) {
                // Light catching the top-left edge and, more faintly, the bottom-right
                drawPath(
                    path,
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.26f * a),
                        0.45f to Color.White.copy(alpha = 0.05f * a),
                        1f to Color.White.copy(alpha = 0.14f * a),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
}

private val frosts = HashMap<Pair<Int, Int>, androidx.compose.ui.graphics.RenderEffect>()

/** Blur plus a saturation boost, cached per size. */
@androidx.annotation.RequiresApi(31)
private fun frost(radius: Float, saturation: Float): androidx.compose.ui.graphics.RenderEffect {
    val key = radius.toInt() to (saturation * 100).toInt()
    return frosts.getOrPut(key) {
        val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
        val matrix = ColorMatrix().apply { setSaturation(saturation) }
        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix), blur).asComposeRenderEffect()
    }
}
