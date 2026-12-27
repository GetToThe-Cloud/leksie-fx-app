package cloud.gettothe.djfx

import cloud.gettothe.djfx.ui.theme.AppThemeMode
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
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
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
import kotlin.coroutines.resume

internal data class DeviceOption(
    val id: Int,
    val label: String,
    val isUsb: Boolean,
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
    val driftCorrectionPpm: Int = 0,
    val ringFillFrames: Int = 0,
)

internal enum class EngineState { STOPPED, STARTING, RUNNING, ERROR }

private data class StoredSampler(
    val banks: List<SamplerBank>,
    val activeBankId: String,
    val padLayout: Int,
    val sampleGain: Float,
    val duckingEnabled: Boolean,
    val duckingDepthDb: Float,
    val duckingAttackMs: Float,
    val duckingReleaseMs: Float,
)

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
    val banks: List<SamplerBank> = defaultBanks(),
    val activeBankId: String = "party",
    val pads: List<PadInfo> = defaultPads(),
    val selectedPad: Int = 0,
    val page: PerformancePage = PerformancePage.FULL_FX,
    val padLayout: Int = 16,
    val padPage: Int = 0,
    val editMode: Boolean = false,
    val sampleGain: Float = 0.7f,
    val samplePeak: Float = 0f,
    val sampleRms: Float = 0f,
    val padProgress: List<Float> = List(16) { -1f },
    val duckingEnabled: Boolean = false,
    val duckingDepthDb: Float = 6f,
    val duckingAttackMs: Float = 10f,
    val duckingReleaseMs: Float = 180f,
    val outputGain: Float = 0.25f,
    val effect: Int = 2,
    val wet: Float = 0.35f,
    val fxAmount: Float = 1f,
    val feedback: Float = 0.35f,
    val cutoffHz: Float = 1_200f,
    val delayBeats: Float = 0.25f,
    val bpm: Int = 120,
    val manualTempo: Boolean = false,
    val detectedBpm: Int? = null,
    val beatConfidence: Float = 0f,
    val beatPhase: Float = 0f,
    val phaseKnown: Boolean = false,
    val isolatorEnabled: Boolean = false,
    val lowBandDb: Float = 0f,
    val midBandDb: Float = 0f,
    val highBandDb: Float = 0f,
    val beatRepeatEnabled: Boolean = false,
    val beatRepeatDivision: Int = 2,
    val breakMode: BreakFxMode = BreakFxMode.OFF,
    val breakAmount: Float = 0.45f,
    val breakDivision: Int = 1,
    val comboPresets: List<ComboPreset> = defaultComboPresets(),
    val selectedComboPresetId: String? = null,
    val scenes: List<PerformanceScene> = emptyList(),
    val selectedSceneId: String? = null,
    val routeProfiles: List<RouteProfile> = emptyList(),
    val selectedRouteProfileId: String? = null,
    val routeProfileWarning: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val buildupArmed: Boolean = false,
    val buildupRunning: Boolean = false,
    val buildupBars: Int = 4,
    val buildupProgress: Float = 0f,
    val bypassed: Boolean = true,
    val panicMuted: Boolean = false,
)

