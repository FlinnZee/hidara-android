package com.nimaa.hidara.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.db.DownloadState
import com.nimaa.hidara.data.model.PlaylistItem
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.Cover
import com.nimaa.hidara.ui.components.EmptyState
import com.nimaa.hidara.ui.components.NameDialog
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PageTitle
import com.nimaa.hidara.ui.components.PrimaryPill
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.components.bleedGutter
import com.nimaa.hidara.ui.search.ItemRow
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch

/** The library's shelves, one chip each. */
enum class Shelf(
    @param:StringRes val label: Int,
    @param:StringRes val emptyHeading: Int,
    @param:StringRes val emptyBody: Int,
) {
    Playlists(R.string.shelf_playlists, R.string.shelf_playlists_empty_heading, R.string.shelf_playlists_empty_body),
    Songs(R.string.shelf_songs, R.string.shelf_songs_empty_heading, R.string.shelf_songs_empty_body),
    Albums(R.string.shelf_albums, R.string.shelf_albums_empty_heading, R.string.shelf_albums_empty_body),
    Artists(R.string.shelf_artists, R.string.shelf_artists_empty_heading, R.string.shelf_artists_empty_body),
    Downloads(R.string.shelf_downloads, R.string.shelf_downloads_empty_heading, R.string.shelf_downloads_empty_body),
    Device(R.string.shelf_device, R.string.shelf_device_empty_heading, R.string.shelf_device_empty_body),
}

@Composable
fun LibraryScreen(contentPadding: PaddingValues) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.Playlists) }
    var menuFor by remember { mutableStateOf<Song?>(null) }
    menuFor?.let { SongMenu(it, onDismiss = { menuFor = null }) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = PageGutter)) {
                Spacer(Modifier.height(28.dp))
                PageTitle(stringResource(R.string.title_library))
                Spacer(Modifier.height(16.dp))
                ShelfChips(selected = shelf, onSelect = { shelf = it })
                Spacer(Modifier.height(12.dp))
            }
        }
        when (shelf) {
            Shelf.Playlists -> playlists()
            Shelf.Songs -> songList(Shelf.Songs, onMore = { menuFor = it })
            Shelf.Albums -> albums()
            Shelf.Artists -> artists()
            Shelf.Downloads -> downloads(onMore = { menuFor = it })
            Shelf.Device -> device(onMore = { menuFor = it })
        }
    }
}

@Composable
private fun ShelfChips(selected: Shelf, onSelect: (Shelf) -> Unit) {
    LazyRow(
        modifier = Modifier.bleedGutter(),
        contentPadding = PaddingValues(horizontal = PageGutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(Shelf.entries) { item ->
            val isSelected = item == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(item) },
                label = { Text(stringResource(item.label), style = MaterialTheme.typography.labelLarge) },
                shape = CircleShape,
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true, selected = isSelected, borderColor = Color.Transparent, selectedBorderColor = Color.Transparent,
                ),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = hidara.bg2, labelColor = hidara.fg1,
                    selectedContainerColor = hidara.fg0, selectedLabelColor = hidara.bg0,
                ),
            )
        }
    }
}

@Composable
private fun Empty(shelf: Shelf, action: (@Composable () -> Unit)? = null) {
    EmptyState(
        stringResource(shelf.emptyHeading), stringResource(shelf.emptyBody),
        Modifier.padding(horizontal = PageGutter, vertical = 20.dp), action,
    )
}

/** A big row that opens a list: Liked songs, History, a playlist. */
@Composable
private fun Tile(title: String, subtitle: String?, cover: String?, icon: Int?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = PageGutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(
                    Brush.linearGradient(listOf(hidara.accent.copy(alpha = 0.55f), hidara.accent2.copy(alpha = 0.25f))),
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(icon), null, tint = hidara.fg0) }
        } else {
            Cover(cover, Modifier.size(56.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = hidara.fg2, maxLines = 1) }
        }
    }
}

