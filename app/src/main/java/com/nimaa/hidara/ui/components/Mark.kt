package com.nimaa.hidara.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The hidara mark, drawn from the same numbers as the desktop's
 * (src/renderer/src/shared/ui/markShape.ts): an "h" whose right leg ends in a
 * note head, on a 1024 grid, fitted to the letter's own square.
 */
@Composable
fun Mark(modifier: Modifier = Modifier, size: Dp = 28.dp, ink: Brush = MarkInk) {
    Canvas(modifier.size(size)) {
        val box = 660f
        val s = this.size.minDimension / box
        scale(s, s, pivot = Offset.Zero) {
            translate(-167f, -183f) {
                val stroke = Stroke(width = 84f, cap = StrokeCap.Round)
                val letter = Path().apply {
                    moveTo(330f, 236f)
                    lineTo(330f, 790f)
                    moveTo(330f, 600f)
                    arcTo(androidx.compose.ui.geometry.Rect(330f, 460f, 610f, 740f), 180f, 180f, false)
                    lineTo(610f, 740f)
                }
                drawPath(letter, ink, style = stroke)
                rotate(-20f, pivot = Offset(610f, 752f)) {
                    drawOval(ink, topLeft = Offset(514f, 674f), size = Size(192f, 156f))
                }
            }
        }
    }
}

val MarkInk = Brush.linearGradient(
    0f to Color(0xFFFFFFFF),
    0.55f to Color(0xFFFFE6D6),
    1f to Color(0xFFFFB98A),
    start = Offset(280f, 830f),
    end = Offset(720f, 230f),
)
