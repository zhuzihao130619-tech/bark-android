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
 * Renders the real Compose UI to PNGs via Roborazzi/Robolectric native
 * graphics (412x893dp, 9:19.5). Sample data injected for history/settings.
 * Run with `./gradlew recordRoborazziDebug` in CI.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h893dp-xhdpi")
class HomeScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun serverLightPreview() {
        composeRule.setContent {
            BarkTheme(darkTheme = false) { BarkHomePreview() }
        }
        composeRule.onRoot()
            .captureRoboImage("build/outputs/roborazzi/bark-preview-1-server-light.png")
    }

    @Test
    fun historyLightPreview() {
        composeRule.setContent {
            BarkTheme(darkTheme = false) { BarkHistoryPreview() }
        }
        composeRule.onRoot()
            .captureRoboImage("build/outputs/roborazzi/bark-preview-2-history-light.png")
    }

    @Test
    fun settingsLightPreview() {
        composeRule.setContent {
            BarkTheme(darkTheme = false) { BarkSettingsPreview() }
        }
        composeRule.onRoot()
            .captureRoboImage("build/outputs/roborazzi/bark-preview-3-settings-light.png")
    }

    @Test
    fun serverDarkPreview() {
        composeRule.setContent {
            BarkTheme(darkTheme = true) { BarkHomePreview() }
        }
        composeRule.onRoot()
            .captureRoboImage("build/outputs/roborazzi/bark-preview-4-server-dark.png")
    }
}
