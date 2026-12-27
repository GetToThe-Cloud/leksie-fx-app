package cloud.gettothe.djfx

import cloud.gettothe.djfx.ui.components.PerformanceTopBar
import cloud.gettothe.djfx.ui.screens.FullFxActions
import cloud.gettothe.djfx.ui.screens.FullFxScreen
import cloud.gettothe.djfx.ui.theme.AppThemeMode
import cloud.gettothe.djfx.ui.theme.BeatFluxTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.roundToInt

@Composable private fun Ink() = MaterialTheme.colorScheme.background
@Composable private fun Panel() = MaterialTheme.colorScheme.surface
@Composable private fun PanelRaised() = MaterialTheme.colorScheme.surfaceVariant
@Composable private fun TextMain() = MaterialTheme.colorScheme.onSurface
@Composable private fun TextMuted() = MaterialTheme.colorScheme.onSurfaceVariant
@Composable private fun Teal() = MaterialTheme.colorScheme.primary
@Composable private fun Amber() = MaterialTheme.colorScheme.secondary
@Composable private fun Red() = MaterialTheme.colorScheme.error

@Composable
internal fun TransferQrCode(url: String) {
    val matrix = remember(url) {
        QRCodeWriter().encode(
            url,
            BarcodeFormat.QR_CODE,
            288,
            288,
            mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 4,
            ),
        )
    }
    Canvas(
        Modifier
            .size(192.dp)
            .background(Color.White, RoundedCornerShape(8.dp))
            .semantics { contentDescription = "QR code for the temporary sample upload link" }
            .testTag("transfer-qr-code"),
    ) {
        drawRect(Color.White)
        val cellWidth = size.width / matrix.width
        val cellHeight = size.height / matrix.height
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    drawRect(
                        Color.Black,
                        topLeft = Offset(x * cellWidth, y * cellHeight),
                        size = Size(cellWidth, cellHeight),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PerformanceScreen(
    state: PerformanceState,
    transferState: SampleTransferState = SampleTransferState(),
    onStartTransfer: () -> Unit = {},
    onStopTransfer: () -> Unit = {},
    onLiveStart: () -> Unit,
    onTestStart: () -> Unit,
    onStop: () -> Unit,
    onSelectInput: (Int) -> Unit,
    onSelectOutput: (Int) -> Unit,
    onEffect: (Int) -> Unit,
    onWet: (Float) -> Unit,
    onCutoff: (Float) -> Unit,
    onDelayBeats: (Float) -> Unit,
    onBpm: (Int) -> Unit,
    onBypass: () -> Unit,
    onPanic: () -> Unit,
    onSampleGain: (Float) -> Unit,
    onOutputGain: (Float) -> Unit,
    onSelectPad: (Int) -> Unit,
    onTriggerPad: (Int) -> Unit,
    onReleasePad: (Int) -> Unit,
    onStopSamples: () -> Unit,
    onLoadSample: (String, Int) -> Unit,
    onClearSample: (String, Int) -> Unit,
    onSetPage: (PerformancePage) -> Unit,
    onSetPadLayout: (Int) -> Unit,
    onSetPadPage: (Int) -> Unit,
    onSetEditMode: (Boolean) -> Unit,
    onSelectBank: (String) -> Unit,
    onCreateBank: () -> Unit,
    onRenameBank: (String, String) -> Unit,
    onDeleteBank: (String) -> Unit,
    onSetPadConfig: (String, Int, PadInfo) -> Unit,
    onDucking: (Boolean, Float, Float, Float) -> Unit,
    onImportBank: () -> Unit,
    onExportBank: (String) -> Unit,
    onTapBpm: (Int) -> Unit = {},
    onAutoTempo: () -> Unit = {},
    onScaleTempo: (Float) -> Unit = {},
    onSetIsolator: (Boolean, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    onSetBeatRepeat: (Boolean, Int) -> Unit = { _, _ -> },
    onArmBuildup: (Int) -> Unit = {},
    onCancelBuildup: () -> Unit = {},
    onSliceSamples: (String, Int, Int) -> Unit = { _, _, _ -> },
    onSetBreakFx: (BreakFxMode, Float, Int) -> Unit = { _, _, _ -> },
    onReleaseFx: (ReleaseFxMode) -> Unit = {},
    onApplyComboPreset: (String) -> Unit = {},
    onSaveComboPreset: (String) -> Unit = {},
    onUpdateComboPreset: (String) -> Unit = {},
    onDeleteComboPreset: (String) -> Unit = {},
    onSaveScene: (String) -> Unit = {},
    onApplyScene: (String) -> Unit = {},
    onDeleteScene: (String) -> Unit = {},
    onSaveRouteProfile: (String) -> Unit = {},
    onApplyRouteProfile: (String) -> Unit = {},
    onDeleteRouteProfile: (String) -> Unit = {},
    onThemeMode: (AppThemeMode) -> Unit = {},
    onFxAmount: (Float) -> Unit = {},
    onFeedback: (Float) -> Unit = {},
) {
    var editingTarget by remember { mutableStateOf<Pair<String, PadInfo>?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var transferOpen by remember { mutableStateOf(false) }
    var renameBankId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteBankId by remember { mutableStateOf<String?>(null) }
    BeatFluxTheme(state.themeMode) {
        Box(Modifier.fillMaxSize().background(Ink()).testTag("performance-screen")) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PerformanceTopBar(
                    state = state,
                    onPage = onSetPage,
                    onBpm = onBpm,
                    onTap = onTapBpm,
                    onAutoTempo = onAutoTempo,
                    onScaleTempo = onScaleTempo,
                    onSettings = { settingsOpen = true },
                    onThemeMode = onThemeMode,
                )
                if (state.page == PerformancePage.SAMPLER && state.engineState != EngineState.RUNNING) {
                    Button(onClick = onTestStart, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("sampler-start"),
                        colors = ButtonDefaults.buttonColors(containerColor = Teal(), contentColor = Ink())) {
                        Text("START SAMPLER OUTPUT", fontWeight = FontWeight.Black)
                    }
                }
                state.error?.let { ErrorBanner("AUDIO", it) }
                state.routeProfileWarning?.let { ErrorBanner("ROUTE PROFILE", it) }
                val missingSamples = state.pads.count { it.missingSource }
                if (missingSamples > 0) ErrorBanner("SAMPLES", "$missingSamples sample file${if (missingSamples == 1) " is" else "s are"} unavailable. Re-select or replace the file in pad edit mode.")
                if (state.page == PerformancePage.SAMPLER) {
                    SamplerPage(
                        modifier = Modifier.weight(1f).fillMaxWidth(), state = state,
                        onSampleGain = onSampleGain, onSelectPad = onSelectPad,
                        onTriggerPad = onTriggerPad, onReleasePad = onReleasePad,
                        onEditPad = { index -> onSelectPad(index); editingTarget = state.activeBankId to state.pads[index] },
                        onSelectBank = onSelectBank, onCreateBank = onCreateBank,
                        onRenameBank = { bank -> renameBankId = bank.id; renameText = bank.name },
                        onDeleteBank = { bank -> deleteBankId = bank.id },
                        onSetLayout = onSetPadLayout, onSetPadPage = onSetPadPage,
                        onSetEditMode = onSetEditMode, onDucking = onDucking,
                        onImportBank = onImportBank, onExportBank = onExportBank,
                        transferState = transferState,
                        onOpenTransfer = { transferOpen = true },
                        onStopSamples = onStopSamples,
                    )
                } else {
                    FullFxScreen(state, FullFxActions(
                        effect = onEffect,
                        amount = { value ->
                            onFxAmount(value)
                            onSetBreakFx(state.breakMode, value, state.breakDivision)
                        },
                        wet = onWet,
                        feedback = onFeedback,
                        delayBeats = onDelayBeats,
                        cutoff = onCutoff,
                        outputGain = onOutputGain,
                        setIsolator = onSetIsolator,
                        setBeatRepeat = onSetBeatRepeat,
                        armBuildup = onArmBuildup,
                        cancelBuildup = onCancelBuildup,
                        setBreakFx = onSetBreakFx,
                        releaseFx = onReleaseFx,
                        applyPreset = onApplyComboPreset,
                        savePreset = onSaveComboPreset,
                        updatePreset = onUpdateComboPreset,
                        deletePreset = onDeleteComboPreset,
                        selectPad = onSelectPad,
                        triggerPad = onTriggerPad,
                        bypass = onBypass,
                        stopSamples = onStopSamples,
                    ))
                }
            }

            if (transferOpen) {
                val clipboard = LocalClipboardManager.current
                AlertDialog(
                    onDismissRequest = { transferOpen = false },
                    title = { Text("COMPUTER SAMPLE TRANSFER", color = MaterialTheme.colorScheme.onSurface) },
                    text = {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Connect your MacBook or PC and tablet to the same Wi-Fi network. Open the link below in a browser and drag in your audio files.")
                            Text("The temporary link accepts up to 16 files, 8 MiB each, for 15 minutes. It stops when BeatFlux leaves the foreground.")
                            transferState.url?.let { url ->
                                Text("SCAN TO OPEN", color = Teal(), fontWeight = FontWeight.Bold)
                                Text("Scan this code with a phone or QR reader to open the upload page without typing.")
                                TransferQrCode(url)
                                Text(url, color = Teal(), fontWeight = FontWeight.Bold, modifier = Modifier.testTag("transfer-url"))
                                TextButton(onClick = { clipboard.setText(AnnotatedString(url)) }) { Text("COPY LINK (TABLET)") }
                            }
                            if (transferState.starting) Text("Starting the local Wi-Fi server…")
                            transferState.error?.let { ErrorBanner("TRANSFER", it) }
                            if (transferState.uploadedFiles > 0) Text("Uploaded ${transferState.uploadedFiles} file(s).")
                            transferState.lastUploadedName?.let { Text("Latest: $it") }
                            Text("On the tablet, open Sampler → EDIT → a pad → LOAD AUDIO. On Android 10 and newer, uploads are saved in Music/BeatFlux.")
                        }
                    },
                    confirmButton = {
                        if (transferState.running || transferState.starting) {
                            TextButton(onClick = onStopTransfer, modifier = Modifier.testTag("stop-transfer")) { Text("STOP SERVER") }
                        } else {
                            TextButton(onClick = onStartTransfer, enabled = !transferState.starting, modifier = Modifier.testTag("start-transfer")) {
                                Text("START TRANSFER")
                            }
                        }
                    },
                    dismissButton = { TextButton(onClick = { transferOpen = false }) { Text("DONE") } },
                )
            }

            if (settingsOpen) {
                AlertDialog(
                    onDismissRequest = { settingsOpen = false },
                    title = { Text("AUDIO SETTINGS", color = MaterialTheme.colorScheme.onSurface) },
                    text = {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RoutePanel(state, onSelectInput, onSelectOutput, onLiveStart, onTestStart, onStop)
                            SessionProfilesPanel(state, onSaveScene, onApplyScene, onDeleteScene,
                                onSaveRouteProfile, onApplyRouteProfile, onDeleteRouteProfile)
                            Button(onClick = onPanic, modifier = Modifier.fillMaxWidth().height(54.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (state.panicMuted) Red() else MaterialTheme.colorScheme.surfaceVariant)) {
                                Text(if (state.panicMuted) "PANIC MUTE ON" else "PANIC MUTE", fontWeight = FontWeight.Black)
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("DONE") } },
                )
            }

            editingTarget?.let { (bankId, pad) ->
                PadEditorDialog(
                    bankId = bankId, source = pad,
                    onDismiss = { editingTarget = null },
                    onSave = { updated -> onSetPadConfig(bankId, pad.index, updated); editingTarget = null },
                    onLoadAudio = { onLoadSample(bankId, pad.index) },
                    onClearAudio = { onClearSample(bankId, pad.index) },
                    onSlice = { count -> onSliceSamples(bankId, pad.index, count); editingTarget = null },
                )
            }
            renameBankId?.let { bankId ->
                AlertDialog(
                    onDismissRequest = { renameBankId = null },
                    title = { Text("Rename bank") },
                    text = { OutlinedTextField(renameText, { renameText = it.take(24) }, label = { Text("Bank name") }, singleLine = true) },
                    confirmButton = { TextButton(onClick = { onRenameBank(bankId, renameText); renameBankId = null }) { Text("SAVE") } },
                    dismissButton = { TextButton(onClick = { renameBankId = null }) { Text("CANCEL") } },
                )
            }
            deleteBankId?.let { bankId ->
                val bank = state.banks.firstOrNull { it.id == bankId }
                AlertDialog(
                    onDismissRequest = { deleteBankId = null },
                    title = { Text("Delete bank?") },
                    text = { Text("Delete ${bank?.name ?: "this bank"} and its imported audio from this device?") },
                    confirmButton = { TextButton(onClick = { onDeleteBank(bankId); deleteBankId = null }) { Text("DELETE") } },
                    dismissButton = { TextButton(onClick = { deleteBankId = null }) { Text("CANCEL") } },
                )
            }
        }
    }
}

@Composable
private fun PageButton(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(48.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) PanelRaised() else Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Teal() else Color(0xFF44515E))) {
        Text(label, color = if (selected) Teal() else TextMuted(), fontWeight = FontWeight.Black)
    }
}

