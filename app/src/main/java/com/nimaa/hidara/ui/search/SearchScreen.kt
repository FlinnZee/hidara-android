package com.nimaa.hidara.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.data.model.AlbumItem
import com.nimaa.hidara.data.model.ArtistItem
import com.nimaa.hidara.data.model.MusicItem
import com.nimaa.hidara.data.model.PlaylistItem
import com.nimaa.hidara.data.model.SearchFilter
import com.nimaa.hidara.data.model.SearchPage
import com.nimaa.hidara.data.model.Song
import com.nimaa.hidara.data.model.Suggestions
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.Load
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.Cover
import com.nimaa.hidara.ui.components.ErrorState
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PageTitle
import com.nimaa.hidara.ui.components.SectionTitle
import com.nimaa.hidara.ui.components.ShelfRow
import com.nimaa.hidara.ui.components.SkeletonRows
import com.nimaa.hidara.ui.components.SongMenu
import com.nimaa.hidara.ui.components.SongRow
import com.nimaa.hidara.ui.home.openItem
import com.nimaa.hidara.ui.rememberLoad
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FILTERS = listOf(
    SearchFilter.All to R.string.filter_all,
    SearchFilter.Songs to R.string.filter_songs,
    SearchFilter.Albums to R.string.filter_albums,
    SearchFilter.Artists to R.string.filter_artists,
    SearchFilter.Playlists to R.string.filter_playlists,
    SearchFilter.Videos to R.string.filter_videos,
)

@Composable
fun SearchScreen(contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val nav = LocalNav.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.All) }
    val recent by graph.library.recentSearches.collectAsState(emptyList())
    var suggestions by remember { mutableStateOf(Suggestions()) }

    fun submit(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        query = q
        submitted = q
        focus.clearFocus(force = true)
        keyboard?.hide()
        // Compose's controller doesn't always win against the keyboard; ask the system directly too
        view.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
        scope.launch { graph.library.rememberSearch(q) }
    }

    BackHandler(enabled = submitted != null) {
        submitted = null
        filter = SearchFilter.All
    }

    // Suggestions and instant results as you type; a longer pause starts the full search,
    // so it's usually there already when Search is pressed
    LaunchedEffect(query, submitted) {
        if (submitted != null || query.isBlank()) {
            suggestions = Suggestions()
            return@LaunchedEffect
        }
        delay(120)
        suggestions = runCatching { graph.music.suggestions(query) }.getOrDefault(Suggestions())
        delay(380)
        graph.music.prefetch(query)
    }
    // The Songs tab, ready before it's tapped
    LaunchedEffect(submitted) { submitted?.let { graph.music.prefetch(it, SearchFilter.Songs) } }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Column(Modifier.padding(horizontal = PageGutter)) {
            Spacer(Modifier.height(28.dp))
            PageTitle(stringResource(R.string.title_search))
            Spacer(Modifier.height(16.dp))
            TextField(
                value = query,
                onValueChange = {
                    query = it
                    if (submitted != null && it != submitted) submitted = null
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = CircleShape,
                textStyle = MaterialTheme.typography.bodyLarge,
                placeholder = { Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(R.drawable.ph_magnifying_glass), null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = ""; submitted = null }) {
                            Icon(painterResource(R.drawable.ph_x), stringResource(R.string.clear_search))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = hidara.bg2,
                    unfocusedContainerColor = hidara.bg2,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = hidara.fg0,
                    focusedTextColor = hidara.fg0,
                    unfocusedTextColor = hidara.fg0,
                    focusedPlaceholderColor = hidara.fg2,
                    unfocusedPlaceholderColor = hidara.fg2,
                    focusedLeadingIconColor = hidara.fg0,
                    unfocusedLeadingIconColor = hidara.fg2,
                    focusedTrailingIconColor = hidara.fg1,
                    unfocusedTrailingIconColor = hidara.fg2,
                ),
            )
        }
        val q = submitted
        if (q == null) {
            Suggestions(
                query = query,
                suggestions = suggestions,
                recent = recent,
                contentPadding = contentPadding,
                onPick = ::submit,
                onItem = { item ->
                    graph.scope.launch { graph.library.rememberSearch(query.trim()) }
                    focus.clearFocus(force = true)
                    view.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
                    if (item is Song) graph.player.play(listOf(item)) else openItem(item, nav, graph.player)
                },
                onForget = { scope.launch { graph.library.forgetSearch(it) } },
                onClear = { scope.launch { graph.library.clearSearches() } },
            )
        } else {
            Spacer(Modifier.height(12.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FILTERS) { (f, label) ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) },
                        shape = CircleShape,
                        border = FilterChipDefaults.filterChipBorder(true, filter == f, Color.Transparent, Color.Transparent),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = hidara.bg2, labelColor = hidara.fg1,
                            selectedContainerColor = hidara.fg0, selectedLabelColor = hidara.bg0,
                        ),
                    )
                }
            }
            Results(q, filter, contentPadding)
        }
    }
}

