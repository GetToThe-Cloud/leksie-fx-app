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
    external fun nativeSetFx(handle: Long, type: Int, wet: Float, cutoffHz: Float, delayMs: Float, bypassed: Boolean)
    external fun nativeSetSampleGain(handle: Long, gain: Float)
    external fun nativeSetOutputGain(handle: Long, gain: Float)
    external fun nativePanicMute(handle: Long, muted: Boolean)
    external fun nativeLoadSample(handle: Long, pad: Int, pcm: FloatArray): Boolean
    external fun nativeTrigger(handle: Long, pad: Int): Boolean
    external fun nativeStopSamples(handle: Long): Boolean
}
