package cloud.gettothe.djfx

import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class BeatEstimate(
    val bpm: Int? = null,
    val confidence: Float = 0f,
    val phase: Float = 0f,
    val phaseKnown: Boolean = false,
    val manual: Boolean = false,
    val detectedBpm: Int? = null,
)

internal class BeatTracker(private val sampleRate: Int = 48_000) {
    private val intervals = ArrayDeque<Long>()
    private var rawFrame: Long? = null
    private var currentFrame = 0L
    private var lastOnsetFrame: Long? = null
    private var manualBpm: Int? = null
    private var manualAnchorFrame: Long? = null
    private var estimate = BeatEstimate()

    @Synchronized
    fun update(snapshot: IntArray): BeatEstimate {
        if (snapshot.size < 2) return estimate
        val currentRaw = unsigned(snapshot[0])
        val previousRaw = rawFrame
        if (previousRaw == null) {
            currentFrame = currentRaw
        } else {
            var step = (currentRaw - previousRaw) and UINT_MASK
            if (step > UINT_HALF) step -= UINT_MODULUS
            currentFrame = (currentFrame + step).coerceAtLeast(0L)
        }
        rawFrame = currentRaw

        val count = snapshot[1].coerceIn(0, snapshot.size - 2)
        for (index in 0 until count) {
            val onsetRaw = unsigned(snapshot[index + 2])
            val age = (currentRaw - onsetRaw) and UINT_MASK
            if (age > UINT_HALF) continue
            val onset = currentFrame - age
            val last = lastOnsetFrame
            if (last == null) {
                lastOnsetFrame = onset
                continue
            }
            if (onset <= last) continue
            val interval = onset - last
            lastOnsetFrame = onset
            if (interval in (sampleRate * 18L / 100L)..(sampleRate * 2L)) {
                if (intervals.size == MAX_INTERVALS) intervals.removeFirst()
                intervals.addLast(interval)
            }
        }

        val detected = detect()
        val manual = manualBpm
        estimate = if (manual != null) {
            val anchor = manualAnchorFrame
            val manualEstimate = if (anchor == null) BeatEstimate(manual, 1f, 0f, false, true)
            else BeatEstimate(manual, 1f, phaseFor(currentFrame, anchor, manual), true, true)
            manualEstimate.copy(detectedBpm = detected.bpm)
        } else detected.copy(detectedBpm = detected.bpm)
        return estimate
    }

    @Synchronized
    fun setManualBpm(bpm: Int, alignAtCurrentFrame: Boolean, preservePhase: Boolean = false): BeatEstimate {
        val safe = bpm.coerceIn(40, 240)
        val old = manualBpm
        val oldAnchor = manualAnchorFrame
        val oldPhase = when {
            preservePhase && old != null && oldAnchor != null -> phaseFor(currentFrame, oldAnchor, old)
            preservePhase && estimate.phaseKnown -> estimate.phase
            else -> 0f
        }
        manualBpm = safe
        manualAnchorFrame = when {
            alignAtCurrentFrame -> currentFrame
            preservePhase && (oldAnchor != null || estimate.phaseKnown) -> currentFrame - (oldPhase * beatFrames(safe)).toLong()
            else -> null
        }
        val anchor = manualAnchorFrame
        estimate = (if (anchor == null) BeatEstimate(safe, 1f, 0f, false, true)
        else BeatEstimate(safe, 1f, phaseFor(currentFrame, anchor, safe), true, true))
            .copy(detectedBpm = detect().bpm)
        return estimate
    }

    @Synchronized
    fun useAutomaticTempo(): BeatEstimate {
        manualBpm = null
        manualAnchorFrame = null
        estimate = detect()
        return estimate
    }

    @Synchronized
    fun reset() {
        intervals.clear()
        rawFrame = null
        currentFrame = 0L
        lastOnsetFrame = null
        manualBpm = null
        manualAnchorFrame = null
        estimate = BeatEstimate()
    }

    private fun detect(): BeatEstimate {
        if (intervals.size < MIN_INTERVALS) return BeatEstimate()
        val values = intervals.toList().sorted()
        val middle = values.size / 2
        val median = if (values.size % 2 == 0) (values[middle - 1] + values[middle]) / 2.0 else values[middle].toDouble()
        if (median <= 0.0) return BeatEstimate()
        var bpm = (60.0 * sampleRate / median).roundToInt()
        if (bpm > 180) bpm = (bpm / 2.0).roundToInt()
        if (bpm < 60) bpm *= 2
        if (bpm !in 40..240) return BeatEstimate()

        val mean = values.average()
        val variance = values.map { (it - mean) * (it - mean) }.average()
        val consistency = (1.0 - sqrt(variance) / median).coerceIn(0.0, 1.0)
        val confidence = (consistency * (values.size / 5.0)).coerceIn(0.0, 1.0).toFloat()
        val last = lastOnsetFrame ?: return BeatEstimate()
        return BeatEstimate(bpm, confidence, phaseFor(currentFrame, last, bpm), confidence >= MIN_CONFIDENCE, false)
    }

    private fun phaseFor(frame: Long, anchor: Long, bpm: Int): Float {
        val period = beatFrames(bpm)
        if (period <= 0.0) return 0f
        val elapsed = (frame - anchor).coerceAtLeast(0L).toDouble()
        return ((elapsed % period) / period).toFloat().coerceIn(0f, 0.999999f)
    }

    private fun beatFrames(bpm: Int): Double = sampleRate * 60.0 / bpm.coerceIn(40, 240)

    private fun unsigned(value: Int): Long = value.toLong() and UINT_MASK

    private companion object {
        const val UINT_MASK = 0xFFFF_FFFFL
        const val UINT_HALF = 0x7FFF_FFFFL
        const val UINT_MODULUS = 0x1_0000_0000L
        const val MAX_INTERVALS = 8
        const val MIN_INTERVALS = 4
        const val MIN_CONFIDENCE = 0.55f
    }
}
