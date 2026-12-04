package com.nimaa.hidara.ui.pages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.Cover
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PhosphorButton
import com.nimaa.hidara.ui.components.PrimaryPill
import com.nimaa.hidara.ui.theme.Figtree
import com.nimaa.hidara.ui.theme.hidara

/** A back button at the top of a pushed page. */
@Composable
fun BackBar(trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 8.dp, end = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val nav = LocalNav.current
        PhosphorButton(R.drawable.ph_caret_left, stringResource(R.string.back), { nav.back() })
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

val CollectionTitle = TextStyle(
    fontFamily = Figtree,
    fontWeight = FontWeight(800),
    fontSize = 30.sp,
    lineHeight = 33.sp,
    letterSpacing = (-0.03).em,
)

/** The top of an album, playlist or liked-songs page: artwork, name, details, play and shuffle. */
@Composable
fun CollectionHeader(
    title: String,
    cover: String?,
    lines: List<String>,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
    modifier: Modifier = Modifier,
    coverShape: Shape = MaterialTheme.shapes.large,
    onSubtitle: (() -> Unit)? = null,
    /** Drawn in place of [cover] (a mix's four covers). */
    art: (@Composable () -> Unit)? = null,
    /** The image blurred behind the header; the cover unless given. */
    backdrop: String? = cover,
    actions: @Composable () -> Unit = {},
) {
    Box(modifier) {
        // The artwork, blurred and fading into the page behind the header
        if (backdrop != null) {
            val blurs = android.os.Build.VERSION.SDK_INT >= 31
            AsyncImage(
                backdrop, null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = if (blurs) 0.55f else 0.22f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.2f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    }
                    .blur(70.dp, BlurredEdgeTreatment.Unbounded),
            )
        }
    Column(Modifier.padding(horizontal = PageGutter)) {
        if (art != null) art() else Cover(cover, Modifier.size(220.dp), shape = coverShape)
        Spacer(Modifier.height(20.dp))
        Text(title, style = CollectionTitle, color = hidara.fg0, maxLines = 3, overflow = TextOverflow.Ellipsis)
        lines.forEachIndexed { i, line ->
            Spacer(Modifier.height(4.dp))
            val clickable = i == 0 && onSubtitle != null
            Text(
                line,
                style = if (i == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
                color = if (i == 0) hidara.fg1 else hidara.fg2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = if (clickable) Modifier.clickable(onClick = onSubtitle!!) else Modifier,
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            onPlay?.let { PrimaryPill(stringResource(R.string.play_all), it) }
            onShuffle?.let {
                OutlinedButton(
                    onClick = it,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, hidara.bg3),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Icon(painterResource(R.drawable.ph_shuffle), null, tint = hidara.fg0, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.shuffle), style = MaterialTheme.typography.labelLarge, color = hidara.fg0)
                }
            }
            Spacer(Modifier.weight(1f))
            actions()
        }
        Spacer(Modifier.height(12.dp))
    }
    }
}

@Composable
fun HeaderIcon(icon: Int, label: String, onClick: () -> Unit, tint: androidx.compose.ui.graphics.Color = hidara.fg1) {
    IconButton(onClick = onClick) { Icon(painterResource(icon), label, tint = tint) }
}

fun totalMinutes(durations: List<Long?>): Int = (durations.sumOf { it ?: 0L } / 60_000).toInt()
