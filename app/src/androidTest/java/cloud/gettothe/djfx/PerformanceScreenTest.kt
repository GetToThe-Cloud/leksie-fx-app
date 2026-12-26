package cloud.gettothe.djfx

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class PerformanceScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun useLandscapeLayout() {
        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }

    @Test
    fun corePerformanceControlsAreVisible() {
        composeRule.onNodeWithText("BEATFLUX").assertIsDisplayed()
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

    @Test
    fun samplerPageLayoutsKeepAllSixteenAssignmentsReachable() {
        composeRule.onNodeWithText("SAMPLER").performClick()
        composeRule.onNodeWithTag("sampler-pad-grid").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-16").assertIsDisplayed()

        composeRule.onNodeWithTag("pad-layout-4").performClick()
        composeRule.onNodeWithTag("pad-4").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-5").assertDoesNotExist()
        composeRule.onNodeWithTag("pad-page-next").performClick()
        composeRule.onNodeWithTag("pad-5").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-8").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-9").assertDoesNotExist()

        composeRule.onNodeWithTag("pad-layout-8").performClick()
        composeRule.onNodeWithTag("pad-8").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-9").assertDoesNotExist()
        composeRule.onNodeWithTag("pad-page-next").performClick()
        composeRule.onNodeWithTag("pad-9").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-16").assertIsDisplayed()
    }

    @Test
    fun samplerEditModeOpensPerPadControls() {
        composeRule.onNodeWithText("SAMPLER").performClick()
        composeRule.onNodeWithTag("input-meter").assertDoesNotExist()
        composeRule.onNodeWithTag("bpm-field").assertDoesNotExist()
        composeRule.onNodeWithTag("edit-mode").performClick()
        composeRule.onNodeWithTag("edit-pad").performClick()
        composeRule.onNodeWithText("EDIT PAD 1").assertIsDisplayed()
        composeRule.onNodeWithText("TRIM START").assertIsDisplayed()
        composeRule.onNodeWithText("FADE OUT").assertIsDisplayed()
    }
}

