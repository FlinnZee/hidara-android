package com.nimaa.hidara.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.LyricsSource
import com.nimaa.hidara.data.lyrics.Lyrics
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.player.PlayerHub
import com.nimaa.hidara.player.QueueEntry
import com.nimaa.hidara.ui.components.MenuRow
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Up next: what follows the current song. Drag to reorder, X to remove, autoplay songs last. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(onDismiss: () -> Unit) {
    val graph = LocalContext.current.graph
    val player = graph.player
    val queue by player.queue.collectAsState()
    val index by player.index.collectAsState()
    val playing by player.isPlaying.collectAsState()
    val prefs by graph.settings.prefs.collectAsState()
    var rows by remember { mutableStateOf(emptyList<QueueEntry>()) }
    LaunchedEffect(queue) { rows = queue }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val a = rows.indexOfFirst { it.uid == from.key }
        val b = rows.indexOfFirst { it.uid == to.key }
        if (a > index && b > index) {
            rows = rows.toMutableList().apply { add(b, removeAt(a)) }
            player.move(a, b)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = hidara.bg1,
    ) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.queue), style = MaterialTheme.typography.headlineSmall, color = hidara.fg0, modifier = Modifier.weight(1f))
                TextButton(onClick = player::clearUpNext) { Text(stringResource(R.string.queue_clear), color = hidara.fg1) }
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
                            SongRow(
                                entry.song,
                                onClick = { player.skipTo(entry.index) },
                                isCurrent = isCurrent,
                                isPlaying = playing,
                                trailing = {
                                    if (!isCurrent) {
                                        IconButton(onClick = { player.remove(entry.index) }) {
                                            Icon(painterResource(R.drawable.ph_x), stringResource(R.string.remove), tint = hidara.fg2, modifier = Modifier.size(18.dp))
                                        }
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
