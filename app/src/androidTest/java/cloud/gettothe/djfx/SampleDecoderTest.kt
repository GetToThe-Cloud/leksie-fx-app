package cloud.gettothe.djfx

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleDecoderTest {
    @Test
    fun decodesAUserStylePcmWaveToStereo48KhzFloat() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = File(context.cacheDir, "beatflux-decoder-test.wav")
        source.writeBytes(makePcmWave())
        try {
            val decoded = SampleDecoder(context).decode(Uri.fromFile(source))
            assertEquals(9_600, decoded.pcm48kStereo.size)
            assertTrue(decoded.pcm48kStereo.all { it.isFinite() && it in -1f..1f })
            assertEquals(128, decoded.waveform.size)
            assertTrue(decoded.waveform.all { it in 0f..1f })
        } finally {
            source.delete()
        }
    }

    @Test
    fun decodesAudioLongerThanTenSeconds() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = File(context.cacheDir, "beatflux-long-decoder-test.wav")
        source.writeBytes(makePcmWave(frameCount = 12 * 48_000))
        try {
            val decoded = SampleDecoder(context).decode(Uri.fromFile(source))
            assertEquals(12 * 48_000 * 2, decoded.pcm48kStereo.size)
        } finally {
            source.delete()
        }
    }

    private fun makePcmWave(frameCount: Int = 4_800): ByteArray {
        val channels = 2
        val sampleRate = 48_000
        val pcm = ByteBuffer.allocate(frameCount * channels * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frameCount) { frame ->
            val value = if (frame % 2 == 0) 8_192.toShort() else (-8_192).toShort()
            pcm.putShort(value)
            pcm.putShort(value)
        }
        val audio = pcm.array()
        val output = ByteArrayOutputStream()
        output.write("RIFF".toByteArray(Charsets.US_ASCII))
        output.write(littleEndianInt(36 + audio.size))
        output.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        output.write(littleEndianInt(16))
        output.write(littleEndianShort(1))
        output.write(littleEndianShort(channels))
        output.write(littleEndianInt(sampleRate))
        output.write(littleEndianInt(sampleRate * channels * 2))
        output.write(littleEndianShort(channels * 2))
        output.write(littleEndianShort(16))
        output.write("data".toByteArray(Charsets.US_ASCII))
        output.write(littleEndianInt(audio.size))
        output.write(audio)
        return output.toByteArray()
    }

    private fun littleEndianInt(value: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun littleEndianShort(value: Int): ByteArray = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
}

