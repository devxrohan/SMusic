package com.devxrohan.smusic.pulse.language

internal data class PulseLanguageEvidence(
    val languages: Set<String>,
    val source: String,
    val confidence: Double,
) {
    val reliable: Boolean get() = languages.isNotEmpty() && confidence >= .95
}

internal object PulseLanguagePolicy {
    private val titleScripts = mapOf(
        "devanagari" to Regex("""[\u0900-\u097F]"""),
        "gurmukhi" to Regex("""[\u0A00-\u0A7F]"""),
        "bengali" to Regex("""[\u0980-\u09FF]"""),
        "tamil" to Regex("""[\u0B80-\u0BFF]"""),
        "telugu" to Regex("""[\u0C00-\u0C7F]"""),
        "kannada" to Regex("""[\u0C80-\u0CFF]"""),
        "malayalam" to Regex("""[\u0D00-\u0D7F]"""),
        "gujarati" to Regex("""[\u0A80-\u0AFF]"""),
        "kana" to Regex("""[\u3040-\u30FF]"""),
        "hangul" to Regex("""[\uAC00-\uD7AF]"""),
        "thai" to Regex("""[\u0E00-\u0E7F]"""),
    )
    private val scriptLanguages = mapOf(
        "devanagari" to setOf("hi", "mr", "ne", "sa"),
        "gurmukhi" to setOf("pa"),
        "bengali" to setOf("bn", "as"),
        "tamil" to setOf("ta"),
        "telugu" to setOf("te"),
        "kannada" to setOf("kn"),
        "malayalam" to setOf("ml"),
        "gujarati" to setOf("gu"),
        "kana" to setOf("ja"),
        "hangul" to setOf("ko"),
        "thai" to setOf("th"),
    )
    private val languageLabel = Regex(
        """(?:[(\[]|[|–—])\s*(English|Hindi|Punjabi|Bengali|Tamil|Telugu|Malayalam|Kannada|Gujarati|Marathi|Korean|Japanese|Spanish|French)\s+(?:version|dub)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val labelCodes = mapOf(
        "english" to "en", "hindi" to "hi", "punjabi" to "pa", "bengali" to "bn",
        "tamil" to "ta", "telugu" to "te", "malayalam" to "ml", "kannada" to "kn",
        "gujarati" to "gu", "marathi" to "mr", "korean" to "ko", "japanese" to "ja",
        "spanish" to "es", "french" to "fr",
    )

    fun fromTitle(title: String): PulseLanguageEvidence? {
        val label = languageLabel.find(title)?.groupValues?.get(1)?.lowercase(java.util.Locale.ROOT)
        label?.let(labelCodes::get)?.let { return PulseLanguageEvidence(setOf(it), "title-version", .98) }

        val letters = title.count { it.isLetter() }
        val scripts = titleScripts.filterValues { pattern ->
            val count = pattern.findAll(title).count { it.value[0].isLetter() }
            count >= 4 && count * 2 >= letters
        }
        val script = scripts.keys.singleOrNull() ?: return null
        return PulseLanguageEvidence(scriptLanguages.getValue(script), "title-script", .95)
    }

    fun compatible(seed: PulseLanguageEvidence?, candidate: PulseLanguageEvidence?): Boolean {
        if (seed?.reliable != true || candidate?.reliable != true) return true
        if ("zxx" in seed.languages || "zxx" in candidate.languages) return true
        return seed.languages.any { it in candidate.languages }
    }

    fun fromConsistentSamples(samples: List<Pair<String, Double>>): PulseLanguageEvidence? {
        if (samples.size < 2 || samples.any { it.first == "und" || it.second < .95 }) return null
        val codes = samples.map { it.first }.toSet()
        if (codes.size != 1) return null
        return PulseLanguageEvidence(codes, "lyrics-model", samples.minOf { it.second })
    }
}
