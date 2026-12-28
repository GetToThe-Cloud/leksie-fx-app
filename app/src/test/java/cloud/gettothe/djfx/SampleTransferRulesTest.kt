package cloud.gettothe.djfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SampleTransferRulesTest {
    @Test
    fun acceptsSupportedAudioAndNormalizesUnsafePathCharacters() {
        assertEquals("drop_beat.MP3", SampleTransferRules.safeFilename("../drop:beat.MP3"))
        assertEquals("summer.wav", SampleTransferRules.safeFilename("summer.wav"))
    }

    @Test
    fun rejectsUnsupportedOrEmptyNames() {
        assertNull(SampleTransferRules.safeFilename("notes.txt"))
        assertNull(SampleTransferRules.safeFilename("../"))
        assertNull(SampleTransferRules.safeFilename("no-extension"))
    }

    @Test
    fun mapsAudioExtensionsToMediaTypes() {
        assertEquals("audio/mpeg", SampleTransferRules.mimeType("loop.mp3"))
        assertEquals("audio/wav", SampleTransferRules.mimeType("loop.wav"))
    }

    @Test
    fun sessionLimitsStayBounded() {
        assertEquals(8L * 1024 * 1024, SampleTransferRules.MAX_FILE_BYTES)
        assertEquals(16, SampleTransferRules.MAX_FILES_PER_SESSION)
        assertEquals(15L * 60 * 1_000, SampleTransferRules.SESSION_DURATION_MS)
    }
}
