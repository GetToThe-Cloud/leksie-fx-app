package cloud.gettothe.djfx

internal enum class PadPlaybackMode(val nativeValue: Int, val title: String) {
    ONE_SHOT(0, "One shot"),
    HOLD(1, "Hold / gate"),
    TOGGLE_LOOP(2, "Toggle loop"),
}

internal enum class RetriggerPolicy(val nativeValue: Int, val title: String) {
    RESTART(0, "Restart"),
    OVERLAP(1, "Overlap"),
    IGNORE(2, "Ignore while playing"),
}

internal enum class QuantizeDivision(val nativeValue: Int, val title: String) {
    IMMEDIATE(0, "Immediate"),
    BEAT(1, "1 beat"),
    EIGHTH(2, "1/8"),
    SIXTEENTH(3, "1/16"),
    THIRTY_SECOND(4, "1/32"),
}

internal enum class PerformancePage { FULL_FX, SAMPLER }

internal data class PadInfo(
    val index: Int,
    val name: String,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val sourceUri: String? = null,
    val sourceName: String? = null,
    val colorArgb: Int = PAD_COLORS[index.mod(PAD_COLORS.size)],
    val gain: Float = 1f,
    val trimStart: Float = 0f,
    val trimEnd: Float = 1f,
    val fadeInMs: Int = 0,
    val fadeOutMs: Int = 0,
    val playbackMode: PadPlaybackMode = PadPlaybackMode.ONE_SHOT,
    val retriggerPolicy: RetriggerPolicy = RetriggerPolicy.RESTART,
    val chokeGroup: Int = 0,
    val quantize: QuantizeDivision = QuantizeDivision.IMMEDIATE,
    val routeThroughFx: Boolean = false,
    val pitchSemitones: Int = 0,
    val reverse: Boolean = false,
    val waveform: List<Float> = emptyList(),
) {
    val missingSource: Boolean get() = sourceUri != null && !loaded && !loading

    fun normalized(): PadInfo = copy(
        index = index.coerceIn(0, 15),
        name = name.trim().replace(Regex("\\s+"), " ").take(28).ifBlank { "PAD %02d".format(index + 1) },
        gain = gain.takeIf(Float::isFinite)?.coerceIn(0f, 1.5f) ?: 1f,
        trimStart = trimStart.takeIf(Float::isFinite)?.coerceIn(0f, 0.99f) ?: 0f,
        trimEnd = trimEnd.takeIf(Float::isFinite)?.coerceIn(0.01f, 1f) ?: 1f,
        fadeInMs = fadeInMs.coerceIn(0, 1_000),
        fadeOutMs = fadeOutMs.coerceIn(0, 1_000),
        chokeGroup = chokeGroup.coerceIn(0, 8),
        pitchSemitones = pitchSemitones.coerceIn(-12, 12),
        waveform = waveform.take(128).map { it.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f },
    ).let { safe ->
        if (safe.trimEnd <= safe.trimStart) safe.copy(trimEnd = (safe.trimStart + 0.01f).coerceAtMost(1f)) else safe
    }
}

internal data class SamplerBank(
    val id: String,
    val name: String,
    val pads: List<PadInfo> = defaultPads(),
) {
    fun normalized(): SamplerBank = copy(
        id = id.take(64).ifBlank { "bank" },
        name = name.trim().replace(Regex("\\s+"), " ").take(24).ifBlank { "CUSTOM" },
        pads = (0 until 16).map { index ->
            pads.firstOrNull { it.index == index }?.normalized() ?: defaultPad(index)
        },
    )
}

internal fun defaultBanks(): List<SamplerBank> = listOf(
    SamplerBank("party", "Party"),
    SamplerBank("apres-ski", "Après-ski"),
    SamplerBank("edm", "EDM"),
    SamplerBank("custom", "Custom"),
)

internal fun defaultPads(): List<PadInfo> = (0 until 16).map(::defaultPad)

private val QUICK_PAD_NAMES = listOf("HORN", "CLAP", "RISER", "JINGLE")

private fun defaultPad(index: Int): PadInfo = PadInfo(
    index,
    QUICK_PAD_NAMES.getOrNull(index) ?: "PAD %02d".format(index + 1),
)

private val PAD_COLORS = intArrayOf(
    0xFF245B61.toInt(), 0xFF4A3F72.toInt(), 0xFF6B4828.toInt(), 0xFF53343D.toInt(),
    0xFF234B3F.toInt(), 0xFF46566B.toInt(), 0xFF61592B.toInt(), 0xFF4A4E54.toInt(),
)


