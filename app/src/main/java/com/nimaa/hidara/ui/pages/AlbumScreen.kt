package com.nimaa.hidara.ui.pages

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.Shelf
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.Load
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.ErrorState
import com.nimaa.hidara.ui.components.ShelfRow
import com.nimaa.hidara.ui.components.SkeletonRows
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.rememberLoad
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch

@Composable
fun AlbumScreen(id: String, contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val page = rememberLoad(id) { graph.music.album(id) }
    val saved by graph.library.isAlbumSaved(id).collectAsState(false)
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
                val album = state.value
                val songs = album.songs
                val source = album.album.title
                item {
                    CollectionHeader(
                        title = album.album.title,
                        cover = album.album.thumbnail,
                        lines = listOfNotNull(
                            album.album.artistLine.ifBlank { null },
                            listOfNotNull(
                                album.album.year,
                                pluralStringResource(R.plurals.songs_count, songs.size, songs.size),
                                stringResource(R.string.minutes_short, totalMinutes(songs.map { it.durationMs })),
                            ).joinToString(" · "),
                        ),
                        onPlay = { graph.player.play(songs, source = source) },
                        onShuffle = { graph.player.play(songs, source = source, shuffle = true) },
                        onSubtitle = album.album.artists.firstOrNull { it.id != null }?.let { a -> { nav.artist(a.id!!) } },
                    ) {
                        HeaderIcon(
                            if (saved) R.drawable.ph_bookmark_simple_fill else R.drawable.ph_bookmark_simple,
                            stringResource(if (saved) R.string.saved_album else R.string.save_album),
                            { scope.launch { graph.library.setAlbumSaved(album.album, !saved) } },
                            tint = if (saved) hidara.accent else hidara.fg1,
                        )
                        val queued = stringResource(R.string.added_all_to_queue)
                        val toast = com.nimaa.hidara.ui.components.LocalToast.current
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
                        song,
                        onClick = { graph.player.play(songs, i, source) },
                        isCurrent = current?.id == song.id,
                        isPlaying = playing,
                        onMore = { menuFor = song },
                    )
                }
                if (album.otherVersions.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(28.dp))
                        ShelfRow(Shelf(stringResource(R.string.other_versions), album.otherVersions), onItem = { nav.album(it.id) })
                    }
                }
            }
        }
    }
}
