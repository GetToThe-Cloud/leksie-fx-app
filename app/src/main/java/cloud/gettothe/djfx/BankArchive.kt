package cloud.gettothe.djfx

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal data class ArchivedPad(val pad: PadInfo, val audioBytes: ByteArray?)

internal data class ImportedBank(val name: String, val pads: List<ArchivedPad>)

/** Versioned, offline-only bank archive with a strict flat asset path allow-list. */
internal object BankArchive {
    const val MIME_TYPE = "application/zip"
    private const val FORMAT = "djfx-sample-bank"
    private const val VERSION = "1"
    private const val MANIFEST = "manifest.properties"
    private const val MAX_MANIFEST_BYTES = 64 * 1024
    private const val MAX_ASSET_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 72 * 1024 * 1024

    fun write(
        output: OutputStream,
        bank: SamplerBank,
        openAudio: (String) -> InputStream,
    ) {
        val safeBank = bank.normalized()
        val properties = Properties().apply {
            setProperty("format", FORMAT)
            setProperty("version", VERSION)
            setProperty("bank.name", safeBank.name)
            setProperty("pad.count", "16")
        }
        safeBank.pads.forEach { pad ->
            val prefix = "pad.${pad.index}."
            properties.setProperty(prefix + "name", pad.name)
            pad.sourceName?.let { properties.setProperty(prefix + "sourceName", it.take(128)) }
            properties.setProperty(prefix + "color", pad.colorArgb.toString())
            properties.setProperty(prefix + "gain", pad.gain.toString())
            properties.setProperty(prefix + "trimStart", pad.trimStart.toString())
            properties.setProperty(prefix + "trimEnd", pad.trimEnd.toString())
            properties.setProperty(prefix + "fadeInMs", pad.fadeInMs.toString())
            properties.setProperty(prefix + "fadeOutMs", pad.fadeOutMs.toString())
            properties.setProperty(prefix + "playbackMode", pad.playbackMode.name)
            properties.setProperty(prefix + "retriggerPolicy", pad.retriggerPolicy.name)
            properties.setProperty(prefix + "chokeGroup", pad.chokeGroup.toString())
            properties.setProperty(prefix + "quantize", pad.quantize.name)
            properties.setProperty(prefix + "routeThroughFx", pad.routeThroughFx.toString())
            properties.setProperty(prefix + "pitchSemitones", pad.pitchSemitones.toString())
            properties.setProperty(prefix + "reverse", pad.reverse.toString())
            if (pad.sourceUri != null) properties.setProperty(prefix + "asset", assetPath(pad.index))
        }
        val manifest = ByteArrayOutputStream().use { buffer ->
            properties.store(buffer, "BeatFlux Performance FX offline sample bank")
            buffer.toByteArray()
        }
        require(manifest.size <= MAX_MANIFEST_BYTES) { "Bank manifest is too large" }

        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest)
            zip.closeEntry()
            var totalBytes = manifest.size
            safeBank.pads.filter { it.sourceUri != null }.forEach { pad ->
                val uri = requireNotNull(pad.sourceUri)
                zip.putNextEntry(ZipEntry(assetPath(pad.index)))
                openAudio(uri).use { input ->
                    totalBytes += copyBounded(input, zip, MAX_ASSET_BYTES)
                }
                require(totalBytes <= MAX_TOTAL_BYTES) { "Bank audio exceeds the 72 MiB archive limit" }
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    fun read(input: InputStream): ImportedBank {
        ZipInputStream(input.buffered()).use { zip ->
            val first = zip.nextEntry ?: throw IllegalArgumentException("The selected file is not a sample bank")
            require(!first.isDirectory && first.name == MANIFEST) { "The bank manifest must be the first ZIP entry" }
            val manifestBytes = readBounded(zip, MAX_MANIFEST_BYTES)
            zip.closeEntry()
            val props = Properties().apply { load(ByteArrayInputStream(manifestBytes)) }
            require(props.getProperty("format") == FORMAT) { "This is not a BeatFlux sample bank" }
            require(props.getProperty("version") == VERSION) { "This sample bank version is not supported" }
            require(props.getProperty("pad.count") == "16") { "The bank must contain exactly 16 pad slots" }
            val name = props.getProperty("bank.name")?.trim()?.take(24).orEmpty()
            require(name.isNotBlank()) { "The bank name is missing" }

            val declaredAssets = mutableMapOf<String, Int>()
            val pads = (0 until 16).map { index ->
                val prefix = "pad.$index."
                val asset = props.getProperty(prefix + "asset")?.takeIf(String::isNotBlank)
                if (asset != null) {
                    require(asset == assetPath(index)) { "Pad $index contains an unsafe audio path" }
                    declaredAssets[asset] = index
                }
                val pad = PadInfo(
                    index = index,
                    name = required(props, prefix + "name"),
                    sourceName = props.getProperty(prefix + "sourceName")?.take(128),
                    colorArgb = required(props, prefix + "color").toIntOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid color"),
                    gain = required(props, prefix + "gain").toFloatOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid gain"),
                    trimStart = required(props, prefix + "trimStart").toFloatOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid trim start"),
                    trimEnd = required(props, prefix + "trimEnd").toFloatOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid trim end"),
                    fadeInMs = required(props, prefix + "fadeInMs").toIntOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid fade-in"),
                    fadeOutMs = required(props, prefix + "fadeOutMs").toIntOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid fade-out"),
                    playbackMode = enumValue(required(props, prefix + "playbackMode"), PadPlaybackMode.values()),
                    retriggerPolicy = enumValue(required(props, prefix + "retriggerPolicy"), RetriggerPolicy.values()),
                    chokeGroup = required(props, prefix + "chokeGroup").toIntOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid choke group"),
                    quantize = enumValue(required(props, prefix + "quantize"), QuantizeDivision.values()),
                    routeThroughFx = required(props, prefix + "routeThroughFx").toBooleanStrictOrNull()
                        ?: throw IllegalArgumentException("Pad $index has an invalid FX routing value"),
                    pitchSemitones = props.getProperty(prefix + "pitchSemitones")?.toIntOrNull() ?: 0,
                    reverse = props.getProperty(prefix + "reverse")?.toBooleanStrictOrNull() ?: false,
                ).normalized()
                pad to asset
            }

            val audio = mutableMapOf<Int, ByteArray>()
            var totalBytes = manifestBytes.size
            var entryCount = 1
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= 17) { "The archive has too many entries" }
                require(!entry.isDirectory) { "Folders are not allowed in a sample bank" }
                val index = declaredAssets[entry.name]
                    ?: throw IllegalArgumentException("The archive contains an unexpected or unsafe path")
                require(index !in audio) { "The archive contains a duplicate pad audio entry" }
                val bytes = readBounded(zip, MAX_ASSET_BYTES)
                totalBytes += bytes.size
                require(totalBytes <= MAX_TOTAL_BYTES) { "Bank audio exceeds the 72 MiB archive limit" }
                require(bytes.isNotEmpty()) { "Pad $index has an empty audio file" }
                audio[index] = bytes
                zip.closeEntry()
            }
            require(audio.keys == declaredAssets.values.toSet()) { "One or more bank audio files are missing" }
            return ImportedBank(name, pads.map { (pad, asset) -> ArchivedPad(pad, if (asset == null) null else audio[pad.index]) })
        }
    }

    private fun assetPath(index: Int): String = "samples/pad-%02d.audio".format(index)

    private fun required(properties: Properties, key: String): String =
        properties.getProperty(key)?.takeIf(String::isNotBlank)
            ?: throw IllegalArgumentException("Bank manifest is missing $key")

    private fun <T : Enum<T>> enumValue(value: String, values: Array<T>): T =
        values.firstOrNull { it.name == value } ?: throw IllegalArgumentException("Unsupported bank setting: $value")

    private fun copyBounded(input: InputStream, output: OutputStream, limit: Int): Int {
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return total
            total += count
            require(total <= limit) { "A pad audio file exceeds the 8 MiB limit" }
            output.write(buffer, 0, count)
        }
    }

    private fun readBounded(input: InputStream, limit: Int): ByteArray = ByteArrayOutputStream().use { output ->
        copyBounded(input, output, limit)
        output.toByteArray()
    }
}

