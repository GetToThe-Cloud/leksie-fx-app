package cloud.gettothe.djfx

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal data class DeviceOption(
    val id: Int,
    val label: String,
    val isUsb: Boolean,
)

internal data class PadInfo(
    val index: Int,
    val name: String,
    val loaded: Boolean = false,
    val loading: Boolean = false,
)

internal data class StreamDiagnostics(
    val inputRate: Int = 0,
    val outputRate: Int = 0,
    val inputChannels: Int = 0,
    val outputChannels: Int = 0,
    val inputBurst: Int = 0,
    val outputBurst: Int = 0,
    val inputBuffer: Int = 0,
    val outputBuffer: Int = 0,
    val inputDeviceId: Int = -1,
    val outputDeviceId: Int = -1,
    val audioApi: Int = 0,
    val ringOverflowFrames: Int = 0,
    val ringUnderflowFrames: Int = 0,
)

internal enum class EngineState { STOPPED, STARTING, RUNNING, ERROR }

internal data class PerformanceState(
    val inputs: List<DeviceOption> = emptyList(),
    val outputs: List<DeviceOption> = emptyList(),
    val selectedInputId: Int? = null,
    val selectedOutputId: Int? = null,
    val engineState: EngineState = EngineState.STOPPED,
    val testMode: Boolean = false,
    val error: String? = null,
    val diagnostics: StreamDiagnostics? = null,
    val inputPeak: Float = 0f,
    val inputRms: Float = 0f,
    val outputPeak: Float = 0f,
    val outputRms: Float = 0f,
    val pads: List<PadInfo> = (0 until 16).map { PadInfo(it, "PAD %02d".format(it + 1)) },
    val selectedPad: Int = 0,
    val sampleGain: Float = 0.7f,
    val outputGain: Float = 0.25f,
    val effect: Int = 2,
    val wet: Float = 0.35f,
    val cutoffHz: Float = 1_200f,
    val delayBeats: Float = 0.25f,
    val bpm: Int = 120,
    val bypassed: Boolean = true,
    val panicMuted: Boolean = false,
)

internal class AudioController(context: Context) : AudioDeviceCallback(), AudioManager.OnAudioFocusChangeListener {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val prefs = appContext.getSharedPreferences("sample-bank-v1", Context.MODE_PRIVATE)
    private val decoder = SampleDecoder(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nativeHandle = NativeAudio.nativeCreate()
    private val commandExecutor = Executors.newSingleThreadExecutor()
    private val pollExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private val generation = AtomicInteger(0)
    private val routeErrorQueued = AtomicBoolean(false)
    private val _state = MutableStateFlow(PerformanceState())
    val state: StateFlow<PerformanceState> = _state.asStateFlow()

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setOnAudioFocusChangeListener(this)
        .build()

    init {
        audioManager.registerAudioDeviceCallback(this, Handler(Looper.getMainLooper()))
        refreshDevices()
        pollExecutor.scheduleAtFixedRate(::pollNativeState, 0, 100, TimeUnit.MILLISECONDS)
        restoreSamples()
    }

    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refreshDevices()
    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refreshDevices()

    override fun onAudioFocusChange(focusChange: Int) {
        if (focusChange != AudioManager.AUDIOFOCUS_GAIN && _state.value.engineState == EngineState.RUNNING) {
            stopWithMessage("Audio focus was lost. Audio stopped; press Start to resume.")
        }
    }

    fun selectInput(id: Int) {
        _state.update { it.copy(selectedInputId = id, error = null) }
    }

    fun selectOutput(id: Int) {
        _state.update { it.copy(selectedOutputId = id, error = null) }
    }

    fun startLive() {
        val current = _state.value
        val input = current.inputs.firstOrNull { it.id == current.selectedInputId }
        val output = current.outputs.firstOrNull { it.id == current.selectedOutputId }
        if (input == null || output == null) {
            _state.update { it.copy(error = "Select an available input and output device first.") }
            return
        }
        if (!input.isUsb || !output.isUsb) {
            _state.update { it.copy(error = "Live passthrough requires a USB input and USB output route.") }
            return
        }
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _state.update { it.copy(error = "Allow microphone access before starting live USB audio.") }
            return
        }
        startRoute(input.id, output.id, testMode = false)
    }

