package cloud.gettothe.djfx

import android.content.ContentResolver
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import java.nio.ByteOrder

internal data class DecodedSample(val name: String, val pcm48kStereo: FloatArray, val waveform: List<Float>)

internal class SampleDecoder(context: Context) {
    private val context = context.applicationContext
    private val resolver: ContentResolver = context.contentResolver

    fun displayName(uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)?.takeIf(String::isNotBlank) ?: "Sample"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf(String::isNotBlank) ?: "Sample"
    }

    fun decode(uri: Uri): DecodedSample {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = index
                    format = candidate
                    break
                }
            }
            require(trackIndex >= 0 && format != null) { "No audio track was found in this file" }
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                val durationUs = format.getLong(MediaFormat.KEY_DURATION)
                require(durationUs <= maxDurationUs) { "Use an audio file of 10 seconds or less for this build" }
            }
            val sourceRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val sourceChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            require(sourceRate in 8_000..192_000 && sourceChannels in 1..8) { "Unsupported audio format" }
            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()

            val sourceCapacityFrames = sourceRate * maxDurationSeconds
            val decoded = FloatArray(sourceCapacityFrames * 2)
            val info = MediaCodec.BufferInfo()
            var decodedFrames = 0
            var outputRate = sourceRate
            var outputChannels = sourceChannels
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var inputEnded = false
            var outputEnded = false
            while (!outputEnded && decodedFrames < sourceCapacityFrames) {
                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(codecTimeoutUs)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex) ?: error("Decoder input buffer unavailable")
                        inputBuffer.clear()
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(info, codecTimeoutUs)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val decodedFormat = codec.outputFormat
                        outputRate = decodedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = decodedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (decodedFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            decodedFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else AudioFormat.ENCODING_PCM_16BIT
                        require(outputRate in 8_000..192_000 && outputChannels in 1..8) { "Unsupported decoded audio format" }
                        require(pcmEncoding == AudioFormat.ENCODING_PCM_16BIT || pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                            "This Android decoder returned an unsupported PCM format"
                        }
                    }
                    else -> if (outputIndex >= 0) {
                        val buffer = codec.getOutputBuffer(outputIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val pcm = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                            val bytesPerSample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            val frames = pcm.remaining() / (bytesPerSample * outputChannels)
                            val takeFrames = minOf(frames, sourceCapacityFrames - decodedFrames)
                            for (frame in 0 until takeFrames) {
                                val base = frame * outputChannels
                                val left = readPcm(pcm, base, bytesPerSample, pcmEncoding)
                                val right = if (outputChannels > 1) {
                                    readPcm(pcm, base + 1, bytesPerSample, pcmEncoding)
                                } else left
                                val target = (decodedFrames + frame) * 2
                                decoded[target] = left
                                decoded[target + 1] = right
                            }
                            decodedFrames += takeFrames
                        }
                        outputEnded = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            require(decodedFrames > 0) { "The selected audio file contains no decodable audio" }
            val targetFrames = maxOf(1, (decodedFrames.toDouble() * targetSampleRate / outputRate).toInt())
            val output = FloatArray(targetFrames * 2)
            for (frame in 0 until targetFrames) {
                val sourcePosition = frame.toDouble() * outputRate / targetSampleRate
                val first = sourcePosition.toInt().coerceAtMost(decodedFrames - 1)
                val second = (first + 1).coerceAtMost(decodedFrames - 1)
                val fraction = (sourcePosition - first).toFloat()
                for (channel in 0..1) {
                    val a = decoded[first * 2 + channel]
                    val b = decoded[second * 2 + channel]
                    output[frame * 2 + channel] = (a + (b - a) * fraction).coerceIn(-1f, 1f)
                }
            }
            return DecodedSample(displayName(uri), output, waveformEnvelope(output))
        } finally {
            try {
                codec?.stop()
            } catch (_: IllegalStateException) {
                // Decoder may already be stopped after a platform error.
            }
            codec?.release()
            extractor.release()
        }
    }

    private fun readPcm(buffer: java.nio.ByteBuffer, sampleIndex: Int, bytesPerSample: Int, encoding: Int): Float {
        val offset = sampleIndex * bytesPerSample
        return if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            buffer.getFloat(offset).coerceIn(-1f, 1f)
        } else {
            buffer.getShort(offset).toFloat() / 32768f
        }
    }

    private fun waveformEnvelope(pcm: FloatArray): List<Float> {
        val frames = pcm.size / 2
        val bins = minOf(waveformBinCount, frames)
        if (bins <= 0) return emptyList()
        return List(bins) { bin ->
            val start = bin * frames / bins
            val end = maxOf(start + 1, (bin + 1) * frames / bins)
            var peak = 0f
            for (frame in start until end) {
                peak = maxOf(peak, kotlin.math.abs(pcm[frame * 2]), kotlin.math.abs(pcm[frame * 2 + 1]))
            }
            peak.coerceIn(0f, 1f)
        }
    }

    private companion object {
        const val targetSampleRate = 48_000
        const val maxDurationSeconds = 10
        const val maxDurationUs = 10_000_000L
        const val codecTimeoutUs = 10_000L
        const val waveformBinCount = 128
    }
}
