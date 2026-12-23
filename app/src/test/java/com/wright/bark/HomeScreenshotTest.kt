package com.wright.bark

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real Compose home UI (fake token shown truncated, notification
 * permission granted, 412dp wide) to a PNG via Roborazzi/Robolectric native
 * graphics. Run with `./gradlew recordRoborazziDebug` in CI.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class HomeScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homePreview() {
        composeRule.setContent {
            BarkTheme { BarkHomePreview() }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/bark-preview.png")
    }
}