@Composable
private fun Header(
    state: PerformanceState,
    onBpm: (Int) -> Unit,
    onTap: (Int) -> Unit,
    onAutoTempo: () -> Unit,
    onScaleTempo: (Float) -> Unit,
) {
    var bpmText by remember { mutableStateOf(state.bpm.toString()) }
    var tapTempo by remember { mutableStateOf(TapTempo()) }
    LaunchedEffect(state.bpm) { bpmText = state.bpm.toString() }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("BEATFLUX", color = TextMain(), fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text("PERFORMANCE FX", color = TextMuted(), fontSize = 11.sp, letterSpacing = 1.5.sp)
            val input = state.inputs.firstOrNull { it.id == state.selectedInputId }?.label ?: "NO INPUT"
            val output = state.outputs.firstOrNull { it.id == state.selectedOutputId }?.label ?: "NO OUTPUT"
            Text(
                when {
                    state.page == PerformancePage.SAMPLER && state.engineState == EngineState.RUNNING && state.testMode -> "OUTPUT ONLY · $output"
                    state.page == PerformancePage.SAMPLER -> "SELECTED OUTPUT · $output"
                    state.engineState == EngineState.RUNNING -> "$input  →  $output"
                    else -> "SELECTED · $input  →  $output"
                },
                color = TextMain(),
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        StatusChip(state.engineState, state.testMode)
        if (state.page == PerformancePage.FULL_FX) {
            MeterBlock("INPUT", state.inputPeak, state.inputRms, state.engineState == EngineState.RUNNING && !state.testMode)
        }
        MeterBlock("OUTPUT", state.outputPeak, state.outputRms, state.engineState == EngineState.RUNNING)
        if (state.page == PerformancePage.FULL_FX) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        state.manualTempo -> "BPM · MANUAL"
                        state.detectedBpm != null -> "BPM · DETECTED"
                        else -> "BPM · UNKNOWN"
                    },
                    color = TextMuted(), fontSize = 10.sp, letterSpacing = 1.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = bpmText,
                        onValueChange = { value ->
                            bpmText = value.filter(Char::isDigit).take(3)
                            bpmText.toIntOrNull()?.takeIf { it in 40..240 }?.let(onBpm)
                        },
                        modifier = Modifier.width(76.dp).height(54.dp).testTag("bpm-field"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(color = TextMain(), fontWeight = FontWeight.Bold, fontSize = 18.sp),
                    )
                    Button(
                        onClick = { tapTempo.tap()?.let(onTap) },
                        modifier = Modifier.height(48.dp).testTag("tap-tempo"),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelRaised(), contentColor = Amber()),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    ) { Text("TAP", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = onAutoTempo,
                        enabled = state.detectedBpm != null,
                        modifier = Modifier.height(48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
                    ) { Text(if (state.detectedBpm != null) "AUTO ${state.detectedBpm}" else "AUTO", color = if (state.manualTempo) TextMuted() else Teal()) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { onScaleTempo(0.5f) }, modifier = Modifier.height(48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                        Text("½", color = TextMain(), fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onScaleTempo(2f) }, modifier = Modifier.height(48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                        Text("2×", color = TextMain(), fontSize = 11.sp)
                    }
                    Text(
                        if (state.phaseKnown) "PHASE ${(state.beatPhase * 100).roundToInt()}% · ${(state.beatConfidence * 100).roundToInt()}% CONF"
                        else "PHASE UNKNOWN",
                        color = if (state.phaseKnown) Teal() else TextMuted(), fontSize = 9.sp,
                    )
                    BeatPhaseVisualizer(state.beatPhase, state.phaseKnown)
                }
            }
        }
    }
}

