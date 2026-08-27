package com.anas.datmatcher.matching.normalization

object ArabicNameNormalizer {

    // Tashkeel / Harakat regex (Fatha, Damma, Kasra, Tanween, Sukun, Shadda, etc.)
    private val TASHKEEL_REGEX = Regex("[\\u064B-\\u065F\\u0670]")
    private val TATWEEL_REGEX = Regex("\\u0640")
    private val PUNCTUATION_REGEX = Regex("[\\p{Punct}\\u060C\\u061B\\u061F\\u06D4\\d_]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun normalize(
        rawText: String?,
        config: NormalizationConfig = NormalizationConfig()
    ): String {
        if (rawText.isNullOrBlank()) return ""

        var text = rawText.trim()

        if (config.removeDiacritics) {
            text = text.replace(TASHKEEL_REGEX, "")
        }

        if (config.removeTatweel) {
            text = text.replace(TATWEEL_REGEX, "")
        }

        if (config.removePunctuation) {
            text = text.replace(PUNCTUATION_REGEX, " ")
        }

        val sb = StringBuilder(text.length)
        for (ch in text) {
            when {
                config.normalizeAlef && (ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ') -> sb.append('ا')
                config.normalizeTaaMarbuta && ch == 'ة' -> sb.append('ه')
                config.normalizeYaa && (ch == 'ى' || ch == 'ئ') -> sb.append('ي')
                ch == 'ؤ' -> sb.append('و')
                else -> sb.append(ch)
            }
        }

        var result = sb.toString().replace(MULTI_SPACE_REGEX, " ").trim()

        // Handle common compound prefixes when config enabled
        if (config.handleCompoundNames) {
            result = normalizeCompoundPrefixes(result)
        }

        return result
    }

    /**
     * Unifies variations like "عبد الله" -> "عبدالله", "عبد الرحمن" -> "عبدالرحمن",
     * "سيف الدين" -> "سيفالدين", "ابن" -> "بن", "أبو" -> "ابو".
     */
    fun normalizeCompoundPrefixes(text: String): String {
        var res = text
        // Unicode-safe word boundaries (do not use ASCII \b for Arabic)
        val abdRegex = Regex("(?<=\\s|^)عبد\\s+(ال[\\p{L}]+|الله)(?=\\s|$)")
        res = abdRegex.replace(res) { matchResult ->
            "عبد" + matchResult.groupValues[1]
        }

        val deenRegex = Regex("(?<=\\s|^)(سيف|نور|شمس|علاء|صلاح|حسام|بهاء|ضياء|عماد|جمال|كمال|جلال)\\s+الدين(?=\\s|$)")
        res = deenRegex.replace(res) { matchResult ->
            matchResult.groupValues[1] + "الدين"
        }

        // Normalize compound "آل " / "ال " -> "ال_" without duplicating if next word already starts with "ال"
        val alRegex = Regex("(?<=\\s|^)(آل|ال)\\s+(?!ال)(?=[\\p{L}]+)")
        res = alRegex.replace(res, "ال")

        return res
    }
}

