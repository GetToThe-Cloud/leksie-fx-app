package cloud.gettothe.djfx

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val Ink = Color(0xFF090D11)
private val Panel = Color(0xFF151B22)
private val PanelRaised = Color(0xFF1D2630)
private val TextMain = Color(0xFFF0F4F7)
private val TextMuted = Color(0xFF9DABB7)
private val Teal = Color(0xFF43D6C5)
private val Amber = Color(0xFFFFC45B)
private val Red = Color(0xFFFF5F6D)

@Composable
internal fun PerformanceScreen(
    state: PerformanceState,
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
    onStopSamples: () -> Unit,
    onLoadSample: (Int) -> Unit,
) {
    MaterialTheme {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Ink).testTag("performance-screen"),
        ) {
            val wide = maxWidth >= 900.dp
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Header(state = state, onBpm = onBpm, onTap = { onBpm(it) })
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (wide) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                RoutePanel(state, onSelectInput, onSelectOutput, onLiveStart, onTestStart, onStop)
                                FxPanel(state, onEffect, onWet, onCutoff, onDelayBeats, onOutputGain)
                            }
                            SamplerPanel(
                                modifier = Modifier.weight(1.25f),
                                state = state,
                                onSampleGain = onSampleGain,
                                onSelectPad = onSelectPad,
                                onTriggerPad = onTriggerPad,
                                onLoadSample = onLoadSample,
                            )
                        }
                    } else {
                        RoutePanel(state, onSelectInput, onSelectOutput, onLiveStart, onTestStart, onStop)
                        FxPanel(state, onEffect, onWet, onCutoff, onDelayBeats, onOutputGain)
                        SamplerPanel(
                            modifier = Modifier.fillMaxWidth(),
                            state = state,
                            onSampleGain = onSampleGain,
                            onSelectPad = onSelectPad,
                            onTriggerPad = onTriggerPad,
                            onLoadSample = onLoadSample,
                        )
                    }
                    state.error?.let { ErrorBanner(it) }
                    Text(
                        "Local audio only · 48 kHz stereo · Output starts at −12 dB · no hardware latency measured",
                        color = TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    )
                }
                SafetyBar(state, onBypass, onPanic, onStopSamples)
            }
        }
    }
}

