package cloud.gettothe.djfx

import java.io.StringReader
import java.io.StringWriter
import java.util.Properties

internal enum class BreakFxMode(val nativeValue: Int, val title: String) {
    OFF(0, "Off"), ECHO(1, "Echo"), REVERB(2, "Reverb"), GATE(3, "Gate"),
    STUTTER(4, "Stutter"), ROLL(5, "Roll"), REVERSE_ROLL(6, "Reverse roll"),
}

internal enum class ReleaseFxMode(val nativeValue: Int, val title: String) {
    ECHO_OUT(1, "Echo out"), VINYL_BRAKE(2, "Vinyl brake"), BACKSPIN(3, "Backspin"),
}

internal data class FxSnapshot(
    val effect: Int = 2,
    val wet: Float = 0.35f,
    val cutoffHz: Float = 1_200f,
    val delayBeats: Float = 0.25f,
    val isolatorEnabled: Boolean = false,
    val lowBandDb: Float = 0f,
    val midBandDb: Float = 0f,
    val highBandDb: Float = 0f,
    val beatRepeatEnabled: Boolean = false,
    val beatRepeatDivision: Int = 2,
    val breakMode: BreakFxMode = BreakFxMode.OFF,
    val breakAmount: Float = 0.45f,
    val breakDivision: Int = 1,
    val amount: Float = 1f,
    val feedback: Float = 0.35f,
) {
    fun normalized() = copy(
        effect = effect.coerceIn(0, 2),
        wet = wet.safeRange(0f, 1f, 0.35f),
        cutoffHz = cutoffHz.safeRange(60f, 12_000f, 1_200f),
        delayBeats = delayBeats.safeRange(0.0625f, 2f, 0.25f),
        lowBandDb = lowBandDb.safeRange(-24f, 6f, 0f),
        midBandDb = midBandDb.safeRange(-24f, 6f, 0f),
        highBandDb = highBandDb.safeRange(-24f, 6f, 0f),
        beatRepeatDivision = beatRepeatDivision.coerceIn(0, 3),
        breakAmount = breakAmount.safeRange(0f, 1f, 0.45f),
        breakDivision = breakDivision.coerceIn(0, 2),
        amount = amount.safeRange(0f, 1f, 1f),
        feedback = feedback.safeRange(0f, 0.95f, 0.35f),
    )
}

private fun Float.safeRange(minimum: Float, maximum: Float, fallback: Float) =
    takeIf(Float::isFinite)?.coerceIn(minimum, maximum) ?: fallback

internal data class ComboPreset(val id: String, val name: String, val fx: FxSnapshot)

internal data class PerformanceScene(
    val id: String,
    val name: String,
    val bpm: Int,
    val sampleGain: Float,
    val outputGain: Float,
    val padLayout: Int,
    val page: PerformancePage,
    val selectedPad: Int,
    val fx: FxSnapshot,
    val bank: SamplerBank,
)

internal data class RouteProfile(
    val id: String,
    val name: String,
    val inputLabel: String,
    val inputUsb: Boolean,
    val outputLabel: String,
    val outputUsb: Boolean,
)

internal data class SavedPerformanceProfiles(
    val presets: List<ComboPreset> = emptyList(),
    val scenes: List<PerformanceScene> = emptyList(),
    val routes: List<RouteProfile> = emptyList(),
)

internal fun PerformanceState.fxSnapshot() = FxSnapshot(
    effect, wet, cutoffHz, delayBeats, isolatorEnabled, lowBandDb, midBandDb, highBandDb,
    beatRepeatEnabled, beatRepeatDivision, breakMode, breakAmount, breakDivision,
    fxAmount, feedback,
).normalized()

