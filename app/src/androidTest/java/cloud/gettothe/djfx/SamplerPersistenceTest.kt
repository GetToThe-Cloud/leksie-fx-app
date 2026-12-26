package cloud.gettothe.djfx

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SamplerPersistenceTest {
    @Test
    fun banksPadSettingsLayoutAndDuckingSurviveControllerRestart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("sample-bank-v2", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()

        val original = AudioController(context)
        original.createBank()
        val bankId = original.state.value.activeBankId
        original.renameBank(bankId, "Test bank")
        original.setPadLayout(8)
        original.setPadConfig(
            bankId,
            3,
            original.state.value.pads[3].copy(
                name = "Cue hit",
                gain = 1.2f,
                trimStart = 0.1f,
                trimEnd = 0.8f,
                playbackMode = PadPlaybackMode.HOLD,
                chokeGroup = 2,
                pitchSemitones = 5,
                reverse = true,
            ),
        )
        original.setDucking(enabled = true, depthDb = 9f, attackMs = 20f, releaseMs = 300f)
        original.close()

        val restored = AudioController(context)
        try {
            val state = restored.state.value
            val bank = state.banks.first { it.id == bankId }
            val pad = bank.pads[3]
            assertEquals("Test bank", bank.name)
            assertEquals(bankId, state.activeBankId)
            assertEquals(8, state.padLayout)
            assertEquals("Cue hit", pad.name)
            assertEquals(1.2f, pad.gain, 0.001f)
            assertEquals(0.1f, pad.trimStart, 0.001f)
            assertEquals(0.8f, pad.trimEnd, 0.001f)
            assertEquals(PadPlaybackMode.HOLD, pad.playbackMode)
            assertEquals(2, pad.chokeGroup)
            assertEquals(5, pad.pitchSemitones)
            assertTrue(pad.reverse)
            assertTrue(state.duckingEnabled)
            assertEquals(9f, state.duckingDepthDb, 0.001f)
            assertEquals(20f, state.duckingAttackMs, 0.001f)
            assertEquals(300f, state.duckingReleaseMs, 0.001f)
        } finally {
            restored.close()
            preferences.edit().clear().commit()
        }
    }
}