    fun startTestMode() {
        val outputId = _state.value.selectedOutputId
        if (outputId == null) {
            _state.update { it.copy(error = "Select an output device for sampler test mode.") }
            return
        }
        startRoute(inputDeviceId = -1, outputDeviceId = outputId, testMode = true)
    }

    fun permissionDenied() {
        _state.update { it.copy(error = "Microphone permission was denied. Live USB input is unavailable until permission is granted.") }
    }

    private fun startRoute(inputDeviceId: Int, outputDeviceId: Int, testMode: Boolean) {
        val token = generation.incrementAndGet()
        routeErrorQueued.set(false)
        _state.update { it.copy(engineState = EngineState.STARTING, error = null, diagnostics = null, testMode = testMode) }
        val focus = audioManager.requestAudioFocus(focusRequest)
        if (focus != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            _state.update { it.copy(engineState = EngineState.ERROR, error = "Android did not grant audio focus.") }
            return
        }
        commandExecutor.execute {
            if (token != generation.get()) return@execute
            NativeAudio.nativeSetOutputGain(nativeHandle, _state.value.outputGain)
            NativeAudio.nativeSetFx(
                nativeHandle,
                _state.value.effect,
                _state.value.wet,
                _state.value.cutoffHz,
                delayMs(_state.value),
                _state.value.bypassed,
            )
            val result = NativeAudio.nativeStart(nativeHandle, inputDeviceId, outputDeviceId)
            if (token != generation.get()) {
                NativeAudio.nativeStop(nativeHandle)
            } else if (result != 0) {
                _state.update {
                    it.copy(engineState = EngineState.ERROR, error = startError(result), diagnostics = null)
                }
                audioManager.abandonAudioFocusRequest(focusRequest)
            } else {
                NativeAudio.nativePanicMute(nativeHandle, _state.value.panicMuted)
                _state.update { it.copy(engineState = EngineState.RUNNING, error = null) }
            }
        }
    }

    fun stop() {
        generation.incrementAndGet()
        commandExecutor.execute { NativeAudio.nativeStop(nativeHandle) }
        audioManager.abandonAudioFocusRequest(focusRequest)
        _state.update { it.copy(engineState = EngineState.STOPPED, diagnostics = null) }
    }

    private fun stopWithMessage(message: String) {
        generation.incrementAndGet()
        commandExecutor.execute { NativeAudio.nativeStop(nativeHandle) }
        audioManager.abandonAudioFocusRequest(focusRequest)
        _state.update { it.copy(engineState = EngineState.ERROR, diagnostics = null, error = message) }
    }

    fun setEffect(effect: Int) = updateFx { it.copy(effect = effect.coerceIn(0, 2)) }
    fun setWet(value: Float) = updateFx { it.copy(wet = value.coerceIn(0f, 1f)) }
    fun setCutoff(value: Float) = updateFx { it.copy(cutoffHz = value.coerceIn(60f, 12_000f)) }
    fun setDelayBeats(value: Float) = updateFx { it.copy(delayBeats = value.coerceIn(0.125f, 0.5f)) }

    fun setBpm(value: Int) {
        val bpm = value.coerceIn(40, 240)
        _state.update { it.copy(bpm = bpm) }
        syncFx(_state.value)
    }

    fun toggleBypass() {
        _state.update { it.copy(bypassed = !it.bypassed) }
        syncFx(_state.value)
    }

    fun togglePanicMute() {
        val next = !_state.value.panicMuted
        _state.update { it.copy(panicMuted = next) }
        NativeAudio.nativePanicMute(nativeHandle, next)
    }

    fun setSampleGain(value: Float) {
        val safe = value.coerceIn(0f, 1f)
        _state.update { it.copy(sampleGain = safe) }
        NativeAudio.nativeSetSampleGain(nativeHandle, safe)
    }

