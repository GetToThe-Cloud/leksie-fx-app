package cloud.gettothe.djfx.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cloud.gettothe.djfx.EngineState
import cloud.gettothe.djfx.PerformancePage
import cloud.gettothe.djfx.PerformanceState
import cloud.gettothe.djfx.ui.theme.AppThemeMode
import cloud.gettothe.djfx.ui.theme.BeatFluxGreen
import kotlin.math.roundToInt

@Composable
internal fun PerformanceTopBar(
    state: PerformanceState,
    onPage: (PerformancePage) -> Unit,
    onBpm: (Int) -> Unit,
    onTap: (Int) -> Unit,
    onAutoTempo: () -> Unit,
    onScaleTempo: (Float) -> Unit,
    onSettings: () -> Unit,
    onThemeMode: (AppThemeMode) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 1040.dp
        val phone = maxWidth < 640.dp
        SurfaceBar {
            if (!compact) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Brand(Modifier.width(168.dp))
                    PageTabs(state.page, onPage)
                    UsbRouteStatus(state, Modifier.width(145.dp))
                    MeterStrip("IN", state.inputPeak, state.inputRms,
                        state.engineState == EngineState.RUNNING && !state.testMode, Modifier.width(112.dp), "input-meter")
                    MeterStrip("OUT", state.outputPeak, state.outputRms,
                        state.engineState == EngineState.RUNNING, Modifier.width(112.dp), "output-meter")
                    Spacer(Modifier.weight(1f))
                    BpmControl(state, onBpm, onTap, onAutoTempo, onScaleTempo, expanded = true)
                    ActionIcons(state.themeMode, onSettings, onThemeMode)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (phone) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Brand(Modifier.weight(1f))
                            BpmControl(state, onBpm, onTap, onAutoTempo, onScaleTempo, expanded = false)
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PageTabs(state.page, onPage, expanded = true)
                            ActionIcons(state.themeMode, onSettings, onThemeMode)
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Brand(Modifier.weight(1f))
                            BpmControl(state, onBpm, onTap, onAutoTempo, onScaleTempo, expanded = false)
                            ActionIcons(state.themeMode, onSettings, onThemeMode)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PageTabs(state.page, onPage)
                            UsbRouteStatus(state, Modifier.weight(1f))
                            MeterStrip("IN", state.inputPeak, state.inputRms,
                                state.engineState == EngineState.RUNNING && !state.testMode, Modifier.weight(1f), "input-meter")
                            MeterStrip("OUT", state.outputPeak, state.outputRms,
                                state.engineState == EngineState.RUNNING, Modifier.weight(1f), "output-meter")
                        }
                    }
                    if (phone) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            UsbRouteStatus(state, Modifier.weight(1.2f), compact = true)
                            MeterStrip("IN", state.inputPeak, state.inputRms,
                                state.engineState == EngineState.RUNNING && !state.testMode, Modifier.weight(.9f), "input-meter")
                            MeterStrip("OUT", state.outputPeak, state.outputRms,
                                state.engineState == EngineState.RUNNING, Modifier.weight(.9f), "output-meter")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurfaceBar(content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { content() }
    }
}

@Composable
private fun Brand(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(26.dp).semantics { contentDescription = "BeatFlux audio waveform logo" }) {
                val center = size.height / 2f
                val heights = floatArrayOf(.22f, .52f, .82f, .48f, .76f, .38f, .58f)
                heights.forEachIndexed { index, height ->
                    val x = size.width * (index + 0.5f) / heights.size
                    val half = size.height * height * 0.5f
                    drawLine(Color(0xFF07120F), Offset(x, center - half), Offset(x, center + half), strokeWidth = 2.4.dp.toPx())
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("BeatFlux", color = MaterialTheme.colorScheme.onSurface,
                fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp, maxLines = 1)
            Text("PERFORMANCE FX", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.15.sp, maxLines = 1)
        }
    }
}

@Composable
private fun PageTabs(page: PerformancePage, onPage: (PerformancePage) -> Unit, expanded: Boolean = false) {
    Row(
        (if (expanded) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Tab("Effecten", page == PerformancePage.FULL_FX, modifier = if (expanded) Modifier.weight(1f) else Modifier.width(105.dp)) { onPage(PerformancePage.FULL_FX) }
        Tab("Jingles", page == PerformancePage.SAMPLER, modifier = if (expanded) Modifier.weight(1f) else Modifier.width(105.dp)) { onPage(PerformancePage.SAMPLER) }
    }
}

@Composable
private fun Tab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
    }
}

