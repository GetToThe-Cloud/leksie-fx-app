package cloud.gettothe.djfx

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Properties
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankArchiveTest {
    @Test
    fun roundTripPreservesPadSettingsAndSelectedAudio() {
        val source = SamplerBank(
            id = "test",
            name = "Weekend set",
            pads = defaultPads().map { pad ->
                if (pad.index == 2) pad.copy(
                    name = "Short horn",
                    colorArgb = 0xFF123456.toInt(),
                    gain = 1.25f,
                    trimStart = 0.13f,
                    trimEnd = 0.87f,
                    fadeInMs = 32,
                    fadeOutMs = 81,
                    playbackMode = PadPlaybackMode.TOGGLE_LOOP,
                    retriggerPolicy = RetriggerPolicy.OVERLAP,
                    chokeGroup = 4,
                    quantize = QuantizeDivision.SIXTEENTH,
                    routeThroughFx = true,
                    pitchSemitones = -7,
                    reverse = true,
                    sourceUri = "memory://pad-2",
                ) else pad
            },
        )
        val expectedAudio = byteArrayOf(1, 3, 5, 7, 9)
        val output = ByteArrayOutputStream()
        BankArchive.write(output, source) { uri ->
            assertEquals("memory://pad-2", uri)
            ByteArrayInputStream(expectedAudio)
        }

        val imported = BankArchive.read(ByteArrayInputStream(output.toByteArray()))
        val archivedPad = imported.pads[2]

        assertEquals("Weekend set", imported.name)
        assertEquals("Short horn", archivedPad.pad.name)
        assertEquals(source.pads[2].colorArgb, archivedPad.pad.colorArgb)
        assertEquals(source.pads[2].gain, archivedPad.pad.gain, 0.0001f)
        assertEquals(source.pads[2].trimStart, archivedPad.pad.trimStart, 0.001f)
        assertEquals(source.pads[2].trimEnd, archivedPad.pad.trimEnd, 0.001f)
        assertEquals(32, archivedPad.pad.fadeInMs)
        assertEquals(81, archivedPad.pad.fadeOutMs)
        assertEquals(PadPlaybackMode.TOGGLE_LOOP, archivedPad.pad.playbackMode)
        assertEquals(RetriggerPolicy.OVERLAP, archivedPad.pad.retriggerPolicy)
        assertEquals(4, archivedPad.pad.chokeGroup)
        assertEquals(QuantizeDivision.SIXTEENTH, archivedPad.pad.quantize)
        assertTrue(archivedPad.pad.routeThroughFx)
        assertEquals(-7, archivedPad.pad.pitchSemitones)
        assertTrue(archivedPad.pad.reverse)
        assertArrayEquals(expectedAudio, requireNotNull(archivedPad.audioBytes))
        assertNull(imported.pads[1].audioBytes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingDeclaredAudioIsRejected() {
        val valid = archiveWithAudio()
        val manifest = readManifest(valid)
        val missing = zip(manifest)

        BankArchive.read(ByteArrayInputStream(missing))
    }

    @Test(expected = IllegalArgumentException::class)
    fun pathTraversalIsRejectedBeforeAudioIsAccepted() {
        val props = Properties().apply { load(ByteArrayInputStream(readManifest(archiveWithAudio()))) }
        props.setProperty("pad.0.asset", "../outside.audio")
        val manifest = serialize(props)
        val unsafe = zip(manifest, "../outside.audio" to byteArrayOf(4, 2))

        BankArchive.read(ByteArrayInputStream(unsafe))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedArchiveVersionIsRejected() {
        val props = Properties().apply { load(ByteArrayInputStream(readManifest(archiveWithAudio()))) }
        props.setProperty("version", "999")
        val manifest = serialize(props)

        BankArchive.read(ByteArrayInputStream(zip(manifest, "samples/pad-00.audio" to byteArrayOf(1))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun corruptNonZipInputIsRejected() {
        BankArchive.read(ByteArrayInputStream("broken archive".toByteArray()))
    }

    @Test
    fun normalizationKeepsSixteenSlotsAndSafeSettings() {
        val bank = SamplerBank(
            id = " ",
            name = "  A   very long sample bank name that is trimmed  ",
            pads = listOf(PadInfo(3, "  Pad   label  ", gain = 8f, trimStart = 0.9f, trimEnd = 0.2f, chokeGroup = 99)),
        ).normalized()

        assertEquals(16, bank.pads.size)
        assertEquals("bank", bank.id)
        assertEquals(24, bank.name.length)
        assertEquals("Pad label", bank.pads[3].name)
        assertEquals(1.5f, bank.pads[3].gain, 0f)
        assertTrue(bank.pads[3].trimEnd > bank.pads[3].trimStart)
        assertEquals(8, bank.pads[3].chokeGroup)
        assertFalse(bank.pads[0].loaded)
    }

    private fun archiveWithAudio(): ByteArray {
        val bank = SamplerBank("test", "Test", defaultPads().map { pad ->
            if (pad.index == 0) pad.copy(sourceUri = "memory://pad-0") else pad
        })
        val output = ByteArrayOutputStream()
        BankArchive.write(output, bank) { _ -> ByteArrayInputStream(byteArrayOf(8, 6, 7, 5, 3, 0, 9)) }
        return output.toByteArray()
    }

    private fun readManifest(archive: ByteArray): ByteArray = ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
        zip.nextEntry
        zip.readBytes()
    }

    private fun zip(manifest: ByteArray, vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("manifest.properties"))
            zip.write(manifest)
            zip.closeEntry()
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun serialize(properties: Properties): ByteArray {
        val output = ByteArrayOutputStream()
        properties.store(output, null)
        return output.toByteArray()
    }
}

