package com.nimaa.hidara.ui.pages

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.Load
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.ErrorState
import com.nimaa.hidara.ui.components.LocalToast
import com.nimaa.hidara.ui.components.MenuRow
import com.nimaa.hidara.ui.components.NameDialog
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.SkeletonRows
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.rememberLoad
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** A YouTube Music playlist (or a mix, or the account's own). */
@Composable
fun PlaylistScreen(id: String, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val graph = context.graph
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val page = rememberLoad(id) { graph.music.playlist(id) }
    val current by graph.player.current.collectAsState()
    val playing by graph.player.isPlaying.collectAsState()
    var menuFor by remember { mutableStateOf<Song?>(null) }
    menuFor?.let { SongMenu(it, onDismiss = { menuFor = null }) }
    val queued = stringResource(R.string.added_all_to_queue)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { BackBar() }
        when (val state = page.state) {
            is Load.Loading -> item { SkeletonRows(10) }
            is Load.Failed -> item { ErrorState(state.message, page.retry) }
            is Load.Ready -> {
                val playlist = state.value
                val songs = playlist.songs
                val source = playlist.playlist.title
                item {
                    CollectionHeader(
                        title = playlist.playlist.title,
                        cover = playlist.playlist.thumbnail,
                        lines = listOfNotNull(
                            playlist.author ?: playlist.playlist.subtitle,
                            listOfNotNull(
                                pluralStringResource(R.plurals.songs_count, songs.size, songs.size),
                                stringResource(R.string.minutes_short, totalMinutes(songs.map { it.durationMs })),
                            ).joinToString(" · "),
                        ),
                        onPlay = if (songs.isEmpty()) null else { { graph.player.play(songs, source = source) } },
                        onShuffle = if (songs.isEmpty()) null else { { graph.player.play(songs, source = source, shuffle = true) } },
                    ) {
                        val saved = stringResource(R.string.saved_playlist)
                        HeaderIcon(R.drawable.ph_plus, stringResource(R.string.save_playlist), {
                            scope.launch {
                                graph.library.createPlaylist(source, songs, ytmId = id, thumbnail = playlist.playlist.thumbnail)
                                toast.showSnackbar(saved)
                            }
                        })
                        HeaderIcon(R.drawable.ph_list_plus, stringResource(R.string.add_all_to_queue), {
                            graph.player.addToQueue(songs)
                            graph.scope.launch { toast.showSnackbar(queued) }
                        })
                        HeaderIcon(R.drawable.ph_download_simple, stringResource(R.string.download_all), {
                            graph.scope.launch { graph.downloads.add(songs) }
                        })
                    }
                }
                itemsIndexed(songs, key = { i, s -> "$i${s.id}" }) { i, song ->
                    SongRow(
                        song, onClick = { graph.player.play(songs, i, source) },
                        isCurrent = current?.id == song.id, isPlaying = playing, onMore = { menuFor = song },
                    )
                }
            }
        }
    }
}