@Composable
private fun BeatPhaseVisualizer(phase: Float, known: Boolean) {
    val activeColor = Teal()
    val mutedColor = TextMuted()
    Canvas(
        Modifier.width(72.dp).height(22.dp).testTag("beat-phase-visualizer")
            .semantics {
                contentDescription = if (known) "Beat phase ${(phase * 100f).roundToInt()} percent" else "Beat phase unknown"
            },
    ) {
        val active = if (known) (phase.coerceIn(0f, 0.999f) * 16f).toInt() else -1
        val column = size.width / 16f
        repeat(16) { index ->
            val isBeat = known && index == active
            val height = if (isBeat) size.height else size.height * 0.35f
            val x = index * column + column / 2f
            drawLine(
                color = if (isBeat) activeColor else mutedColor.copy(alpha = if (known) 0.62f else 0.24f),
                start = Offset(x, (size.height - height) / 2f),
                end = Offset(x, (size.height + height) / 2f),
                strokeWidth = (column * 0.58f).coerceAtLeast(1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun StatusChip(engineState: EngineState, testMode: Boolean) {
    val active = engineState == EngineState.RUNNING
    val color = when (engineState) {
        EngineState.RUNNING -> Teal()
        EngineState.STARTING -> Amber()
        EngineState.ERROR -> Red()
        EngineState.STOPPED -> TextMuted()
    }
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(PanelRaised()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (active) "ENGINE RUNNING" else engineState.name, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (active) Text(if (testMode) "TEST · NO INPUT" else "USB ROUTE", color = TextMuted(), fontSize = 10.sp)
    }
}

@Composable
private fun MeterBlock(label: String, peak: Float, rms: Float, active: Boolean) {
    Column(
        Modifier.width(110.dp).testTag("${label.lowercase()}-meter").semantics {
            contentDescription = "$label audio meter"
            stateDescription = if (active) "Peak ${dbLabel(peak)} dBFS, RMS ${dbLabel(rms)} dBFS" else "Inactive"
        },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMuted(), fontSize = 10.sp, letterSpacing = 1.sp)
            Text(
                if (!active) "—" else if (peak >= 0.98f) "CLIP ${dbLabel(peak)}" else "PK ${dbLabel(peak)}",
                color = if (peak >= 0.98f) Red() else TextMain(),
                fontSize = 10.sp,
            )
        }
        MeterBar(peak, active)
        Text(if (active) "RMS ${dbLabel(rms)} dBFS" else "RMS —", color = TextMuted(), fontSize = 9.sp)
    }
}

@Composable
private fun MeterBar(level: Float, active: Boolean) {
    val safe = if (active) level.coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF303943))) {
        if (safe > 0f) {
            Box(
                Modifier.fillMaxWidth(safe).fillMaxHeight().background(if (safe >= 0.95f) Red() else Teal()),
            )
        }
    }
}

@Composable
private fun RoutePanel(
    state: PerformanceState,
    onSelectInput: (Int) -> Unit,
    onSelectOutput: (Int) -> Unit,
    onLiveStart: () -> Unit,
    onTestStart: () -> Unit,
    onStop: () -> Unit,
) {
    PanelCard("DEVICE ROUTE", "USB input and output are selected explicitly") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val routeEditable = state.engineState != EngineState.STARTING && state.engineState != EngineState.RUNNING
            DevicePicker("INPUT", state.inputs, state.selectedInputId, onSelectInput, Modifier.weight(1f), enabled = routeEditable)
            DevicePicker("OUTPUT", state.outputs, state.selectedOutputId, onSelectOutput, Modifier.weight(1f), enabled = routeEditable)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onLiveStart,
                enabled = state.engineState != EngineState.STARTING && state.engineState != EngineState.RUNNING,
                modifier = Modifier.weight(1f).height(48.dp).testTag("start-live"),
                colors = ButtonDefaults.buttonColors(containerColor = Teal(), contentColor = Ink()),
            ) { Text("START LIVE USB", fontWeight = FontWeight.Black) }
            OutlinedButton(
                onClick = onTestStart,
                enabled = state.engineState != EngineState.STARTING && state.engineState != EngineState.RUNNING,
                modifier = Modifier.weight(1f).height(48.dp).testTag("start-test"),
            ) { Text("SAMPLER TEST", color = TextMain(), fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onStop,
                enabled = state.engineState == EngineState.RUNNING || state.engineState == EngineState.STARTING,
                modifier = Modifier.height(48.dp),
            ) { Text("STOP", color = Red(), fontWeight = FontWeight.Bold) }
        }
        val diagnostics = state.diagnostics
        if (diagnostics != null) {
            val input = if (state.testMode) "No live input" else "IN ${diagnostics.inputRate} Hz · ${diagnostics.inputChannels} ch · buffer ${diagnostics.inputBuffer}f"
            Text(
                "$input   /   OUT ${diagnostics.outputRate} Hz · ${diagnostics.outputChannels} ch · buffer ${diagnostics.outputBuffer}f · burst ${diagnostics.outputBurst}f · API ${diagnostics.audioApi} · ring drop ${diagnostics.ringOverflowFrames}f / underflow ${diagnostics.ringUnderflowFrames}f · drift trim ${diagnostics.driftCorrectionPpm} ppm · ring fill ${diagnostics.ringFillFrames}f",
                color = TextMuted(),
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun DevicePicker(
    label: String,
    choices: List<DeviceOption>,
    selectedId: Int?,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = choices.firstOrNull { it.id == selectedId }
    Column(modifier) {
        Text(label, color = TextMuted(), fontSize = 10.sp, letterSpacing = 1.sp)
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(selected?.label ?: "NO DEVICE", color = if (selected == null) Red() else TextMain(), fontSize = 12.sp, maxLines = 1)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                choices.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label, color = TextMain()) },
                        onClick = { expanded = false; onSelected(option.id) },
                        enabled = enabled,
                    )
                }
                if (choices.isEmpty()) DropdownMenuItem(text = { Text("No audio devices detected") }, onClick = { expanded = false }, enabled = false)
            }
        }
    }
}

