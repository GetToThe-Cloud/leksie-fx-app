package cloud.gettothe.djfx

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        composeRule.onNodeWithText("BeatFlux").assertIsDisplayed()
        composeRule.onNodeWithTag("input-meter").assertIsDisplayed()
        composeRule.onNodeWithTag("output-meter").assertIsDisplayed()
        composeRule.onNodeWithTag("bpm-field").assertIsDisplayed()
        composeRule.onNodeWithTag("tap-tempo").assertIsDisplayed()
        composeRule.onNodeWithTag("fx-amount-dial").assertIsDisplayed()
        composeRule.onNodeWithTag("fx-mode-filter").assertIsDisplayed()
        composeRule.onNodeWithTag("fx-mode-echo").assertIsDisplayed()
        composeRule.onNodeWithTag("fx-mode-reverb").assertIsDisplayed()
        composeRule.onNodeWithTag("fx-time").fetchSemanticsNode()
        composeRule.onNodeWithTag("fx-feedback").fetchSemanticsNode()
        composeRule.onNodeWithTag("fx-wet-dry").fetchSemanticsNode()
        composeRule.onNodeWithTag("fx-bypass").assertIsDisplayed()
        composeRule.onNodeWithTag("stop-all-samples").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced-fx-toggle").performClick()
        composeRule.onNodeWithTag("beat-phase-visualizer").fetchSemanticsNode()
        composeRule.onNodeWithTag("combo-save").fetchSemanticsNode()

        composeRule.onNodeWithTag("open-settings").performClick()
        composeRule.onNodeWithTag("start-live").fetchSemanticsNode()
        composeRule.onNodeWithTag("scene-save").fetchSemanticsNode()
        composeRule.onNodeWithTag("route-profile-save").fetchSemanticsNode()
    }

    @Test
    fun themeCanChangeWithoutHidingSharedStatusControls() {
        composeRule.onNodeWithTag("theme-toggle").performClick()
        composeRule.onNodeWithTag("input-meter").assertIsDisplayed()
        composeRule.onNodeWithTag("bpm-field").assertIsDisplayed()
        composeRule.onNodeWithTag("theme-toggle").performClick()
        composeRule.onNodeWithTag("fx-bypass").assertIsDisplayed()
    }

    @Test
    fun metersExposeAccessibleNamesAndPadCanBeActivated() {
        composeRule.onNodeWithTag("input-meter").assertContentDescriptionEquals("IN audio meter")
        composeRule.onNodeWithTag("output-meter").assertContentDescriptionEquals("OUT audio meter")
        composeRule.onNodeWithText("Jingles").performClick()
        composeRule.onNodeWithTag("pad-2").performClick().assertIsSelected()
        composeRule.onNodeWithTag("pad-1").assertIsNotSelected()
    }

    @Test
    fun anEmptyPadCanBeSelectedBeforeLoadingAudio() {
        composeRule.onNodeWithText("Jingles").performClick()
        composeRule.onNodeWithTag("pad-2").performClick().assertIsSelected()
        composeRule.onNodeWithTag("edit-mode").performClick()
        composeRule.onNodeWithTag("edit-pad").performClick()
        composeRule.onNodeWithText("EDIT PAD 02", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("LOAD AUDIO").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun computerTransferDialogExplainsLocalUpload() {
        composeRule.onNodeWithText("Jingles").performClick()
        composeRule.onNodeWithTag("sampler-transfer").performClick()
        composeRule.onNodeWithText("COMPUTER SAMPLE TRANSFER").assertIsDisplayed()
        composeRule.onNodeWithText("same Wi-Fi network", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("START TRANSFER").assertIsDisplayed()
        composeRule.onNodeWithText("LOAD AUDIO", substring = true).assertIsDisplayed()
    }

    @Test
    fun samplerPageLayoutsKeepAllSixteenAssignmentsReachable() {
        composeRule.onNodeWithText("Jingles").performClick()
        composeRule.onNodeWithTag("sampler-pad-grid").assertIsDisplayed()
        composeRule.onNodeWithTag("pad-16").assertIsDisplayed()
        composeRule.onNodeWithTag("sampler-one-shot").assertIsDisplayed()
        composeRule.onNodeWithTag("sampler-repeat").assertIsDisplayed()
        composeRule.onNodeWithTag("music-duck").assertIsDisplayed()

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
    fun padTilesGrowForSmallerLayoutsAndUseTheAvailableGridHeight() {
        composeRule.onNodeWithText("Jingles").performClick()
        val sixteenPadHeight = composeRule.onNodeWithTag("pad-1").fetchSemanticsNode().boundsInRoot.height

        composeRule.onNodeWithTag("pad-layout-4").performClick()
        val fourPadHeight = composeRule.onNodeWithTag("pad-1").fetchSemanticsNode().boundsInRoot.height
        assertTrue("Four-pad tiles should be taller than sixteen-pad tiles", fourPadHeight > sixteenPadHeight)
    }

    @Test
    fun samplerEditModeOpensPerPadControls() {
        composeRule.onNodeWithText("Jingles").performClick()
        composeRule.onNodeWithTag("input-meter").assertIsDisplayed()
        composeRule.onNodeWithTag("output-meter").assertIsDisplayed()
        composeRule.onNodeWithTag("bpm-field").assertIsDisplayed()
        composeRule.onNodeWithTag("edit-mode").performClick()
        composeRule.onNodeWithTag("edit-pad").performClick()
        composeRule.onNodeWithText("EDIT PAD 01 — HORN").assertIsDisplayed()
        composeRule.onNodeWithText("TRIM START").assertIsDisplayed()
        composeRule.onNodeWithText("FADE OUT").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PLAY MODE").fetchSemanticsNode()
        composeRule.onNodeWithText("RETRIGGER").fetchSemanticsNode()
        composeRule.onNodeWithText("QUANTIZE").fetchSemanticsNode()
        composeRule.onNodeWithText("PITCH").assertIsDisplayed()
        composeRule.onNodeWithText("REVERSE").assertIsDisplayed()
        composeRule.onNodeWithTag("slice-2").fetchSemanticsNode()
    }

    private fun assertTagDoesNotExist(testTag: String) {
        assertTrue(
            "Expected no node with test tag '$testTag'",
            composeRule.onAllNodesWithTag(testTag).fetchSemanticsNodes().isEmpty(),
        )
    }
}
