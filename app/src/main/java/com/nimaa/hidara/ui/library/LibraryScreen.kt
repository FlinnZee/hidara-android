package com.nimaa.hidara.ui.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.components.EmptyState
import com.nimaa.hidara.ui.components.bleedGutter
import com.nimaa.hidara.ui.components.Page
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PageTitle
import com.nimaa.hidara.ui.theme.hidara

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
fun LibraryScreen() {
    var shelf by rememberSaveable { mutableStateOf(Shelf.Playlists) }
    Page {
        Spacer(Modifier.height(28.dp))
        PageTitle(stringResource(R.string.title_library))
        Spacer(Modifier.height(16.dp))
        ShelfChips(selected = shelf, onSelect = { shelf = it })
        Spacer(Modifier.height(32.dp))
        EmptyState(heading = stringResource(shelf.emptyHeading), body = stringResource(shelf.emptyBody))
    }
}

/** Chips scroll to the screen edge, past the page gutter, so the row reads as more than fits. */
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
                    enabled = true,
                    selected = isSelected,
                    borderColor = Color.Transparent,
                    selectedBorderColor = Color.Transparent,
                ),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = hidara.bg2,
                    labelColor = hidara.fg1,
                    selectedContainerColor = hidara.fg0,
                    selectedLabelColor = hidara.bg0,
                ),
            )
        }
    }
}
