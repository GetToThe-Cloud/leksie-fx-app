package cloud.gettothe.djfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TapTempoTest {
    @Test
    fun steadyTapsReturnExpectedTempo() {
        var now = 1_000L
        val tapTempo = TapTempo { now }
        assertNull(tapTempo.tap())
        now += 500L
        assertEquals(120, tapTempo.tap())
        now += 505L
        assertEquals(119, tapTempo.tap())
    }

    @Test
    fun outliersDoNotEnterTheMedianWindow() {
        var now = 2_000L
        val tapTempo = TapTempo { now }
        tapTempo.tap()
        now += 500L
        assertEquals(120, tapTempo.tap())
        now += 120L
        assertEquals(120, tapTempo.tap())
        now += 500L
        assertEquals(120, tapTempo.tap())
    }

    @Test
    fun longGapStartsANewTempoWindow() {
        var now = 0L
        val tapTempo = TapTempo { now }
        tapTempo.tap()
        now += 500L
        assertEquals(120, tapTempo.tap())
        now += 3_000L
        assertNull(tapTempo.tap())
        now += 750L
        assertEquals(80, tapTempo.tap())
    }
}
