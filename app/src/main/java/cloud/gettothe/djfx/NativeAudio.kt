package cloud.gettothe.djfx

internal object NativeAudio {
    init {
        System.loadLibrary("djfx_audio")
    }

    external fun nativeCreate(): Long
    external fun nativeDestroy(handle: Long)
    external fun nativeStart(handle: Long, inputDeviceId: Int, outputDeviceId: Int): Int
    external fun nativeStop(handle: Long)
    external fun nativeState(handle: Long): Int
    external fun nativeLastError(handle: Long): Int
    external fun nativeDiagnostics(handle: Long): IntArray
    external fun nativeMeters(handle: Long): FloatArray
    external fun nativePadProgress(handle: Long): FloatArray
    external fun nativeSetFx(handle: Long, type: Int, amount: Float, wet: Float, feedback: Float,
        cutoffHz: Float, delayMs: Float, bypassed: Boolean)
    external fun nativeSetBpm(handle: Long, bpm: Int)
    external fun nativeBeatSnapshot(handle: Long): IntArray
    external fun nativeSetIsolator(handle: Long, enabled: Boolean, lowGain: Float, midGain: Float, highGain: Float)
    external fun nativeSetBeatRepeat(handle: Long, enabled: Boolean, divisionIndex: Int)
    external fun nativeSetBuildup(handle: Long, enabled: Boolean, progress: Float, intensity: Float)
    external fun nativeSetBreakFx(handle: Long, mode: Int, amount: Float, divisionIndex: Int)
    external fun nativeTriggerRelease(handle: Long, mode: Int): Boolean
    external fun nativeSetPadConfig(
        handle: Long,
        pad: Int,
        gain: Float,
        trimStart: Float,
        trimEnd: Float,
        fadeInMs: Int,
        fadeOutMs: Int,
        mode: Int,
        retrigger: Int,
        chokeGroup: Int,
        quantize: Int,
        routeThroughFx: Boolean,
        pitchSemitones: Int,
        reverse: Boolean,
    )
    external fun nativeSetDucking(handle: Long, enabled: Boolean, depthDb: Float, attackMs: Float, releaseMs: Float)
    external fun nativeSetSampleGain(handle: Long, gain: Float)
    external fun nativeSetOutputGain(handle: Long, gain: Float)
    external fun nativePanicMute(handle: Long, muted: Boolean)
    external fun nativeLoadSample(handle: Long, pad: Int, pcm: FloatArray): Boolean
    external fun nativeAssignSample(handle: Long, sourcePad: Int, targetPad: Int): Boolean
    external fun nativeClearSample(handle: Long, pad: Int): Boolean
    external fun nativeTrigger(handle: Long, pad: Int): Boolean
    external fun nativeRelease(handle: Long, pad: Int): Boolean
    external fun nativeStopSamples(handle: Long): Boolean
}

