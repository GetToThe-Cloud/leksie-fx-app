package cloud.gettothe.djfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildupMacroSchedulerTest {
    @Test
    fun macroWaitsForKnownDownbeatAndRunsForRequestedBars() {
        val scheduler = BuildupMacroScheduler()
        assertFalse(scheduler.arm(1, phaseKnown = false, phase = 0f).armed)
        assertTrue(scheduler.arm(1, phaseKnown = true, phase = 0.8f).armed)
        assertTrue(scheduler.update(phaseKnown = true, phase = 0.95f).armed)
        assertTrue(scheduler.update(phaseKnown = true, phase = 0.02f).running)

        var state = scheduler.update(true, 0.27f)
        repeat(15) {
            state = scheduler.update(true, (0.27f + ((it + 1) % 4) * 0.25f) % 1f)
        }
        assertFalse(state.running)
        assertEquals(1f, state.progress, 0.001f)
    }

    @Test
    fun cancellationStopsAnArmedOrRunningMacro() {
        val scheduler = BuildupMacroScheduler()
        scheduler.arm(4, phaseKnown = true, phase = 0.9f)
        val stopped = scheduler.cancel()
        assertFalse(stopped.armed)
        assertFalse(stopped.running)
        assertEquals(0f, stopped.progress, 0f)
    }
}