@Composable
private fun UsbRouteStatus(state: PerformanceState, modifier: Modifier = Modifier, compact: Boolean = false) {
    val input = state.inputs.firstOrNull { it.id == state.selectedInputId }
    val output = state.outputs.firstOrNull { it.id == state.selectedOutputId }
    val hasUsb = input?.isUsb == true || output?.isUsb == true
    val bothUsb = input?.isUsb == true && output?.isUsb == true
    val active = state.engineState == EngineState.RUNNING
    val color = when {
        state.engineState == EngineState.ERROR -> MaterialTheme.colorScheme.error
        hasUsb -> BeatFluxGreen
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val title = when {
        bothUsb -> "USB AUDIO"
        input?.isUsb == true -> "USB INPUT"
        output?.isUsb == true -> "USB OUTPUT"
        else -> "AUDIO ROUTE"
    }
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = color, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp, maxLines = 1)
            val detail = when {
                state.engineState == EngineState.ERROR -> "ROUTE STOPPED · RESTART REQUIRED"
                active && state.testMode -> "SAMPLE OUTPUT → ${output?.label ?: "NO OUTPUT"}"
                active -> "${input?.label ?: "NO INPUT"} → ${output?.label ?: "NO OUTPUT"}"
                hasUsb -> "SELECTED · AUDIO STOPPED"
                input != null || output != null -> "${input?.label ?: "NO INPUT"} → ${output?.label ?: "NO OUTPUT"}"
                else -> "NO ROUTE SELECTED"
            }
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = if (compact) 8.sp else 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            state.diagnostics?.let { diagnostics ->
                val rate = if (state.testMode) "OUT ${rateLabel(diagnostics.outputRate)}"
                else "IN ${rateLabel(diagnostics.inputRate)} · OUT ${rateLabel(diagnostics.outputRate)}"
                Text(rate, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

@Composable
private fun MeterStrip(
    label: String,
    peak: Float,
    rms: Float,
    active: Boolean,
    modifier: Modifier,
    tag: String,
) {
    val safePeak = if (active) peak.coerceIn(0f, 1f) else 0f
    val peakText = if (active) "${db(peak)} dB" else "— dB"
    Column(
        modifier.testTag(tag).semantics {
            contentDescription = "$label audio meter"
            stateDescription = if (active) "Peak $peakText, RMS ${db(rms)} dBFS" else "Inactive"
        },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
            Text(peakText, color = if (peak >= .98f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = .7f))) {
            if (safePeak > 0f) {
                Box(Modifier.fillMaxWidth(safePeak).height(8.dp).background(if (safePeak >= .95f) MaterialTheme.colorScheme.error else BeatFluxGreen))
            }
        }
        Text("RMS ${if (active) db(rms) else "—"} dBFS", color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 8.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun BpmControl(
    state: PerformanceState,
    onBpm: (Int) -> Unit,
    onTap: (Int) -> Unit,
    onAutoTempo: () -> Unit,
    onScaleTempo: (Float) -> Unit,
    expanded: Boolean,
) {
    var text by remember { mutableStateOf(state.bpm.toString()) }
    var tapTempo by remember { mutableStateOf(cloud.gettothe.djfx.TapTempo()) }
    LaunchedEffect(state.bpm) { text = state.bpm.toString() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (expanded) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("BPM", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                Text(
                    state.bpm.toString(), color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(38.dp),
                )
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { value ->
                text = value.filter(Char::isDigit).take(3)
                text.toIntOrNull()?.takeIf { it in 40..240 }?.let(onBpm)
            },
            modifier = Modifier.width(if (expanded) 58.dp else 64.dp).height(56.dp).testTag("bpm-field"),
            singleLine = true,
            label = { if (!expanded) Text("BPM", fontSize = 9.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Button(
            onClick = { tapTempo.tap()?.let(onTap) },
            modifier = Modifier.height(56.dp).testTag("tap-tempo"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.primary),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 11.dp),
        ) { Text("Tap", fontWeight = FontWeight.Black, fontSize = 12.sp) }
        if (expanded) {
            OutlinedButton(onClick = onAutoTempo, enabled = state.detectedBpm != null,
                modifier = Modifier.height(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp)) {
                Text(if (state.detectedBpm != null) "AUTO ${state.detectedBpm}" else "AUTO", fontSize = 10.sp)
            }
            OutlinedButton(onClick = { onScaleTempo(.5f) }, modifier = Modifier.size(width = 42.dp, height = 48.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("½", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = { onScaleTempo(2f) }, modifier = Modifier.size(width = 42.dp, height = 48.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("2×", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ActionIcons(
    mode: AppThemeMode,
    onSettings: () -> Unit,
    onThemeMode: (AppThemeMode) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        IconButton(onClick = { onThemeMode(mode.toggled()) }, modifier = Modifier.size(48.dp).testTag("theme-toggle")) {
            Icon(if (mode == AppThemeMode.DARK) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                contentDescription = if (mode == AppThemeMode.DARK) "Switch to light theme" else "Switch to dark theme",
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onSettings, modifier = Modifier.size(48.dp).testTag("open-settings")) {
            Icon(Icons.Filled.Settings, contentDescription = "Open audio settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun db(amplitude: Float): String = if (amplitude <= .00001f) "−∞" else (20f * kotlin.math.log10(amplitude)).roundToInt().toString()

private fun rateLabel(rate: Int): String = if (rate <= 0) "—" else "${rate / 1000f} kHz"
