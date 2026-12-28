package cloud.gettothe.djfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceProfileCodecTest {
    @Test
    fun comboPresetsScenesAndRouteProfilesRoundTripLocally() {
        val bank = SamplerBank("party", "Party", defaultPads().map { pad ->
            if (pad.index == 2) pad.copy(
                name = "Horn cue",
                sourceUri = "content://sample/provider/file one",
                trimStart = 0.1f,
                trimEnd = 0.8f,
                pitchSemitones = -3,
                reverse = true,
            ) else pad
        })
        val fx = FxSnapshot(
            effect = 2, wet = 0.62f, cutoffHz = 2_400f, delayBeats = 0.125f,
            isolatorEnabled = true, lowBandDb = -6f, highBandDb = 3f,
            beatRepeatEnabled = true, beatRepeatDivision = 3,
            breakMode = BreakFxMode.REVERSE_ROLL, breakAmount = 0.8f, breakDivision = 2,
        )
        val source = SavedPerformanceProfiles(
            presets = listOf(ComboPreset("night", "Late night", fx)),
            scenes = listOf(PerformanceScene("warmup", "Warmup", 126, 0.6f, 0.3f, 8,
                PerformancePage.SAMPLER, 2, fx, bank)),
            routes = listOf(RouteProfile("usb", "USB interface", "USB · UCA202", true,
                "USB · UCA202", true)),
        )

        val restored = PerformanceProfileCodec.decode(PerformanceProfileCodec.encode(source))

        assertEquals(source.presets, restored.presets)
        assertEquals(source.scenes.single().name, restored.scenes.single().name)
        assertEquals(source.scenes.single().fx, restored.scenes.single().fx)
        assertEquals(source.scenes.single().bank.pads[2].sourceUri, restored.scenes.single().bank.pads[2].sourceUri)
        assertEquals(-3, restored.scenes.single().bank.pads[2].pitchSemitones)
        assertTrue(restored.scenes.single().bank.pads[2].reverse)
        assertEquals(source.routes, restored.routes)
    }

    @Test
    fun invalidSavedProfileTextFallsBackToEmptyProfiles() {
        assertEquals(SavedPerformanceProfiles(), PerformanceProfileCodec.decode("not a properties profile"))
    }
}