@Composable
private fun Header(state: PerformanceState, onBpm: (Int) -> Unit, onTap: (Int) -> Unit) {
    var bpmText by remember { mutableStateOf(state.bpm.toString()) }
    var tapTempo by remember { mutableStateOf(TapTempo()) }
    LaunchedEffect(state.bpm) { bpmText = state.bpm.toString() }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("DJ PERFORMANCE FX", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text("LIVE PERFORMANCE · LOCAL AUDIO", color = TextMuted, fontSize = 11.sp, letterSpacing = 1.5.sp)
            val input = state.inputs.firstOrNull { it.id == state.selectedInputId }?.label ?: "NO INPUT"
            val output = state.outputs.firstOrNull { it.id == state.selectedOutputId }?.label ?: "NO OUTPUT"
            Text("$input  →  $output", color = TextMain, fontSize = 10.sp, maxLines = 1)
        }
        StatusChip(state.engineState, state.testMode)
        MeterBlock("INPUT", state.inputPeak, state.inputRms, state.engineState == EngineState.RUNNING && !state.testMode)
        MeterBlock("OUTPUT", state.outputPeak, state.outputRms, state.engineState == EngineState.RUNNING)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("BPM · MANUAL", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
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
                    textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontWeight = FontWeight.Bold, fontSize = 18.sp),
                )
                Button(
                    onClick = { tapTempo.tap()?.let(onTap) },
                    modifier = Modifier.height(48.dp).testTag("tap-tempo"),
                    colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Amber),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                ) { Text("TAP", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun StatusChip(engineState: EngineState, testMode: Boolean) {
    val active = engineState == EngineState.RUNNING
    val color = when (engineState) {
        EngineState.RUNNING -> Teal
        EngineState.STARTING -> Amber
        EngineState.ERROR -> Red
        EngineState.STOPPED -> TextMuted
    }
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(PanelRaised).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (active) "ENGINE RUNNING" else engineState.name, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (active) Text(if (testMode) "TEST · NO INPUT" else "USB ROUTE", color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun MeterBlock(label: String, peak: Float, rms: Float, active: Boolean) {
    Column(Modifier.width(110.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
            Text(
                if (!active) "—" else if (peak >= 0.98f) "CLIP ${dbLabel(peak)}" else "PK ${dbLabel(peak)}",
                color = if (peak >= 0.98f) Red else TextMain,
                fontSize = 10.sp,
            )
        }
        MeterBar(peak, active)
        Text(if (active) "RMS ${dbLabel(rms)} dBFS" else "RMS —", color = TextMuted, fontSize = 9.sp)
    }
}

@Composable
private fun MeterBar(level: Float, active: Boolean) {
    val safe = if (active) level.coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF303943))) {
        if (safe > 0f) {
            Box(
                Modifier.fillMaxWidth(safe).fillMaxHeight().background(if (safe >= 0.95f) Red else Teal),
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
            DevicePicker("INPUT", state.inputs, state.selectedInputId, onSelectInput, Modifier.weight(1f))
            DevicePicker("OUTPUT", state.outputs, state.selectedOutputId, onSelectOutput, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onLiveStart,
                enabled = state.engineState != EngineState.STARTING && state.engineState != EngineState.RUNNING,
                modifier = Modifier.weight(1f).height(48.dp).testTag("start-live"),
                colors = ButtonDefaults.buttonColors(containerColor = Teal, contentColor = Ink),
            ) { Text("START LIVE USB", fontWeight = FontWeight.Black) }
            OutlinedButton(
                onClick = onTestStart,
                enabled = state.engineState != EngineState.STARTING && state.engineState != EngineState.RUNNING,
                modifier = Modifier.weight(1f).height(48.dp).testTag("start-test"),
            ) { Text("SAMPLER TEST", color = TextMain, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onStop,
                enabled = state.engineState == EngineState.RUNNING || state.engineState == EngineState.STARTING,
                modifier = Modifier.height(48.dp),
            ) { Text("STOP", color = Red, fontWeight = FontWeight.Bold) }
        }
        val diagnostics = state.diagnostics
        if (diagnostics != null) {
            val input = if (state.testMode) "No live input" else "IN ${diagnostics.inputRate} Hz · ${diagnostics.inputChannels} ch · buffer ${diagnostics.inputBuffer}f"
            Text(
                "$input   /   OUT ${diagnostics.outputRate} Hz · ${diagnostics.outputChannels} ch · buffer ${diagnostics.outputBuffer}f · burst ${diagnostics.outputBurst}f · API ${diagnostics.audioApi} · ring drop ${diagnostics.ringOverflowFrames}f / underflow ${diagnostics.ringUnderflowFrames}f",
                color = TextMuted,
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
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = choices.firstOrNull { it.id == selectedId }
    Column(modifier) {
        Text(label, color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().height(46.dp)) {
                Text(selected?.label ?: "NO DEVICE", color = if (selected == null) Red else TextMain, fontSize = 12.sp, maxLines = 1)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                choices.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label, color = TextMain) },
                        onClick = { expanded = false; onSelected(option.id) },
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
                Text("ECHO DIVISION", color = TextMuted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                DivisionButton("1/2", state.delayBeats == 0.5f, { onDelayBeats(0.5f) })
                DivisionButton("1/4", state.delayBeats == 0.25f, { onDelayBeats(0.25f) })
                DivisionButton("1/8", state.delayBeats == 0.125f, { onDelayBeats(0.125f) })
            }
            Text("Delay: ${((60_000f / state.bpm) * state.delayBeats).roundToInt()} ms · manual BPM", color = TextMuted, fontSize = 11.sp)
        }
        LabeledSlider("OUTPUT LEVEL", state.outputGain, "${(state.outputGain * 100).roundToInt()}%", onOutputGain, Modifier.fillMaxWidth())
        Text("Limiter ceiling: −0.01 dBFS · no hardware fail-through", color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun EffectButton(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) PanelRaised else Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Amber else Color(0xFF44515E)),
    ) { Text(label, color = if (selected) Amber else TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun DivisionButton(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.height(40.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) PanelRaised else Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Amber else Color(0xFF44515E)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
    ) { Text(label, color = if (selected) Amber else TextMain, fontWeight = FontWeight.Bold) }
}

@Composable
private fun LabeledSlider(label: String, value: Float, valueLabel: String, onValue: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
            Text(valueLabel, color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
    onLoadSample: (Int) -> Unit,
) {
    PanelCard("16-PAD SAMPLER", "One-shot · immediate trigger · 8-voice polyphony", modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LabeledSlider("SAMPLE MASTER", state.sampleGain, "${(state.sampleGain * 100).roundToInt()}%", onSampleGain, Modifier.weight(1f))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(360.dp).testTag("pad-grid"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            userScrollEnabled = false,
        ) {
            items(state.pads, key = { it.index }) { pad ->
                PadButton(
                    pad = pad,
                    selected = state.selectedPad == pad.index,
                    canTrigger = state.engineState == EngineState.RUNNING && pad.loaded && !pad.loading,
                    onClick = {
                        onSelectPad(pad.index)
                        if (state.engineState == EngineState.RUNNING && pad.loaded && !pad.loading) onTriggerPad(pad.index)
                    },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            val selected = state.pads.getOrNull(state.selectedPad)
            Text("SELECTED ${selected?.name ?: "PAD"}", color = TextMuted, fontSize = 10.sp, maxLines = 1)
            OutlinedButton(
                onClick = { onLoadSample(state.selectedPad) },
                modifier = Modifier.height(42.dp).testTag("load-sample"),
            ) { Text(if (selected?.loaded == true) "REPLACE AUDIO" else "LOAD AUDIO", color = Teal, fontWeight = FontWeight.Bold) }
        }
        Text("Local WAV / MP3 · mono or stereo · maximum 10 seconds per pad", color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun PadButton(pad: PadInfo, selected: Boolean, canTrigger: Boolean, onClick: () -> Unit) {
    val edge = when {
        selected -> Amber
        pad.loaded -> Teal
        else -> Color(0xFF34414D)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().height(78.dp).border(1.dp, edge, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .semantics {
                contentDescription = "Pad ${pad.index + 1}"
                stateDescription = when {
                    pad.loading -> "Loading audio"
                    pad.loaded && canTrigger -> "Loaded and ready to play"
                    pad.loaded -> "Loaded; select an output route to play"
                    else -> "Empty; selected for audio assignment"
                }
            }
            .testTag("pad-${pad.index + 1}"),
        color = if (selected) Color(0xFF29303A) else PanelRaised,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${pad.index + 1}".padStart(2, '0'), color = if (selected) Amber else TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Black)
                Text(
                    when { pad.loading -> "LOADING"; pad.loaded -> "READY"; else -> "EMPTY" },
                    color = if (pad.loaded) Teal else TextMuted,
                    fontSize = 9.sp,
                )
            }
            Text(pad.name, color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun SafetyBar(state: PerformanceState, onBypass: () -> Unit, onPanic: () -> Unit, onStopSamples: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onBypass,
            modifier = Modifier.weight(1f).height(54.dp).testTag("fx-bypass"),
            colors = ButtonDefaults.buttonColors(containerColor = if (state.bypassed) Amber else PanelRaised, contentColor = if (state.bypassed) Ink else TextMain),
        ) { Text(if (state.bypassed) "FX BYPASSED · DRY + SAMPLES" else "FX ACTIVE", fontWeight = FontWeight.Black) }
        Button(
            onClick = onStopSamples,
            modifier = Modifier.weight(1.1f).height(54.dp).testTag("stop-all-samples"),
            colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Ink),
        ) { Text("STOP ALL SAMPLES", fontWeight = FontWeight.Black) }
        Button(
            onClick = onPanic,
            modifier = Modifier.weight(0.85f).height(54.dp).testTag("panic-mute"),
            colors = ButtonDefaults.buttonColors(containerColor = if (state.panicMuted) Red else Color(0xFF451F27), contentColor = TextMain),
        ) { Text(if (state.panicMuted) "UNMUTE OUTPUT" else "PANIC MUTE", fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun PanelCard(title: String, subtitle: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = {
            Text(title, color = TextMain, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.2.sp)
            Text(subtitle, color = TextMuted, fontSize = 10.sp)
            content()
        },
    )
}

@Composable
private fun ErrorBanner(message: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF451F27)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("AUDIO ROUTE", color = Red, fontWeight = FontWeight.Black, fontSize = 11.sp)
        Spacer(Modifier.width(10.dp))
        Text(message, color = TextMain, fontSize = 12.sp)
    }
}

private fun dbLabel(amplitude: Float): String = if (amplitude <= 0.00001f) "−∞" else "${(20f * kotlin.math.log10(amplitude)).roundToInt()}"

@Preview(widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun PerformanceScreenPreview() {
    PerformanceScreen(
        state = PerformanceState(
            inputs = listOf(DeviceOption(1, "USB · USB Audio CODEC", true)),
            outputs = listOf(DeviceOption(2, "USB · USB Audio CODEC", true)),
            selectedInputId = 1,
            selectedOutputId = 2,
            pads = (0 until 16).map { PadInfo(it, if (it < 4) listOf("FIREWORK", "HORN", "BUILD", "DROP")[it] else "PAD %02d".format(it + 1), it < 4) },
        ),
        onLiveStart = {}, onTestStart = {}, onStop = {}, onSelectInput = {}, onSelectOutput = {},
        onEffect = {}, onWet = {}, onCutoff = {}, onDelayBeats = {}, onBpm = {}, onBypass = {}, onPanic = {},
        onSampleGain = {}, onOutputGain = {}, onSelectPad = {}, onTriggerPad = {}, onStopSamples = {}, onLoadSample = {},
    )
}