@Composable
private fun FxPanel(
    state: PerformanceState,
    onEffect: (Int) -> Unit,
    onWet: (Float) -> Unit,
    onCutoff: (Float) -> Unit,
    onDelayBeats: (Float) -> Unit,
    onOutputGain: (Float) -> Unit,
    onSetIsolator: (Boolean, Float, Float, Float) -> Unit,
    onSetBeatRepeat: (Boolean, Int) -> Unit,
    onArmBuildup: (Int) -> Unit,
    onCancelBuildup: () -> Unit,
    onSetBreakFx: (BreakFxMode, Float, Int) -> Unit,
    onReleaseFx: (ReleaseFxMode) -> Unit,
    onApplyComboPreset: (String) -> Unit,
    onSaveComboPreset: (String) -> Unit,
    onUpdateComboPreset: (String) -> Unit,
    onDeleteComboPreset: (String) -> Unit,
) {
    PanelCard("FX PROCESSOR", "One-pole filter and bounded stereo echo") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EffectButton("LOW PASS", state.effect == 0, { onEffect(0) }, Modifier.weight(1f))
            EffectButton("HIGH PASS", state.effect == 1, { onEffect(1) }, Modifier.weight(1f))
            EffectButton("ECHO", state.effect == 2, { onEffect(2) }, Modifier.weight(1f))
        }
        LabeledSlider("WET / DRY", state.wet, "${(state.wet * 100).roundToInt()}%", onWet, Modifier.fillMaxWidth())
        if (state.effect != 2) {
            LabeledSlider("CUTOFF", (state.cutoffHz - 60f) / (12_000f - 60f), "${state.cutoffHz.roundToInt()} Hz", { onCutoff(60f + it * (12_000f - 60f)) }, Modifier.fillMaxWidth())
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ECHO DIVISION", color = TextMuted(), fontSize = 11.sp, modifier = Modifier.weight(1f))
                DivisionButton("1/2", state.delayBeats == 0.5f, { onDelayBeats(0.5f) })
                DivisionButton("1/4", state.delayBeats == 0.25f, { onDelayBeats(0.25f) })
                DivisionButton("1/8", state.delayBeats == 0.125f, { onDelayBeats(0.125f) })
            }
            Text("Delay: ${((60_000f / state.bpm) * state.delayBeats).roundToInt()} ms · manual BPM", color = TextMuted(), fontSize = 11.sp)
        }
        LabeledSlider("OUTPUT LEVEL", state.outputGain, "${(state.outputGain * 100).roundToInt()}%", onOutputGain, Modifier.fillMaxWidth())
        Text("Limiter ceiling: −0.01 dBFS · no hardware fail-through", color = TextMuted(), fontSize = 10.sp)
    }
    PanelCard("THREE-BAND ISOLATOR", "250 Hz / 2.5 kHz crossover · applied to live + samples") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { onSetIsolator(!state.isolatorEnabled, state.lowBandDb, state.midBandDb, state.highBandDb) },
                modifier = Modifier.height(48.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (state.isolatorEnabled) PanelRaised() else Color.Transparent),
            ) { Text(if (state.isolatorEnabled) "ISOLATOR ON" else "ISOLATOR OFF", color = if (state.isolatorEnabled) Amber() else TextMuted()) }
            BandFader("LOW", state.lowBandDb, Modifier.weight(1f)) {
                onSetIsolator(state.isolatorEnabled, it, state.midBandDb, state.highBandDb)
            }
            BandFader("MID", state.midBandDb, Modifier.weight(1f)) {
                onSetIsolator(state.isolatorEnabled, state.lowBandDb, it, state.highBandDb)
            }
            BandFader("HIGH", state.highBandDb, Modifier.weight(1f)) {
                onSetIsolator(state.isolatorEnabled, state.lowBandDb, state.midBandDb, it)
            }
        }
        Text("0 dB keeps the magnitude response flat; boost is capped at +6 dB per band.", color = TextMuted(), fontSize = 10.sp)
    }
    PanelCard("BEAT REPEAT", "Captures a recent beat window and loops it at the manual or detected tempo") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { onSetBeatRepeat(!state.beatRepeatEnabled, state.beatRepeatDivision) },
                modifier = Modifier.height(48.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (state.beatRepeatEnabled) PanelRaised() else Color.Transparent),
            ) { Text(if (state.beatRepeatEnabled) "REPEAT ON" else "REPEAT OFF", color = if (state.beatRepeatEnabled) Amber() else TextMuted()) }
            listOf("1/1", "1/2", "1/4", "1/8", "1/16").forEachIndexed { index, label ->
                DivisionButton(label, state.beatRepeatDivision == index, {
                    onSetBeatRepeat(state.beatRepeatEnabled, index)
                })
            }
        }
        val beatText = if (state.phaseKnown) {
            "Beat phase ${(state.beatPhase * 100f).roundToInt()}% · confidence ${(state.beatConfidence * 100f).roundToInt()}%"
        } else {
            "Beat phase unknown · align with TAP before phase-aware scheduling"
        }
        Text(beatText, color = if (state.phaseKnown) Teal() else TextMuted(), fontSize = 10.sp)
    }
    PanelCard("BUILD MACRO", "Arm on a known beat phase · 4/4 bars · 0.7 maximum intensity") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 2, 4, 8).forEach { bars ->
                OutlinedButton(
                    onClick = { onArmBuildup(bars) },
                    enabled = state.phaseKnown && state.engineState == EngineState.RUNNING && !state.testMode && !state.bypassed &&
                        !state.buildupRunning && !state.buildupArmed,
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = if (state.buildupBars == bars) PanelRaised() else Color.Transparent),
                ) { Text("ARM $bars BAR", color = if (state.buildupBars == bars) Amber() else TextMain(), fontSize = 10.sp) }
            }
            if (state.buildupArmed || state.buildupRunning) {
                OutlinedButton(onClick = onCancelBuildup, modifier = Modifier.height(48.dp)) {
                    Text("CANCEL", color = Red(), fontWeight = FontWeight.Bold)
                }
            }
        }
        val macroStatus = when {
            state.buildupRunning -> "DROP IN ${((1f - state.buildupProgress) * state.buildupBars * 4f).roundToInt()} BEATS"
            state.buildupArmed -> "ARMED · WAITING FOR NEXT DOWNBEAT"
            state.phaseKnown -> "READY · NEXT DOWNBEAT"
            else -> "PHASE UNKNOWN · TAP TO ALIGN BEFORE ARMING"
        }
        Text(macroStatus, color = if (state.phaseKnown) Teal() else TextMuted(), fontSize = 10.sp)
        if (state.buildupRunning) {
            Slider(value = state.buildupProgress, onValueChange = {}, enabled = false, modifier = Modifier.height(34.dp))
        }
        Text("Filtered noise, rising tone and a snare-like roll accelerate toward the drop.", color = TextMuted(), fontSize = 10.sp)
    }
    PanelCard("BREAK FX", "Echo, reverb, gate and loop breaks affect live input only") {
        EnumPicker("BREAK MODE", state.breakMode.title, BreakFxMode.values().toList(), { it.title }) {
            onSetBreakFx(it, state.breakAmount, state.breakDivision)
        }
        LabeledSlider("BREAK AMOUNT", state.breakAmount, "${(state.breakAmount * 100f).roundToInt()}%", {
            onSetBreakFx(state.breakMode, it, state.breakDivision)
        }, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("LOOP", color = TextMuted(), fontSize = 10.sp, modifier = Modifier.weight(1f))
            listOf("1/2", "1/4", "1/8").forEachIndexed { index, label ->
                DivisionButton(label, state.breakDivision == index, { onSetBreakFx(state.breakMode, state.breakAmount, index) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReleaseFxMode.values().forEach { mode ->
                OutlinedButton(
                    onClick = { onReleaseFx(mode) },
                    enabled = state.engineState == EngineState.RUNNING && !state.testMode && !state.bypassed &&
                        (mode != ReleaseFxMode.ECHO_OUT || state.breakMode == BreakFxMode.ECHO || state.breakMode == BreakFxMode.REVERB),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("release-${mode.name.lowercase()}"),
                ) { Text(mode.title.uppercase(), color = Amber(), fontSize = 9.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Text("Echo out drains the live delay. Brake and backspin use a short preallocated live-input buffer. The sampler bus stays independent.", color = TextMuted(), fontSize = 10.sp)
    }
    ComboPresetPanel(state, onApplyComboPreset, onSaveComboPreset, onUpdateComboPreset, onDeleteComboPreset)
}

@Composable
private fun BandFader(label: String, db: Float, modifier: Modifier = Modifier, onValue: (Float) -> Unit) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMuted(), fontSize = 10.sp, letterSpacing = 1.sp)
            Text("${db.roundToInt()} dB", color = TextMain(), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = db.coerceIn(-24f, 6f),
            onValueChange = { onValue(it.coerceIn(-24f, 6f)) },
            valueRange = -24f..6f,
            modifier = Modifier.height(48.dp),
        )
    }
}

@Composable
private fun ComboPresetPanel(
    state: PerformanceState,
    onApply: (String) -> Unit,
    onSave: (String) -> Unit,
    onUpdate: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var selectedId by remember(state.selectedComboPresetId, state.comboPresets) {
        mutableStateOf(state.selectedComboPresetId ?: state.comboPresets.firstOrNull()?.id)
    }
    var expanded by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val selected = state.comboPresets.firstOrNull { it.id == selectedId }
    PanelCard("COMBO PRESETS", "Save and recall a complete FX combination") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(selected?.name ?: "Select preset", color = TextMain(), maxLines = 1)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    state.comboPresets.forEach { preset ->
                        DropdownMenuItem(text = { Text(preset.name) }, onClick = {
                            selectedId = preset.id
                            expanded = false
                            onApply(preset.id)
                        })
                    }
                }
            }
            OutlinedButton(onClick = { selectedId?.let(onUpdate) }, enabled = selected != null,
                modifier = Modifier.height(48.dp).testTag("combo-update")) { Text("UPDATE", color = Teal()) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { name = ""; showSave = true }, modifier = Modifier.weight(1f).height(48.dp)
                .testTag("combo-save")) { Text("SAVE AS", color = Teal()) }
            OutlinedButton(onClick = { selectedId?.let(onDelete) }, enabled = selected != null,
                modifier = Modifier.weight(1f).height(48.dp).testTag("combo-delete")) { Text("DELETE", color = Red()) }
        }
    }
    if (showSave) {
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Save combo preset") },
            text = { OutlinedTextField(name, { name = it.take(24) }, label = { Text("Preset name") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onSave(name); showSave = false }) { Text("SAVE") } },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text("CANCEL") } },
        )
    }
}

