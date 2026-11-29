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
                        HeaderIcon(R.drawable.ph_download_simple, stringResource(R.string.download_all), {
                            scope.launch { graph.downloads.add(songs) }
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
    val name = playlist?.name.orEmpty()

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
                HeaderIcon(R.drawable.ph_download_simple, stringResource(R.string.download_all), { scope.launch { graph.downloads.add(songs) } })
            }
            if (stored != null && songs.isEmpty()) {
                Text(
                    stringResource(R.string.empty_playlist), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 16.dp),
                )
            }
        }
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
}
