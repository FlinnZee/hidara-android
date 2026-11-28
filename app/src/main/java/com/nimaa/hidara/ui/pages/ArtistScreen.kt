package com.nimaa.hidara.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.Load
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.ErrorState
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PrimaryPill
import com.nimaa.hidara.ui.components.SectionTitle
import com.nimaa.hidara.ui.components.ShelfRow
import com.nimaa.hidara.ui.components.SkeletonRows
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.home.openItem
import com.nimaa.hidara.ui.rememberLoad
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch

@Composable
fun ArtistScreen(id: String, contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val page = rememberLoad(id) { graph.music.artist(id) }
    val following by graph.library.isArtistSaved(id).collectAsState(false)
    val current by graph.player.current.collectAsState()
    val playing by graph.player.isPlaying.collectAsState()
    var menuFor by remember { mutableStateOf<Song?>(null) }
    menuFor?.let { SongMenu(it, onDismiss = { menuFor = null }) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            when (val state = page.state) {
                is Load.Loading -> item {
                    BackBar()
                    SkeletonRows(10)
                }
                is Load.Failed -> item {
                    BackBar()
                    ErrorState(state.message, page.retry)
                }
                is Load.Ready -> {
                    val artist = state.value
                    item {
                        // The artist's picture, fading into the page under the name
                        Box(Modifier.fillMaxWidth().aspectRatio(1.05f)) {
                            AsyncImage(artist.artist.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(0f to Color.Transparent, 0.55f to hidara.bg0.copy(alpha = 0.35f), 1f to hidara.bg0),
                                ),
                            )
                            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = PageGutter)) {
                                Text(artist.artist.title, style = CollectionTitle.copy(fontSize = CollectionTitle.fontSize * 1.4f), color = hidara.fg0)
                                artist.subscribers?.let { count ->
                                    // YouTube sends just "14.1M"; say what it counts
                                    val words = count.any { it.isLetter() && it.uppercaseChar() !in "KMB" }
                                    Text(
                                        if (words) count else stringResource(R.string.subscribers, count),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = hidara.fg1,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        val topSongs = artist.shelves.firstOrNull()?.items?.filterIsInstance<Song>().orEmpty()
                        Row(Modifier.padding(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            artist.radioId?.let { radio ->
                                PrimaryPill(stringResource(R.string.radio), {
                                    scope.launch {
                                        runCatching { graph.music.next(null, radio).songs }.getOrNull()?.let {
                                            graph.player.play(it, source = artist.artist.title)
                                        }
                                    }
                                })
                            }
                            if (topSongs.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { graph.player.play(topSongs, source = artist.artist.title, shuffle = true) },
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, hidara.bg3),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                                ) {
                                    Icon(painterResource(R.drawable.ph_shuffle), stringResource(R.string.shuffle), tint = hidara.fg0, modifier = Modifier.size(18.dp))
                                }
                            }
                            OutlinedButton(
                                onClick = { scope.launch { graph.library.setArtistSaved(artist.artist, !following) } },
                                shape = CircleShape,
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (following) hidara.accent else hidara.bg3),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    stringResource(if (following) R.string.following else R.string.follow),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (following) hidara.accent else hidara.fg0,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    artist.shelves.forEachIndexed { index, shelf ->
                        val songs = shelf.items.filterIsInstance<Song>()
                        if (index == 0 && songs.size == shelf.items.size) {
                            item(key = "title$index") {
                                Spacer(Modifier.height(12.dp))
                                SectionTitle(shelf.title, Modifier.padding(horizontal = PageGutter))
                            }
                            items(songs.take(5), key = { "top${it.id}" }) { song ->
                                SongRow(
                                    song, onClick = { graph.player.play(songs, songs.indexOf(song), artist.artist.title) },
                                    isCurrent = current?.id == song.id, isPlaying = playing, onMore = { menuFor = song },
                                )
                            }
                        } else {
                            item(key = "shelf$index") {
                                Spacer(Modifier.height(28.dp))
                                ShelfRow(shelf, onItem = { openItem(it, nav, graph.player, artist.artist.title) })
                            }
                        }
                    }
                    artist.description?.let { about ->
                        item {
                            Spacer(Modifier.height(28.dp))
                            Text(
                                about,
                                style = MaterialTheme.typography.bodyMedium,
                                color = hidara.fg1,
                                maxLines = 8,
                                modifier = Modifier.padding(horizontal = PageGutter),
                            )
                        }
                    }
                }
            }
        }
        if (page.state is Load.Ready) Box(Modifier.align(Alignment.TopStart)) { BackBar() }
    }
}