@Composable
private fun SessionProfilesPanel(
    state: PerformanceState,
    onSaveScene: (String) -> Unit,
    onApplyScene: (String) -> Unit,
    onDeleteScene: (String) -> Unit,
    onSaveRoute: (String) -> Unit,
    onApplyRoute: (String) -> Unit,
    onDeleteRoute: (String) -> Unit,
) {
    var sceneId by remember(state.selectedSceneId, state.scenes) {
        mutableStateOf(state.selectedSceneId ?: state.scenes.firstOrNull()?.id)
    }
    var routeId by remember(state.selectedRouteProfileId, state.routeProfiles) {
        mutableStateOf(state.selectedRouteProfileId ?: state.routeProfiles.firstOrNull()?.id)
    }
    var sceneMenu by remember { mutableStateOf(false) }
    var routeMenu by remember { mutableStateOf(false) }
    var pendingSceneId by remember { mutableStateOf<String?>(null) }
    var saveKind by remember { mutableStateOf<String?>(null) }
    var profileName by remember { mutableStateOf("") }
    val selectedScene = state.scenes.firstOrNull { it.id == sceneId }
    val selectedRoute = state.routeProfiles.firstOrNull { it.id == routeId }

    PanelCard("SHOW SCENES & ROUTES", "Local recalls for sets and exact device labels") {
        Text("SCENE · BPM, FX, bank and pad settings", color = TextMuted(), fontSize = 10.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { sceneMenu = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(selectedScene?.name ?: "No saved scene", color = TextMain(), maxLines = 1)
                }
                DropdownMenu(expanded = sceneMenu, onDismissRequest = { sceneMenu = false }) {
                    state.scenes.forEach { scene ->
                        DropdownMenuItem(text = { Text(scene.name) }, onClick = { sceneId = scene.id; sceneMenu = false })
                    }
                }
            }
            OutlinedButton(onClick = { pendingSceneId = sceneId }, enabled = selectedScene != null,
                modifier = Modifier.height(48.dp).testTag("scene-apply")) { Text("RECALL", color = Teal()) }
            OutlinedButton(onClick = { saveKind = "scene"; profileName = "" },
                modifier = Modifier.height(48.dp).testTag("scene-save")) { Text("SAVE", color = Amber()) }
            OutlinedButton(onClick = { sceneId?.let(onDeleteScene) }, enabled = selectedScene != null,
                modifier = Modifier.height(48.dp).testTag("scene-delete")) { Text("DELETE", color = Red()) }
        }

        Text("ROUTE PROFILE · select devices, then start explicitly", color = TextMuted(), fontSize = 10.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { routeMenu = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(selectedRoute?.name ?: "No saved route", color = TextMain(), maxLines = 1)
                }
                DropdownMenu(expanded = routeMenu, onDismissRequest = { routeMenu = false }) {
                    state.routeProfiles.forEach { profile ->
                        DropdownMenuItem(text = { Text(profile.name) }, onClick = { routeId = profile.id; routeMenu = false })
                    }
                }
            }
            OutlinedButton(onClick = { routeId?.let(onApplyRoute) }, enabled = selectedRoute != null,
                modifier = Modifier.height(48.dp).testTag("route-profile-apply")) { Text("SELECT", color = Teal()) }
            OutlinedButton(onClick = { saveKind = "route"; profileName = "" },
                modifier = Modifier.height(48.dp).testTag("route-profile-save")) { Text("SAVE", color = Amber()) }
            OutlinedButton(onClick = { routeId?.let(onDeleteRoute) }, enabled = selectedRoute != null,
                modifier = Modifier.height(48.dp).testTag("route-profile-delete")) { Text("DELETE", color = Red()) }
        }
    }

    saveKind?.let { kind ->
        AlertDialog(
            onDismissRequest = { saveKind = null },
            title = { Text(if (kind == "scene") "Save performance scene" else "Save route profile") },
            text = { OutlinedTextField(profileName, { profileName = it.take(24) }, label = { Text("Name") }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                if (kind == "scene") onSaveScene(profileName) else onSaveRoute(profileName)
                saveKind = null
            }) { Text("SAVE") } },
            dismissButton = { TextButton(onClick = { saveKind = null }) { Text("CANCEL") } },
        )
    }
    pendingSceneId?.let { id ->
        val scene = state.scenes.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { pendingSceneId = null },
            title = { Text("Recall ${scene?.name ?: "scene"}?") },
            text = { Text("This restores tempo, FX, levels, bank selection and all 16 pad assignments. Missing sample files will be shown as warnings.") },
            confirmButton = { TextButton(onClick = { pendingSceneId = null; onApplyScene(id) }) { Text("RECALL") } },
            dismissButton = { TextButton(onClick = { pendingSceneId = null }) { Text("CANCEL") } },
        )
    }
}

@Composable
private fun EffectButton(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) PanelRaised() else Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Amber() else Color(0xFF44515E)),
    ) { Text(label, color = if (selected) Amber() else TextMuted(), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun DivisionButton(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.height(48.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) PanelRaised() else Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Amber() else Color(0xFF44515E)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
    ) { Text(label, color = if (selected) Amber() else TextMain(), fontWeight = FontWeight.Bold) }
}

@Composable
private fun LabeledSlider(label: String, value: Float, valueLabel: String, onValue: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMuted(), fontSize = 10.sp, letterSpacing = 1.sp)
            Text(valueLabel, color = TextMain(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = value.coerceIn(0f, 1f), onValueChange = onValue, modifier = Modifier.height(48.dp))
    }
}

@Composable
private fun SamplerPanel(
    modifier: Modifier,
    state: PerformanceState,
    onSampleGain: (Float) -> Unit,
    onSelectPad: (Int) -> Unit,
    onTriggerPad: (Int) -> Unit,
    onReleasePad: (Int) -> Unit,
    onLoadSample: (Int) -> Unit,
    editMode: Boolean,
) {
    PanelCard("16-PAD SAMPLER", "One-shot · immediate trigger · 8-voice polyphony", modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LabeledSlider("SAMPLE MASTER", state.sampleGain, "${(state.sampleGain * 100).roundToInt()}%", onSampleGain, Modifier.weight(1f))
        }
        PadGrid(state, state.pads, columns = 4, padHeight = 72.dp, onSelectPad, onTriggerPad, onReleasePad,
            editMode, onEditPad = { onSelectPad(it) }, modifier = Modifier.height(310.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            val selected = state.pads.getOrNull(state.selectedPad)
            Text(
                selected?.let { "SELECTED PAD ${"%02d".format(it.index + 1)} · ${it.name.uppercase()}" } ?: "SELECTED PAD —",
                color = TextMuted(), fontSize = 10.sp, maxLines = 1,
            )
            OutlinedButton(
                onClick = { onLoadSample(state.selectedPad) },
                modifier = Modifier.height(48.dp).testTag("load-sample"),
                enabled = editMode,
            ) { Text(if (selected?.loaded == true) "REPLACE AUDIO" else "LOAD AUDIO", color = Teal(), fontWeight = FontWeight.Bold) }
        }
        Text("WAV / MP3 · mono or stereo · up to 2 min per pad, subject to memory", color = TextMuted(), fontSize = 10.sp)
    }
}