    fun setOutputGain(value: Float) {
        val safe = value.coerceIn(0f, 1f)
        _state.update { it.copy(outputGain = safe) }
        NativeAudio.nativeSetOutputGain(nativeHandle, safe)
    }

    fun selectPad(index: Int) {
        if (index in 0..15) _state.update { it.copy(selectedPad = index) }
    }

    fun triggerPad(index: Int) {
        if (_state.value.engineState == EngineState.RUNNING && index in 0..15) {
            NativeAudio.nativeTrigger(nativeHandle, index)
        }
    }

    fun stopAllSamples() {
        NativeAudio.nativeStopSamples(nativeHandle)
    }

    fun importSample(index: Int, uri: Uri) {
        if (index !in 0..15) return
        _state.update { current ->
            current.copy(pads = current.pads.map { if (it.index == index) it.copy(loading = true) else it })
        }
        scope.launch {
            try {
                try {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: SecurityException) {
                    // Some providers grant a transient URI; its sample remains loaded for this process.
                }
                val decoded = withContext(Dispatchers.IO) { decoder.decode(uri) }
                val accepted = NativeAudio.nativeLoadSample(nativeHandle, index, decoded.pcm48kStereo)
                require(accepted) { "Sample could not be loaded. Use a valid stereo or mono audio file under 10 seconds." }
                prefs.edit().putString("pad.$index.uri", uri.toString()).putString("pad.$index.name", decoded.name).apply()
                _state.update { current ->
                    current.copy(
                        pads = current.pads.map {
                            if (it.index == index) it.copy(name = decoded.name.take(28), loaded = true, loading = false) else it
                        },
                        error = null,
                    )
                }
            } catch (failure: Exception) {
                _state.update { current ->
                    current.copy(
                        pads = current.pads.map { if (it.index == index) it.copy(loading = false) else it },
                        error = failure.message ?: "The selected audio could not be decoded.",
                    )
                }
            }
        }
    }

    private fun restoreSamples() {
        scope.launch {
            for (index in 0..15) {
                val uriText = prefs.getString("pad.$index.uri", null) ?: continue
                val uri = Uri.parse(uriText)
                val name = prefs.getString("pad.$index.name", "Sample") ?: "Sample"
                _state.update { current ->
                    current.copy(pads = current.pads.map { if (it.index == index) it.copy(name = name.take(28), loading = true) else it })
                }
                try {
                    val decoded = withContext(Dispatchers.IO) { decoder.decode(uri) }
                    val loaded = NativeAudio.nativeLoadSample(nativeHandle, index, decoded.pcm48kStereo)
                    require(loaded) { "Sample bank memory limit reached. Restart the app before replacing more files." }
                    _state.update { current ->
                        current.copy(pads = current.pads.map { if (it.index == index) it.copy(name = name.take(28), loaded = true, loading = false) else it })
                    }
                } catch (_: Exception) {
                    _state.update { current ->
                        current.copy(pads = current.pads.map { if (it.index == index) it.copy(loading = false, loaded = false, name = "MISSING FILE") else it })
                    }
                }
            }
        }
    }

    private fun updateFx(transform: (PerformanceState) -> PerformanceState) {
        _state.update(transform)
        syncFx(_state.value)
    }

    private fun syncFx(current: PerformanceState) {
        NativeAudio.nativeSetFx(
            nativeHandle,
            current.effect,
            current.wet,
            current.cutoffHz,
            delayMs(current),
            current.bypassed,
        )
    }

    private fun delayMs(current: PerformanceState): Float =
        (60_000f / current.bpm.toFloat()) * current.delayBeats

