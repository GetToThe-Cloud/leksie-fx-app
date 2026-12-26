package cloud.gettothe.djfx

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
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
        composeRule.onNodeWithTag("beat-phase-visualizer").assertExists()
        composeRule.onNodeWithTag("combo-save").assertExists()
        composeRule.onNodeWithTag("scene-save").assertExists()
        composeRule.onNodeWithTag("route-profile-save").assertExists()
    }

    @Test
    fun metersExposeAccessibleNamesAndPadCanBeActivated() {
        composeRule.onNodeWithTag("input-meter").assertContentDescriptionEquals("INPUT audio meter")
        composeRule.onNodeWithTag("output-meter").assertContentDescriptionEquals("OUTPUT audio meter")
        composeRule.onNodeWithTag("pad-1").performClick()
        composeRule.onNodeWithText("SELECTED PAD 01").assertIsDisplayed()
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
        assertTagDoesNotExist("pad-5")
        composeRule.onNodeWithTag("pad-page-next").performClick()
        composeRule.onNodeWithTag("pad-5").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-8").assertIsDisplayed()
        assertTagDoesNotExist("pad-9")

        composeRule.onNodeWithTag("pad-layout-8").performClick()
        composeRule.onNodeWithTag("pad-8").assertIsDisplayed()
        assertTagDoesNotExist("pad-9")
        composeRule.onNodeWithTag("pad-page-next").performClick()
        composeRule.onNodeWithTag("pad-9").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-16").assertIsDisplayed()
    }

    @Test
    fun samplerEditModeOpensPerPadControls() {
        composeRule.onNodeWithText("SAMPLER").performClick()
        assertTagDoesNotExist("input-meter")
        assertTagDoesNotExist("bpm-field")
        composeRule.onNodeWithTag("edit-mode").performClick()
        composeRule.onNodeWithTag("edit-pad").performClick()
        composeRule.onNodeWithText("EDIT PAD 1").assertIsDisplayed()
        composeRule.onNodeWithText("TRIM START").assertIsDisplayed()
        composeRule.onNodeWithText("FADE OUT").assertIsDisplayed()
        composeRule.onNodeWithText("PITCH").assertIsDisplayed()
        composeRule.onNodeWithText("REVERSE").assertIsDisplayed()
        composeRule.onNodeWithTag("slice-2").assertExists()
    }

    private fun assertTagDoesNotExist(testTag: String) {
        assertTrue(
            "Expected no node with test tag '$testTag'",
            composeRule.onAllNodesWithTag(testTag).fetchSemanticsNodes().isEmpty(),
        )
    }
}
