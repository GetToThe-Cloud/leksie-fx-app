package cloud.gettothe.djfx

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class PerformanceScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun corePerformanceControlsAreVisible() {
        composeRule.onNodeWithText("DJ PERFORMANCE FX").assertIsDisplayed()
        composeRule.onNodeWithTag("stop-all-samples").assertIsDisplayed()
        composeRule.onNodeWithTag("start-live").assertIsDisplayed()
        composeRule.onNodeWithTag("fx-bypass").assertIsDisplayed()
    }

    @Test
    fun anEmptyPadCanBeSelectedBeforeLoadingAudio() {
        composeRule.onNodeWithTag("pad-1").performClick()
        composeRule.onNodeWithText("SELECTED PAD 01").assertIsDisplayed()
        composeRule.onNodeWithTag("load-sample").assertIsDisplayed()
    }
}
