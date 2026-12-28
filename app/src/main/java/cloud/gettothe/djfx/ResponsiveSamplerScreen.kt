package cloud.gettothe.djfx

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cloud.gettothe.djfx.ui.screens.FullFxActions
import cloud.gettothe.djfx.ui.screens.SamplerFxPanel
import kotlin.math.roundToInt

@Composable
internal fun ResponsiveSamplerPage(
    modifier: Modifier,
    state: PerformanceState,
    fxActions: FullFxActions,
    onStartOutput: () -> Unit,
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
    onSetPadConfig: (String, Int, PadInfo) -> Unit,
    onDucking: (Boolean, Float, Float, Float) -> Unit,
    onImportBank: () -> Unit,
    onExportBank: (String) -> Unit,
    transferState: SampleTransferState,
    onOpenTransfer: () -> Unit,
    onApplyScene: (String) -> Unit,
    onStopSamples: () -> Unit,
) {
    var bankMenuExpanded by remember { mutableStateOf(false) }
    val activeBank = state.banks.firstOrNull { it.id == state.activeBankId }
    val selectedPad = state.pads.getOrNull(state.selectedPad)
    val playingIndex = state.padProgress.indexOfFirst { it.isFinite() && it >= 0f }
    val playingPad = state.pads.getOrNull(playingIndex)
    val progress = state.padProgress.getOrNull(playingIndex)?.coerceIn(0f, 1f) ?: 0f
    val currentPad = playingPad ?: selectedPad

    BoxWithConstraints(modifier.testTag("sampler-screen")) {
        val landscape = maxWidth > maxHeight
        val tabletPortrait = !landscape && maxWidth >= 700.dp
        val showFxRail = landscape && maxWidth >= 960.dp && maxHeight >= 430.dp
        val pageCount = (16 + state.padLayout - 1) / state.padLayout
        val visiblePads = state.pads.drop(state.padPage * state.padLayout).take(state.padLayout)
        val columns = if (state.padLayout == 4) 2 else 4
        val rows = (visiblePads.size + columns - 1) / columns
        val gridShare = when {
            landscape && showFxRail -> .48f
            landscape -> .56f
            tabletPortrait -> .79f
            else -> .98f
        }
        val reservedHeight = when {
            landscape -> 126.dp
            tabletPortrait -> 182.dp
            else -> 292.dp
        }
        val cellWidth = ((maxWidth * gridShare) - ((columns - 1).toFloat() * 6.dp)) / columns.toFloat()
        val cellHeight = (maxHeight - reservedHeight).coerceAtLeast(56.dp) / rows.coerceAtLeast(1).toFloat()
        val padHeight = minOf(cellWidth, cellHeight).coerceIn(56.dp, 210.dp)

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (state.scenes.isNotEmpty()) SceneShortcuts(state, onApplyScene)
            when {
                landscape -> {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PadGrid(
                            state = state, pads = visiblePads, columns = columns, padHeight = padHeight,
                            onSelectPad = onSelectPad, onTriggerPad = onTriggerPad, onReleasePad = onReleasePad,
                            editMode = state.editMode, onEditPad = onEditPad,
                            modifier = Modifier.weight(if (showFxRail) 1.02f else 1.1f).fillMaxHeight(),
                        )
                        Column(
                            Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            BankPills(
                                state, activeBank, bankMenuExpanded, { bankMenuExpanded = it },
                                onSelectBank, onCreateBank, onRenameBank, onDeleteBank,
                                onImportBank, onExportBank, transferState, onOpenTransfer,
                            )
                            PadLayoutToolbar(state, pageCount, onSetLayout, onSetPadPage, onSetEditMode) {
                                selectedPad?.let { onEditPad(it.index) }
                            }
                            PadPlaybackModes(state, selectedPad, onSetPadConfig)
                            SamplerOptions(state, selectedPad, onSetPadConfig, onDucking)
                            if (showFxRail) {
                                SamplerFxPanel(state, fxActions, Modifier.weight(1f).fillMaxWidth())
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                tabletPortrait -> {
                    BankPills(
                        state, activeBank, bankMenuExpanded, { bankMenuExpanded = it },
                        onSelectBank, onCreateBank, onRenameBank, onDeleteBank,
                        onImportBank, onExportBank, transferState, onOpenTransfer,
                    )
                    PadLayoutToolbar(state, pageCount, onSetLayout, onSetPadPage, onSetEditMode) {
                        selectedPad?.let { onEditPad(it.index) }
                    }
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PadGrid(
                            state = state, pads = visiblePads, columns = columns, padHeight = padHeight,
                            onSelectPad = onSelectPad, onTriggerPad = onTriggerPad, onReleasePad = onReleasePad,
                            editMode = state.editMode, onEditPad = onEditPad,
                            modifier = Modifier.weight(3.9f).fillMaxHeight(),
                        )
                        Column(
                            Modifier.weight(1.05f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            PadPlaybackModes(state, selectedPad, onSetPadConfig, stacked = true)
                            SamplerOptions(state, selectedPad, onSetPadConfig, onDucking, stacked = true)
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                else -> {
                    BankPills(
                        state, activeBank, bankMenuExpanded, { bankMenuExpanded = it },
                        onSelectBank, onCreateBank, onRenameBank, onDeleteBank,
                        onImportBank, onExportBank, transferState, onOpenTransfer,
                    )
                    PadLayoutToolbar(state, pageCount, onSetLayout, onSetPadPage, onSetEditMode) {
                        selectedPad?.let { onEditPad(it.index) }
                    }
                    PadPlaybackModes(state, selectedPad, onSetPadConfig)
                    SamplerOptions(state, selectedPad, onSetPadConfig, onDucking)
                    PadGrid(
                        state = state, pads = visiblePads, columns = columns, padHeight = padHeight,
                        onSelectPad = onSelectPad, onTriggerPad = onTriggerPad, onReleasePad = onReleasePad,
                        editMode = state.editMode, onEditPad = onEditPad,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }

            SamplePlaybackFooter(
                state = state,
                currentPad = currentPad,
                progress = progress,
                isPlaying = playingPad != null,
                onSampleGain = onSampleGain,
                onStartOutput = onStartOutput,
                onReleasePad = { playingPad?.let { onReleasePad(it.index) } },
                onStopSamples = onStopSamples,
                landscape = landscape,
            )
        }
    }
}

@Composable
private fun SceneShortcuts(state: PerformanceState, onApplyScene: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.scenes.take(3).forEach { scene ->
            val selected = scene.id == state.selectedSceneId
            Button(
                onClick = { onApplyScene(scene.id) },
                modifier = Modifier.height(42.dp).widthIn(min = 88.dp).testTag("sampler-scene-${scene.id}"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ),
            ) { Text(scene.name, maxLines = 1, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun BankPills(
    state: PerformanceState,
    activeBank: SamplerBank?,
    expanded: Boolean,
    onExpanded: (Boolean) -> Unit,
    onSelectBank: (String) -> Unit,
    onCreateBank: () -> Unit,
    onRenameBank: (SamplerBank) -> Unit,
    onDeleteBank: (SamplerBank) -> Unit,
    onImportBank: () -> Unit,
    onExportBank: (String) -> Unit,
    transferState: SampleTransferState,
    onOpenTransfer: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        state.banks.forEach { bank ->
            val selected = bank.id == state.activeBankId
            Button(
                onClick = { onSelectBank(bank.id) },
                modifier = Modifier.height(44.dp).widthIn(min = 70.dp).testTag("bank-${bank.id}"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            ) {
                Text(bank.name, maxLines = 1, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        Box {
            OutlinedButton(
                onClick = { onExpanded(true) },
                modifier = Modifier.size(width = 48.dp, height = 44.dp).testTag("bank-actions"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) { Text("⋯", fontSize = 20.sp) }
            DropdownMenu(expanded = expanded, onDismissRequest = { onExpanded(false) }) {
                DropdownMenuItem(text = { Text("New bank") }, onClick = { onExpanded(false); onCreateBank() })
                DropdownMenuItem(text = { Text("Import bank") }, onClick = { onExpanded(false); onImportBank() })
                DropdownMenuItem(
                    text = { Text(if (transferState.running) "Transfer running" else "Transfer from computer") },
                    onClick = { onExpanded(false); onOpenTransfer() },
                )
                DropdownMenuItem(
                    text = { Text("Export bank") },
                    onClick = { onExpanded(false); activeBank?.let { onExportBank(it.id) } },
                    enabled = activeBank != null,
                )
                DropdownMenuItem(
                    text = { Text("Rename bank") },
                    onClick = { onExpanded(false); activeBank?.let(onRenameBank) },
                    enabled = activeBank != null,
                )
                DropdownMenuItem(
                    text = { Text("Delete bank") },
                    onClick = { onExpanded(false); activeBank?.let(onDeleteBank) },
                    enabled = state.banks.size > 1,
                )
            }
        }
    }
}

@Composable
private fun PadLayoutToolbar(
    state: PerformanceState,
    pageCount: Int,
    onSetLayout: (Int) -> Unit,
    onSetPadPage: (Int) -> Unit,
    onSetEditMode: (Boolean) -> Unit,
    onEditSelected: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("PADS", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        listOf(4, 8, 16).forEach { layout ->
            val selected = state.padLayout == layout
            Button(
                onClick = { onSetLayout(layout) },
                modifier = Modifier.size(width = 52.dp, height = 44.dp).testTag("pad-layout-$layout"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) { Text("$layout", fontWeight = FontWeight.Black) }
        }
        if (pageCount > 1) {
            OutlinedButton(
                onClick = { onSetPadPage(state.padPage - 1) },
                enabled = state.padPage > 0,
                modifier = Modifier.size(width = 44.dp, height = 44.dp).testTag("pad-page-prev"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) { Text("‹", fontSize = 22.sp) }
            Text("${state.padPage + 1}/$pageCount", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            OutlinedButton(
                onClick = { onSetPadPage(state.padPage + 1) },
                enabled = state.padPage < pageCount - 1,
                modifier = Modifier.size(width = 44.dp, height = 44.dp).testTag("pad-page-next"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) { Text("›", fontSize = 22.sp) }
        }
        Button(
            onClick = { onSetEditMode(true) },
            modifier = Modifier.height(44.dp).testTag("edit-mode"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.editMode) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (state.editMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            ),
        ) { Text("EDIT", fontWeight = FontWeight.Black, fontSize = 12.sp) }
        OutlinedButton(
            onClick = { onSetEditMode(false) },
            modifier = Modifier.height(44.dp).testTag("lock-pads"),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (!state.editMode) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
            ),
        ) { Text("LOCK", fontWeight = FontWeight.Black, fontSize = 12.sp) }
        OutlinedButton(
            onClick = onEditSelected,
            enabled = state.editMode,
            modifier = Modifier.height(44.dp).testTag("edit-pad"),
        ) { Text("EDIT SELECTED", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
    }
}

@Composable
private fun PadPlaybackModes(
    state: PerformanceState,
    selectedPad: PadInfo?,
    onSetPadConfig: (String, Int, PadInfo) -> Unit,
    stacked: Boolean = false,
) {
    if (stacked) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaybackModeButton("Eén keer", selectedPad?.playbackMode == PadPlaybackMode.ONE_SHOT, selectedPad != null, Modifier.fillMaxWidth().testTag("sampler-one-shot")) {
                selectedPad?.let { onSetPadConfig(state.activeBankId, it.index, it.copy(playbackMode = PadPlaybackMode.ONE_SHOT)) }
            }
            PlaybackModeButton("Herhalen", selectedPad?.playbackMode == PadPlaybackMode.TOGGLE_LOOP, selectedPad != null, Modifier.fillMaxWidth().testTag("sampler-repeat")) {
                selectedPad?.let { onSetPadConfig(state.activeBankId, it.index, it.copy(playbackMode = PadPlaybackMode.TOGGLE_LOOP)) }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaybackModeButton("Eén keer", selectedPad?.playbackMode == PadPlaybackMode.ONE_SHOT, selectedPad != null, Modifier.weight(1f).testTag("sampler-one-shot")) {
                selectedPad?.let { onSetPadConfig(state.activeBankId, it.index, it.copy(playbackMode = PadPlaybackMode.ONE_SHOT)) }
            }
            PlaybackModeButton("Herhalen", selectedPad?.playbackMode == PadPlaybackMode.TOGGLE_LOOP, selectedPad != null, Modifier.weight(1f).testTag("sampler-repeat")) {
                selectedPad?.let { onSetPadConfig(state.activeBankId, it.index, it.copy(playbackMode = PadPlaybackMode.TOGGLE_LOOP)) }
            }
        }
    }
}

@Composable
private fun PlaybackModeButton(title: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
    ) { Text(title, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1) }
}

@Composable
private fun SamplerOptions(
    state: PerformanceState,
    selectedPad: PadInfo?,
    onSetPadConfig: (String, Int, PadInfo) -> Unit,
    onDucking: (Boolean, Float, Float, Float) -> Unit,
    stacked: Boolean = false,
) {
    if (stacked) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionToggle(
                title = "Muziek zachter",
                checked = state.duckingEnabled,
                tag = "music-duck",
                modifier = Modifier.fillMaxWidth(),
            ) { onDucking(it, state.duckingDepthDb, state.duckingAttackMs, state.duckingReleaseMs) }
            OptionToggle(
                title = "Op de tel",
                checked = selectedPad?.quantize != null && selectedPad.quantize != QuantizeDivision.IMMEDIATE,
                tag = "sampler-quantize",
                modifier = Modifier.fillMaxWidth(),
            ) { checked ->
                selectedPad?.let {
                    val division = if (checked) QuantizeDivision.BEAT else QuantizeDivision.IMMEDIATE
                    onSetPadConfig(state.activeBankId, it.index, it.copy(quantize = division))
                }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionToggle(
                title = "Muziek zachter",
                checked = state.duckingEnabled,
                tag = "music-duck",
                modifier = Modifier.weight(1f),
            ) { onDucking(it, state.duckingDepthDb, state.duckingAttackMs, state.duckingReleaseMs) }
            OptionToggle(
                title = "Op de tel",
                checked = selectedPad?.quantize != null && selectedPad.quantize != QuantizeDivision.IMMEDIATE,
                tag = "sampler-quantize",
                modifier = Modifier.weight(1f),
            ) { checked ->
                selectedPad?.let {
                    val division = if (checked) QuantizeDivision.BEAT else QuantizeDivision.IMMEDIATE
                    onSetPadConfig(state.activeBankId, it.index, it.copy(quantize = division))
                }
            }
        }
    }
}

@Composable
private fun OptionToggle(
    title: String,
    checked: Boolean,
    tag: String,
    modifier: Modifier,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = modifier.height(48.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
        }
    }
}

@Composable
private fun SamplePlaybackFooter(
    state: PerformanceState,
    currentPad: PadInfo?,
    progress: Float,
    isPlaying: Boolean,
    onSampleGain: (Float) -> Unit,
    onStartOutput: () -> Unit,
    onReleasePad: () -> Unit,
    onStopSamples: () -> Unit,
    landscape: Boolean,
) {
    val footerHeight = if (landscape) 104.dp else 136.dp
    Surface(
        modifier = Modifier.fillMaxWidth().height(footerHeight).border(
            1.dp,
            MaterialTheme.colorScheme.outline,
            RoundedCornerShape(20.dp),
        ).testTag("sampler-playback-footer"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(currentPad?.name ?: "Kies een jingle", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Black, fontSize = 16.sp, maxLines = 1)
                    Text(
                        when {
                            state.engineState != EngineState.RUNNING -> "UITGANG GESTOPT"
                            isPlaying -> "SPEELT · ${(progress * 100).roundToInt()}%"
                            currentPad?.loaded == true -> "GEREED"
                            else -> "KIES AUDIO IN BEWERKEN",
                        },
                        color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                if (state.engineState != EngineState.RUNNING) {
                    Button(
                        onClick = onStartOutput,
                        modifier = Modifier.height(48.dp).testTag("sampler-start"),
                        shape = RoundedCornerShape(13.dp),
                    ) { Text("START UITGANG", fontWeight = FontWeight.Black, fontSize = 11.sp, maxLines = 1) }
                }
                OutlinedButton(
                    onClick = onReleasePad,
                    enabled = isPlaying && currentPad?.playbackMode == PadPlaybackMode.HOLD,
                    modifier = Modifier.height(48.dp).testTag("sampler-fade-out"),
                ) { Text("UITFADEN", fontWeight = FontWeight.Bold, fontSize = 10.sp) }
                Button(
                    onClick = onStopSamples,
                    modifier = Modifier.height(48.dp).testTag("stop-all-samples"),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("STOP ALLES", fontWeight = FontWeight.Black, fontSize = 11.sp, maxLines = 1) }
            }
            Box(
                Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = .45f)),
            ) {
                if (isPlaying) {
                    Box(
                        Modifier.fillMaxWidth(progress.coerceIn(.02f, 1f)).height(7.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("SAMPLE LEVEL", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Slider(
                    value = state.sampleGain,
                    onValueChange = onSampleGain,
                    modifier = Modifier.weight(1f).height(38.dp).testTag("sample-level"),
                )
                Text("${(state.sampleGain * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