    private fun refreshDevices() {
        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .filter { it.isSource && !it.isBluetooth() }.map { it.toOption() }.sortedBy { !it.isUsb }
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink && !it.isBluetooth() }.map { it.toOption() }.sortedBy { !it.isUsb }
        _state.update { old ->
            val inputId = old.selectedInputId?.takeIf { id -> inputs.any { it.id == id } }
                ?: inputs.firstOrNull { it.isUsb }?.id
            val outputId = old.selectedOutputId?.takeIf { id -> outputs.any { it.id == id } }
                ?: outputs.firstOrNull { it.isUsb }?.id
                ?: outputs.firstOrNull()?.id
            old.copy(inputs = inputs, outputs = outputs, selectedInputId = inputId, selectedOutputId = outputId)
        }
        val current = _state.value
        if (current.engineState == EngineState.RUNNING) {
            val diagnostics = current.diagnostics
            if (diagnostics != null &&
                ((diagnostics.inputDeviceId >= 0 && inputs.none { it.id == diagnostics.inputDeviceId }) ||
                    outputs.none { it.id == diagnostics.outputDeviceId })) {
                stopWithMessage("The selected USB route disconnected. Audio stopped; reconnect it and press Start.")
            }
        }
    }

    private fun pollNativeState() {
        if (nativeHandle == 0L) return
        val nativeState = NativeAudio.nativeState(nativeHandle)
        val values = NativeAudio.nativeDiagnostics(nativeHandle)
        val meters = NativeAudio.nativeMeters(nativeHandle)
        if (nativeState == 2 && routeErrorQueued.compareAndSet(false, true)) {
            val errorCode = NativeAudio.nativeLastError(nativeHandle)
            val message = startError(errorCode)
            _state.update { it.copy(engineState = EngineState.ERROR, error = message) }
            commandExecutor.execute { NativeAudio.nativeStop(nativeHandle) }
            audioManager.abandonAudioFocusRequest(focusRequest)
        } else if (nativeState == 1) {
            val diagnostics = StreamDiagnostics(
                inputRate = values.getOrElse(1) { 0 },
                outputRate = values.getOrElse(2) { 0 },
                inputChannels = values.getOrElse(3) { 0 },
                outputChannels = values.getOrElse(4) { 0 },
                inputBurst = values.getOrElse(5) { 0 },
                outputBurst = values.getOrElse(6) { 0 },
                inputBuffer = values.getOrElse(7) { 0 },
                outputBuffer = values.getOrElse(8) { 0 },
                inputDeviceId = values.getOrElse(9) { -1 },
                outputDeviceId = values.getOrElse(10) { -1 },
                audioApi = values.getOrElse(11) { 0 },
                ringOverflowFrames = values.getOrElse(12) { 0 },
                ringUnderflowFrames = values.getOrElse(13) { 0 },
            )
            _state.update {
                it.copy(
                    engineState = EngineState.RUNNING,
                    diagnostics = diagnostics,
                    inputPeak = meters.getOrElse(0) { 0f },
                    inputRms = meters.getOrElse(1) { 0f },
                    outputPeak = meters.getOrElse(2) { 0f },
                    outputRms = meters.getOrElse(3) { 0f },
                )
            }
        }
    }

    private fun startError(code: Int): String = when (code) {
        1 -> "Could not open the selected audio input. Check permission and USB routing."
        2 -> "Could not open the selected audio output. Select another route and retry."
        3 -> "The USB input did not start. Reconnect it and retry."
        4 -> "The audio output did not start. Check the output route and retry."
        5 -> "The device did not negotiate 48 kHz stereo float audio. This route is unsupported."
        6 -> "Android closed the audio stream. Output was muted; reconnect and press Start."
        else -> "The native audio engine could not start."
    }

    private fun AudioDeviceInfo.isBluetooth(): Boolean = type in setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
    )

    private fun AudioDeviceInfo.toOption(): DeviceOption {
        val usb = type == AudioDeviceInfo.TYPE_USB_DEVICE || type == AudioDeviceInfo.TYPE_USB_HEADSET
        val name = productName.toString().takeIf(String::isNotBlank) ?: "Android audio device"
        return DeviceOption(id, if (usb) "USB · $name" else name, usb)
    }

    fun close() {
        audioManager.unregisterAudioDeviceCallback(this)
        audioManager.abandonAudioFocusRequest(focusRequest)
        pollExecutor.shutdownNow()
        scope.cancel()
        generation.incrementAndGet()
        commandExecutor.execute {
            NativeAudio.nativeStop(nativeHandle)
            NativeAudio.nativeDestroy(nativeHandle)
        }
        commandExecutor.shutdown()
    }
}
