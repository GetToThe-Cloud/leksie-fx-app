package cloud.gettothe.djfx

import kotlin.math.max
import kotlin.math.min

internal data class BuildupMacroState(
    val armed: Boolean = false,
    val running: Boolean = false,
    val bars: Int = 4,
    val progress: Float = 0f,
)

internal class BuildupMacroScheduler {
    private var state = BuildupMacroState()
    private var previousPhase: Float? = null
    private var elapsedBeats = 0f

    @Synchronized
    fun arm(bars: Int, phaseKnown: Boolean, phase: Float): BuildupMacroState {
        if (!phaseKnown) return state
        val safeBars = bars.coerceIn(1, 8).let { candidate ->
            if (candidate in setOf(1, 2, 4, 8)) candidate else 4
        }
        elapsedBeats = 0f
        previousPhase = phase.coerceIn(0f, 0.999999f)
        state = BuildupMacroState(armed = phase >= DOWNBEAT_WINDOW, running = phase < DOWNBEAT_WINDOW,
            bars = safeBars, progress = 0f)
        return state
    }

    @Synchronized
    fun update(phaseKnown: Boolean, phase: Float): BuildupMacroState {
        if (!state.armed && !state.running) return state
        if (!phaseKnown) return cancel()
        val current = phase.coerceIn(0f, 0.999999f)
        val previous = previousPhase
        previousPhase = current
        if (previous == null) return state
        val wrapped = previous > 0.85f && current < 0.15f
        if (state.armed) {
            if (wrapped) state = state.copy(armed = false, running = true)
            return state
        }
        var delta = current - previous
        if (delta < -0.5f) delta += 1f
        if (delta < 0f || delta > 0.5f) delta = 0f
        elapsedBeats += delta
        val totalBeats = state.bars * 4f
        val progress = (elapsedBeats / totalBeats).coerceIn(0f, 1f)
        state = if (progress >= 1f) state.copy(running = false, progress = 1f)
        else state.copy(progress = progress)
        return state
    }

    @Synchronized
    fun cancel(): BuildupMacroState {
        state = state.copy(armed = false, running = false, progress = 0f)
        previousPhase = null
        elapsedBeats = 0f
        return state
    }

    fun current(): BuildupMacroState = synchronized(this) { state }

    private companion object {
        const val DOWNBEAT_WINDOW = 0.06f
    }
}
