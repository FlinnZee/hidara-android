package com.nimaa.hidara.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * hidara's palette on Android: Ember. Warm near-black surfaces that step up
 * in lightness with no outlines, a warm white for text and the primary pill,
 * and an ember orange with an amber partner for what's alive: the playing
 * song, counts, charts, the dock's selection.
 */
@Immutable
data class HidaraColors(
    /** App base. */
    val bg0: Color = Color(0xFF0D0C0B),
    /** One step up: cards, the tab bar's pressed state. */
    val bg1: Color = Color(0xFF171513),
    /** Inputs, unselected chips, skeletons. */
    val bg2: Color = Color(0xFF221F1C),
    /** Tracks, dividers that need to be seen. */
    val bg3: Color = Color(0xFF322E2A),
    /** Primary text and the primary pill. */
    val fg0: Color = Color(0xFFF6F2EC),
    /** Secondary text. */
    val fg1: Color = Color(0xFFC6BFB6),
    /** Tertiary text, inactive tabs. */
    val fg2: Color = Color(0xFF8F877D),
    /** Data: counts, charts, the playing state. Replaced by the cover's palette while a song plays. */
    val accent: Color = Color(0xFFFF7A45),
    val accent2: Color = Color(0xFFFFB547),
    /** Errors and destructive actions. */
    val danger: Color = Color(0xFFFF5C6C),
) {
    /** Hairline between regions: fg0 at 9% over the base. */
    val line: Color get() = fg0.copy(alpha = 0.09f)

    companion object {
        /** The OLED option: true black, the surface steps kept just above it. */
        val PureBlack = HidaraColors(
            bg0 = Color(0xFF000000),
            bg1 = Color(0xFF100E0D),
            bg2 = Color(0xFF1B1816),
            bg3 = Color(0xFF2A2622),
        )
    }
}

val LocalHidaraColors = staticCompositionLocalOf { HidaraColors() }
