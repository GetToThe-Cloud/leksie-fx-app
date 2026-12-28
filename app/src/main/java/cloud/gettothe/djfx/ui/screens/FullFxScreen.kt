package cloud.gettothe.djfx.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cloud.gettothe.djfx.BreakFxMode
import cloud.gettothe.djfx.EngineState
import cloud.gettothe.djfx.PerformanceState
import cloud.gettothe.djfx.PadInfo
import cloud.gettothe.djfx.ReleaseFxMode
import cloud.gettothe.djfx.ui.theme.BeatFluxOrange
import cloud.gettothe.djfx.ui.theme.BeatFluxPurple
import kotlin.math.atan2
import kotlin.math.roundToInt

internal data class FullFxActions(
    val effect: (Int) -> Unit,
    val amount: (Float) -> Unit,
    val wet: (Float) -> Unit,
    val feedback: (Float) -> Unit,
    val delayBeats: (Float) -> Unit,
    val cutoff: (Float) -> Unit,
    val outputGain: (Float) -> Unit,
    val setIsolator: (Boolean, Float, Float, Float) -> Unit,
    val setBeatRepeat: (Boolean, Int) -> Unit,
    val armBuildup: (Int) -> Unit,
    val cancelBuildup: () -> Unit,
    val setBreakFx: (BreakFxMode, Float, Int) -> Unit,
    val releaseFx: (ReleaseFxMode) -> Unit,
    val applyPreset: (String) -> Unit,
    val savePreset: (String) -> Unit,
    val updatePreset: (String) -> Unit,
    val deletePreset: (String) -> Unit,
    val selectPad: (Int) -> Unit,
    val triggerPad: (Int) -> Unit,
    val bypass: () -> Unit,
    val stopSamples: () -> Unit,
)

private enum class FxButton(val title: String) {
    FILTER("Filter"), ECHO("Echo"), REVERB("Galm"), NOISE("Ruis"), SPIRAL("Spiraal"), ROLL("Roll"),
}

@Composable
internal fun FullFxScreen(state: PerformanceState, actions: FullFxActions) {
    BoxWithConstraints(Modifier.fillMaxSize().testTag("full-fx-screen")) {
        val wide = maxWidth >= 820.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FxCorePanel(state, actions, Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()))
                    FxPerformancePanel(state, actions, Modifier.weight(1.05f).fillMaxSize().verticalScroll(rememberScrollState()))
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FxCorePanel(state, actions, Modifier.fillMaxWidth())
                    FxPerformancePanel(state, actions, Modifier.fillMaxWidth())
                }
            }
            AdvancedFxPanel(state, actions)
            FxActionBar(state, actions)
            FxSampleFooter(state, actions)
        }
    }
}

