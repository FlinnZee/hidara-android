package com.nimaa.hidara.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * hidara's base palette, the same tokens as the desktop app
 * (src/renderer/src/styles/tokens.css), converted from OKLCH.
 *
 * Roles follow the desktop's true-black-flat frame: surfaces step up in
 * lightness and have no outlines, the primary action is a white pill, and
 * violet is kept for data (counts, charts, the playing state).
 */
@Immutable
data class HidaraColors(
    /** App base. */
    val bg0: Color = Color(0xFF0A0C13),
    /** One step up: cards, the tab bar's pressed state. */
    val bg1: Color = Color(0xFF11131C),
    /** Inputs, unselected chips, skeletons. */
    val bg2: Color = Color(0xFF1B1D28),
    /** Tracks, dividers that need to be seen. */
    val bg3: Color = Color(0xFF2A2D39),
    /** Primary text and the primary pill. */
    val fg0: Color = Color(0xFFF0F2F6),
    /** Secondary text. */
    val fg1: Color = Color(0xFFBABDC6),
    /** Tertiary text, inactive tabs. */
    val fg2: Color = Color(0xFF888C96),
    /** Data: counts, charts, the playing state. Replaced by the cover's palette while a song plays. */
    val accent: Color = Color(0xFFAFA9FF),
    val accent2: Color = Color(0xFF4DDAE9),
    /** Errors and destructive actions. */
    val danger: Color = Color(0xFFF462A4),
) {
    /** Hairline between regions: fg0 at 9% over the base. */
    val line: Color get() = fg0.copy(alpha = 0.09f)

    companion object {
        /** The OLED option: true black, the surface steps kept just above it. */
        val PureBlack = HidaraColors(
            bg0 = Color(0xFF000000),
            bg1 = Color(0xFF0C0D12),
            bg2 = Color(0xFF16171F),
            bg3 = Color(0xFF24262F),
        )
    }
}

val LocalHidaraColors = staticCompositionLocalOf { HidaraColors() }
