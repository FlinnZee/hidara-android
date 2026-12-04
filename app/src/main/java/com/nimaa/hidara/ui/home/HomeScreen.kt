package com.nimaa.hidara.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.AlbumItem
import com.nimaa.hidara.data.model.ArtistItem
import com.nimaa.hidara.data.model.MusicItem
import com.nimaa.hidara.data.model.PlaylistItem
import com.nimaa.hidara.data.model.Shelf
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.Load
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.Nav
import com.nimaa.hidara.ui.components.Cover
import com.nimaa.hidara.ui.components.EmptyState
import com.nimaa.hidara.ui.components.ErrorState
import com.nimaa.hidara.ui.components.ItemCard
import com.nimaa.hidara.ui.components.Mark
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PhosphorButton
import com.nimaa.hidara.ui.components.PrimaryPill
import com.nimaa.hidara.ui.components.SectionTitle
import com.nimaa.hidara.ui.components.ShelfRow
import com.nimaa.hidara.ui.components.SkeletonRows
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.Wordmark
import com.nimaa.hidara.ui.rememberLoad
import com.nimaa.hidara.ui.theme.hidara
import com.nimaa.hidara.ui.update.UpdateBanner
import com.nimaa.hidara.ui.mix.MadeForYou
import com.nimaa.hidara.player.PlayerConnection

/** What a tap on a card does: songs play (and become a radio), the rest open their page. */
fun openItem(item: MusicItem, nav: Nav, player: PlayerConnection, source: String? = null) = when (item) {
    is Song -> player.play(listOf(item), source = source)
    is AlbumItem -> nav.album(item.id)
    is ArtistItem -> nav.artist(item.id)
    is PlaylistItem -> nav.playlist(item.id)
}

@Composable
fun HomeScreen(onSearch: () -> Unit, contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val nav = LocalNav.current
    val account by graph.account.info.collectAsState()
    val recent by graph.library.recent(16).collectAsState(emptyList())
    val home = rememberLoad(account?.name) { graph.music.home() }
    var menuFor by remember { mutableStateOf<Song?>(null) }
    menuFor?.let { SongMenu(it, onDismiss = { menuFor = null }) }
    // Pull down to refresh: YouTube Music's shelves and the mixes
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(home.state) { if (home.state !is Load.Loading) refreshing = false }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            home.retry()
            graph.mixes.refreshIfStale(force = true)
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = PageGutter, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Mark(size = 26.dp)
                Spacer(Modifier.width(10.dp))
                Wordmark(Modifier.weight(1f))
                account?.photo?.let { photo ->
                    AsyncImage(photo, account?.name, Modifier.size(30.dp).clip(CircleShape).background(hidara.bg2))
                    Spacer(Modifier.width(4.dp))
                }
                PhosphorButton(R.drawable.ph_gear_six, stringResource(R.string.open_settings), nav::settings)
            }
            Greeting(account?.name)
            UpdateBanner(Modifier.padding(bottom = 24.dp))
        }
        if (recent.isNotEmpty()) {
            item {
                SectionTitle(stringResource(R.string.home_jump_back), Modifier.padding(horizontal = PageGutter))
                Spacer(Modifier.height(12.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recent, key = { it.id }) { song ->
                        ItemCard(song, onClick = { graph.player.play(recent, recent.indexOf(song)) }, width = 128.dp)
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
        item(key = "mixes") { MadeForYou(Modifier.padding(bottom = 28.dp)) }
        when (val state = home.state) {
            is Load.Loading -> item { SkeletonRows(8) }
            is Load.Failed -> item {
                if (recent.isEmpty()) Spacer(Modifier.height(24.dp))
                ErrorState(state.message, home.retry)
            }
            is Load.Ready -> {
                val shelves = state.value
                if (shelves.isEmpty() && recent.isEmpty()) {
                    item {
                        EmptyState(
                            stringResource(R.string.home_empty_heading),
                            stringResource(R.string.home_empty_body),
                            Modifier.padding(horizontal = PageGutter),
                        ) { PrimaryPill(stringResource(R.string.home_empty_action), onSearch) }
                    }
                }
                items(shelves, key = { it.title }) { shelf ->
                    if (shelf.items.count { it is Song } * 2 > shelf.items.size && shelf.items.size >= 8) {
                        QuickPicks(shelf, onPlay = { song -> graph.player.play(listOf(song)) }, onMore = { menuFor = it })
                    } else {
                        ShelfRow(shelf, onItem = { openItem(it, nav, graph.player) })
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }
        }
    }
    }
}

/** A shelf of songs laid out four rows deep, scrolling sideways in columns. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPicks(shelf: Shelf, onPlay: (Song) -> Unit, onMore: (Song) -> Unit) {
    Column {
        SectionTitle(shelf.title, Modifier.padding(horizontal = PageGutter))
        Spacer(Modifier.height(8.dp))
        LazyHorizontalGrid(
            rows = GridCells.Fixed(4),
            modifier = Modifier.height(64.dp * 4),
            contentPadding = PaddingValues(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(shelf.items.filterIsInstance<Song>(), key = { it.id }) { song ->
                Row(
                    Modifier
                        .width(300.dp)
                        .height(64.dp)
                        .clip(MaterialTheme.shapes.small)
                        .combinedClickable(onClick = { onPlay(song) }, onLongClick = { onMore(song) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box { Cover(song.thumbnail, Modifier.size(50.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = hidara.fg2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** "Good evening", and the person's first name when signed in. */
@Composable
private fun Greeting(name: String?) {
    val hour = remember { java.time.LocalTime.now().hour }
    val greeting = stringResource(
        when (hour) {
            in 5..11 -> R.string.greet_morning
            in 12..16 -> R.string.greet_afternoon
            in 17..21 -> R.string.greet_evening
            else -> R.string.greet_night
        },
    )
    Column(Modifier.padding(start = PageGutter, end = PageGutter, top = 18.dp, bottom = 22.dp)) {
        Text(
            listOfNotNull(greeting, name?.substringBefore(' ')?.takeIf { it.isNotBlank() }).joinToString(", "),
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(760)),
            color = hidara.fg0,
        )
        Text(stringResource(R.string.greet_line), style = MaterialTheme.typography.bodyMedium, color = hidara.fg2)
    }
}