private fun LazyListScope.playlists() {
    item {
        val graph = LocalContext.current.graph
        val nav = LocalNav.current
        val scope = rememberCoroutineScope()
        val playlists by graph.library.playlists.collectAsState(emptyList())
        val liked by graph.library.liked.collectAsState(emptyList())
        val signedIn by graph.account.auth.collectAsState()
        var naming by remember { mutableStateOf(false) }
        var ytm by remember { mutableStateOf(emptyList<PlaylistItem>()) }
        LaunchedEffect(signedIn) {
            ytm = if (signedIn != null) runCatching { graph.ytm.libraryPlaylists() }.getOrDefault(emptyList()) else emptyList()
        }
        if (naming) {
            NameDialog(stringResource(R.string.new_playlist), "", onDismiss = { naming = false }) { name ->
                scope.launch { nav.localPlaylist(graph.library.createPlaylist(name)) }
                naming = false
            }
        }
        Column {
            Tile(stringResource(R.string.new_playlist), null, null, R.drawable.ph_plus) { naming = true }
            Tile(
                stringResource(R.string.liked_songs),
                pluralStringResource(R.plurals.songs_count, liked.size, liked.size),
                null, R.drawable.ph_heart_fill,
            ) { graph.player.play(liked, source = null) }
            Tile(stringResource(R.string.history_open), null, null, R.drawable.ph_clock_counter_clockwise) { nav.history() }
            for (p in playlists) {
                Tile(p.name, pluralStringResource(R.plurals.songs_count, p.count, p.count), p.thumbnail, null) { nav.localPlaylist(p.id) }
            }
            if (ytm.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.from_youtube_music), style = MaterialTheme.typography.headlineSmall, color = hidara.fg0,
                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 8.dp),
                )
                for (p in ytm) Tile(p.title, p.subtitle, p.thumbnail, null) { nav.playlist(p.id) }
            }
        }
    }
}

