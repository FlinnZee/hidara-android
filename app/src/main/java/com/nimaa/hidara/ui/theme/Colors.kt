package com.nimaa.hidara.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * hidara's palette since 0.6: the dark of a music app that gets out of the
 * way. A true black page, grey surfaces that step up for grouped rows, sheets
 * and fills, white type with translucent greys under it, and Ember orange as
 * the one tint: links, the play buttons on a page, switches, the playing song.
 */
@Immutable
data class HidaraColors(
    /** The page. */
    val bg0: Color = Color(0xFF000000),
    /** Grouped rows, sheets, cards. */
    val bg1: Color = Color(0xFF1C1C1E),
    /** Fills: buttons, inputs, skeletons, rows inside a sheet. */
    val bg2: Color = Color(0xFF2C2C2E),
    /** Raised fills and the tracks of sliders. */
    val bg3: Color = Color(0xFF3A3A3C),
    /** Titles. */
    val fg0: Color = Color(0xFFFFFFFF),
    /** Secondary text: translucent, so it takes on the colour of whatever it sits on. */
    val fg1: Color = Color(0x99EBEBF5),
    /** Metadata: years, counts, durations. */
    val fg2: Color = Color(0xFF8E8E93),
    /** The tint: links, page play buttons, switches, the playing song. Replaced by the cover's colour in Now Playing. */
    val accent: Color = Color(0xFFFF7A45),
    val accent2: Color = Color(0xFFFFB547),
    /** Destructive actions. */
    val danger: Color = Color(0xFFFF453A),
) {
    /** Hairline between rows. */
    val line: Color get() = Color(0xFF38383A)

    /** Tertiary text and placeholder glyphs. */
    val fg3: Color get() = Color(0x4DEBEBF5)

    companion object {
        /** Kept for the old setting; the page is already true black. */
        val PureBlack = HidaraColors()
    }
}

val LocalHidaraColors = staticCompositionLocalOf { HidaraColors() }