internal fun defaultComboPresets(): List<ComboPreset> = listOf(
    ComboPreset("clean-filter", "Clean filter", FxSnapshot(effect = 0, wet = 0.22f, cutoffHz = 8_000f)),
    ComboPreset("echo-drop", "Echo drop", FxSnapshot(effect = 2, wet = 0.52f, delayBeats = 0.25f,
        beatRepeatEnabled = true, beatRepeatDivision = 2, breakMode = BreakFxMode.ECHO, breakAmount = 0.55f)),
    ComboPreset("reverse-roll", "Reverse roll", FxSnapshot(effect = 2, wet = 0.32f, delayBeats = 0.125f,
        breakMode = BreakFxMode.REVERSE_ROLL, breakAmount = 0.72f, breakDivision = 1)),
)

/** Small local-only properties codec; it never includes sample audio bytes. */
internal object PerformanceProfileCodec {
    fun encode(profiles: SavedPerformanceProfiles): String {
        val properties = Properties()
        properties.setProperty("version", "1")
        val presets = profiles.presets.take(32)
        val scenes = profiles.scenes.take(24)
        val routes = profiles.routes.take(16)
        properties.setProperty("preset.count", presets.size.toString())
        properties.setProperty("scene.count", scenes.size.toString())
        properties.setProperty("route.count", routes.size.toString())
        presets.forEachIndexed { index, preset ->
            val prefix = "preset.$index."
            properties.setProperty(prefix + "id", preset.id)
            properties.setProperty(prefix + "name", preset.name)
            writeFx(properties, prefix, preset.fx)
        }
        scenes.forEachIndexed { index, scene ->
            val prefix = "scene.$index."
            properties.setProperty(prefix + "id", scene.id)
            properties.setProperty(prefix + "name", scene.name)
            properties.setProperty(prefix + "bpm", scene.bpm.toString())
            properties.setProperty(prefix + "sampleGain", scene.sampleGain.toString())
            properties.setProperty(prefix + "outputGain", scene.outputGain.toString())
            properties.setProperty(prefix + "padLayout", scene.padLayout.toString())
            properties.setProperty(prefix + "page", scene.page.name)
            properties.setProperty(prefix + "selectedPad", scene.selectedPad.toString())
            writeFx(properties, prefix, scene.fx)
            properties.setProperty(prefix + "bank.id", scene.bank.id)
            properties.setProperty(prefix + "bank.name", scene.bank.name)
            scene.bank.normalized().pads.forEach { pad -> writePad(properties, "${prefix}bank.pad.${pad.index}.", pad) }
        }
        routes.forEachIndexed { index, route ->
            val prefix = "route.$index."
            properties.setProperty(prefix + "id", route.id)
            properties.setProperty(prefix + "name", route.name)
            properties.setProperty(prefix + "inputLabel", route.inputLabel)
            properties.setProperty(prefix + "inputUsb", route.inputUsb.toString())
            properties.setProperty(prefix + "outputLabel", route.outputLabel)
            properties.setProperty(prefix + "outputUsb", route.outputUsb.toString())
        }
        return StringWriter().also { properties.store(it, "BeatFlux local performance profiles") }.toString()
    }