@Composable
private fun SamplerPage(
    modifier: Modifier,
    state: PerformanceState,
    onSampleGain: (Float) -> Unit,
    onSelectPad: (Int) -> Unit,
    onTriggerPad: (Int) -> Unit,
    onReleasePad: (Int) -> Unit,
    onEditPad: (Int) -> Unit,
    onSelectBank: (String) -> Unit,
    onCreateBank: () -> Unit,
    onRenameBank: (SamplerBank) -> Unit,
    onDeleteBank: (SamplerBank) -> Unit,
    onSetLayout: (Int) -> Unit,
    onSetPadPage: (Int) -> Unit,
    onSetEditMode: (Boolean) -> Unit,
    onDucking: (Boolean, Float, Float, Float) -> Unit,
    onImportBank: () -> Unit,
    onExportBank: (String) -> Unit,
    transferState: SampleTransferState,
    onOpenTransfer: () -> Unit,
    onStopSamples: () -> Unit,
) {
    val bank = state.banks.firstOrNull { it.id == state.activeBankId }
    val pageCount = (16 + state.padLayout - 1) / state.padLayout
    val visiblePads = state.pads.drop(state.padPage * state.padLayout).take(state.padLayout)
    var bankMenuExpanded by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        val phone = maxWidth < 640.dp
        val compact = phone || maxHeight < 450.dp
        val bankIndex = state.banks.indexOfFirst { it.id == state.activeBankId }.coerceAtLeast(0)
        val previousBank = state.banks.getOrNull((bankIndex - 1 + state.banks.size) % state.banks.size)
        val nextBank = state.banks.getOrNull((bankIndex + 1) % state.banks.size)
        val bodyModifier = if (compact) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()
        val columns = if (phone || state.padLayout == 4) 2 else 4
        val visibleRows = (visiblePads.size + columns - 1) / columns
        val rowGaps = ((visibleRows - 1).coerceAtLeast(0) * 8).dp
        val availablePadHeight = (maxHeight - 172.dp - rowGaps) / visibleRows.coerceAtLeast(1)
        val padHeight = if (compact) {
            if (state.padLayout == 16) 74.dp else 110.dp
        } else {
            availablePadHeight.coerceAtLeast(56.dp)
        }
        Column(bodyModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box {
                OutlinedButton(onClick = { bankMenuExpanded = true }, modifier = Modifier.height(48.dp)) {
                    Text(bank?.name ?: "SELECT BANK", color = Teal(), maxLines = 1)
                }
                DropdownMenu(expanded = bankMenuExpanded, onDismissRequest = { bankMenuExpanded = false }) {
                    state.banks.forEach { item -> DropdownMenuItem(
                        text = { Text(item.name) },
                        onClick = { bankMenuExpanded = false; onSelectBank(item.id) },
                    ) }
                }
            }
            OutlinedButton(onClick = { previousBank?.let { onSelectBank(it.id) } }, modifier = Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("‹", fontSize = 22.sp)
            }
            OutlinedButton(onClick = { nextBank?.let { onSelectBank(it.id) } }, modifier = Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("›", fontSize = 22.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.banks.forEach { item ->
                    PageButton(item.name.uppercase(), item.id == state.activeBankId, { onSelectBank(item.id) })
                }
            }
            OutlinedButton(onClick = onCreateBank, modifier = Modifier.height(48.dp).testTag("add-bank")) { Text("+ BANK", color = Teal()) }
            OutlinedButton(onClick = onImportBank, modifier = Modifier.height(48.dp).testTag("import-bank")) { Text("IMPORT", color = TextMain()) }
            OutlinedButton(onClick = onOpenTransfer, modifier = Modifier.height(48.dp).testTag("sampler-transfer")) {
                Text(if (transferState.running) "TRANSFER ON" else "TRANSFER", color = if (transferState.running) Teal() else TextMain())
            }
            OutlinedButton(onClick = { bank?.let { onExportBank(it.id) } }, modifier = Modifier.height(48.dp).testTag("export-bank"), enabled = bank != null) { Text("EXPORT", color = TextMain()) }
            Box {
                OutlinedButton(onClick = { bankMenuExpanded = true }, modifier = Modifier.height(48.dp)) { Text("⋯", color = TextMain()) }
                DropdownMenu(expanded = bankMenuExpanded, onDismissRequest = { bankMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Rename bank") }, onClick = { bankMenuExpanded = false; bank?.let(onRenameBank) })
                    DropdownMenuItem(text = { Text("Delete bank") }, onClick = { bankMenuExpanded = false; bank?.let(onDeleteBank) }, enabled = state.banks.size > 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("PADS", color = TextMuted(), fontSize = 10.sp, letterSpacing = 1.sp)
            listOf(4, 8, 16).forEach { layout ->
                PageButton(layout.toString(), state.padLayout == layout, { onSetLayout(layout) },
                    Modifier.width(58.dp).testTag("pad-layout-$layout"))
            }
            if (pageCount > 1) {
                OutlinedButton(onClick = { onSetPadPage(state.padPage - 1) }, enabled = state.padPage > 0,
                    modifier = Modifier.height(48.dp).testTag("pad-page-prev")) { Text("‹") }
                Text("${state.padPage + 1} / $pageCount", color = TextMuted(), fontSize = 11.sp)
                OutlinedButton(onClick = { onSetPadPage(state.padPage + 1) }, enabled = state.padPage < pageCount - 1,
                    modifier = Modifier.height(48.dp).testTag("pad-page-next")) { Text("›") }
            }
            OutlinedButton(onClick = { onSetEditMode(true) }, modifier = Modifier.height(48.dp).testTag("edit-mode"),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (state.editMode) Amber().copy(alpha = 0.18f) else Color.Transparent)) {
                Text("EDIT", color = if (state.editMode) Amber() else TextMain())
            }
            OutlinedButton(onClick = { onSetEditMode(false) }, modifier = Modifier.height(48.dp).testTag("lock-pads"),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (!state.editMode) PanelRaised() else Color.Transparent)) {
                Text("LOCK", color = if (!state.editMode) Teal() else TextMuted())
            }
            OutlinedButton(onClick = { onEditPad(state.selectedPad) }, enabled = state.editMode,
                modifier = Modifier.height(48.dp).testTag("edit-pad")) { Text("EDIT SELECTED", color = Teal()) }
            OutlinedButton(onClick = { onDucking(!state.duckingEnabled, state.duckingDepthDb, state.duckingAttackMs, state.duckingReleaseMs) },
                modifier = Modifier.height(48.dp).testTag("music-duck"),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (state.duckingEnabled) PanelRaised() else Color.Transparent)) {
                Text(if (state.duckingEnabled) "DUCK −${state.duckingDepthDb.roundToInt()} dB" else "DUCK OFF", color = if (state.duckingEnabled) Amber() else TextMuted())
            }
            if (state.duckingEnabled) {
                Column(Modifier.width(155.dp)) {
                    Text("MUSIC DUCK DEPTH", color = TextMuted(), fontSize = 9.sp)
                    Slider(state.duckingDepthDb / 18f, { onDucking(true, it * 18f, state.duckingAttackMs, state.duckingReleaseMs) },
                        modifier = Modifier.height(48.dp))
                }
            }
        }
        PadGrid(
            state = state, pads = visiblePads, columns = columns,
            padHeight = padHeight,
            onSelectPad = onSelectPad, onTriggerPad = onTriggerPad, onReleasePad = onReleasePad,
            editMode = state.editMode, onEditPad = onEditPad,
            modifier = if (compact) Modifier.height(padHeight * visibleRows.toFloat() + ((visibleRows - 1).coerceAtLeast(0) * 8).dp) else Modifier.weight(1f),
        )
        if (phone) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeterBlock("SAMPLES", state.samplePeak, state.sampleRms, state.engineState == EngineState.RUNNING)
                    LabeledSlider("SAMPLE LEVEL", state.sampleGain, "${(state.sampleGain * 100).roundToInt()}%", onSampleGain, Modifier.weight(1f))
                }
                Button(onClick = onStopSamples, modifier = Modifier.fillMaxWidth().height(58.dp).testTag("stop-all-samples"),
                    colors = ButtonDefaults.buttonColors(containerColor = Red(), contentColor = MaterialTheme.colorScheme.onError),
                    shape = RoundedCornerShape(14.dp)) {
                    Text("STOP ALL", fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MeterBlock("SAMPLES", state.samplePeak, state.sampleRms, state.engineState == EngineState.RUNNING)
                LabeledSlider("SAMPLE LEVEL", state.sampleGain, "${(state.sampleGain * 100).roundToInt()}%", onSampleGain, Modifier.weight(1f))
                Button(onClick = onStopSamples, modifier = Modifier.widthIn(min = 180.dp).height(58.dp).testTag("stop-all-samples"),
                    colors = ButtonDefaults.buttonColors(containerColor = Red(), contentColor = MaterialTheme.colorScheme.onError),
                    shape = RoundedCornerShape(14.dp)) {
                    Text("STOP ALL", fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            }
        }
        }
    }
}

@Composable
private fun PadGrid(
    state: PerformanceState,
    pads: List<PadInfo>,
    columns: Int,
    padHeight: androidx.compose.ui.unit.Dp,
    onSelectPad: (Int) -> Unit,
    onTriggerPad: (Int) -> Unit,
    onReleasePad: (Int) -> Unit,
    editMode: Boolean,
    onEditPad: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxWidth().testTag(if (state.page == PerformancePage.SAMPLER) "sampler-pad-grid" else "pad-grid"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false,
    ) {
        items(pads, key = { "${state.activeBankId}:${it.index}" }) { pad ->
            val canTrigger = state.engineState == EngineState.RUNNING && pad.loaded && !pad.loading && !editMode
            PadButton(
                pad = pad,
                progress = state.padProgress.getOrNull(pad.index) ?: -1f,
                selected = state.selectedPad == pad.index,
                canTrigger = canTrigger,
                editMode = editMode,
                height = padHeight,
                onSelect = { if (editMode) onEditPad(pad.index) else onSelectPad(pad.index) },
                onPress = { if (canTrigger) onTriggerPad(pad.index) },
                onRelease = { if (pad.playbackMode == PadPlaybackMode.HOLD) onReleasePad(pad.index) },
            )
        }
    }
}

@Composable
private fun PadButton(
    pad: PadInfo,
    progress: Float,
    selected: Boolean,
    canTrigger: Boolean,
    editMode: Boolean,
    height: androidx.compose.ui.unit.Dp,
    onSelect: () -> Unit,
    onPress: () -> Unit,
    onRelease: () -> Unit,
) {
    var isPressed by remember(pad.index) { mutableStateOf(false) }
    val baseColor = Color(pad.colorArgb)
    val playing = progress.isFinite() && progress >= 0f
    val edge = if (playing) MaterialTheme.colorScheme.primary else if (selected) MaterialTheme.colorScheme.secondary
        else if (pad.loaded) baseColor.copy(alpha = 0.95f) else MaterialTheme.colorScheme.outline
    Surface(
        modifier = Modifier.fillMaxWidth().height(height).border(2.dp, edge, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .graphicsLayer { scaleX = if (isPressed) .98f else 1f; scaleY = if (isPressed) .98f else 1f }
            .pointerInput(pad.index, canTrigger, editMode, pad.playbackMode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onSelect()
                    val shouldTrigger = !editMode && canTrigger
                    isPressed = shouldTrigger
                    if (shouldTrigger) onPress()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        if (shouldTrigger && pad.playbackMode == PadPlaybackMode.HOLD) onRelease()
                        isPressed = false
                    }
                }
            }
            .semantics {
                contentDescription = "Pad ${pad.index + 1}: ${pad.name}"
                stateDescription = when {
                    pad.loading -> "Loading audio"
                    pad.missingSource -> "Sample file unavailable; choose audio again"
                    playing -> "Playing sample, ${(progress * 100).roundToInt()} percent"
                    pad.loaded && canTrigger -> "Loaded and ready to play"
                    pad.loaded -> "Loaded; start an output route to play"
                    else -> "Empty; select and edit to assign audio"
                }
                role = Role.Button
                this.selected = selected
                onClick {
                    onSelect()
                    if (!editMode && canTrigger) {
                        onPress()
                        if (pad.playbackMode == PadPlaybackMode.HOLD) onRelease()
                    }
                    true
                }
            }
            .testTag("pad-${pad.index + 1}"),
        color = if (selected) baseColor.copy(alpha = 0.32f) else if (pad.loaded) baseColor.copy(alpha = 0.20f) else PanelRaised(),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${pad.index + 1}".padStart(2, '0'), color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text(when { pad.loading -> "LOADING"; playing -> "PLAY ${(progress * 100).roundToInt()}%"; pad.loaded -> "READY"; pad.missingSource -> "MISSING"; else -> "EMPTY" },
                    color = if (playing || pad.loaded) MaterialTheme.colorScheme.primary else if (pad.missingSource) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
            }
            Text(pad.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, lineHeight = 18.sp)
            if (pad.playbackMode != PadPlaybackMode.ONE_SHOT) {
                Text(pad.playbackMode.title.uppercase(), color = TextMuted(), fontSize = 8.sp, maxLines = 1)
            }
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.outline)) {
                if (playing) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
            }
        }
    }
}

