package com.nimaa.hidara.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nimaa.hidara.R

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) = Font(
    resId = res,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** The frame's one family, as on desktop: display, body and numbers. */
val Figtree = FontFamily(
    variable(R.font.figtree, 400),
    variable(R.font.figtree, 500),
    variable(R.font.figtree, 600),
    variable(R.font.figtree, 700),
    variable(R.font.figtree, 800),
)

/** Only for the wordmark. */
val Unbounded = FontFamily(variable(R.font.unbounded, 600))

/**
 * Page titles are big, heavy and lowercase, pulled tight: the type is the
 * design on screens that have little else yet. Everything under them is
 * small and quiet so the hierarchy is never in doubt.
 */
val HidaraType = Typography(
    // Page title ("library", "search")
    displaySmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(800),
        fontSize = 44.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.045).em,
    ),
    // Empty-state and section headings
    headlineSmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(700),
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.01).em,
    ),
    // Row titles
    titleMedium = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(600),
        fontSize = 16.sp,
        lineHeight = 21.sp,
    ),
    // Search input
    bodyLarge = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(500),
        fontSize = 17.sp,
        lineHeight = 22.sp,
    ),
    // Default copy
    bodyMedium = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(400),
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    // Secondary lines
    bodySmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(400),
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    // Buttons, chips
    labelLarge = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(600),
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    // Tab labels
    labelMedium = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight(600),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.01.em,
    ),
)

val WordmarkStyle = TextStyle(
    fontFamily = Unbounded,
    fontWeight = FontWeight(600),
    fontSize = 22.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.02).em,
)
