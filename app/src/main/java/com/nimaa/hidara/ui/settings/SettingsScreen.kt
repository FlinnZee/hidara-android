package com.nimaa.hidara.ui.settings

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nimaa.hidara.BuildConfig
import com.nimaa.hidara.R
import com.nimaa.hidara.data.LyricsSource
import com.nimaa.hidara.data.stream.StreamQuality
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.Mark
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PageTitle
import com.nimaa.hidara.ui.components.PrimaryPill
import com.nimaa.hidara.ui.components.Wordmark
import com.nimaa.hidara.ui.pages.BackBar
import com.nimaa.hidara.ui.theme.hidara
import com.nimaa.hidara.ui.update.UpdateCard
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val graph = context.graph
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val prefs by graph.settings.prefs.collectAsState()
    val account by graph.account.info.collectAsState()
    val signedIn by graph.account.auth.collectAsState()
    val sync by graph.ytm.state.collectAsState()
    var cache by remember { mutableLongStateOf(graph.audioCacheBytes()) }
    fun set(change: com.nimaa.hidara.data.Prefs.() -> com.nimaa.hidara.data.Prefs) = graph.settings.update(change)
    var importing by remember { mutableStateOf(false) }
    if (importing) ImportLinkDialog(onDismiss = { importing = false })

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { BackBar() }
        item {
            PageTitle(stringResource(R.string.title_settings), Modifier.padding(horizontal = PageGutter))
            Spacer(Modifier.height(20.dp))
        }

        // YouTube Music
        item {
            Section(stringResource(R.string.set_account)) {
                Card {
                    if (signedIn == null) {
                        Text(stringResource(R.string.set_account_signed_out), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1)
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryPill(stringResource(R.string.set_sign_in), nav::signIn)
                            TextButton(onClick = { importing = true }) { Text(stringResource(R.string.import_link), color = hidara.fg0) }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(account?.photo, null, Modifier.size(44.dp).clip(CircleShape).background(hidara.bg2))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(account?.name.orEmpty(), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                                val status = when {
                                    sync.syncing -> stringResource(R.string.set_syncing)
                                    sync.problem != null -> sync.problem!!
                                    sync.lastSync != null -> stringResource(
                                        R.string.set_synced,
                                        DateUtils.getRelativeTimeSpanString(sync.lastSync!!).toString().lowercase(),
                                    )
                                    else -> account?.handle.orEmpty()
                                }
                                Text(status, style = MaterialTheme.typography.bodySmall, color = if (sync.problem != null) hidara.danger else hidara.fg2)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { scope.launch { graph.ytm.sync() } }) { Text(stringResource(R.string.set_sync_now), color = hidara.fg0) }
                            TextButton(onClick = { graph.ytm.signOut(); android.webkit.CookieManager.getInstance().removeAllCookies(null) }) {
                                Text(stringResource(R.string.set_sign_out), color = hidara.danger)
                            }
                        }
                    }
                }
                if (signedIn != null) {
                    Toggle(stringResource(R.string.set_report_plays), stringResource(R.string.set_report_plays_body), prefs.ytmReportPlays) { set { copy(ytmReportPlays = it) } }
                    Toggle(stringResource(R.string.set_count_elsewhere), stringResource(R.string.set_count_elsewhere_body), prefs.ytmCountElsewhere) { set { copy(ytmCountElsewhere = it) } }
                    Toggle(stringResource(R.string.set_sync_likes), stringResource(R.string.set_sync_likes_body), prefs.ytmSyncLikes) { set { copy(ytmSyncLikes = it) } }
                }
            }
        }

        // Playback
        item {
            Section(stringResource(R.string.set_playback)) {
                Quality(stringResource(R.string.set_quality_wifi), prefs.qualityWifi) { set { copy(qualityWifi = it) } }
                Quality(stringResource(R.string.set_quality_mobile), prefs.qualityMobile) { set { copy(qualityMobile = it) } }
                Quality(stringResource(R.string.set_quality_download), prefs.downloadQuality) { set { copy(downloadQuality = it) } }
                Toggle(stringResource(R.string.set_level), stringResource(R.string.set_level_body), prefs.levelVolume) { set { copy(levelVolume = it) } }
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.set_fade), style = MaterialTheme.typography.titleMedium, color = hidara.fg0, modifier = Modifier.weight(1f))
                        Text(
                            if (prefs.fadeSeconds == 0) stringResource(R.string.set_fade_off) else stringResource(R.string.set_fade_seconds, prefs.fadeSeconds),
                            style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                        )
                    }
                    Slider(
                        value = prefs.fadeSeconds.toFloat(),
                        onValueChange = { v -> set { copy(fadeSeconds = v.toInt()) } },
                        valueRange = 0f..12f,
                        steps = 11,
                        colors = sliderColors(),
                    )
                }
                Toggle(stringResource(R.string.set_autoplay), stringResource(R.string.set_autoplay_body), prefs.autoplay) { set { copy(autoplay = it) } }
                Toggle(stringResource(R.string.set_skip_silence), stringResource(R.string.set_skip_silence_body), prefs.skipSilence) { set { copy(skipSilence = it) } }
            }
        }

        // Sound
        item {
            Section(stringResource(R.string.set_sound)) {
                Card(Modifier.clickable(onClick = nav::effects)) {
                    Text(stringResource(R.string.set_equalizer), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                    Text(stringResource(R.string.set_equalizer_body), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
                }
                Toggle(stringResource(R.string.set_haptics), stringResource(R.string.set_haptics_body), prefs.haptics) { set { copy(haptics = it) } }
                Toggle(stringResource(R.string.set_pulse), null, prefs.bassPulse) { set { copy(bassPulse = it) } }
            }
        }

        // Lyrics
        item {
            Section(stringResource(R.string.set_lyrics)) {
                Card {
                    Text(stringResource(R.string.set_lyrics_source), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                    Spacer(Modifier.height(10.dp))
                    val options = listOf(
                        LyricsSource.Auto to R.string.lyrics_auto,
                        LyricsSource.Lrclib to R.string.lyrics_lrclib,
                        LyricsSource.YouTube to R.string.lyrics_youtube,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        options.forEachIndexed { i, (value, label) ->
                            SegmentedButton(
                                selected = prefs.lyricsSource == value,
                                onClick = { set { copy(lyricsSource = value) } },
                                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                colors = segmentColors(),
                            ) { Text(stringResource(label), style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }
        }

        // Look
        item {
            Section(stringResource(R.string.set_look)) {
                Card {
                    Text(stringResource(R.string.set_player_style), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                    Text(stringResource(R.string.set_player_style_body), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
                    Spacer(Modifier.height(10.dp))
                    val styles = listOf("Classic" to R.string.player_style_classic, "Vinyl" to R.string.player_style_vinyl)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        styles.forEachIndexed { i, (value, label) ->
                            SegmentedButton(
                                selected = prefs.playerStyle == value,
                                onClick = { set { copy(playerStyle = value) } },
                                shape = SegmentedButtonDefaults.itemShape(i, styles.size),
                                colors = segmentColors(),
                            ) { Text(stringResource(label), style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
                Toggle(stringResource(R.string.set_cover_colors), stringResource(R.string.set_cover_colors_body), prefs.coverColors) { set { copy(coverColors = it) } }
                Toggle(stringResource(R.string.set_pure_black), stringResource(R.string.set_pure_black_body), prefs.pureBlack) { set { copy(pureBlack = it) } }
            }
        }

        // Storage
        item {
            Section(stringResource(R.string.set_storage)) {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.set_cache), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                            Text(
                                stringResource(R.string.set_cache_body, Formatter.formatShortFileSize(context, cache)),
                                style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                            )
                        }
                        TextButton(onClick = { graph.clearAudioCache(); cache = graph.audioCacheBytes() }) {
                            Text(stringResource(R.string.set_clear_cache), color = hidara.fg0)
                        }
                    }
                }
                DownloadsCard()
            }
        }

        // Updates: only the website APK updates itself
        if (graph.updater.enabled) {
            item {
                Section(stringResource(R.string.set_updates)) {
                    UpdateCard()
                    Toggle(stringResource(R.string.update_auto), stringResource(R.string.update_auto_body), prefs.autoUpdate) { set { copy(autoUpdate = it) } }
                }
            }
        }

        // About
        item {
            Section(stringResource(R.string.about)) { AboutCard(onLicenses = nav::licenses) }
        }
    }
}

/** Downloads: how much space, where they live, and removing them all. */
@Composable
private fun DownloadsCard() {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val bytes by graph.downloads.bytes.collectAsState(0L)
    val songs by graph.downloads.songs.collectAsState(emptyList())
    var confirming by remember { mutableStateOf(false) }
    if (confirming) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirming = false },
            containerColor = hidara.bg1,
            text = { Text(stringResource(R.string.set_downloads_confirm, songs.size), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    scope.launch { graph.downloads.removeAll() }
                }) { Text(stringResource(R.string.set_downloads_clear), color = hidara.danger) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.set_downloads), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                Text(
                    pluralStringResource(R.plurals.set_downloads_body, songs.size, Formatter.formatShortFileSize(context, bytes), songs.size),
                    style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                )
            }
            if (songs.isNotEmpty()) {
                TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.set_downloads_clear), color = hidara.fg0) }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = PageGutter)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = hidara.fg1)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        Spacer(Modifier.height(28.dp))
    }
}

/** One setting, on its own surface step: no outline, as in the desktop's flat style. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(hidara.bg1)
            .then(modifier)
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun Toggle(title: String, body: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(Modifier.clickable { onChange(!checked) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                body?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = hidara.fg2) }
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = hidara.fg0, checkedThumbColor = hidara.bg0,
                    uncheckedTrackColor = hidara.bg2, uncheckedThumbColor = hidara.fg2, uncheckedBorderColor = hidara.bg3,
                ),
            )
        }
    }
}

@Composable
private fun Quality(title: String, value: StreamQuality, onChange: (StreamQuality) -> Unit) {
    Card {
        Text(title, style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
        Spacer(Modifier.height(10.dp))
        val options = listOf(
            StreamQuality.High to R.string.quality_high,
            StreamQuality.Normal to R.string.quality_normal,
            StreamQuality.DataSaver to R.string.quality_saver,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (q, label) ->
                SegmentedButton(
                    selected = value == q,
                    onClick = { onChange(q) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                    colors = segmentColors(),
                ) { Text(stringResource(label), style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

@Composable
fun segmentColors() = SegmentedButtonDefaults.colors(
    activeContainerColor = hidara.fg0, activeContentColor = hidara.bg0, activeBorderColor = hidara.fg0,
    inactiveContainerColor = hidara.bg2, inactiveContentColor = hidara.fg1, inactiveBorderColor = hidara.bg3,
)

@Composable
fun sliderColors() = SliderDefaults.colors(
    thumbColor = hidara.fg0, activeTrackColor = hidara.fg0, inactiveTrackColor = hidara.bg3,
    activeTickColor = hidara.bg0, inactiveTickColor = hidara.fg2,
)

/** The credit, as on desktop: NiMAA, and the alias while it's held. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AboutCard(onLicenses: () -> Unit) {
    var alias by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(size = 30.dp)
            Spacer(Modifier.width(10.dp))
            Wordmark()
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.about_version, com.nimaa.hidara.data.update.currentVersionLabel), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = "file:///android_asset/nimaa.jpg",
                contentDescription = null,
                modifier = Modifier.size(52.dp).clip(CircleShape).background(hidara.bg2),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    stringResource(R.string.about_made_by, if (alias) "dr.v0id" else "NiMAA"),
                    style = MaterialTheme.typography.titleMedium,
                    color = hidara.fg0,
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            alias = !alias
                        },
                    ),
                )
                Text(stringResource(R.string.about_for), style = MaterialTheme.typography.bodySmall, color = hidara.fg1)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.about_place), style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.about_licenses),
            style = MaterialTheme.typography.bodySmall,
            color = hidara.fg1,
            modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onLicenses).padding(vertical = 8.dp),
        )
    }
}

/** Settings › About › Open-source licenses: what hidara is built with, and under which license. */
@Composable
fun LicensesScreen(contentPadding: PaddingValues) {
    val parts = listOf(
        "NewPipe Extractor" to "GPL-3.0",
        "AndroidX Media3, Jetpack Compose, Room, WorkManager, DataStore, WebKit" to "Apache-2.0",
        "OkHttp" to "Apache-2.0",
        "Coil" to "Apache-2.0",
        "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache-2.0",
        "Reorderable" to "Apache-2.0",
        "Phosphor icons" to "MIT",
        "Figtree, Unbounded" to "SIL OFL 1.1",
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { BackBar() }
        item {
            PageTitle(stringResource(R.string.licenses_title), Modifier.padding(horizontal = PageGutter))
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.licenses_note), style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                modifier = Modifier.padding(horizontal = PageGutter),
            )
            Spacer(Modifier.height(16.dp))
        }
        items(parts.size) { i ->
            val (name, license) = parts[i]
            Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.bodyMedium, color = hidara.fg0, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text(license, style = MaterialTheme.typography.bodySmall, color = hidara.fg2)
            }
        }
        item {
            Text(
                stringResource(R.string.licenses_lyrics), style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                modifier = Modifier.padding(horizontal = PageGutter, vertical = 16.dp),
            )
        }
    }
}