@Composable
private fun Suggestions(
    query: String,
    suggestions: Suggestions,
    recent: List<String>,
    contentPadding: PaddingValues,
    onPick: (String) -> Unit,
    onItem: (MusicItem) -> Unit,
    onForget: (String) -> Unit,
    onClear: () -> Unit,
) {
    val matching = if (query.isBlank()) recent else recent.filter { it.contains(query, ignoreCase = true) }.take(3)
    LazyColumn(contentPadding = contentPadding) {
        if (query.isBlank() && recent.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = 8.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleMedium, color = hidara.fg1, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClear) { Text(stringResource(R.string.search_clear_recent), color = hidara.fg2) }
                }
            }
        }
        items(matching, key = { "r$it" }) { text ->
            SuggestionRow(text, R.drawable.ph_clock_counter_clockwise, onClick = { onPick(text) }) {
                IconButton(onClick = { onForget(text) }) {
                    Icon(painterResource(R.drawable.ph_x), stringResource(R.string.search_forget, text), tint = hidara.fg2, modifier = Modifier.size(18.dp))
                }
            }
        }
        // Songs, artists and albums that already match, first (above the keyboard): one tap plays or opens them
        items(suggestions.items, key = { "i" + it.id }) { item -> ItemRow(item, onClick = { onItem(item) }) }
        items(suggestions.texts.filter { it !in matching }, key = { "s$it" }) { text ->
            SuggestionRow(text, R.drawable.ph_magnifying_glass, onClick = { onPick(text) })
        }
    }
}

@Composable
private fun SuggestionRow(text: String, icon: Int, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = PageGutter, end = 8.dp).height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = hidara.fg2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = hidara.fg0, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
private fun Results(query: String, filter: SearchFilter, contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val nav = LocalNav.current
    val current by graph.player.current.collectAsState()
    val playing by graph.player.isPlaying.collectAsState()
    val results = rememberLoad(query to filter, ready = { graph.music.cached(query, filter) }) { graph.music.search(query, filter) }
    var menuFor by remember { mutableStateOf<Song?>(null) }
    menuFor?.let { SongMenu(it, onDismiss = { menuFor = null }) }

    when (val state = results.state) {
        is Load.Loading -> SkeletonRows(8)
        is Load.Failed -> {
            Spacer(Modifier.height(24.dp))
            ErrorState(state.message, results.retry)
        }
        is Load.Ready -> {
            val page: SearchPage = state.value
            val shelves = page.shelves
            if (page.top == null && shelves.all { it.items.isEmpty() }) {
                Text(
                    stringResource(R.string.search_nothing, query),
                    style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 24.dp),
                )
                return
            }
            LazyColumn(contentPadding = contentPadding) {
                item { Spacer(Modifier.height(12.dp)) }
                page.top?.let { top ->
                    item { TopResult(top, onClick = { openItem(top, nav, graph.player) }) }
                }
                if (filter == SearchFilter.All) {
                    for (shelf in shelves) {
                        val songs = shelf.items.filterIsInstance<Song>()
                        if (songs.size == shelf.items.size) {
                            item(key = "t${shelf.title}") {
                                Spacer(Modifier.height(16.dp))
                                SectionTitle(shelf.title, Modifier.padding(horizontal = PageGutter))
                                Spacer(Modifier.height(4.dp))
                            }
                            items(songs.take(5), key = { "${shelf.title}${it.id}" }) { song ->
                                SongRow(
                                    song, onClick = { graph.player.play(listOf(song)) },
                                    isCurrent = current?.id == song.id, isPlaying = playing, onMore = { menuFor = song },
                                )
                            }
                        } else {
                            item(key = "c${shelf.title}") {
                                Spacer(Modifier.height(20.dp))
                                ShelfRow(shelf, onItem = { openItem(it, nav, graph.player) })
                            }
                        }
                    }
                } else {
                    val items = shelves.flatMap { it.items }
                    items(items, key = { it.id + it.title }) { item ->
                        when (item) {
                            is Song -> SongRow(
                                item, onClick = { graph.player.play(listOf(item)) },
                                isCurrent = current?.id == item.id, isPlaying = playing, onMore = { menuFor = item },
                            )
                            else -> ItemRow(item, onClick = { openItem(item, nav, graph.player) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopResult(item: MusicItem, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = PageGutter)) {
        Text(stringResource(R.string.search_top), style = MaterialTheme.typography.titleMedium, color = hidara.fg1)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(item.thumbnail, Modifier.size(96.dp), shape = if (item is ArtistItem) CircleShape else MaterialTheme.shapes.medium)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.headlineSmall, color = hidara.fg0, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(kindLine(item), style = MaterialTheme.typography.bodySmall, color = hidara.fg2, maxLines = 1)
            }
        }
    }
}

@Composable
fun ItemRow(item: MusicItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = PageGutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(item.thumbnail, Modifier.size(56.dp), shape = if (item is ArtistItem) CircleShape else MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(kindLine(item), style = MaterialTheme.typography.bodySmall, color = hidara.fg2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun kindLine(item: MusicItem): String = when (item) {
    is Song -> listOf(stringResource(if (item.isVideo) R.string.filter_videos else R.string.filter_songs).removeSuffix("s"), item.artistLine)
        .filter { it.isNotBlank() }.joinToString(" · ")
    is AlbumItem -> listOfNotNull(if (item.isSingle) "Single" else "Album", item.artistLine.ifBlank { null }, item.year).joinToString(" · ")
    is ArtistItem -> item.subtitle ?: "Artist"
    is PlaylistItem -> item.subtitle ?: "Playlist"
}