    fun decode(encoded: String?): SavedPerformanceProfiles {
        if (encoded.isNullOrBlank()) return SavedPerformanceProfiles()
        return runCatching {
            val properties = Properties().apply { load(StringReader(encoded)) }
            require(properties.getProperty("version") == "1")
            val presets = (0 until properties.count("preset.count", 32)).mapNotNull { index ->
                val prefix = "preset.$index."
                properties.getProperty(prefix + "id")?.let { id ->
                    ComboPreset(id, properties.getProperty(prefix + "name", "Preset"), readFx(properties, prefix))
                }
            }
            val scenes = (0 until properties.count("scene.count", 24)).mapNotNull { index ->
                val prefix = "scene.$index."
                val id = properties.getProperty(prefix + "id") ?: return@mapNotNull null
                val bankId = properties.getProperty(prefix + "bank.id") ?: return@mapNotNull null
                val pads = (0 until 16).map { padIndex ->
                    readPad(properties, "${prefix}bank.pad.$padIndex.", defaultPads()[padIndex])
                }
                PerformanceScene(
                    id = id,
                    name = properties.getProperty(prefix + "name", "Scene"),
                    bpm = properties.int(prefix + "bpm", 120).coerceIn(40, 240),
                    sampleGain = properties.float(prefix + "sampleGain", 0.7f).coerceIn(0f, 1f),
                    outputGain = properties.float(prefix + "outputGain", 0.25f).coerceIn(0f, 1f),
                    padLayout = properties.int(prefix + "padLayout", 16).takeIf { it == 4 || it == 8 || it == 16 } ?: 16,
                    page = runCatching { PerformancePage.valueOf(properties.getProperty(prefix + "page", "FULL_FX")) }
                        .getOrDefault(PerformancePage.FULL_FX),
                    selectedPad = properties.int(prefix + "selectedPad", 0).coerceIn(0, 15),
                    fx = readFx(properties, prefix),
                    bank = SamplerBank(bankId, properties.getProperty(prefix + "bank.name", "Scene bank"), pads).normalized(),
                )
            }
            val routes = (0 until properties.count("route.count", 16)).mapNotNull { index ->
                val prefix = "route.$index."
                val id = properties.getProperty(prefix + "id") ?: return@mapNotNull null
                RouteProfile(id, properties.getProperty(prefix + "name", "Route"),
                    properties.getProperty(prefix + "inputLabel", ""), properties.bool(prefix + "inputUsb", false),
                    properties.getProperty(prefix + "outputLabel", ""), properties.bool(prefix + "outputUsb", false))
            }
            SavedPerformanceProfiles(presets, scenes, routes)
        }.getOrDefault(SavedPerformanceProfiles())
    }

    private fun writeFx(p: Properties, prefix: String, fx: FxSnapshot) {
        val safe = fx.normalized()
        p.setProperty(prefix + "fx.effect", safe.effect.toString())
        p.setProperty(prefix + "fx.wet", safe.wet.toString())
        p.setProperty(prefix + "fx.cutoff", safe.cutoffHz.toString())
        p.setProperty(prefix + "fx.delay", safe.delayBeats.toString())
        p.setProperty(prefix + "fx.iso", safe.isolatorEnabled.toString())
        p.setProperty(prefix + "fx.low", safe.lowBandDb.toString())
        p.setProperty(prefix + "fx.mid", safe.midBandDb.toString())
        p.setProperty(prefix + "fx.high", safe.highBandDb.toString())
        p.setProperty(prefix + "fx.repeat", safe.beatRepeatEnabled.toString())
        p.setProperty(prefix + "fx.repeatDivision", safe.beatRepeatDivision.toString())
        p.setProperty(prefix + "fx.break", safe.breakMode.name)
        p.setProperty(prefix + "fx.breakAmount", safe.breakAmount.toString())
        p.setProperty(prefix + "fx.breakDivision", safe.breakDivision.toString())
        p.setProperty(prefix + "fx.amount", safe.amount.toString())
        p.setProperty(prefix + "fx.feedback", safe.feedback.toString())
    }

    private fun readFx(p: Properties, prefix: String) = FxSnapshot(
        effect = p.int(prefix + "fx.effect", 2),
        wet = p.float(prefix + "fx.wet", 0.35f),
        cutoffHz = p.float(prefix + "fx.cutoff", 1_200f),
        delayBeats = p.float(prefix + "fx.delay", 0.25f),
        isolatorEnabled = p.bool(prefix + "fx.iso", false),
        lowBandDb = p.float(prefix + "fx.low", 0f),
        midBandDb = p.float(prefix + "fx.mid", 0f),
        highBandDb = p.float(prefix + "fx.high", 0f),
        beatRepeatEnabled = p.bool(prefix + "fx.repeat", false),
        beatRepeatDivision = p.int(prefix + "fx.repeatDivision", 2),
        breakMode = runCatching { BreakFxMode.valueOf(p.getProperty(prefix + "fx.break", "OFF")) }
            .getOrDefault(BreakFxMode.OFF),
        breakAmount = p.float(prefix + "fx.breakAmount", 0.45f),
        breakDivision = p.int(prefix + "fx.breakDivision", 1),
        amount = p.float(prefix + "fx.amount", 1f),
        feedback = p.float(prefix + "fx.feedback", 0.35f),
    ).normalized()

