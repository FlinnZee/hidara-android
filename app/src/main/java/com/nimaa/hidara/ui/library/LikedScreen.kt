package com.nimaa.hidara.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.components.LocalToast
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.pages.BackBar
import com.nimaa.hidara.ui.pages.CollectionHeader
import com.nimaa.hidara.ui.pages.HeaderIcon
import com.nimaa.hidara.ui.pages.totalMinutes
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch

/** How Liked songs is ordered. */
enum class LikedSort(val label: Int) { Recent(R.string.sort_recent), Title(R.string.sort_title), Artist(R.string.sort_artist) }

/** Liked songs as a page of its own: play, shuffle, find, sort, queue, download. */
@Composable
fun LikedScreen(contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val toast = LocalToast.current
    val liked by graph.library.liked.collectAsState(null)
    val current by graph.player.current.collectAsState()
    val playing by graph.player.isPlaying.collectAsState()
    var find by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(LikedSort.Recent) }
    var menuFor by remember { mutableStateOf<Song?>(null) }
    menuFor?.let { SongMenu(it, onDismiss = { menuFor = null }) }
    val queued = stringResource(R.string.added_all_to_queue)
    val all = liked.orEmpty()
    val songs = remember(all, find, sort) {
        val words = find.trim()
        val matched = if (words.isEmpty()) all else all.filter {
            it.title.contains(words, ignoreCase = true) || it.artistLine.contains(words, ignoreCase = true) ||
                it.album?.title?.contains(words, ignoreCase = true) == true
        }
        when (sort) {
            LikedSort.Recent -> matched
            LikedSort.Title -> matched.sortedBy { it.title.lowercase() }
            LikedSort.Artist -> matched.sortedBy { it.artistLine.lowercase() }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { BackBar() }
        item {
            CollectionHeader(
                title = stringResource(R.string.liked_songs),
                cover = null,
                lines = listOf(
                    listOf(
                        pluralStringResource(R.plurals.songs_count, all.size, all.size),
                        stringResource(R.string.minutes_short, totalMinutes(all.map { it.durationMs })),
                    ).joinToString(" · "),
                ),
                onPlay = if (songs.isEmpty()) null else { { graph.player.play(songs, source = null) } },
                onShuffle = if (songs.isEmpty()) null else { { graph.player.play(songs, source = null, shuffle = true) } },
                art = {
                    Box(
                        Modifier.size(180.dp).clip(MaterialTheme.shapes.large).background(
                            Brush.linearGradient(listOf(hidara.accent.copy(alpha = 0.7f), hidara.accent2.copy(alpha = 0.35f))),
                        ),
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(R.drawable.ph_heart_fill), null, tint = hidara.fg0, modifier = Modifier.size(72.dp)) }
                },
            ) {
                if (songs.isNotEmpty()) {
                    HeaderIcon(R.drawable.ph_list_plus, stringResource(R.string.add_all_to_queue), {
                        graph.player.addToQueue(songs)
                        graph.scope.launch { toast.showSnackbar(queued) }
                    })
                    HeaderIcon(R.drawable.ph_download_simple, stringResource(R.string.download_all), {
                        graph.scope.launch { graph.downloads.add(songs) }
                    })
                }
            }
        }
        if (all.size > 6) {
            item {
                FindAndSort(find, { find = it }, LikedSort.entries.map { it.label }, sort.ordinal, { sort = LikedSort.entries[it] })
            }
        }
        if (liked != null && all.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.liked_empty), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 16.dp),
                )
            }
        }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, song ->
            SongRow(
                song, onClick = { graph.player.play(songs, i, null) },
                isCurrent = current?.id == song.id, isPlaying = playing, onMore = { menuFor = song },
            )
        }
    }
}

/** A search box for a long list, with sort chips under it (labels in order). Used by Liked songs and playlists. */
@Composable
fun FindAndSort(find: String, onFind: (String) -> Unit, sorts: List<Int>, sorted: Int, onSort: (Int) -> Unit) {
    TextField(
        value = find,
        onValueChange = onFind,
        singleLine = true,
        shape = CircleShape,
        placeholder = { Text(stringResource(R.string.find_in_list), color = hidara.fg2) },
        leadingIcon = { Icon(painterResource(R.drawable.ph_magnifying_glass), null, tint = hidara.fg2) },
        trailingIcon = {
            if (find.isNotEmpty()) {
                IconButton(onClick = { onFind("") }) { Icon(painterResource(R.drawable.ph_x), stringResource(R.string.clear_search), tint = hidara.fg2) }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = hidara.bg2, unfocusedContainerColor = hidara.bg2,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            cursorColor = hidara.fg0, focusedTextColor = hidara.fg0, unfocusedTextColor = hidara.fg0,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp),
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = PageGutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        itemsIndexed(sorts) { i, label ->
            FilterChip(
                selected = sorted == i,
                onClick = { onSort(i) },
                label = { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) },
                shape = CircleShape,
                border = FilterChipDefaults.filterChipBorder(true, sorted == i, Color.Transparent, Color.Transparent),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = hidara.bg2, labelColor = hidara.fg1,
                    selectedContainerColor = hidara.fg0, selectedLabelColor = hidara.bg0,
                ),
            )
        }
    }
}
