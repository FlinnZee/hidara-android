package com.nimaa.hidara

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nimaa.hidara.ui.shell.HidaraShell
import com.nimaa.hidara.ui.theme.HidaraTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every page of the shell on the JVM (no emulator needed) and walks
 * the tabs the way a person would. `gradlew recordRoborazziDebug` writes the
 * PNGs to app/build/screenshots for review.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class ShellScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screenshots/$name.png")

    @Test
    fun walkThroughTheTabs() {
        compose.setContent { HidaraTheme { HidaraShell() } }
        shot("1-home")

        compose.onNodeWithText("Search music").performClick()
        shot("2-search")

        compose.onNodeWithText("Library").performClick()
        shot("3-library")

        compose.onNodeWithText("Downloads").performClick()
        shot("4-library-downloads")

        compose.onNodeWithText("Wrapped").performClick()
        shot("5-wrapped")

        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        shot("6-settings")
    }
}
