package cloud.gettothe.djfx

internal object SampleTransferRules {
    const val MAX_FILE_BYTES = 8L * 1024L * 1024L
    const val MAX_FILES_PER_SESSION = 16
    const val SESSION_DURATION_MS = 15L * 60L * 1_000L

    private val supportedExtensions = setOf("wav", "mp3", "m4a", "aac", "ogg", "flac")

    fun safeFilename(candidate: String): String? {
        val leaf = candidate.substringAfterLast('/').substringAfterLast('\\').trim()
        val safe = buildString(leaf.length) {
            leaf.forEach { character ->
                append(if (character.isLetterOrDigit() || character in " ._-()[]") character else '_')
            }
        }.trim().trim('.', ' ').take(120)

        if (safe.isBlank() || safe == "." || safe == "..") return null
        return safe.takeIf { extension(it) in supportedExtensions }
    }

    fun mimeType(filename: String): String = when (extension(filename)) {
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        else -> "application/octet-stream"
    }

    private fun extension(filename: String): String = filename.substringAfterLast('.', "").lowercase()
}
