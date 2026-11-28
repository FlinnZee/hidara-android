package com.nimaa.hidara.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.AlbumItem
import com.nimaa.hidara.data.model.ArtistItem
import com.nimaa.hidara.data.model.MusicItem
import com.nimaa.hidara.data.model.PlaylistItem
import com.nimaa.hidara.data.model.Shelf
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.ui.theme.hidara

/** Artwork on the second surface step, so an unloaded cover still holds its place. */
@Composable
fun Cover(url: String?, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) {
    Box(modifier.clip(shape).background(hidara.bg2)) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Three bars that move while this song plays: the one place the accent marks state in a list. */
@Composable
fun PlayingBars(playing: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "bars")
    val heights = (0..2).map { i ->
        transition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(420 + i * 130), RepeatMode.Reverse),
            label = "bar$i",
        )
    }
    Row(modifier.size(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        heights.forEach { h ->
            val value by h
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight(if (playing) value else 0.35f)
                    .background(hidara.accent, RoundedCornerShape(1.dp)),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    leading: String? = null,
    onMore: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onMore)
            .padding(horizontal = PageGutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Text(
                leading, style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                modifier = Modifier.width(28.dp),
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Cover(song.thumbnail, Modifier.size(48.dp))
                if (isCurrent) {
                    Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(hidara.bg0.copy(alpha = 0.55f)))
                    PlayingBars(isPlaying)
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) hidara.accent else hidara.fg0,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(
                if (song.isVideo) stringResource(R.string.kind_video) else null,
                song.artistLine.ifEmpty { null },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = hidara.fg2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
        if (onMore != null) {
            IconButton(onClick = onMore) {
                Icon(painterResource(R.drawable.ph_dots_three_vertical), stringResource(R.string.more), tint = hidara.fg2)
            }
        }
    }
}

/** A square (or round, for artists) card in a carousel. */
@Composable
fun ItemCard(item: MusicItem, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 148.dp) {
    val round = item is ArtistItem
    Column(modifier.width(width).clip(MaterialTheme.shapes.small).combinedClickable(onClick = onClick)) {
        Cover(
            item.thumbnail,
            Modifier.fillMaxWidth().aspectRatio(1f),
            shape = if (round) CircleShape else MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            item.title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0, maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = when (item) {
            is Song -> item.artistLine
            is AlbumItem -> listOfNotNull(item.artistLine.ifEmpty { null }, item.year).joinToString(" · ")
            is PlaylistItem -> item.subtitle
            is ArtistItem -> item.subtitle
        }
        if (!sub.isNullOrBlank()) {
            Text(sub, style = MaterialTheme.typography.bodySmall, color = hidara.fg2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A titled carousel. */
@Composable
fun ShelfRow(shelf: Shelf, onItem: (MusicItem) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        SectionTitle(shelf.title, Modifier.padding(horizontal = PageGutter))
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(shelf.items, key = { it.id + it.title }) { item -> ItemCard(item, onClick = { onItem(item) }) }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = hidara.fg0, modifier = modifier)
}

/** Grey rows standing in for songs while they load, the same height as the real ones. */
@Composable
fun SkeletonRows(count: Int = 6) {
    Column {
        repeat(count) {
            Row(Modifier.padding(horizontal = PageGutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(hidara.bg2))
                Spacer(Modifier.width(14.dp))
                Column {
                    Box(Modifier.width(160.dp).height(12.dp).clip(CircleShape).background(hidara.bg2))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(96.dp).height(10.dp).clip(CircleShape).background(hidara.bg1))
                }
            }
        }
    }
}

/** A failed load: what went wrong and the button that tries again. */
@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        heading = stringResource(R.string.error_heading),
        body = message,
        modifier = modifier.padding(horizontal = PageGutter),
    ) { PrimaryPill(stringResource(R.string.try_again), onRetry) }
}