@Composable
private fun FxCorePanel(state: PerformanceState, actions: FullFxActions, modifier: Modifier) {
    FxCard("EFFECTEN", "Kies een effect · stel de sterkte af", modifier) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(FxButton.ECHO, FxButton.NOISE, FxButton.SPIRAL, FxButton.REVERB, FxButton.FILTER, FxButton.ROLL)
                    .forEach { button ->
                        val active = selected(button, state)
                        Button(
                            onClick = { choose(button, state, actions) },
                            enabled = button != FxButton.NOISE || state.phaseKnown || state.buildupRunning || state.buildupArmed,
                            modifier = Modifier.fillMaxWidth().height(43.dp).testTag("fx-mode-${button.name.lowercase()}"),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            ),
                        ) { Text(button.title, fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1) }
                    }
            }
            FxAmountFader(value = state.fxAmount, onValue = actions.amount, modifier = Modifier.width(72.dp).height(300.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("TIJD · ${delayLabel(state)}", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
            Slider(
                value = state.delayBeats.coerceIn(.0625f, 2f),
                onValueChange = actions.delayBeats,
                valueRange = .0625f..2f,
                modifier = Modifier.fillMaxWidth().height(42.dp).testTag("fx-time"),
            )
        }
        if (state.effect != 2) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val filterType = if (state.effect == 1) "HIGH-PASS" else "LOW-PASS"
                Text("$filterType · ${state.cutoffHz.roundToInt()} Hz", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = ((state.cutoffHz - 60f) / (12_000f - 60f)).coerceIn(0f, 1f),
                    onValueChange = { actions.cutoff(60f + it * (12_000f - 60f)) },
                    modifier = Modifier.fillMaxWidth().height(42.dp).testTag("fx-cutoff"),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("FEEDBACK · ${(state.feedback * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
            Slider(value = state.feedback, onValueChange = actions.feedback, valueRange = 0f..0.95f,
                modifier = Modifier.fillMaxWidth().height(42.dp).testTag("fx-feedback"))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("WET / DRY · ${(state.wet * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                Slider(value = state.wet, onValueChange = actions.wet, modifier = Modifier.fillMaxWidth().height(42.dp).testTag("fx-wet-dry"))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("FX AAN", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Switch(checked = !state.bypassed, onCheckedChange = { actions.bypass() }, modifier = Modifier.testTag("fx-on-toggle"))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("UITGANG · ${(state.outputGain * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Slider(value = state.outputGain, onValueChange = actions.outputGain,
                modifier = Modifier.fillMaxWidth().height(40.dp).testTag("output-level"))
        }
    }
}

@Composable
private fun FxAmountFader(value: Float, onValue: (Float) -> Unit, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
        Text("OPBOUW", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, fontSize = 12.sp)
        Box(Modifier.width(72.dp).weight(1f), contentAlignment = Alignment.Center) {
            Slider(
                value = value.coerceIn(0f, 1f),
                onValueChange = { onValue(it.coerceIn(0f, 1f)) },
                modifier = Modifier.requiredWidth(216.dp).height(48.dp).graphicsRotateFader()
                    .semantics {
                        contentDescription = "FX amount"
                        progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(value, 0f..1f)
                        setProgress { target -> onValue(target.coerceIn(0f, 1f)); true }
                    }
                    .testTag("fx-amount-dial"),
            )
        }
        Text("${(value * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.Black)
        Text("AFBOUW", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }
}

@Composable
private fun FxPerformancePanel(state: PerformanceState, actions: FullFxActions, modifier: Modifier) {
    FxCard("EQUALIZER + JINGLES", "Drie banden · beat-herhaling · snelle triggers", modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("3-BAND EQ", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Switch(checked = state.isolatorEnabled, onCheckedChange = {
                actions.setIsolator(it, state.lowBandDb, state.midBandDb, state.highBandDb)
            }, modifier = Modifier.testTag("isolator-toggle"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            VerticalEqFader("LOW", "250 Hz", state.lowBandDb, Modifier.weight(1f)) {
                actions.setIsolator(state.isolatorEnabled, it, state.midBandDb, state.highBandDb)
            }
            VerticalEqFader("MID", "250–2.5 kHz", state.midBandDb, Modifier.weight(1f)) {
                actions.setIsolator(state.isolatorEnabled, state.lowBandDb, it, state.highBandDb)
            }
            VerticalEqFader("HIGH", "2.5 kHz+", state.highBandDb, Modifier.weight(1f)) {
                actions.setIsolator(state.isolatorEnabled, state.lowBandDb, state.midBandDb, it)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("BEATVERDELING", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            listOf("1/1", "1/2", "1/4", "1/8", "1/16").forEachIndexed { index, label ->
                val selected = state.beatRepeatEnabled && state.beatRepeatDivision == index
                OutlinedButton(
                    onClick = { actions.setBeatRepeat(true, index) },
                    modifier = Modifier.weight(1f).height(46.dp).testTag("beat-division-$index"),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp),
                ) { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }
        QuickSamplePads(state.pads.take(4), state, actions)
    }
}

@Composable
private fun VerticalEqFader(
    label: String,
    frequency: String,
    value: Float,
    modifier: Modifier,
    height: androidx.compose.ui.unit.Dp = 142.dp,
    onValue: (Float) -> Unit,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Black, fontSize = 12.sp)
        Text(frequency, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, maxLines = 1)
        Box(Modifier.width(66.dp).height(height), contentAlignment = Alignment.Center) {
            Slider(
                value = value.coerceIn(-12f, 6f),
                onValueChange = { onValue(it.coerceIn(-12f, 6f)) },
                valueRange = -12f..6f,
                modifier = Modifier.requiredWidth(height).height(48.dp).graphicsRotateFader(),
            )
        }
        Text("${value.roundToInt()} dB", color = MaterialTheme.colorScheme.primary,
            fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}
private fun Modifier.graphicsRotateFader() = graphicsLayer { rotationZ = -90f }

@Composable
private fun QuickSamplePads(pads: List<PadInfo>, state: PerformanceState, actions: FullFxActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pads.forEachIndexed { index, pad ->
            val color = Color(pad.colorArgb)
            val playable = state.engineState == EngineState.RUNNING && pad.loaded && !pad.loading && !state.editMode
            Surface(
                modifier = Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(12.dp))
                    .border(1.dp, color.copy(alpha = .8f), RoundedCornerShape(12.dp))
                    .clickable(enabled = playable) { actions.selectPad(pad.index); actions.triggerPad(pad.index) }
                    .testTag("quick-pad-${index + 1}"),
                color = color.copy(alpha = if (pad.loaded) .26f else .10f), shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("${pad.index + 1}".padStart(2, '0'), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
                    Text(pad.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun SamplerFxPanel(state: PerformanceState, actions: FullFxActions, modifier: Modifier = Modifier) {
    FxPerformancePanel(state, actions, modifier.verticalScroll(rememberScrollState()))
}

@Composable
private fun AdvancedFxPanel(state: PerformanceState, actions: FullFxActions) {
    var expanded by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    var saveDialog by remember { mutableStateOf(false) }
    var breakMenu by remember { mutableStateOf(false) }
    var presetMenu by remember { mutableStateOf(false) }
    var selectedPreset by remember(state.selectedComboPresetId) { mutableStateOf(state.selectedComboPresetId) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
    ) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.testTag("advanced-fx-toggle").padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("ADVANCED PERFORMANCE FX", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Button(
                onClick = actions.stopSamples,
                modifier = Modifier.height(42.dp).testTag("stop-all-samples"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                shape = RoundedCornerShape(10.dp),
            ) { Text("STOP ALL", fontSize = 10.sp, fontWeight = FontWeight.Black) }
            Spacer(Modifier.width(10.dp))
            Text(if (expanded) "HIDE －" else "SHOW ＋", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("BREAK MODE", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    Box {
                        OutlinedButton(onClick = { breakMenu = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text(state.breakMode.title.uppercase(), color = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(expanded = breakMenu, onDismissRequest = { breakMenu = false }) {
                            BreakFxMode.entries.forEach { mode -> DropdownMenuItem(
                                text = { Text(mode.title) }, onClick = { breakMenu = false; actions.setBreakFx(mode, state.breakAmount, state.breakDivision) },
                            ) }
                        }
                    }
                    Text("BREAK AMOUNT · ${(state.breakAmount * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    Slider(state.breakAmount, { actions.setBreakFx(state.breakMode, it, state.breakDivision) }, modifier = Modifier.height(40.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("1/2", "1/4", "1/8").forEachIndexed { index, label ->
                            val selected = state.breakDivision == index
                            OutlinedButton(onClick = { actions.setBreakFx(state.breakMode, state.breakAmount, index) },
                                modifier = Modifier.weight(1f).height(42.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)) {
                                Text(label, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(1, 2, 4, 8).forEach { bars ->
                            OutlinedButton(onClick = { actions.armBuildup(bars) }, enabled = state.phaseKnown && !state.buildupArmed && !state.buildupRunning,
                                modifier = Modifier.weight(1f).height(42.dp)) { Text("$bars BAR", fontSize = 9.sp) }
                        }
                        if (state.buildupArmed || state.buildupRunning) {
                            OutlinedButton(onClick = actions.cancelBuildup, modifier = Modifier.height(42.dp)) { Text("CANCEL") }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("COMBO PRESETS", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            OutlinedButton(onClick = { presetMenu = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                Text(state.comboPresets.firstOrNull { it.id == selectedPreset }?.name ?: "SELECT PRESET", maxLines = 1)
                            }
                            DropdownMenu(expanded = presetMenu, onDismissRequest = { presetMenu = false }) {
                                state.comboPresets.forEach { preset -> DropdownMenuItem(text = { Text(preset.name) }, onClick = {
                                    selectedPreset = preset.id; presetMenu = false; actions.applyPreset(preset.id)
                                }) }
                            }
                        }
                        OutlinedButton(onClick = { selectedPreset?.let(actions.updatePreset) }, enabled = selectedPreset != null,
                            modifier = Modifier.height(48.dp).testTag("combo-update")) { Text("UPDATE") }
                        OutlinedButton(onClick = { selectedPreset?.let(actions.deletePreset) }, enabled = selectedPreset != null,
                            modifier = Modifier.height(48.dp).testTag("combo-delete")) { Text("DELETE") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { presetName = ""; saveDialog = true }, modifier = Modifier.weight(1f).height(48.dp).testTag("combo-save")) { Text("SAVE CURRENT COMBO") }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (state.phaseKnown) "PHASE ${(state.beatPhase * 100).roundToInt()}%" else "PHASE UNKNOWN",
                                color = if (state.phaseKnown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                            BeatPhaseTiny(state.beatPhase, state.phaseKnown)
                        }
                    }
                }
            }
        }
    }
    if (saveDialog) AlertDialog(
        onDismissRequest = { saveDialog = false },
        title = { Text("Save combo preset") },
        text = { OutlinedTextField(presetName, { presetName = it.take(24) }, label = { Text("Preset name") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { actions.savePreset(presetName); saveDialog = false }) { Text("SAVE") } },
        dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("CANCEL") } },
    )
}

@Composable
private fun FxActionBar(state: PerformanceState, actions: FullFxActions) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val landscape = maxWidth > maxHeight
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(.9f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Button(
                    onClick = {
                        actions.effect(0)
                        actions.setBreakFx(BreakFxMode.OFF, state.breakAmount, state.breakDivision)
                        actions.setBeatRepeat(false, state.beatRepeatDivision)
                        actions.cancelBuildup()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fx-echo-off"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .16f),
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) { Text("Echo uit", fontWeight = FontWeight.Black, fontSize = 13.sp) }
                ReleaseAction("Plaat remt", state, ReleaseFxMode.VINYL_BRAKE, actions, true,
                    BeatFluxOrange, Modifier.fillMaxWidth())
                ReleaseAction("Terugspin", state, ReleaseFxMode.BACKSPIN, actions, true,
                    BeatFluxPurple, Modifier.fillMaxWidth())
                BypassButton(state, actions, Modifier.fillMaxWidth())
            }
            Button(
                onClick = { actions.releaseFx(ReleaseFxMode.ECHO_OUT) },
                enabled = state.engineState == EngineState.RUNNING && !state.testMode && !state.bypassed &&
                    (state.effect == 2 || state.breakMode == BreakFxMode.ECHO || state.breakMode == BreakFxMode.REVERB),
                modifier = Modifier.weight(2.4f).height(if (landscape) 172.dp else 172.dp).testTag("release-echo_out"),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .18f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) { Text("Loslaten", fontWeight = FontWeight.Black, fontSize = 28.sp) }
        }
    }
}

@Composable
private fun FxSampleFooter(state: PerformanceState, actions: FullFxActions) {
    val playingIndex = state.padProgress.indexOfFirst { it.isFinite() && it >= 0f }
    val playingPad = state.pads.getOrNull(playingIndex)
    val progress = state.padProgress.getOrNull(playingIndex)?.coerceIn(0f, 1f) ?: 0f
    Surface(
        modifier = Modifier.fillMaxWidth().height(76.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .testTag("fx-sample-playback"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.widthIn(min = 70.dp, max = 170.dp)) {
                Text(playingPad?.name ?: "Geen jingle actief", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1)
                Text(
                    if (playingPad != null) "SPEELT · ${(progress * 100).roundToInt()}%" else "SAMPLEPLAYER",
                    color = if (playingPad != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
            Box(
                Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = .55f)),
            ) {
                if (playingPad != null) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(.02f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
            }
            Text(if (playingPad != null) "${(progress * 100).roundToInt()}%" else "—", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Button(
                onClick = actions.stopSamples,
                modifier = Modifier.height(48.dp).testTag("stop-all-samples"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text("STOP", fontWeight = FontWeight.Black, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun BypassButton(state: PerformanceState, actions: FullFxActions, modifier: Modifier) {
    Button(onClick = actions.bypass, modifier = modifier.height(58.dp).testTag("fx-bypass"),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError), shape = RoundedCornerShape(14.dp)) {
        Text(if (state.bypassed) "FX BYPASSED" else "BYPASS", fontWeight = FontWeight.Black, fontSize = 12.sp)
    }
}

@Composable
private fun ReleaseAction(
    title: String,
    state: PerformanceState,
    mode: ReleaseFxMode,
    actions: FullFxActions,
    enabled: Boolean,
    color: Color,
    modifier: Modifier,
) {
    OutlinedButton(
        onClick = { actions.releaseFx(mode) },
        enabled = enabled && state.engineState == EngineState.RUNNING && !state.testMode && !state.bypassed,
        modifier = modifier.height(58.dp).testTag("release-${mode.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(title, fontWeight = FontWeight.Black, fontSize = 11.sp) }
}

@Composable
private fun FxAmountDial(value: Float, onValue: (Float) -> Unit, modifier: Modifier) {
    val currentValue by rememberUpdatedState(value)
    val currentOnValue by rememberUpdatedState(onValue)
    Box(
        modifier.pointerInput(Unit) {
            detectDragGestures(
                onDrag = { change, drag ->
                    change.consume()
                    currentOnValue((currentValue - drag.y / size.height * 1.7f).coerceIn(0f, 1f))
                },
            )
        }.semantics {
            contentDescription = "FX amount dial"
            progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(value, 0f..1f)
            setProgress { target -> onValue(target.coerceIn(0f, 1f)); true }
        }.testTag("fx-amount-dial"),
        contentAlignment = Alignment.Center,
    ) {
        val primary = MaterialTheme.colorScheme.primary
        val outline = MaterialTheme.colorScheme.outline
        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
            drawArc(outline, 135f, 270f, false, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
            drawArc(primary, 135f, 270f * value.coerceIn(0f, 1f), false,
                style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
            val angle = Math.toRadians((135f + 270f * value.coerceIn(0f, 1f)).toDouble())
            val radius = size.minDimension * .39f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(primary, radius = 4.dp.toPx(),
                center = Offset(center.x + kotlin.math.cos(angle).toFloat() * radius, center.y + kotlin.math.sin(angle).toFloat() * radius))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("FX AMOUNT", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Black)
            Text("${(value * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurface,
                fontSize = 26.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun FxCard(title: String, subtitle: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        content()
    }
}

@Composable
private fun BeatPhaseTiny(phase: Float, known: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .4f)
    Canvas(Modifier.width(112.dp).height(18.dp).testTag("beat-phase-visualizer").semantics {
        contentDescription = if (known) "Beat phase ${(phase * 100).roundToInt()} percent" else "Beat phase unknown"
    }) {
        val current = if (known) (phase.coerceIn(0f, .999f) * 16).toInt() else -1
        repeat(16) { i ->
            val x = size.width * (i + .5f) / 16f
            val height = if (i == current) size.height else size.height * .38f
            drawLine(if (i == current) primary else muted,
                Offset(x, (size.height - height) / 2), Offset(x, (size.height + height) / 2), strokeWidth = 2.dp.toPx())
        }
    }
}

private fun selected(button: FxButton, state: PerformanceState) = when (button) {
    FxButton.FILTER -> state.effect != 2 && state.breakMode == BreakFxMode.OFF
    FxButton.ECHO -> state.effect == 2 && (state.breakMode == BreakFxMode.ECHO || state.breakMode == BreakFxMode.OFF)
    FxButton.REVERB -> state.breakMode == BreakFxMode.REVERB
    FxButton.NOISE -> state.buildupArmed || state.buildupRunning
    FxButton.SPIRAL -> state.breakMode == BreakFxMode.REVERSE_ROLL
    FxButton.ROLL -> state.beatRepeatEnabled
}

private fun choose(button: FxButton, state: PerformanceState, actions: FullFxActions) {
    when (button) {
        FxButton.FILTER -> {
            actions.effect(if (state.effect == 0) 1 else 0)
            actions.setBreakFx(BreakFxMode.OFF, state.breakAmount, state.breakDivision)
            actions.setBeatRepeat(false, state.beatRepeatDivision)
            actions.cancelBuildup()
        }
        FxButton.ECHO -> {
            if (selected(button, state)) {
                actions.effect(0)
                actions.setBreakFx(BreakFxMode.OFF, state.breakAmount, state.breakDivision)
            } else {
                actions.effect(2)
                actions.setBreakFx(BreakFxMode.ECHO, state.fxAmount, state.breakDivision)
            }
            actions.setBeatRepeat(false, state.beatRepeatDivision)
            actions.cancelBuildup()
        }
        FxButton.REVERB -> {
            actions.effect(0)
            actions.setBreakFx(if (selected(button, state)) BreakFxMode.OFF else BreakFxMode.REVERB,
                state.fxAmount, state.breakDivision)
            actions.setBeatRepeat(false, state.beatRepeatDivision)
            actions.cancelBuildup()
        }
        FxButton.NOISE -> if (state.buildupArmed || state.buildupRunning) actions.cancelBuildup() else {
            actions.effect(0)
            actions.setBreakFx(BreakFxMode.OFF, state.fxAmount, state.breakDivision)
            actions.setBeatRepeat(false, state.beatRepeatDivision)
            actions.armBuildup(1)
        }
        FxButton.SPIRAL -> {
            actions.effect(0)
            actions.setBeatRepeat(false, state.beatRepeatDivision)
            actions.cancelBuildup()
            actions.setBreakFx(if (selected(button, state)) BreakFxMode.OFF else BreakFxMode.REVERSE_ROLL,
                state.fxAmount, state.breakDivision)
        }
        FxButton.ROLL -> {
            actions.effect(0)
            actions.setBreakFx(BreakFxMode.OFF, state.fxAmount, state.breakDivision)
            actions.cancelBuildup()
            actions.setBeatRepeat(!state.beatRepeatEnabled, state.beatRepeatDivision)
        }
    }
}

private fun delayLabel(state: PerformanceState): String {
    val milliseconds = (60_000f / state.bpm.coerceAtLeast(40)) * state.delayBeats
    return "${milliseconds.roundToInt()} ms"
}