private fun LazyListScope.songList(shelf: Shelf, onMore: (Song) -> Unit) {
    item {
        val graph = LocalContext.current.graph
        val liked by graph.library.liked.collectAsState(null)
        val current by graph.player.current.collectAsState()
        val playing by graph.player.isPlaying.collectAsState()
        val songs = liked ?: return@item
        if (songs.isEmpty()) {
            Empty(shelf)
            return@item
        }
        Column {
            Row(Modifier.padding(horizontal = PageGutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryPill(stringResource(R.string.play_all), { graph.player.play(songs) })
                PrimaryPill(stringResource(R.string.shuffle), { graph.player.play(songs, shuffle = true) })
            }
            songs.forEachIndexed { i, song ->
                SongRow(song, { graph.player.play(songs, i) }, isCurrent = current?.id == song.id, isPlaying = playing, onMore = { onMore(song) })
            }
        }
    }
}

private fun LazyListScope.albums() {
    item {
        val graph = LocalContext.current.graph
        val nav = LocalNav.current
        val albums by graph.library.savedAlbums.collectAsState(null)
        val list = albums ?: return@item
        if (list.isEmpty()) Empty(Shelf.Albums) else Column { list.forEach { ItemRow(it) { nav.album(it.id) } } }
    }
}

private fun LazyListScope.artists() {
    item {
        val graph = LocalContext.current.graph
        val nav = LocalNav.current
        val artists by graph.library.savedArtists.collectAsState(null)
        val list = artists ?: return@item
        if (list.isEmpty()) Empty(Shelf.Artists) else Column { list.forEach { ItemRow(it) { nav.artist(it.id) } } }
    }
}

private fun LazyListScope.downloads(onMore: (Song) -> Unit) {
    item {
        val graph = LocalContext.current.graph
        val scope = rememberCoroutineScope()
        val rows by graph.downloads.all.collectAsState(null)
        val done by graph.downloads.songs.collectAsState(emptyList())
        val list = rows ?: return@item
        val note = @Composable {
            Text(
                stringResource(R.string.downloads_private), style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                modifier = Modifier.padding(horizontal = PageGutter, vertical = 8.dp),
            )
        }
        if (list.isEmpty()) {
            Empty(Shelf.Downloads)
            note()
            return@item
        }
        val songs = remember(list) { mutableStateOf(emptyMap<String, Song>()) }
        LaunchedEffect(list) {
            songs.value = graph.db.songs().getAll(list.map { it.songId }).associate { it.id to it.toSong() }
        }
        Column {
            note()
            if (done.isNotEmpty()) {
                Row(Modifier.padding(horizontal = PageGutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryPill(stringResource(R.string.play_all), { graph.player.play(done, source = null) })
                    PrimaryPill(stringResource(R.string.shuffle), { graph.player.play(done, shuffle = true) })
                }
            }
            for (row in list) {
                val song = songs.value[row.songId] ?: continue
                SongRow(
                    song,
                    onClick = {
                        when (row.state) {
                            DownloadState.Done -> graph.player.play(done, done.indexOfFirst { it.id == song.id }.coerceAtLeast(0))
                            DownloadState.Failed -> scope.launch { graph.downloads.remove(song.id); graph.downloads.add(listOf(song)) }
                            else -> Unit
                        }
                    },
                    onMore = { onMore(song) },
                )
                when (row.state) {
                    DownloadState.Running, DownloadState.Queued -> LinearProgressIndicator(
                        progress = { if (row.totalBytes > 0) row.bytes.toFloat() / row.totalBytes else 0f },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter).height(2.dp),
                        color = hidara.accent,
                        trackColor = hidara.bg2,
                    )
                    DownloadState.Failed -> Text(
                        stringResource(R.string.download_failed), style = MaterialTheme.typography.bodySmall, color = hidara.danger,
                        modifier = Modifier.padding(horizontal = PageGutter),
                    )
                    DownloadState.Done -> Unit
                }
            }
        }
    }
}

private fun LazyListScope.device(onMore: (Song) -> Unit) {
    item {
        val graph = LocalContext.current.graph
        var allowed by remember { mutableStateOf(graph.device.allowed()) }
        var songs by remember { mutableStateOf<List<Song>?>(null) }
        val current by graph.player.current.collectAsState()
        val playing by graph.player.isPlaying.collectAsState()
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
        LaunchedEffect(allowed) { if (allowed) songs = graph.device.songs() }
        if (!allowed) {
            Empty(Shelf.Device) { PrimaryPill(stringResource(R.string.allow_access), { ask.launch(graph.device.permission) }) }
            return@item
        }
        val list = songs ?: return@item
        if (list.isEmpty()) {
            Text(
                stringResource(R.string.shelf_device_none), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                modifier = Modifier.padding(horizontal = PageGutter, vertical = 20.dp),
            )
            return@item
        }
        Column {
            Row(Modifier.padding(horizontal = PageGutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryPill(stringResource(R.string.play_all), { graph.player.play(list) })
                PrimaryPill(stringResource(R.string.shuffle), { graph.player.play(list, shuffle = true) })
            }
            list.forEachIndexed { i, song ->
                SongRow(song, { graph.player.play(list, i) }, isCurrent = current?.id == song.id, isPlaying = playing, onMore = { onMore(song) })
            }
        }
    }
}

/** Songs played lately, newest first. */
@Composable
fun HistoryScreen(contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val recent by graph.library.recent(300).collectAsState(null)
    val current by graph.player.current.collectAsState()
    val playing by graph.player.isPlaying.collectAsState()
    var menuFor by remember { mutableStateOf<Song?>(null) }
    menuFor?.let { SongMenu(it, onDismiss = { menuFor = null }) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { com.nimaa.hidara.ui.pages.BackBar() }
        item {
            PageTitle(stringResource(R.string.title_history), Modifier.padding(horizontal = PageGutter))
            Spacer(Modifier.height(16.dp))
        }
        val songs = recent ?: return@LazyColumn
        if (songs.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                    modifier = Modifier.padding(horizontal = PageGutter),
                )
            }
        }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, song ->
            SongRow(song, { graph.player.play(songs, i) }, isCurrent = current?.id == song.id, isPlaying = playing, onMore = { menuFor = song })
        }
    }
}
