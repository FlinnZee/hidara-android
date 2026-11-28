package com.nimaa.hidara.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nimaa.hidara.R
import com.nimaa.hidara.graph
import com.nimaa.hidara.player.PlayerHub
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.components.PageTitle
import com.nimaa.hidara.ui.components.bleedGutter
import com.nimaa.hidara.ui.pages.BackBar
import com.nimaa.hidara.ui.theme.hidara

/** The phone's own equalizer on hidara's sound: presets or bands, bass boost, stereo width. */
@Composable
fun EqualizerScreen(contentPadding: PaddingValues) {
    val graph = LocalContext.current.graph
    val prefs by graph.settings.prefs.collectAsState()
    val eq by PlayerHub.equalizer.collectAsState()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { BackBar() }
        item {
            Column(Modifier.padding(horizontal = PageGutter)) {
                PageTitle(stringResource(R.string.title_equalizer))
                Spacer(Modifier.height(20.dp))
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.eq_on), style = MaterialTheme.typography.titleMedium, color = hidara.fg0, modifier = Modifier.weight(1f))
                        Switch(
                            checked = prefs.eqEnabled,
                            onCheckedChange = { on -> graph.settings.update { copy(eqEnabled = on) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = hidara.fg0, checkedThumbColor = hidara.bg0),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        val info = eq
        if (info == null) {
            item {
                Text(
                    stringResource(R.string.eq_unavailable), style = MaterialTheme.typography.bodyMedium, color = hidara.fg1,
                    modifier = Modifier.padding(horizontal = PageGutter, vertical = 8.dp),
                )
            }
        } else {
            item {
                Column(Modifier.padding(horizontal = PageGutter)) {
                    Text(stringResource(R.string.eq_presets), style = MaterialTheme.typography.titleMedium, color = hidara.fg1)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        Modifier.bleedGutter(),
                        contentPadding = PaddingValues(horizontal = PageGutter),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(info.presets) { preset ->
                            FilterChip(
                                selected = prefs.eqPreset == preset,
                                onClick = { graph.settings.update { copy(eqPreset = preset, eqEnabled = true) } },
                                label = { Text(preset, style = MaterialTheme.typography.labelLarge) },
                                shape = CircleShape,
                                border = FilterChipDefaults.filterChipBorder(true, prefs.eqPreset == preset, Color.Transparent, Color.Transparent),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = hidara.bg2, labelColor = hidara.fg1,
                                    selectedContainerColor = hidara.fg0, selectedLabelColor = hidara.bg0,
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    val levels = prefs.eqBands.split(',').mapNotNull { it.trim().toIntOrNull() }
                    Card {
                        info.bandsHz.forEachIndexed { band, hz ->
                            val level = if (prefs.eqPreset == "Custom") levels.getOrElse(band) { 0 } else 0
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (hz >= 1000) stringResource(R.string.eq_khz, "%.1f".format(hz / 1000f).removeSuffix(".0")) else stringResource(R.string.eq_hz, hz),
                                    style = MaterialTheme.typography.bodySmall, color = hidara.fg1, modifier = Modifier.width(64.dp),
                                )
                                Slider(
                                    value = level.toFloat(),
                                    onValueChange = { v ->
                                        val next = List(info.bandsHz.size) { i -> if (i == band) v.toInt() else levels.getOrElse(i) { 0 } }
                                        graph.settings.update { copy(eqBands = next.joinToString(","), eqPreset = "Custom", eqEnabled = true) }
                                    },
                                    valueRange = info.minMb.toFloat()..info.maxMb.toFloat(),
                                    colors = sliderColors(),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "%+d".format(level / 100), style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
                                    modifier = Modifier.width(36.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = PageGutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Card {
                    Text(stringResource(R.string.eq_bass), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                    Slider(
                        value = prefs.bassBoost.toFloat(),
                        onValueChange = { v -> graph.settings.update { copy(bassBoost = v.toInt()) } },
                        valueRange = 0f..100f,
                        colors = sliderColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Card {
                    Text(stringResource(R.string.eq_widen), style = MaterialTheme.typography.titleMedium, color = hidara.fg0)
                    Slider(
                        value = prefs.widen.toFloat(),
                        onValueChange = { v -> graph.settings.update { copy(widen = v.toInt()) } },
                        valueRange = 0f..100f,
                        colors = sliderColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