    private fun writePad(p: Properties, prefix: String, pad: PadInfo) {
        p.setProperty(prefix + "name", pad.name)
        p.setProperty(prefix + "sourceName", pad.sourceName.orEmpty())
        p.setProperty(prefix + "uri", pad.sourceUri.orEmpty())
        p.setProperty(prefix + "color", pad.colorArgb.toString())
        p.setProperty(prefix + "gain", pad.gain.toString())
        p.setProperty(prefix + "trimStart", pad.trimStart.toString())
        p.setProperty(prefix + "trimEnd", pad.trimEnd.toString())
        p.setProperty(prefix + "fadeIn", pad.fadeInMs.toString())
        p.setProperty(prefix + "fadeOut", pad.fadeOutMs.toString())
        p.setProperty(prefix + "mode", pad.playbackMode.name)
        p.setProperty(prefix + "retrigger", pad.retriggerPolicy.name)
        p.setProperty(prefix + "choke", pad.chokeGroup.toString())
        p.setProperty(prefix + "quantize", pad.quantize.name)
        p.setProperty(prefix + "routeFx", pad.routeThroughFx.toString())
        p.setProperty(prefix + "pitch", pad.pitchSemitones.toString())
        p.setProperty(prefix + "reverse", pad.reverse.toString())
    }

    private fun readPad(p: Properties, prefix: String, fallback: PadInfo) = PadInfo(
        index = fallback.index,
        name = p.getProperty(prefix + "name", fallback.name),
        sourceName = p.getProperty(prefix + "sourceName")?.takeIf(String::isNotBlank),
        sourceUri = p.getProperty(prefix + "uri")?.takeIf(String::isNotBlank),
        colorArgb = p.int(prefix + "color", fallback.colorArgb),
        gain = p.float(prefix + "gain", fallback.gain),
        trimStart = p.float(prefix + "trimStart", fallback.trimStart),
        trimEnd = p.float(prefix + "trimEnd", fallback.trimEnd),
        fadeInMs = p.int(prefix + "fadeIn", fallback.fadeInMs),
        fadeOutMs = p.int(prefix + "fadeOut", fallback.fadeOutMs),
        playbackMode = enumValue(p.getProperty(prefix + "mode"), fallback.playbackMode),
        retriggerPolicy = enumValue(p.getProperty(prefix + "retrigger"), fallback.retriggerPolicy),
        chokeGroup = p.int(prefix + "choke", fallback.chokeGroup),
        quantize = enumValue(p.getProperty(prefix + "quantize"), fallback.quantize),
        routeThroughFx = p.bool(prefix + "routeFx", fallback.routeThroughFx),
        pitchSemitones = p.int(prefix + "pitch", fallback.pitchSemitones),
        reverse = p.bool(prefix + "reverse", fallback.reverse),
    ).normalized()

    private inline fun <reified T : Enum<T>> enumValue(value: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: fallback

    private fun Properties.count(key: String, maximum: Int) = int(key, 0).coerceIn(0, maximum)
    private fun Properties.int(key: String, fallback: Int) = getProperty(key)?.toIntOrNull() ?: fallback
    private fun Properties.float(key: String, fallback: Float) = getProperty(key)?.toFloatOrNull() ?: fallback
    private fun Properties.bool(key: String, fallback: Boolean) = getProperty(key)?.toBooleanStrictOrNull() ?: fallback
}