/** A playlist kept on this phone: reorder by dragging the handle, rename, delete. */
@Composable
fun LocalPlaylistScreen(id: Long, contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val playlist by graph.db.playlists().observe(id).collectAsState(null)
    val stored by graph.library.playlistSongs(id).collectAsState(null)
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    LaunchedEffect(stored) { stored?.let { songs = it } }
    val current by graph.player.current.collectAsState()
    val playing by graph.player.isPlaying.collectAsState()
    var menuFor by remember { mutableStateOf<Int?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var find by rememberSaveable { mutableStateOf("") }
    val name = playlist?.name.orEmpty()
    val toast = LocalToast.current
    val queued = stringResource(R.string.added_all_to_queue)
    val filtering = find.isNotBlank()
    val shown = if (!filtering) songs else songs.filter {
        it.title.contains(find.trim(), ignoreCase = true) || it.artistLine.contains(find.trim(), ignoreCase = true)
    }
    // Songs to add: a radio from one of the playlist's songs, a different one each time it's refreshed
    var suggestSeed by remember { mutableIntStateOf(0) }
    var suggestions by remember { mutableStateOf(emptyList<Song>()) }
    LaunchedEffect(id, suggestSeed, songs.isEmpty()) {
        val pool = songs.filterNot { it.isLocalFile }
        if (pool.isEmpty()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        val seed = pool[(suggestSeed + pool.size - 1) % pool.size]
        val have = songs.map { it.id }.toSet()
        suggestions = runCatching { graph.music.next(seed.id).songs }.getOrDefault(emptyList())
            .filter { it.id !in have && !it.isVideo }.distinctBy { it.id }.take(8)
    }

    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        // The header is item 0 and 1 in the list
        val a = from.index - 2
        val b = to.index - 2
        if (a in songs.indices && b in songs.indices) songs = songs.toMutableList().apply { add(b, removeAt(a)) }
    }

    menuFor?.let { index ->
        songs.getOrNull(index)?.let { song ->
            SongMenu(song, onDismiss = { menuFor = null }) { close ->
                MenuRow(R.drawable.ph_trash, stringResource(R.string.remove_from_playlist)) {
                    val next = songs.toMutableList().apply { removeAt(index) }
                    songs = next
                    scope.launch { graph.library.setPlaylistOrder(id, next.map { it.id }) }
                    close()
                }
            }
        }
    }
    if (renaming) {
        NameDialog(stringResource(R.string.rename), name, onDismiss = { renaming = false }) { newName ->
            scope.launch { graph.library.renamePlaylist(id, newName) }
            renaming = false
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            containerColor = hidara.bg1,
            text = { Text(stringResource(R.string.delete_playlist_confirm, name), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launch {
                        graph.library.deletePlaylist(id)
                        nav.back()
                    }
                }) { Text(stringResource(R.string.delete), color = hidara.danger) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item(key = "bar") {
            BackBar {
                HeaderIcon(R.drawable.ph_pencil_simple, stringResource(R.string.rename), { renaming = true })
                HeaderIcon(R.drawable.ph_trash, stringResource(R.string.delete_playlist), { deleting = true })
            }
        }
        item(key = "header") {
            CollectionHeader(
                title = name,
                cover = playlist?.thumbnail ?: songs.firstOrNull()?.thumbnail,
                lines = listOf(
                    listOf(
                        pluralStringResource(R.plurals.songs_count, songs.size, songs.size),
                        stringResource(R.string.minutes_short, totalMinutes(songs.map { it.durationMs })),
                    ).joinToString(" · "),
                ),
                onPlay = if (songs.isEmpty()) null else { { graph.player.play(songs, source = name) } },
                onShuffle = if (songs.isEmpty()) null else { { graph.player.play(songs, source = name, shuffle = true) } },
            ) {
                if (songs.isNotEmpty()) {
                    HeaderIcon(R.drawable.ph_list_plus, stringResource(R.string.add_all_to_queue), {
                        graph.player.addToQueue(songs)
                        graph.scope.launch { toast.showSnackbar(queued) }
                    })
                }
                HeaderIcon(R.drawable.ph_download_simple, stringResource(R.string.download_all), { graph.scope.launch { graph.downloads.add(songs) } })
            }
            if (songs.size > 8) {
                com.nimaa.hidara.ui.library.FindAndSort(find, { find = it }, emptyList(), 0, {})
            }
            if (stored != null && songs.isEmpty()) {
                Text(
                    stringResource(R.string.empty_playlist), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 16.dp),
                )
            }
        }
        if (filtering) {
            // Found songs only; reordering waits until the search is cleared
            itemsIndexed(shown, key = { i, s -> "f$i${s.id}" }) { i, song ->
                SongRow(
                    song, onClick = { graph.player.play(shown, i, name) },
                    isCurrent = current?.id == song.id, isPlaying = playing, onMore = { menuFor = songs.indexOf(song) },
                )
            }
        } else {
            itemsIndexed(songs, key = { i, s -> s.id + "#" + songs.subList(0, i).count { it.id == s.id } }) { i, song ->
                ReorderableItem(reorder, key = song.id + "#" + songs.subList(0, i).count { it.id == song.id }) {
                    SongRow(
                        song, onClick = { graph.player.play(songs, i, name) },
                        isCurrent = current?.id == song.id, isPlaying = playing, onMore = { menuFor = i },
                        trailing = {
                            Row(Modifier.draggableHandle(onDragStopped = {
                                scope.launch { graph.library.setPlaylistOrder(id, songs.map { it.id }) }
                            }).padding(8.dp)) {
                                Icon(painterResource(R.drawable.ph_dots_six_vertical), stringResource(R.string.reorder), tint = hidara.fg2)
                            }
                        },
                    )
                }
            }
        }
        if (!filtering && suggestions.isNotEmpty()) {
            item(key = "suggest") {
                Row(
                    Modifier.fillMaxWidth().padding(start = PageGutter, end = 8.dp, top = 24.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.playlist_suggest), style = MaterialTheme.typography.titleLarge, color = hidara.fg0)
                        Text(stringResource(R.string.playlist_suggest_body), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
                    }
                    TextButton(onClick = { suggestSeed++ }) { Text(stringResource(R.string.refresh), color = hidara.fg1) }
                }
            }
            itemsIndexed(suggestions, key = { _, s -> "s" + s.id }) { _, song ->
                SongRow(
                    song, onClick = { graph.player.play(listOf(song)) },
                    trailing = {
                        IconButton(onClick = {
                            suggestions = suggestions - song
                            graph.scope.launch {
                                graph.library.addToPlaylist(id, listOf(song))
                                playlist?.ytmId?.let { runCatching { graph.ytm.addToPlaylist(it, listOf(song)) } }
                            }
                        }) {
                            Icon(painterResource(R.drawable.ph_plus), stringResource(R.string.add_to_this_playlist), tint = hidara.fg0)
                        }
                    },
                )
            }
        }
    }
}
