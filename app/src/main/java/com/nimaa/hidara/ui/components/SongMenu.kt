package com.nimaa.hidara.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.db.DownloadState
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch

/** Short confirmations ("Added to the queue") at the bottom of the screen. */
val LocalToast = staticCompositionLocalOf<SnackbarHostState> { SnackbarHostState() }

/** Liking a song here and, when signed in, on YouTube Music. */
suspend fun setLiked(context: Context, song: Song, liked: Boolean) {
    context.graph.library.setLiked(song, liked)
    context.graph.ytm.rate(song, liked)
}

fun shareSong(context: Context, song: Song) {
    if (song.isLocalFile) return
    val text = "${song.title} – ${song.artistLine}\nhttps://music.youtube.com/watch?v=${song.id}"
    context.startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null),
    )
}

/** Everything that can be done with one song, as a sheet. [extra] adds context actions (remove from playlist). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenu(song: Song, onDismiss: () -> Unit, extra: (@Composable (close: () -> Unit) -> Unit)? = null) {
    val context = LocalContext.current
    val graph = context.graph
    val nav = LocalNav.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val liked by graph.library.likedIds.collectAsState(emptySet())
    val download by graph.downloads.observe(song.id).collectAsState(null)
    var picking by remember { mutableStateOf(false) }
    val isLiked = song.id in liked

    fun close() = onDismiss()
    // Work started from the sheet outlives it: the sheet's own scope ends the moment it closes
    val app = graph.scope
    fun say(text: String) = app.launch { toast.showSnackbar(text) }

    if (picking) {
        AddToPlaylistSheet(listOf(song), onDismiss = { picking = false; close() })
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = hidara.bg1) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
            Row(Modifier.padding(horizontal = PageGutter, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song.thumbnail, Modifier.size(52.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = hidara.fg2, maxLines = 1)
                }
            }
            Spacer(Modifier.height(14.dp))
            // The four things done most, as round buttons
            val downloading = stringResource(R.string.download_started)
            val saved = download?.state == DownloadState.Done || download?.state == DownloadState.Running
            Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter - 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundAction(
                    if (isLiked) R.drawable.ph_heart_fill else R.drawable.ph_heart,
                    stringResource(if (isLiked) R.string.unlike else R.string.like),
                    active = isLiked,
                ) { app.launch { setLiked(context, song, !isLiked) }; close() }
                if (!song.isLocalFile) {
                    RoundAction(
                        if (saved) R.drawable.ph_check_circle_fill else R.drawable.ph_download_simple,
                        stringResource(if (saved) R.string.remove_download else R.string.download),
                        active = saved,
                    ) {
                        if (saved) app.launch { graph.downloads.remove(song.id) } else {
                            app.launch { graph.downloads.add(listOf(song)) }
                            say(downloading)
                        }
                        close()
                    }
                }
                RoundAction(R.drawable.ph_plus, stringResource(R.string.playlist_short)) { picking = true }
                if (!song.isLocalFile) {
                    RoundAction(R.drawable.ph_share_network, stringResource(R.string.share)) { shareSong(context, song); close() }
                }
            }
            Spacer(Modifier.height(10.dp))
            val playNext = stringResource(R.string.playing_next)
            val queued = stringResource(R.string.added_to_queue)
            MenuRow(R.drawable.ph_queue, stringResource(R.string.play_next)) {
                graph.player.playNext(listOf(song)); say(playNext); close()
            }
            MenuRow(R.drawable.ph_list_plus, stringResource(R.string.add_to_queue)) {
                graph.player.addToQueue(listOf(song)); say(queued); close()
            }
            if (!song.isLocalFile) {
                MenuRow(R.drawable.ph_radio, stringResource(R.string.start_radio)) {
                    graph.player.radio(song); close()
                }
            }
            song.album?.takeIf { !it.id.startsWith("localalbum") }?.let { album ->
                MenuRow(R.drawable.ph_folder, stringResource(R.string.go_to_album)) { nav.album(album.id); close() }
            }
            song.artists.firstOrNull { it.id != null }?.let { artist ->
                MenuRow(R.drawable.ph_user_circle, stringResource(R.string.go_to_artist, artist.name)) {
                    nav.artist(artist.id!!); close()
                }
            }
            extra?.invoke { close() }
        }
    }
}

/** A round button with its label under it, for the song menu's top row. */
@Composable
private fun RoundAction(icon: Int, label: String, active: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.width(80.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (active) hidara.accent.copy(alpha = 0.2f) else hidara.bg2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, tint = if (active) hidara.accent else hidara.fg0, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = hidara.fg1, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MenuRow(icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = PageGutter, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = hidara.fg1, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = hidara.fg0)
    }
}

/** Pick a playlist (or make one) for [songs]. YouTube Music playlists show too when signed in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(songs: List<Song>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val playlists by graph.library.playlists.collectAsState(emptyList())
    var naming by remember { mutableStateOf(false) }
    // Saved on the app's scope: this sheet closes straight away, and its own scope would cancel the save
    val app = graph.scope
    // Which playlists already hold these songs (all of them), marked with a tick
    var holding by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(playlists, songs) {
        holding = playlists.filter { p -> graph.library.playlistSongIds(p.id).containsAll(songs.map { it.id }) }.map { it.id }.toSet()
    }

    if (naming) {
        NameDialog(
            title = stringResource(R.string.new_playlist),
            initial = "",
            onDismiss = { naming = false },
            onSave = { name ->
                app.launch {
                    graph.library.createPlaylist(name, songs)
                    toast.showSnackbar(context.getString(R.string.added_to, name))
                }
                naming = false
                onDismiss()
            },
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = hidara.bg1) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                stringResource(R.string.add_to_playlist), style = MaterialTheme.typography.headlineSmall, color = hidara.fg0,
                modifier = Modifier.padding(horizontal = PageGutter, vertical = 8.dp),
            )
            MenuRow(R.drawable.ph_plus, stringResource(R.string.new_playlist)) { naming = true }
            for (playlist in playlists) {
                val has = playlist.id in holding
                MenuRow(if (has) R.drawable.ph_check_circle_fill else R.drawable.ph_music_notes, playlist.name) {
                    app.launch {
                        val added = graph.library.addToPlaylist(playlist.id, songs)
                        if (added.isNotEmpty()) playlist.ytmId?.let { runCatching { graph.ytm.addToPlaylist(it, added) } }
                        toast.showSnackbar(
                            if (added.isEmpty()) context.getString(R.string.already_in, playlist.name)
                            else context.getString(R.string.added_to, playlist.name),
                        )
                    }
                    onDismiss()
                }
            }
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hidara.bg1,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.playlist_name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
