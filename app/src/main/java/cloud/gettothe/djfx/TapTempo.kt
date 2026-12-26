package cloud.gettothe.djfx

import kotlin.math.roundToInt

class TapTempo(private val nowMs: () -> Long = System::currentTimeMillis) {
    private val intervals = ArrayDeque<Long>()
    private var lastTapMs: Long? = null

    fun tap(): Int? {
        val now = nowMs()
        val previous = lastTapMs
        lastTapMs = now
        if (previous == null || now - previous > timeoutMs || now <= previous) {
            intervals.clear()
            return null
        }
        val interval = now - previous
        if (interval in minIntervalMs..maxIntervalMs) {
            intervals.addLast(interval)
            while (intervals.size > 5) intervals.removeFirst()
        }
        if (intervals.isEmpty()) return null
        val sorted = intervals.sorted()
        val median = sorted[sorted.size / 2]
        return (60_000.0 / median).roundToInt().coerceIn(40, 240)
    }

    fun reset() {
        lastTapMs = null
        intervals.clear()
    }

    private companion object {
        const val minIntervalMs = 250L
        const val maxIntervalMs = 1_500L
        const val timeoutMs = 2_500L
    }
}
