package cloud.gettothe.djfx

import cloud.gettothe.djfx.ui.theme.AppThemeMode
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat

internal val sampleAudioPickerMimeTypes = arrayOf("*/*")

class MainActivity : ComponentActivity() {
    private lateinit var audioController: AudioController
    private lateinit var sampleTransferServer: LocalSampleTransferServer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audioController = AudioController(this)
        sampleTransferServer = LocalSampleTransferServer(this)
        setContent {
            val state by audioController.state.collectAsState()
            val transferState by sampleTransferServer.state.collectAsState()
            androidx.compose.runtime.SideEffect {
                val light = state.themeMode == AppThemeMode.LIGHT
                window.statusBarColor = AndroidColor.parseColor(if (light) "#F8FAFC" else "#0F1115")
                window.navigationBarColor = AndroidColor.parseColor(if (light) "#F8FAFC" else "#0F1115")
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            var sampleTarget by remember { mutableIntStateOf(state.selectedPad) }
            var sampleTargetBankId by remember { mutableStateOf(state.activeBankId) }
            var exportBankId by remember { mutableStateOf(state.activeBankId) }
            var confirmReplace by remember { mutableStateOf(false) }
            val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) audioController.importSample(sampleTargetBankId, sampleTarget, uri)
            }
            val bankImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) audioController.importBank(uri)
            }
            val bankExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BankArchive.MIME_TYPE)) { uri ->
                if (uri != null) audioController.exportBank(exportBankId, uri)
            }
            val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) audioController.startLive()
                else audioController.permissionDenied()
            }

            if (confirmReplace) {
                AlertDialog(
                    onDismissRequest = { confirmReplace = false },
                    title = { Text("Replace pad audio?") },
                    text = { Text("The current file assigned to this pad will be replaced.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmReplace = false
                            audioPicker.launch(sampleAudioPickerMimeTypes)
                        }) { Text("CHOOSE FILE") }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmReplace = false }) { Text("CANCEL") }
                    },
                )
            }

            DisposableEffect(state.engineState) {
                if (state.engineState == EngineState.RUNNING) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }

            PerformanceScreen(
                state = state,
                transferState = transferState,
                onStartTransfer = sampleTransferServer::start,
                onStopTransfer = sampleTransferServer::stop,
                onLiveStart = {
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        audioController.startLive()
                    } else {
                        permissionRequest.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onTestStart = audioController::startTestMode,
                onStop = audioController::stop,
                onSelectInput = audioController::selectInput,
                onSelectOutput = audioController::selectOutput,
                onEffect = audioController::setEffect,
                onWet = audioController::setWet,
                onFxAmount = audioController::setFxAmount,
                onFeedback = audioController::setFeedback,
                onCutoff = audioController::setCutoff,
                onDelayBeats = audioController::setDelayBeats,
                onBpm = audioController::setBpm,
                onTapBpm = audioController::tapTempo,
                onAutoTempo = audioController::useDetectedTempo,
                onScaleTempo = audioController::scaleTempo,
                onSetIsolator = audioController::setIsolator,
                onSetBeatRepeat = audioController::setBeatRepeat,
                onArmBuildup = audioController::armBuildup,
                onCancelBuildup = audioController::cancelBuildup,
                onSliceSamples = audioController::sliceSample,
                onSetBreakFx = audioController::setBreakFx,
                onReleaseFx = audioController::triggerRelease,
                onApplyComboPreset = audioController::applyComboPreset,
                onSaveComboPreset = audioController::saveComboPreset,
                onUpdateComboPreset = audioController::updateComboPreset,
                onDeleteComboPreset = audioController::deleteComboPreset,
                onSaveScene = audioController::saveScene,
                onApplyScene = audioController::applyScene,
                onDeleteScene = audioController::deleteScene,
                onSaveRouteProfile = audioController::saveRouteProfile,
                onApplyRouteProfile = audioController::applyRouteProfile,
                onDeleteRouteProfile = audioController::deleteRouteProfile,
                onBypass = audioController::toggleBypass,
                onPanic = audioController::togglePanicMute,
                onSampleGain = audioController::setSampleGain,
                onOutputGain = audioController::setOutputGain,
                onSelectPad = audioController::selectPad,
                onTriggerPad = audioController::triggerPad,
                onReleasePad = audioController::releasePad,
                onStopSamples = audioController::stopAllSamples,
                onLoadSample = { bankId, index ->
                    sampleTargetBankId = bankId
                    sampleTarget = index
                    val pad = state.banks.firstOrNull { it.id == bankId }?.pads?.getOrNull(index)
                    if (pad?.sourceUri != null) confirmReplace = true
                    else audioPicker.launch(sampleAudioPickerMimeTypes)
                },
                onClearSample = audioController::clearPad,
                onSetPage = audioController::selectPage,
                onThemeMode = audioController::setThemeMode,
                onSetPadLayout = audioController::setPadLayout,
                onSetPadPage = audioController::setPadPage,
                onSetEditMode = audioController::setEditMode,
                onSelectBank = audioController::selectBank,
                onCreateBank = audioController::createBank,
                onRenameBank = audioController::renameBank,
                onDeleteBank = audioController::deleteBank,
                onSetPadConfig = audioController::setPadConfig,
                onDucking = audioController::setDucking,
                onImportBank = { bankImporter.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                onExportBank = { bankId ->
                    exportBankId = bankId
                    val name = state.banks.firstOrNull { it.id == bankId }?.name ?: "bank"
                    val safeName = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
                    bankExporter.launch("djfx-${safeName.ifBlank { "bank" }}.zip")
                },
            )
        }
    }

    override fun onStop() {
        if (::audioController.isInitialized) audioController.stop()
        if (::sampleTransferServer.isInitialized) sampleTransferServer.stop()
        super.onStop()
    }

    override fun onDestroy() {
        if (::sampleTransferServer.isInitialized) sampleTransferServer.close()
        if (::audioController.isInitialized) audioController.close()
        super.onDestroy()
    }
}