@Composable
private fun PadEditorDialog(
    bankId: String,
    source: PadInfo,
    onDismiss: () -> Unit,
    onSave: (PadInfo) -> Unit,
    onLoadAudio: () -> Unit,
    onClearAudio: () -> Unit,
    onSlice: (Int) -> Unit,
) {
    var draft by remember(bankId, source.index) { mutableStateOf(source) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmSlice by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("EDIT PAD ${"%02d".format(source.index + 1)} — ${source.name.uppercase()}", maxLines = 1) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 570.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(draft.name, { draft = draft.copy(name = it.take(28)) }, label = { Text("Pad name") }, singleLine = true)
                Text("PAD COLOR", color = TextMuted(), fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    padColorChoices.forEach { color ->
                        Surface(
                            Modifier.size(34.dp).border(if (draft.colorArgb == color) 3.dp else 1.dp,
                                if (draft.colorArgb == color) Amber() else Color(0xFF63717D), RoundedCornerShape(8.dp))
                                .clip(RoundedCornerShape(8.dp)).clickable { draft = draft.copy(colorArgb = color) },
                            color = Color(color), shape = RoundedCornerShape(8.dp),
                        ) {}
                    }
                }
                SampleWaveform(draft.waveform, draft.trimStart, draft.trimEnd)
                LabeledSlider("PAD GAIN", draft.gain / 1.5f, "${(draft.gain * 100).roundToInt()}%", { draft = draft.copy(gain = it * 1.5f) }, Modifier.fillMaxWidth())
                LabeledSlider("TRIM START", draft.trimStart, "${(draft.trimStart * 100).roundToInt()}%", { draft = draft.copy(trimStart = it.coerceAtMost(draft.trimEnd - 0.01f)) }, Modifier.fillMaxWidth())
                LabeledSlider("TRIM END", draft.trimEnd, "${(draft.trimEnd * 100).roundToInt()}%", { draft = draft.copy(trimEnd = it.coerceAtLeast(draft.trimStart + 0.01f)) }, Modifier.fillMaxWidth())
                LabeledSlider("PITCH", (draft.pitchSemitones + 12) / 24f, "${draft.pitchSemitones} st", { draft = draft.copy(pitchSemitones = (it * 24f - 12f).roundToInt()) }, Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("REVERSE", color = TextMain(), modifier = Modifier.weight(1f))
                    Switch(checked = draft.reverse, onCheckedChange = { draft = draft.copy(reverse = it) })
                }
                LabeledSlider("FADE IN", draft.fadeInMs / 1000f, "${draft.fadeInMs} ms", { draft = draft.copy(fadeInMs = (it * 1000).roundToInt()) }, Modifier.fillMaxWidth())
                LabeledSlider("FADE OUT", draft.fadeOutMs / 1000f, "${draft.fadeOutMs} ms", { draft = draft.copy(fadeOutMs = (it * 1000).roundToInt()) }, Modifier.fillMaxWidth())
                EnumPicker("PLAY MODE", draft.playbackMode.title, PadPlaybackMode.values().toList(), { it.title }) { draft = draft.copy(playbackMode = it) }
                EnumPicker("RETRIGGER", draft.retriggerPolicy.title, RetriggerPolicy.values().toList(), { it.title }) { draft = draft.copy(retriggerPolicy = it) }
                EnumPicker("QUANTIZE", quantizeTitle(draft.quantize), QuantizeDivision.values().toList(), ::quantizeTitle) {
                    draft = draft.copy(quantize = it)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("CHOKE", color = TextMuted(), fontSize = 10.sp, modifier = Modifier.weight(1f))
                    listOf(0, 1, 2, 3).forEach { group ->
                        OutlinedButton(onClick = { draft = draft.copy(chokeGroup = group) },
                            modifier = Modifier.weight(1f).height(42.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = if (draft.chokeGroup == group) PanelRaised() else Color.Transparent)) {
                            Text(if (group == 0) "NONE" else "$group", color = if (draft.chokeGroup == group) Teal() else TextMain(), fontSize = 10.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ROUTE", color = TextMuted(), fontSize = 10.sp, modifier = Modifier.weight(1f))
                    EffectButton("DRY", !draft.routeThroughFx, { draft = draft.copy(routeThroughFx = false) }, Modifier.weight(1f))
                    EffectButton("FX", draft.routeThroughFx, { draft = draft.copy(routeThroughFx = true) }, Modifier.weight(1f))
                }
                val fileName = draft.sourceName?.takeLast(32)
                    ?: draft.sourceUri?.substringAfterLast('/')?.takeLast(32)?.ifBlank { "Assigned audio" }
                Text("SAMPLE FILE · ${fileName ?: "No file assigned"}", color = TextMuted(), fontSize = 11.sp, maxLines = 1)
                Text("Audio: ${if (draft.loaded) "ready" else if (draft.missingSource) "file unavailable" else "empty"}", color = TextMuted(), fontSize = 11.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SPLIT SAMPLE", color = TextMuted(), fontSize = 10.sp, modifier = Modifier.weight(1f))
                    listOf(2, 4, 8).forEach { count ->
                        OutlinedButton(
                            onClick = { confirmSlice = count },
                            enabled = draft.loaded && source.index + count <= 16,
                            modifier = Modifier.height(48.dp).testTag("slice-$count"),
                        ) { Text("$count PADS", color = Teal()) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onDismiss(); onLoadAudio() }, modifier = Modifier.weight(1f)) {
                        Text(if (draft.sourceUri == null) "LOAD AUDIO" else "REPLACE AUDIO", color = Teal())
                    }
                    OutlinedButton(onClick = { confirmClear = true }, enabled = draft.sourceUri != null, modifier = Modifier.weight(1f)) {
                        Text("CLEAR AUDIO", color = Red())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("SAVE") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
    )
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear pad audio?") },
            text = { Text("This removes the audio assignment from this pad. The source file on your device is kept.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; draft = draft.copy(sourceUri = null, sourceName = null, loaded = false); onClearAudio() }) { Text("CLEAR") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("CANCEL") } },
        )
    }
    confirmSlice?.let { count ->
        AlertDialog(
            onDismissRequest = { confirmSlice = null },
            title = { Text("Split sample across $count pads?") },
            text = { Text("This assigns equal slices of the selected trim range to pads ${source.index + 1}–${source.index + count}. Existing assignments in those slots will be replaced; source files stay on this device.") },
            confirmButton = { TextButton(onClick = { confirmSlice = null; onSlice(count) }) { Text("SPLIT") } },
            dismissButton = { TextButton(onClick = { confirmSlice = null }) { Text("CANCEL") } },
        )
    }
}

@Composable
private fun SampleWaveform(peaks: List<Float>, trimStart: Float, trimEnd: Float) {
    if (peaks.isEmpty()) {
        Text("WAVEFORM · load audio to preview", color = TextMuted(), fontSize = 10.sp)
        return
    }
    val activeColor = Teal()
    val mutedColor = TextMuted()
    Canvas(
        Modifier.fillMaxWidth().height(78.dp).clip(RoundedCornerShape(8.dp)).background(PanelRaised())
            .testTag("pad-waveform")
            .semantics { contentDescription = "Sample waveform with highlighted trim range" },
    ) {
        val center = size.height / 2f
        val step = size.width / peaks.size
        peaks.forEachIndexed { index, peak ->
            val position = index.toFloat() / peaks.size
            val color = if (position in trimStart..trimEnd) activeColor else mutedColor.copy(alpha = 0.35f)
            val half = (peak.coerceIn(0f, 1f) * center * 0.9f).coerceAtLeast(1.dp.toPx())
            drawLine(color, Offset(index * step + step / 2f, center - half),
                Offset(index * step + step / 2f, center + half), strokeWidth = 2.dp.toPx())
        }
    }
}

@Composable
private fun <T> EnumPicker(label: String, selected: String, options: List<T>, title: (T) -> String, onSelected: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextMuted(), fontSize = 10.sp, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.height(48.dp)) { Text(selected, color = TextMain()) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option -> DropdownMenuItem(text = { Text(title(option)) }, onClick = { expanded = false; onSelected(option) }) }
            }
        }
    }
}

private fun quantizeTitle(value: QuantizeDivision): String = when (value) {
    QuantizeDivision.IMMEDIATE -> "Off"
    QuantizeDivision.BEAT -> "1/4"
    QuantizeDivision.EIGHTH -> "1/8"
    QuantizeDivision.SIXTEENTH -> "1/16"
    QuantizeDivision.THIRTY_SECOND -> "1/32"
}

private val padColorChoices = listOf(
    0xFF245B61.toInt(), 0xFF4A3F72.toInt(), 0xFF6B4828.toInt(), 0xFF53343D.toInt(),
    0xFF234B3F.toInt(), 0xFF46566B.toInt(), 0xFF61592B.toInt(), 0xFF4A4E54.toInt(),
)

@Composable
private fun SafetyBar(state: PerformanceState, onBypass: () -> Unit, onPanic: () -> Unit, onStopSamples: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onBypass,
            modifier = Modifier.weight(1f).height(54.dp).testTag("fx-bypass"),
            colors = ButtonDefaults.buttonColors(containerColor = if (state.bypassed) Amber() else PanelRaised(), contentColor = if (state.bypassed) Ink() else TextMain()),
        ) { Text(if (state.bypassed) "FX BYPASSED · DRY + SAMPLES" else "FX ACTIVE", fontWeight = FontWeight.Black) }
        Button(
            onClick = onStopSamples,
            modifier = Modifier.weight(1.1f).height(54.dp).testTag("stop-all-samples"),
            colors = ButtonDefaults.buttonColors(containerColor = Red(), contentColor = Ink()),
        ) { Text("STOP ALL SAMPLES", fontWeight = FontWeight.Black) }
        Button(
            onClick = onPanic,
            modifier = Modifier.weight(0.85f).height(54.dp).testTag("panic-mute"),
            colors = ButtonDefaults.buttonColors(containerColor = if (state.panicMuted) Red() else Color(0xFF451F27), contentColor = TextMain()),
        ) { Text(if (state.panicMuted) "UNMUTE OUTPUT" else "PANIC MUTE", fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun PanelCard(title: String, subtitle: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = {
            Text(title, color = TextMain(), fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.2.sp)
            Text(subtitle, color = TextMuted(), fontSize = 10.sp)
            content()
        },
    )
}

@Composable
private fun ErrorBanner(label: String, message: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF451F27)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Red(), fontWeight = FontWeight.Black, fontSize = 11.sp)
        Spacer(Modifier.width(10.dp))
        Text(message, color = TextMain(), fontSize = 12.sp)
    }
}