internal class AudioController(context: Context) : AudioDeviceCallback(), AudioManager.OnAudioFocusChangeListener {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val prefs = appContext.getSharedPreferences("sample-bank-v2", Context.MODE_PRIVATE)
    private val legacyPrefs = appContext.getSharedPreferences("sample-bank-v1", Context.MODE_PRIVATE)
    private val profilePrefs = appContext.getSharedPreferences("performance-profiles-v1", Context.MODE_PRIVATE)
    private val uiPrefs = appContext.getSharedPreferences("beatflux-ui-v1", Context.MODE_PRIVATE)
    private val storedProfiles = loadProfiles()
    private val decoder = SampleDecoder(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nativeHandle = NativeAudio.nativeCreate()
    private val commandExecutor = Executors.newSingleThreadExecutor()
    private val pollExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private val generation = AtomicInteger(0)
    private val bankLoadGeneration = AtomicInteger(0)
    private val routeErrorQueued = AtomicBoolean(false)
    private val beatTracker = BeatTracker()
    private val buildupScheduler = BuildupMacroScheduler()
    private val macroLock = Any()
    private val nativeLifecycleLock = Any()
    private val closed = AtomicBoolean(false)
    private val storedSampler = loadStoredSampler()
    private val initialBanks = markActiveBankLoading(storedSampler.banks, storedSampler.activeBankId)
    private val _state = MutableStateFlow(
        PerformanceState(
            banks = initialBanks,
            activeBankId = storedSampler.activeBankId,
            pads = initialBanks.first { it.id == storedSampler.activeBankId }.pads,
            padLayout = storedSampler.padLayout,
            sampleGain = storedSampler.sampleGain,
            duckingEnabled = storedSampler.duckingEnabled,
            duckingDepthDb = storedSampler.duckingDepthDb,
            duckingAttackMs = storedSampler.duckingAttackMs,
            duckingReleaseMs = storedSampler.duckingReleaseMs,
            comboPresets = storedProfiles.presets,
            selectedComboPresetId = storedProfiles.presets.firstOrNull()?.id,
            scenes = storedProfiles.scenes,
            routeProfiles = storedProfiles.routes,
            themeMode = AppThemeMode.fromStored(uiPrefs.getString("theme", null)),
        ),
    )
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
        persistSampler()
        loadSelectedBankSamples()
    }

    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refreshDevices()

    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
        val active = _state.value
        val removedIds = removedDevices.map { it.id }.toSet()
        val activeInputId = active.diagnostics?.inputDeviceId?.takeIf { it >= 0 } ?: active.selectedInputId
        val activeOutputId = active.diagnostics?.outputDeviceId?.takeIf { it >= 0 } ?: active.selectedOutputId
        val inputLost = !active.testMode && activeInputId != null && activeInputId in removedIds
        val outputLost = activeOutputId != null && activeOutputId in removedIds
        if ((active.engineState == EngineState.RUNNING || active.engineState == EngineState.STARTING) &&
            (inputLost || outputLost)
        ) {
            stopWithMessage("The selected USB route disconnected. Audio stopped; reconnect it and press Start.")
        }
        refreshDevices()
    }

    override fun onAudioFocusChange(focusChange: Int) {
        if (focusChange != AudioManager.AUDIOFOCUS_GAIN && _state.value.engineState == EngineState.RUNNING) {
            stopWithMessage("Audio focus was lost. Audio stopped; press Start to resume.")
        }
    }

    fun selectInput(id: Int) {
        _state.update { it.copy(selectedInputId = id, error = null, routeProfileWarning = null) }
    }

    fun selectOutput(id: Int) {
        _state.update { it.copy(selectedOutputId = id, error = null, routeProfileWarning = null) }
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
        beatTracker.reset()
        _state.update { it.copy(detectedBpm = null, beatConfidence = 0f, beatPhase = 0f, phaseKnown = false) }
        val token = generation.incrementAndGet()
        routeErrorQueued.set(false)
        _state.update {
            it.copy(engineState = EngineState.STARTING, error = null, diagnostics = null,
                testMode = testMode, padProgress = List(16) { -1f })
        }
        val focus = audioManager.requestAudioFocus(focusRequest)
        if (focus != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            _state.update { it.copy(engineState = EngineState.ERROR, error = "Android did not grant audio focus.") }
            return
        }
        commandExecutor.execute {
            if (token != generation.get()) return@execute
            NativeAudio.nativeSetOutputGain(nativeHandle, _state.value.outputGain)
            NativeAudio.nativeSetSampleGain(nativeHandle, _state.value.sampleGain)
            NativeAudio.nativeSetBpm(nativeHandle, _state.value.bpm)
            NativeAudio.nativeSetDucking(nativeHandle, _state.value.duckingEnabled,
                _state.value.duckingDepthDb, _state.value.duckingAttackMs, _state.value.duckingReleaseMs)
            _state.value.pads.forEach(::syncNativePadConfig)
            NativeAudio.nativeSetFx(
                nativeHandle,
                _state.value.effect,
                _state.value.fxAmount,
                _state.value.wet,
                _state.value.feedback,
                _state.value.cutoffHz,
                delayMs(_state.value),
                _state.value.bypassed,
            )
            syncPhase3(_state.value)
            syncBuildup(_state.value)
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
        cancelBuildup()
        generation.incrementAndGet()
        commandExecutor.execute { NativeAudio.nativeStop(nativeHandle) }
        audioManager.abandonAudioFocusRequest(focusRequest)
        _state.update { it.copy(engineState = EngineState.STOPPED, diagnostics = null, padProgress = List(16) { -1f }) }
    }

    private fun stopWithMessage(message: String) {
        cancelBuildup()
        generation.incrementAndGet()
        commandExecutor.execute { NativeAudio.nativeStop(nativeHandle) }
        audioManager.abandonAudioFocusRequest(focusRequest)
        _state.update { it.copy(engineState = EngineState.ERROR, diagnostics = null, error = message, padProgress = List(16) { -1f }) }
    }

    fun setEffect(effect: Int) = updateFx { it.copy(effect = effect.coerceIn(0, 2)) }
    fun setWet(value: Float) = updateFx { it.copy(wet = value.coerceIn(0f, 1f)) }

    fun setFxAmount(value: Float) = updateFx { it.copy(fxAmount = value.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f) }

    fun setFeedback(value: Float) = updateFx { it.copy(feedback = value.takeIf(Float::isFinite)?.coerceIn(0f, 0.95f) ?: 0.35f) }
    fun setCutoff(value: Float) = updateFx { it.copy(cutoffHz = value.coerceIn(60f, 12_000f)) }
    fun setDelayBeats(value: Float) = updateFx { it.copy(delayBeats = value.coerceIn(0.125f, 0.5f)) }

    fun setBpm(value: Int) {
        val bpm = value.coerceIn(40, 240)
        beatTracker.setManualBpm(bpm, alignAtCurrentFrame = false)
        _state.update { it.copy(bpm = bpm, manualTempo = true) }
        NativeAudio.nativeSetBpm(nativeHandle, bpm)
        syncFx(_state.value)
    }

    fun tapTempo(value: Int) {
        val bpm = value.coerceIn(40, 240)
        val aligned = _state.value.engineState == EngineState.RUNNING && !_state.value.testMode
        beatTracker.setManualBpm(bpm, alignAtCurrentFrame = aligned)
        _state.update {
            it.copy(bpm = bpm, manualTempo = true, beatPhase = 0f,
                phaseKnown = aligned, beatConfidence = if (aligned) 1f else 0f)
        }
        NativeAudio.nativeSetBpm(nativeHandle, bpm)
        syncFx(_state.value)
    }

    fun scaleTempo(factor: Float) {
        if (!factor.isFinite() || factor <= 0f) return
        val bpm = (_state.value.bpm * factor).toInt().coerceIn(40, 240)
        beatTracker.setManualBpm(bpm, alignAtCurrentFrame = false, preservePhase = true)
        _state.update { it.copy(bpm = bpm, manualTempo = true) }
        NativeAudio.nativeSetBpm(nativeHandle, bpm)
        syncFx(_state.value)
    }

    fun useDetectedTempo() {
        val estimate = beatTracker.useAutomaticTempo()
        val bpm = estimate.bpm?.takeIf { estimate.confidence >= 0.55f } ?: _state.value.bpm
        _state.update {
            it.copy(manualTempo = false, bpm = bpm, detectedBpm = estimate.bpm,
                beatConfidence = estimate.confidence, beatPhase = estimate.phase, phaseKnown = estimate.phaseKnown)
        }
        NativeAudio.nativeSetBpm(nativeHandle, bpm)
        syncFx(_state.value)
    }

    fun setIsolator(enabled: Boolean, lowDb: Float, midDb: Float, highDb: Float) {
        _state.update {
            it.copy(
                isolatorEnabled = enabled,
                lowBandDb = lowDb.coerceIn(-24f, 6f),
                midBandDb = midDb.coerceIn(-24f, 6f),
                highBandDb = highDb.coerceIn(-24f, 6f),
            )
        }
        syncPhase3(_state.value)
    }

    fun setBeatRepeat(enabled: Boolean, division: Int) {
        _state.update { it.copy(beatRepeatEnabled = enabled, beatRepeatDivision = division.coerceIn(0, 4)) }
        syncPhase3(_state.value)
    }

    fun setBreakFx(mode: BreakFxMode, amount: Float, division: Int) {
        val safeAmount = amount.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.45f
        _state.update { it.copy(breakMode = mode, breakAmount = safeAmount, breakDivision = division.coerceIn(0, 2)) }
        syncBreakFx(_state.value)
    }

    fun triggerRelease(mode: ReleaseFxMode) {
        val current = _state.value
        if (current.bypassed || current.engineState != EngineState.RUNNING || current.testMode) return
        commandExecutor.execute { NativeAudio.nativeTriggerRelease(nativeHandle, mode.nativeValue) }
    }

    fun applyComboPreset(id: String) {
        val preset = _state.value.comboPresets.firstOrNull { it.id == id } ?: return
        applyFxSnapshot(preset.fx)
        _state.update { it.copy(selectedComboPresetId = id) }
    }

    fun saveComboPreset(name: String) {
        val safeName = name.trim().replace(Regex("\\s+"), " ").take(24)
        if (safeName.isBlank()) return
        val current = _state.value
        if (current.comboPresets.size >= MAX_PRESETS) {
            _state.update { it.copy(error = "A maximum of $MAX_PRESETS combo presets is supported.") }
            return
        }
        val preset = ComboPreset(UUID.randomUUID().toString(), safeName, current.fxSnapshot())
        _state.update { it.copy(comboPresets = it.comboPresets + preset, selectedComboPresetId = preset.id) }
        persistProfiles()
    }

    fun updateComboPreset(id: String) {
        _state.update { state ->
            state.copy(comboPresets = state.comboPresets.map { if (it.id == id) it.copy(fx = state.fxSnapshot()) else it },
                selectedComboPresetId = id)
        }
        persistProfiles()
    }

    fun deleteComboPreset(id: String) {
        _state.update { state ->
            state.copy(comboPresets = state.comboPresets.filterNot { it.id == id },
                selectedComboPresetId = state.selectedComboPresetId.takeUnless { it == id })
        }
        persistProfiles()
    }

    fun saveScene(name: String) {
        val safeName = name.trim().replace(Regex("\\s+"), " ").take(24)
        if (safeName.isBlank()) return
        val current = _state.value
        if (current.scenes.size >= MAX_SCENES) {
            _state.update { it.copy(error = "A maximum of $MAX_SCENES saved scenes is supported.") }
            return
        }
        val activeBank = current.banks.firstOrNull { it.id == current.activeBankId } ?: return
        val scene = PerformanceScene(
            id = UUID.randomUUID().toString(), name = safeName, bpm = current.bpm,
            sampleGain = current.sampleGain, outputGain = current.outputGain, padLayout = current.padLayout,
            page = current.page, selectedPad = current.selectedPad, fx = current.fxSnapshot(),
            bank = activeBank.copy(pads = activeBank.pads.map { it.copy(loaded = false, loading = false, waveform = emptyList()) }),
        )
        _state.update { it.copy(scenes = it.scenes + scene, selectedSceneId = scene.id) }
        persistProfiles()
    }

    fun applyScene(id: String) {
        val current = _state.value
        val scene = current.scenes.firstOrNull { it.id == id } ?: return
        val existing = current.banks.any { it.id == scene.bank.id }
        if (!existing && current.banks.size >= MAX_BANKS) {
            _state.update { it.copy(error = "Cannot restore this scene: all $MAX_BANKS bank slots are occupied.") }
            return
        }
        val normalizedBank = scene.bank.normalized()
        val restoredBank = normalizedBank.copy(pads = normalizedBank.pads.map {
            it.copy(loaded = false, loading = it.sourceUri != null, waveform = emptyList())
        }).normalized()
        val banks = if (existing) current.banks.map { if (it.id == restoredBank.id) restoredBank else it }
        else current.banks + restoredBank
        beatTracker.setManualBpm(scene.bpm.coerceIn(40, 240), alignAtCurrentFrame = false)
        _state.update { state ->
            state.copy(
                banks = banks, activeBankId = restoredBank.id, pads = restoredBank.pads,
                selectedPad = scene.selectedPad.coerceIn(0, 15), padLayout = scene.padLayout,
                padPage = 0, page = scene.page, bpm = scene.bpm.coerceIn(40, 240),
                manualTempo = true, sampleGain = scene.sampleGain.coerceIn(0f, 1f),
                outputGain = scene.outputGain.coerceIn(0f, 1f), selectedSceneId = scene.id,
                beatPhase = 0f, phaseKnown = false, beatConfidence = 0f,
            ).withFx(scene.fx)
        }
        NativeAudio.nativeSetBpm(nativeHandle, _state.value.bpm)
        NativeAudio.nativeSetSampleGain(nativeHandle, _state.value.sampleGain)
        NativeAudio.nativeSetOutputGain(nativeHandle, _state.value.outputGain)
        syncFx(_state.value)
        syncPhase3(_state.value)
        syncBuildup(_state.value)
        persistSampler()
        activateBank(restoredBank.id)
    }

    fun deleteScene(id: String) {
        _state.update { it.copy(scenes = it.scenes.filterNot { scene -> scene.id == id },
            selectedSceneId = it.selectedSceneId.takeUnless { selected -> selected == id }) }
        persistProfiles()
    }

    fun saveRouteProfile(name: String) {
        val safeName = name.trim().replace(Regex("\\s+"), " ").take(24)
        if (safeName.isBlank()) return
        val current = _state.value
        val input = current.inputs.firstOrNull { it.id == current.selectedInputId }
        val output = current.outputs.firstOrNull { it.id == current.selectedOutputId }
        if (input == null || output == null) {
            _state.update { it.copy(routeProfileWarning = "Select available input and output routes before saving a route profile.") }
            return
        }
        if (current.routeProfiles.size >= MAX_ROUTE_PROFILES) {
            _state.update { it.copy(error = "A maximum of $MAX_ROUTE_PROFILES route profiles is supported.") }
            return
        }
        val profile = RouteProfile(UUID.randomUUID().toString(), safeName, input.label, input.isUsb, output.label, output.isUsb)
        _state.update { it.copy(routeProfiles = it.routeProfiles + profile, selectedRouteProfileId = profile.id, routeProfileWarning = null) }
        persistProfiles()
    }

    fun applyRouteProfile(id: String) {
        val state = _state.value
        val profile = state.routeProfiles.firstOrNull { it.id == id } ?: return
        val input = state.inputs.firstOrNull { it.label == profile.inputLabel && it.isUsb == profile.inputUsb }
        val output = state.outputs.firstOrNull { it.label == profile.outputLabel && it.isUsb == profile.outputUsb }
        if (input == null || output == null) {
            val missing = buildList {
                if (input == null) add("input '${profile.inputLabel}'")
                if (output == null) add("output '${profile.outputLabel}'")
            }.joinToString(" and ")
            _state.update { it.copy(selectedRouteProfileId = id,
                routeProfileWarning = "Route profile '${profile.name}' is unavailable: $missing. Select devices manually, then press Start.") }
            return
        }
        _state.update { it.copy(selectedInputId = input.id, selectedOutputId = output.id,
            selectedRouteProfileId = id, routeProfileWarning = null, error = null) }
    }

    fun deleteRouteProfile(id: String) {
        _state.update { it.copy(routeProfiles = it.routeProfiles.filterNot { profile -> profile.id == id },
            selectedRouteProfileId = it.selectedRouteProfileId.takeUnless { selected -> selected == id }) }
        persistProfiles()
    }

    fun armBuildup(bars: Int) {
        synchronized(macroLock) {
            val current = _state.value
            val macro = buildupScheduler.arm(bars, current.phaseKnown, current.beatPhase)
            _state.update {
                it.copy(buildupArmed = macro.armed, buildupRunning = macro.running,
                    buildupBars = macro.bars, buildupProgress = macro.progress)
            }
            syncBuildup(_state.value)
        }
    }

    fun cancelBuildup() {
        synchronized(macroLock) {
            val macro = buildupScheduler.cancel()
            _state.update { it.copy(buildupArmed = macro.armed, buildupRunning = macro.running, buildupProgress = 0f) }
            syncBuildup(_state.value)
        }
    }

    fun toggleBypass() {
        _state.update { it.copy(bypassed = !it.bypassed) }
        if (_state.value.bypassed) cancelBuildup()
        val current = _state.value
        syncFx(current)
        syncPhase3(current)
        syncBuildup(current)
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
        persistSampler()
    }

    fun setDucking(enabled: Boolean, depthDb: Float, attackMs: Float, releaseMs: Float) {
        _state.update {
            it.copy(
                duckingEnabled = enabled,
                duckingDepthDb = depthDb.coerceIn(0f, 18f),
                duckingAttackMs = attackMs.coerceIn(1f, 250f),
                duckingReleaseMs = releaseMs.coerceIn(10f, 1000f),
            )
        }
        val current = _state.value
        NativeAudio.nativeSetDucking(nativeHandle, current.duckingEnabled, current.duckingDepthDb,
            current.duckingAttackMs, current.duckingReleaseMs)
        persistSampler()
    }

    fun selectPage(page: PerformancePage) {
        _state.update { it.copy(page = page) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        uiPrefs.edit().putString("theme", mode.name).apply()
        _state.update { it.copy(themeMode = mode) }
    }

    fun setPadLayout(layout: Int) {
        if (layout !in setOf(4, 8, 16)) return
        _state.update { it.copy(padLayout = layout, padPage = 0) }
        persistSampler()
    }

    fun setPadPage(page: Int) {
        val current = _state.value
        val lastPage = (16 + current.padLayout - 1) / current.padLayout - 1
        _state.update { it.copy(padPage = page.coerceIn(0, lastPage)) }
    }

    fun setEditMode(enabled: Boolean) {
        _state.update { it.copy(editMode = enabled) }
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
            commandExecutor.execute { NativeAudio.nativeTrigger(nativeHandle, index) }
        }
    }

    fun releasePad(index: Int) {
        if (index in 0..15) commandExecutor.execute { NativeAudio.nativeRelease(nativeHandle, index) }
    }

    fun stopAllSamples() {
        commandExecutor.execute { NativeAudio.nativeStopSamples(nativeHandle) }
    }

    fun setPadConfig(bankId: String, index: Int, edited: PadInfo) {
        if (index !in 0..15) return
        updateBankPad(bankId, index) { current ->
            edited.copy(index = index, loaded = current.loaded, loading = current.loading,
                sourceUri = current.sourceUri, sourceName = current.sourceName).normalized()
        }
    }

    fun clearPad(bankId: String, index: Int) {
        if (index !in 0..15 || _state.value.banks.none { it.id == bankId }) return
        val active = _state.value.activeBankId == bankId
        updateBankPad(bankId, index) { it.copy(sourceUri = null, sourceName = null, loaded = false, loading = false) }
        if (active) commandExecutor.execute { NativeAudio.nativeClearSample(nativeHandle, index) }
    }

    fun renameBank(bankId: String, name: String) {
        val safeName = name.trim().replace(Regex("\\s+"), " ").take(24)
        if (safeName.isBlank()) return
        _state.update { current ->
            current.copy(banks = current.banks.map { if (it.id == bankId) it.copy(name = safeName) else it })
        }
        persistSampler()
    }

    fun createBank() {
        val current = _state.value
        if (current.banks.size >= MAX_BANKS) {
            _state.update { it.copy(error = "A maximum of $MAX_BANKS banks is supported. Delete a bank before adding another.") }
            return
        }
        val bank = SamplerBank(UUID.randomUUID().toString(), "CUSTOM ${current.banks.size + 1}")
        _state.update { it.copy(banks = it.banks + bank) }
        persistSampler()
        selectBank(bank.id)
    }

    fun deleteBank(bankId: String) {
        val current = _state.value
        if (current.banks.size <= 1 || current.banks.none { it.id == bankId }) return
        val remaining = current.banks.filterNot { it.id == bankId }
        val nextId = if (current.activeBankId == bankId) remaining.first().id else current.activeBankId
        _state.update { it.copy(banks = remaining, activeBankId = nextId, pads = remaining.first { bank -> bank.id == nextId }.pads) }
        persistSampler()
        if (current.activeBankId == bankId) activateBank(nextId)
        val oldDirectory = File(appContext.filesDir, "sample-banks/$bankId")
        scope.launch(Dispatchers.IO) { oldDirectory.deleteRecursively() }
    }

    fun selectBank(bankId: String) {
        if (_state.value.activeBankId == bankId) return
        if (_state.value.banks.none { it.id == bankId }) return
        _state.update { current ->
            val bank = current.banks.first { it.id == bankId }
            current.copy(activeBankId = bankId, pads = bank.pads, selectedPad = 0, padPage = 0)
        }
        persistSampler()
        activateBank(bankId)
    }

    private fun activateBank(bankId: String) {
        val token = bankLoadGeneration.incrementAndGet()
        val bank = _state.value.banks.firstOrNull { it.id == bankId } ?: return
        val prepared = bank.copy(pads = bank.pads.map { it.copy(loaded = false, loading = it.sourceUri != null) })
        _state.update { current ->
            val banks = current.banks.map { if (it.id == bankId) prepared else it }
            current.copy(banks = banks, pads = prepared.pads, activeBankId = bankId)
        }
        commandExecutor.execute {
            for (index in 0..15) NativeAudio.nativeClearSample(nativeHandle, index)
        }
        loadBankSamples(bankId, token)
        persistSampler()
    }

    fun importSample(bankId: String, index: Int, uri: Uri) {
        if (index !in 0..15 || _state.value.banks.none { it.id == bankId }) return
        val oldPad = _state.value.banks.first { it.id == bankId }.pads[index]
        updateBankPad(bankId, index) { it.copy(loaded = false, loading = true) }
        scope.launch {
            try {
                try {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: SecurityException) {
                    // Some providers grant a transient URI; keep the decoder failure visible after restart.
                }
                val decoded = withContext(Dispatchers.IO) { decoder.decode(uri) }
                val active = _state.value.activeBankId == bankId
                if (active) {
                    syncNativePadConfig(oldPad)
                    require(loadNativeSample(index, decoded.pcm48kStereo)) {
                        "Sample could not be loaded. Stop samples or clear unused pads; the sampler has a 96 MiB active-sample memory limit."
                    }
                }
                updateBankPad(bankId, index) { current ->
                    current.copy(
                        name = if (current.name.startsWith("PAD ")) decoded.name.take(28) else current.name,
                        sourceUri = uri.toString(), sourceName = decoded.name.take(128), loaded = active, loading = false,
                        waveform = decoded.waveform,
                    ).normalized()
                }
                _state.update { it.copy(error = null) }
            } catch (failure: Exception) {
                updateBankPad(bankId, index) { oldPad.copy(loading = false) }
                _state.update { it.copy(error = failure.message ?: "The selected audio could not be decoded.") }
            }
        }
    }

    private fun loadSelectedBankSamples() {
        val bankId = _state.value.activeBankId
        val token = bankLoadGeneration.incrementAndGet()
        loadBankSamples(bankId, token)
    }

    private fun loadBankSamples(bankId: String, token: Int) {
        scope.launch {
            val bank = _state.value.banks.firstOrNull { it.id == bankId } ?: return@launch
            val loadedSources = mutableMapOf<String, Pair<Int, List<Float>>>()
            for (pad in bank.pads) {
                if (token != bankLoadGeneration.get()) return@launch
                val uriText = pad.sourceUri ?: continue
                try {
                    val alreadyLoaded = loadedSources[uriText]
                    if (alreadyLoaded != null) {
                        syncNativePadConfig(pad)
                        require(assignNativeSample(alreadyLoaded.first, pad.index)) {
                            "Sample assignment could not be queued. Stop playback and try again."
                        }
                        updateBankPad(bankId, pad.index) {
                            it.copy(loaded = true, loading = false, waveform = alreadyLoaded.second)
                        }
                        continue
                    }
                    val decoded = withContext(Dispatchers.IO) { decoder.decode(Uri.parse(uriText)) }
                    if (token != bankLoadGeneration.get()) return@launch
                    syncNativePadConfig(pad)
                    require(loadNativeSample(pad.index, decoded.pcm48kStereo)) {
                        "Sample engine memory is full. Stop playback and try again."
                    }
                    loadedSources[uriText] = pad.index to decoded.waveform
                    updateBankPad(bankId, pad.index) {
                        it.copy(loaded = true, loading = false, waveform = decoded.waveform,
                            sourceName = it.sourceName ?: decoded.name.take(128))
                    }
                } catch (failure: Exception) {
                    if (token != bankLoadGeneration.get()) return@launch
                    updateBankPad(bankId, pad.index) { it.copy(loaded = false, loading = false) }
                    _state.update { it.copy(error = "${pad.name}: ${failure.message ?: "sample file is unavailable"}") }
                }
            }
        }
    }

    private suspend fun loadNativeSample(index: Int, pcm: FloatArray): Boolean =
        suspendCancellableCoroutine { continuation ->
            commandExecutor.execute {
                val loaded = NativeAudio.nativeLoadSample(nativeHandle, index, pcm)
                if (continuation.isActive) continuation.resume(loaded)
            }
        }

    private suspend fun assignNativeSample(sourceIndex: Int, targetIndex: Int): Boolean =
        suspendCancellableCoroutine { continuation ->
            commandExecutor.execute {
                val assigned = NativeAudio.nativeAssignSample(nativeHandle, sourceIndex, targetIndex)
                if (continuation.isActive) continuation.resume(assigned)
            }
        }

    fun sliceSample(bankId: String, sourceIndex: Int, count: Int) {
        if (sourceIndex !in 0..15 || count !in setOf(2, 4, 8) || sourceIndex + count > 16) return
        val current = _state.value
        val source = current.banks.firstOrNull { it.id == bankId }?.pads?.getOrNull(sourceIndex) ?: return
        if (source.sourceUri == null || !source.loaded || source.trimEnd <= source.trimStart) return
        val active = current.activeBankId == bankId
        val sourceRange = source.trimEnd - source.trimStart
        val replacements = (0 until count).map { offset ->
            val index = sourceIndex + offset
            val existing = current.banks.first { it.id == bankId }.pads[index]
            val start = source.trimStart + sourceRange * offset / count
            val end = source.trimStart + sourceRange * (offset + 1) / count
            source.copy(
                index = index,
                name = "${source.name.take(22)} ${offset + 1}".take(28),
                colorArgb = existing.colorArgb,
                trimStart = start,
                trimEnd = end,
                loaded = active,
                loading = false,
            ).normalized()
        }
        _state.update { state ->
            val banks = state.banks.map { bank ->
                if (bank.id != bankId) bank else bank.copy(pads = bank.pads.map { pad ->
                    replacements.firstOrNull { it.index == pad.index } ?: pad
                })
            }
            state.copy(banks = banks, pads = if (active) banks.first { it.id == bankId }.pads else state.pads)
        }
        persistSampler()
        if (active) {
            commandExecutor.execute {
                replacements.forEach { replacement ->
                    syncNativePadConfig(replacement)
                    if (replacement.index != sourceIndex) {
                        NativeAudio.nativeAssignSample(nativeHandle, sourceIndex, replacement.index)
                    }
                }
            }
        }
    }

    fun exportBank(bankId: String, uri: Uri) {
        val bank = _state.value.banks.firstOrNull { it.id == bankId } ?: return
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = appContext.contentResolver.openOutputStream(uri, "wt")
                        ?: error("The selected destination could not be opened")
                    output.use { stream ->
                        BankArchive.write(stream, bank) { audioUri ->
                            appContext.contentResolver.openInputStream(Uri.parse(audioUri))
                                ?: error("A sample file for ${bank.name} is missing")
                        }
                    }
                }
                _state.update { it.copy(error = null) }
            } catch (failure: Exception) {
                _state.update { it.copy(error = failure.message ?: "The bank could not be exported") }
            }
        }
    }

    fun importBank(uri: Uri) {
        scope.launch {
            val stagingId = UUID.randomUUID().toString()
            val stagingDirectory = File(appContext.filesDir, "sample-banks/.import-$stagingId")
            val destinationId = UUID.randomUUID().toString()
            val destinationDirectory = File(appContext.filesDir, "sample-banks/$destinationId")
            try {
                val archive = withContext(Dispatchers.IO) {
                    val stream = appContext.contentResolver.openInputStream(uri)
                        ?: error("The selected bank archive could not be opened")
                    stream.use(BankArchive::read)
                }
                require(_state.value.banks.size < MAX_BANKS) {
                    "A maximum of $MAX_BANKS banks is supported. Delete a bank before importing another."
                }
                val pads = withContext(Dispatchers.IO) {
                    require(stagingDirectory.mkdirs() || stagingDirectory.isDirectory) { "Could not create temporary bank storage" }
                    val sharedAudio = mutableListOf<Pair<ByteArray, String>>()
                    archive.pads.map { archived ->
                        val bytes = archived.audioBytes ?: return@map archived.pad.copy(loaded = false, loading = false)
                        require(bytes.size <= 8 * 1024 * 1024) { "A pad audio file exceeds the 8 MiB limit" }
                        val existing = sharedAudio.firstOrNull { it.first.contentEquals(bytes) }
                        if (existing != null) {
                            return@map archived.pad.copy(sourceUri = existing.second, loaded = false, loading = false)
                        }
                        val file = File(stagingDirectory, "pad-%02d.audio".format(archived.pad.index))
                        file.writeBytes(bytes)
                        decoder.decode(Uri.fromFile(file))
                        val sourceUri = Uri.fromFile(file).toString()
                        sharedAudio += bytes to sourceUri
                        archived.pad.copy(sourceUri = sourceUri, loaded = false, loading = false)
                    }
                }
                val parent = destinationDirectory.parentFile
                require(parent != null && (parent.mkdirs() || parent.isDirectory)) { "Could not create bank storage" }
                require(stagingDirectory.renameTo(destinationDirectory)) { "Could not save the imported bank" }
                val bank = SamplerBank(destinationId, archive.name, pads.map { pad ->
                    pad.copy(sourceUri = pad.sourceUri?.replace(stagingDirectory.absolutePath, destinationDirectory.absolutePath))
                }).normalized()
                _state.update { it.copy(banks = it.banks + bank, error = null) }
                persistSampler()
                selectBank(bank.id)
            } catch (failure: Exception) {
                stagingDirectory.deleteRecursively()
                destinationDirectory.deleteRecursively()
                _state.update { it.copy(error = failure.message ?: "The bank archive is invalid") }
            }
        }
    }

    private fun updateBankPad(bankId: String, index: Int, transform: (PadInfo) -> PadInfo) {
        _state.update { current ->
            val banks = current.banks.map { bank ->
                if (bank.id != bankId) bank else bank.copy(pads = bank.pads.map { pad ->
                    if (pad.index == index) transform(pad).normalized() else pad
                })
            }
            val activePads = banks.firstOrNull { it.id == current.activeBankId }?.pads ?: current.pads
            current.copy(banks = banks, pads = activePads)
        }
        persistSampler()
        if (_state.value.activeBankId == bankId) {
            _state.value.pads.firstOrNull { it.index == index }?.let(::syncNativePadConfig)
        }
    }

    private fun syncNativePadConfig(pad: PadInfo) {
        NativeAudio.nativeSetPadConfig(
            nativeHandle,
            pad.index,
            pad.gain,
            pad.trimStart,
            pad.trimEnd,
            pad.fadeInMs,
            pad.fadeOutMs,
            pad.playbackMode.nativeValue,
            pad.retriggerPolicy.nativeValue,
            pad.chokeGroup,
            pad.quantize.nativeValue,
            pad.routeThroughFx,
            pad.pitchSemitones,
            pad.reverse,
        )
    }

    private fun markActiveBankLoading(banks: List<SamplerBank>, activeId: String): List<SamplerBank> =
        banks.map { bank ->
            if (bank.id == activeId) bank.copy(pads = bank.pads.map { it.copy(loaded = false, loading = it.sourceUri != null) })
            else bank.copy(pads = bank.pads.map { it.copy(loaded = false, loading = false) })
        }

    private fun loadStoredSampler(): StoredSampler {
        val savedCount = prefs.getInt("bank.count", 0)
        val banks = if (savedCount in 1..MAX_BANKS) {
            (0 until savedCount).map { position ->
                val id = prefs.getString("bank.$position.id", null) ?: "bank-$position"
                val name = prefs.getString("bank.$position.name", "Custom") ?: "Custom"
                val pads = (0 until 16).map { index -> readStoredPad(id, index) }
                SamplerBank(id, name, pads).normalized()
            }
        } else {
            val defaults = defaultBanks()
            val party = defaults.first().copy(pads = defaults.first().pads.map { defaultPad ->
                val uri = legacyPrefs.getString("pad.${defaultPad.index}.uri", null)
                val name = legacyPrefs.getString("pad.${defaultPad.index}.name", defaultPad.name) ?: defaultPad.name
                defaultPad.copy(name = name, sourceUri = uri)
            })
            listOf(party) + defaults.drop(1)
        }
        val requestedBank = prefs.getString("activeBankId", banks.first().id) ?: banks.first().id
        val activeBankId = requestedBank.takeIf { requested -> banks.any { it.id == requested } } ?: banks.first().id
        val layout = prefs.getInt("padLayout", 16).takeIf { it == 4 || it == 8 || it == 16 } ?: 16
        return StoredSampler(
            banks = banks,
            activeBankId = activeBankId,
            padLayout = layout,
            sampleGain = prefs.getFloat("sampleGain", 0.7f).coerceIn(0f, 1f),
            duckingEnabled = prefs.getBoolean("duckingEnabled", false),
            duckingDepthDb = prefs.getFloat("duckingDepthDb", 6f).coerceIn(0f, 18f),
            duckingAttackMs = prefs.getFloat("duckingAttackMs", 10f).coerceIn(1f, 250f),
            duckingReleaseMs = prefs.getFloat("duckingReleaseMs", 180f).coerceIn(10f, 1000f),
        )
    }

    private fun loadProfiles(): SavedPerformanceProfiles {
        val saved = PerformanceProfileCodec.decode(profilePrefs.getString("profiles", null))
        return if (saved.presets.isEmpty()) saved.copy(presets = defaultComboPresets()) else saved
    }

    private fun readStoredPad(bankId: String, index: Int): PadInfo {
        val fallback = defaultPads()[index]
        val key = "bank.$bankId.pad.$index."
        return PadInfo(
            index = index,
            name = prefs.getString(key + "name", fallback.name) ?: fallback.name,
            sourceUri = prefs.getString(key + "uri", null),
            sourceName = prefs.getString(key + "sourceName", null),
            colorArgb = prefs.getInt(key + "color", fallback.colorArgb),
            gain = prefs.getFloat(key + "gain", 1f),
            trimStart = prefs.getFloat(key + "trimStart", 0f),
            trimEnd = prefs.getFloat(key + "trimEnd", 1f),
            fadeInMs = prefs.getInt(key + "fadeInMs", 0),
            fadeOutMs = prefs.getInt(key + "fadeOutMs", 0),
            playbackMode = enumValue(prefs.getString(key + "mode", null), PadPlaybackMode.ONE_SHOT),
            retriggerPolicy = enumValue(prefs.getString(key + "retrigger", null), RetriggerPolicy.RESTART),
            chokeGroup = prefs.getInt(key + "choke", 0),
            quantize = enumValue(prefs.getString(key + "quantize", null), QuantizeDivision.IMMEDIATE),
            routeThroughFx = prefs.getBoolean(key + "routeFx", false),
            pitchSemitones = prefs.getInt(key + "pitchSemitones", 0),
            reverse = prefs.getBoolean(key + "reverse", false),
        ).normalized()
    }

    private inline fun <reified T : Enum<T>> enumValue(value: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: fallback

    private fun persistSampler() {
        val current = _state.value
        val edit = prefs.edit()
            .putInt("bank.count", current.banks.size)
            .putString("activeBankId", current.activeBankId)
            .putInt("padLayout", current.padLayout)
            .putFloat("sampleGain", current.sampleGain)
            .putBoolean("duckingEnabled", current.duckingEnabled)
            .putFloat("duckingDepthDb", current.duckingDepthDb)
            .putFloat("duckingAttackMs", current.duckingAttackMs)
            .putFloat("duckingReleaseMs", current.duckingReleaseMs)
        current.banks.forEachIndexed { position, bank ->
            edit.putString("bank.$position.id", bank.id)
            edit.putString("bank.$position.name", bank.name)
            bank.pads.forEach { pad ->
                val key = "bank.${bank.id}.pad.${pad.index}."
                edit.putString(key + "name", pad.name)
                edit.putString(key + "uri", pad.sourceUri)
                edit.putString(key + "sourceName", pad.sourceName)
                edit.putInt(key + "color", pad.colorArgb)
                edit.putFloat(key + "gain", pad.gain)
                edit.putFloat(key + "trimStart", pad.trimStart)
                edit.putFloat(key + "trimEnd", pad.trimEnd)
                edit.putInt(key + "fadeInMs", pad.fadeInMs)
                edit.putInt(key + "fadeOutMs", pad.fadeOutMs)
                edit.putString(key + "mode", pad.playbackMode.name)
                edit.putString(key + "retrigger", pad.retriggerPolicy.name)
                edit.putInt(key + "choke", pad.chokeGroup)
                edit.putString(key + "quantize", pad.quantize.name)
                edit.putBoolean(key + "routeFx", pad.routeThroughFx)
                edit.putInt(key + "pitchSemitones", pad.pitchSemitones)
                edit.putBoolean(key + "reverse", pad.reverse)
            }
        }
        edit.apply()
    }

    private fun persistProfiles() {
        val current = _state.value
        profilePrefs.edit().putString(
            "profiles",
            PerformanceProfileCodec.encode(SavedPerformanceProfiles(current.comboPresets, current.scenes, current.routeProfiles)),
        ).apply()
    }

    private companion object {
        const val MAX_BANKS = 8
        const val MAX_PRESETS = 32
        const val MAX_SCENES = 24
        const val MAX_ROUTE_PROFILES = 16
    }

    private fun updateFx(transform: (PerformanceState) -> PerformanceState) {
        _state.update(transform)
        syncFx(_state.value)
    }

    private fun syncFx(current: PerformanceState) {
        NativeAudio.nativeSetFx(
            nativeHandle,
            current.effect,
            current.fxAmount,
            current.wet,
            current.feedback,
            current.cutoffHz,
            delayMs(current),
            current.bypassed,
        )
    }

    private fun syncPhase3(current: PerformanceState) {
        fun linearGain(db: Float): Float = Math.pow(10.0, db.coerceIn(-24f, 6f) / 20.0).toFloat()
        NativeAudio.nativeSetIsolator(
            nativeHandle,
            current.isolatorEnabled && !current.bypassed,
            linearGain(current.lowBandDb),
            linearGain(current.midBandDb),
            linearGain(current.highBandDb),
        )
        NativeAudio.nativeSetBeatRepeat(nativeHandle, current.beatRepeatEnabled && !current.bypassed, current.beatRepeatDivision)
        syncBreakFx(current)
    }

    private fun syncBreakFx(current: PerformanceState) {
        NativeAudio.nativeSetBreakFx(nativeHandle,
            if (current.bypassed) BreakFxMode.OFF.nativeValue else current.breakMode.nativeValue,
            current.breakAmount, current.breakDivision)
    }

    private fun applyFxSnapshot(snapshot: FxSnapshot) {
        _state.update { it.withFx(snapshot) }
        syncFx(_state.value)
        syncPhase3(_state.value)
    }

    private fun syncBuildup(current: PerformanceState) {
        NativeAudio.nativeSetBuildup(nativeHandle, current.buildupRunning && !current.bypassed,
            current.buildupProgress, 0.7f)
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
        synchronized(nativeLifecycleLock) {
            if (nativeHandle == 0L || closed.get()) return@synchronized
            val nativeState = NativeAudio.nativeState(nativeHandle)
            val values = NativeAudio.nativeDiagnostics(nativeHandle)
            val meters = NativeAudio.nativeMeters(nativeHandle)
            val padProgress = NativeAudio.nativePadProgress(nativeHandle)
            val beat = if (nativeState == 1) beatTracker.update(NativeAudio.nativeBeatSnapshot(nativeHandle)) else null
            if (nativeState == 2 && routeErrorQueued.compareAndSet(false, true)) {
                val errorCode = NativeAudio.nativeLastError(nativeHandle)
                val message = startError(errorCode)
                _state.update { it.copy(engineState = EngineState.ERROR, error = message, padProgress = List(16) { -1f }) }
                commandExecutor.execute { NativeAudio.nativeStop(nativeHandle) }
                audioManager.abandonAudioFocusRequest(focusRequest)
            } else if (nativeState == 1) {
                val observation = beat ?: BeatEstimate()
                val current = _state.value
                val detected = observation.detectedBpm
                val automaticBpm = observation.bpm?.takeIf { !observation.manual && observation.confidence >= 0.55f }
                val effectiveBpm = if (!current.manualTempo && automaticBpm != null) automaticBpm else current.bpm
                if (effectiveBpm != current.bpm) {
                    NativeAudio.nativeSetBpm(nativeHandle, effectiveBpm)
                    syncFx(current.copy(bpm = effectiveBpm))
                }
                val macro = synchronized(macroLock) {
                    val next = buildupScheduler.update(observation.phaseKnown, observation.phase)
                    NativeAudio.nativeSetBuildup(nativeHandle, next.running && !current.bypassed, next.progress, 0.7f)
                    next
                }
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
                    driftCorrectionPpm = values.getOrElse(14) { 0 },
                    ringFillFrames = values.getOrElse(15) { 0 },
                )
                _state.update {
                    it.copy(
                        engineState = EngineState.RUNNING,
                        diagnostics = diagnostics,
                        inputPeak = meters.getOrElse(0) { 0f },
                        inputRms = meters.getOrElse(1) { 0f },
                        outputPeak = meters.getOrElse(2) { 0f },
                        outputRms = meters.getOrElse(3) { 0f },
                        samplePeak = meters.getOrElse(4) { 0f },
                        sampleRms = meters.getOrElse(5) { 0f },
                        bpm = if (!it.manualTempo && automaticBpm != null) automaticBpm else it.bpm,
                        detectedBpm = detected,
                        beatConfidence = observation.confidence,
                        beatPhase = observation.phase,
                        phaseKnown = observation.phaseKnown,
                        buildupArmed = macro.armed,
                        buildupRunning = macro.running,
                        buildupBars = macro.bars,
                        buildupProgress = macro.progress,
                        padProgress = (0 until 16).map { padProgress.getOrElse(it) { -1f } },
                    )
                }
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
        if (!closed.compareAndSet(false, true)) return
        cancelBuildup()
        audioManager.unregisterAudioDeviceCallback(this)
        audioManager.abandonAudioFocusRequest(focusRequest)
        pollExecutor.shutdownNow()
        synchronized(nativeLifecycleLock) {
            // Wait for a poll that entered JNI before shutdown; no later poll can use the native handle.
        }
        scope.cancel()
        bankLoadGeneration.incrementAndGet()
        generation.incrementAndGet()
        commandExecutor.execute {
            NativeAudio.nativeStop(nativeHandle)
            NativeAudio.nativeDestroy(nativeHandle)
        }
        commandExecutor.shutdown()
    }
}

private fun PerformanceState.withFx(snapshot: FxSnapshot) = copy(
    effect = snapshot.effect,
    wet = snapshot.wet,
    fxAmount = snapshot.amount,
    feedback = snapshot.feedback,
    cutoffHz = snapshot.cutoffHz,
    delayBeats = snapshot.delayBeats,
    isolatorEnabled = snapshot.isolatorEnabled,
    lowBandDb = snapshot.lowBandDb,
    midBandDb = snapshot.midBandDb,
    highBandDb = snapshot.highBandDb,
    beatRepeatEnabled = snapshot.beatRepeatEnabled,
    beatRepeatDivision = snapshot.beatRepeatDivision,
    breakMode = snapshot.breakMode,
    breakAmount = snapshot.breakAmount,
    breakDivision = snapshot.breakDivision,
)

