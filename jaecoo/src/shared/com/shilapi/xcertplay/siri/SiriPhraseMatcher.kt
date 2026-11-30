package com.shilapi.xcertplay.siri

/**
 * Normalizes Vosk partial/final text and checks for wake phrases.
 * Grammar also includes `[unk]`; that token alone must not wake.
 */
object SiriPhraseMatcher {
    /** Phrases the recognizer grammar is restricted to (plus `[unk]`). */
    val TARGET_PHRASES = listOf(
        "привет сири",
        "hey siri",
        "сири",
    )

    /** JSON grammar array for [org.vosk.Recognizer]. */
    val GRAMMAR_JSON: String =
        TARGET_PHRASES.joinToString(
            prefix = "[",
            postfix = ",\"[unk]\"]",
            separator = ",",
        ) { "\"$it\"" }

    fun normalize(text: String): String =
        text.lowercase()
            .replace('\u00a0', ' ')
            .replace(Regex("[.,!?;:\"'«»]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * True when [text] (partial or final) contains a target phrase as a
     * whole-word / contiguous normalized span.
     */
    fun matches(text: String): Boolean {
        val n = normalize(text)
        if (n.isEmpty() || n == "unk" || n == "[unk]") return false
        return TARGET_PHRASES.any { phrase ->
            n == phrase ||
                n.startsWith("$phrase ") ||
                n.endsWith(" $phrase") ||
                n.contains(" $phrase ")
        }
    }

    /** Pulls `partial` or `text` from a Vosk JSON result string. */
    fun extractHeard(json: String): String {
        // Prefer "text" (final), then "partial".
        val text = Regex("\"text\"\\s*:\\s*\"([^\"]*)\"")
            .find(json)?.groupValues?.getOrNull(1)
        if (!text.isNullOrBlank()) return text
        return Regex("\"partial\"\\s*:\\s*\"([^\"]*)\"")
            .find(json)?.groupValues?.getOrNull(1)
            .orEmpty()
    }
}
