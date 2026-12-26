package cloud.gettothe.djfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatTrackerTest {
    @Test
    fun estimatesTempoAndPhaseFromRegularOnsets() {
        val tracker = BeatTracker(48_000)
        var estimate = BeatEstimate()
        val events = IntArray(9) { it * 24_000 }
        for (end in 0..8) {
            val snapshot = intArrayOf(events[end], end + 1, *events.copyOfRange(0, end + 1))
            estimate = tracker.update(snapshot)
        }
        assertEquals(120, estimate.bpm)
        assertTrue(estimate.confidence >= 0.55f)
        assertTrue(estimate.phaseKnown)
        assertEquals(0f, estimate.phase, 0.001f)
    }

    @Test
    fun correctsDoubledOnsetRateAndKeepsManualPhaseHonest() {
        val tracker = BeatTracker(48_000)
        var estimate = BeatEstimate()
        val events = IntArray(9) { it * 12_000 }
        for (end in 0..8) {
            estimate = tracker.update(intArrayOf(events[end], end + 1, *events.copyOfRange(0, end + 1)))
        }
        assertEquals(120, estimate.bpm)

        val beforeAnchor = tracker.update(intArrayOf(120_000, 0))
        assertFalse(beforeAnchor.manual)
        tracker.setManualBpm(120, alignAtCurrentFrame = false)
        val unknown = tracker.update(intArrayOf(124_800, 0))
        assertTrue(unknown.manual)
        assertFalse(unknown.phaseKnown)
    }

    @Test
    fun tapAlignmentReportsHalfBeatPhase() {
        val tracker = BeatTracker(48_000)
        tracker.update(intArrayOf(48_000, 0))
        tracker.setManualBpm(120, alignAtCurrentFrame = true)
        val estimate = tracker.update(intArrayOf(60_000, 0))
        assertEquals(0.5f, estimate.phase, 0.001f)
        assertTrue(estimate.phaseKnown)
    }
}