private fun dbLabel(amplitude: Float): String = if (amplitude <= 0.00001f) "−∞" else "${(20f * kotlin.math.log10(amplitude)).roundToInt()}"

@Preview(name = "Full FX · dark tablet", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun DarkFxTabletPreview() = PerformanceScreenPreviewContent(AppThemeMode.DARK, PerformancePage.FULL_FX)

@Preview(name = "Full FX · light tablet", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun LightFxTabletPreview() = PerformanceScreenPreviewContent(AppThemeMode.LIGHT, PerformancePage.FULL_FX)

@Preview(name = "Sampler · dark tablet", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun DarkSamplerTabletPreview() = PerformanceScreenPreviewContent(AppThemeMode.DARK, PerformancePage.SAMPLER)

@Preview(name = "Sampler · light tablet", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun LightSamplerTabletPreview() = PerformanceScreenPreviewContent(AppThemeMode.LIGHT, PerformancePage.SAMPLER)

@Preview(name = "Sampler · light phone", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun LightSamplerPhonePreview() = PerformanceScreenPreviewContent(AppThemeMode.LIGHT, PerformancePage.SAMPLER)

@Composable
private fun PerformanceScreenPreviewContent(mode: AppThemeMode, page: PerformancePage) {
    PerformanceScreen(
        state = PerformanceState(
            inputs = listOf(DeviceOption(1, "USB · USB Audio CODEC", true)),
            outputs = listOf(DeviceOption(2, "USB · USB Audio CODEC", true)),
            selectedInputId = 1,
            selectedOutputId = 2,
            page = page,
            themeMode = mode,
        ),
        onLiveStart = {},
        onTestStart = {},
        onStop = {},
        onSelectInput = {},
        onSelectOutput = {},
        onEffect = {},
        onWet = {},
        onCutoff = {},
        onDelayBeats = {},
        onBpm = {},
        onBypass = {},
        onPanic = {},
        onSampleGain = {},
        onOutputGain = {},
        onSelectPad = {},
        onTriggerPad = {},
        onReleasePad = {},
        onStopSamples = {},
        onLoadSample = { _, _ -> },
        onClearSample = { _, _ -> },
        onSetPage = {},
        onSetPadLayout = {},
        onSetPadPage = {},
        onSetEditMode = {},
        onSelectBank = {},
        onCreateBank = {},
        onRenameBank = { _, _ -> },
        onDeleteBank = {},
        onSetPadConfig = { _, _, _ -> },
        onDucking = { _, _, _, _ -> },
        onImportBank = {},
        onExportBank = {},
    )
}

