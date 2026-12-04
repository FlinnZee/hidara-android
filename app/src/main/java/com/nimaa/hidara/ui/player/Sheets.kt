package com.nimaa.hidara.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.LyricsSource
import com.nimaa.hidara.data.lyrics.Lyrics
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.player.PlayerHub
import com.nimaa.hidara.player.QueueEntry
import com.nimaa.hidara.ui.components.LocalToast
import com.nimaa.hidara.ui.components.MenuRow
import com.nimaa.hidara.ui.components.NameDialog
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * Up next: what follows the current song. Drag to reorder, swipe or X to remove, the song menu on
 * a long press; shuffle what's coming or keep the whole queue as a playlist. Autoplay songs come last.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val player = graph.player
    val toast = LocalToast.current
    val queue by player.queue.collectAsState()
    val index by player.index.collectAsState()
    val playing by player.isPlaying.collectAsState()
    val prefs by graph.settings.prefs.collectAsState()
    var rows by remember { mutableStateOf(emptyList<QueueEntry>()) }
    LaunchedEffect(queue) { rows = queue }
    var menuFor by remember { mutableStateOf<QueueEntry?>(null) }
    var saving by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val a = rows.indexOfFirst { it.uid == from.key }
        val b = rows.indexOfFirst { it.uid == to.key }
        if (a > index && b > index) {
            rows = rows.toMutableList().apply { add(b, removeAt(a)) }
            player.move(a, b)
        }
    }
    val upNext = rows.drop(index + 1)
    val minutes = (upNext.sumOf { it.song.durationMs ?: 0L } / 60_000).toInt()

    menuFor?.let { entry ->
        SongMenu(entry.song, onDismiss = { menuFor = null }) { close ->
            if (entry.index != index) {
                MenuRow(R.drawable.ph_x, stringResource(R.string.remove_from_queue)) {
                    player.remove(entry.index)
                    close()
                }
            }
        }
    }
    if (saving) {
        val saved = stringResource(R.string.saved_playlist)
        NameDialog(stringResource(R.string.queue_save), "", onDismiss = { saving = false }) { name ->
            saving = false
            graph.scope.launch {
                graph.library.createPlaylist(name, rows.map { it.song }.distinctBy { it.id })
                toast.showSnackbar(saved)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = hidara.bg1,
    ) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.queue), style = MaterialTheme.typography.headlineSmall, color = hidara.fg0)
                    if (upNext.isNotEmpty()) {
                        Text(
                            pluralStringResource(R.plurals.queue_count, upNext.size, upNext.size, minutes),
                            style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                        )
                    }
                }
            }
            if (rows.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = PageGutter - 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QueueAction(R.drawable.ph_shuffle, stringResource(R.string.queue_shuffle), enabled = upNext.size > 1) { player.shuffleUpNext() }
                    QueueAction(R.drawable.ph_list_plus, stringResource(R.string.queue_save)) { saving = true }
                    QueueAction(R.drawable.ph_trash, stringResource(R.string.queue_clear), enabled = upNext.isNotEmpty()) { player.clearUpNext() }
                }
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(rows, key = { it.uid }) { entry ->
                    val isCurrent = entry.index == index
                    if (entry.index < index) return@items
                    ReorderableItem(reorder, key = entry.uid, enabled = !isCurrent) {
                        Column {
                            val previous = rows.getOrNull(entry.index - 1)
                            if (entry.autoplay && previous != null && !previous.autoplay) {
                                Row(Modifier.padding(start = PageGutter, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.queue_autoplay), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                                        Text(stringResource(R.string.queue_autoplay_body), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
                                    }
                                    Switch(
                                        checked = prefs.autoplay,
                                        onCheckedChange = { on -> graph.settings.update { copy(autoplay = on) } },
                                        colors = SwitchDefaults.colors(checkedTrackColor = hidara.fg0, checkedThumbColor = hidara.bg0),
                                    )
                                }
                            }
                            val row = @Composable {
                                SongRow(
                                    entry.song,
                                    onClick = { player.skipTo(entry.index) },
                                    modifier = Modifier.background(hidara.bg1),
                                    swipeToQueue = false,
                                    isCurrent = isCurrent,
                                    isPlaying = playing,
                                    onMore = { menuFor = entry },
                                    trailing = {
                                        if (!isCurrent) {
                                            Icon(
                                                painterResource(R.drawable.ph_dots_six_vertical),
                                                stringResource(R.string.reorder),
                                                tint = hidara.fg2,
                                                modifier = Modifier.draggableHandle().padding(8.dp),
                                            )
                                        }
                                    },
                                )
                            }
                            if (isCurrent) {
                                row()
                            } else {
                                // Swipe a song away to take it out of the queue
                                val swipe = rememberSwipeToDismissBoxState()
                                LaunchedEffect(swipe.currentValue) {
                                    if (swipe.currentValue != SwipeToDismissBoxValue.Settled) player.remove(entry.index)
                                }
                                SwipeToDismissBox(
                                    state = swipe,
                                    backgroundContent = {
                                        Box(
                                            Modifier.fillMaxSize().background(hidara.danger.copy(alpha = 0.22f)).padding(horizontal = PageGutter),
                                            contentAlignment = if (swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                                        ) { Icon(painterResource(R.drawable.ph_trash), stringResource(R.string.remove), tint = hidara.fg0) }
                                    },
                                ) { row() }
                            }
                        }
                    }
                }
                if (rows.size <= index + 1) {
                    item {
                        Text(
                            stringResource(R.string.queue_empty), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                            modifier = Modifier.padding(PageGutter),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueAction(icon: Int, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Icon(painterResource(icon), null, tint = if (enabled) hidara.fg0 else hidara.fg2, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) hidara.fg0 else hidara.fg2)
    }
}

/** Stop playing after a while, or at the end of this song. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepSheet(onDismiss: () -> Unit) {
    val sleepAt by PlayerHub.sleepAt.collectAsState()
    val atEnd by PlayerHub.sleepAtSongEnd.collectAsState()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = hidara.bg1) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                stringResource(R.string.sleep_title), style = MaterialTheme.typography.headlineSmall, color = hidara.fg0,
                modifier = Modifier.padding(horizontal = PageGutter, vertical = 8.dp),
            )
            for (minutes in listOf(15, 30, 45, 60, 90)) {
                MenuRow(R.drawable.ph_moon, stringResource(R.string.minutes_short, minutes)) {
                    PlayerHub.sleepAtSongEnd.value = false
                    PlayerHub.sleepAt.value = System.currentTimeMillis() + minutes * 60_000L
                    onDismiss()
                }
            }
            MenuRow(R.drawable.ph_music_notes, stringResource(R.string.sleep_end_of_song)) {
                PlayerHub.sleepAt.value = null
                PlayerHub.sleepAtSongEnd.value = true
                onDismiss()
            }
            if (sleepAt != null || atEnd) {
                MenuRow(R.drawable.ph_x, stringResource(R.string.sleep_off)) {
                    PlayerHub.sleepAt.value = null
                    PlayerHub.sleepAtSongEnd.value = false
                    onDismiss()
                }
            }
        }
    }
}

/** Where the lyrics come from, and their timing, for when they're off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSourceSheet(
    song: Song,
    offsetMs: Long,
    onLyrics: (Lyrics) -> Unit,
    onOffset: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = hidara.bg1) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                stringResource(R.string.lyrics_sources), style = MaterialTheme.typography.headlineSmall, color = hidara.fg0,
                modifier = Modifier.padding(horizontal = PageGutter, vertical = 8.dp),
            )
            SourceRow(stringResource(R.string.lyrics_lrclib), stringResource(R.string.lyrics_lrclib_body)) {
                scope.launch { onLyrics(graph.lyrics.from(song, LyricsSource.Lrclib)) }
                onDismiss()
            }
            SourceRow(stringResource(R.string.lyrics_youtube), stringResource(R.string.lyrics_youtube_body)) {
                scope.launch { onLyrics(graph.lyrics.from(song, LyricsSource.YouTube)) }
                onDismiss()
            }
            SourceRow(stringResource(R.string.lyrics_search_again), null) {
                scope.launch { onLyrics(graph.lyrics.get(song, graph.settings.prefs.value.lyricsSource, refresh = true).lyrics) }
                onDismiss()
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = PageGutter), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.lyrics_offset, "%+.2f".format(offsetMs / 1000f)),
                    style = MaterialTheme.typography.bodyLarge, color = hidara.fg0, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onOffset(offsetMs - 250) }) { Text(stringResource(R.string.lyrics_earlier), color = hidara.fg1) }
                TextButton(onClick = { onOffset(offsetMs + 250) }) { Text(stringResource(R.string.lyrics_later), color = hidara.fg1) }
            }
        }
    }
}

@Composable
private fun SourceRow(title: String, body: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = PageGutter, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
        body?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = hidara.fg2) }
    }
}
