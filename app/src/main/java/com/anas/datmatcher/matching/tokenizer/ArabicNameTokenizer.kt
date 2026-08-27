package com.anas.datmatcher.matching.tokenizer

import com.anas.datmatcher.matching.normalization.ArabicNameNormalizer
import com.anas.datmatcher.matching.normalization.NormalizationConfig

data class NameToken(
    val originalText: String,
    val normalizedText: String,
    val position: Int
)

object ArabicNameTokenizer {

    fun tokenize(
        rawName: String?,
        config: NormalizationConfig = NormalizationConfig()
    ): List<NameToken> {
        if (rawName.isNullOrBlank()) return emptyList()

        val normalized = ArabicNameNormalizer.normalize(rawName, config)
        val rawParts = rawName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val normParts = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }

        if (normParts.isEmpty()) return emptyList()
        if (rawParts.size == normParts.size) {
            return normParts.mapIndexed { index, norm ->
                NameToken(
                    originalText = rawParts[index],
                    normalizedText = norm,
                    position = index
                )
            }
        }

        // Align multi-word compound tokens with raw tokens
        val tokens = mutableListOf<NameToken>()
        var rawIdx = 0

        for (normIdx in normParts.indices) {
            val norm = normParts[normIdx]
            if (rawIdx >= rawParts.size) {
                tokens.add(NameToken(originalText = norm, normalizedText = norm, position = normIdx))
                continue
            }

            var matchedRaw = rawParts[rawIdx]
            rawIdx++

            while (rawIdx < rawParts.size && ArabicNameNormalizer.normalize(matchedRaw, config) != norm) {
                val nextCandidate = "$matchedRaw ${rawParts[rawIdx]}"
                if (ArabicNameNormalizer.normalize(nextCandidate, config) == norm ||
                    norm.startsWith(ArabicNameNormalizer.normalize(nextCandidate, config))
                ) {
                    matchedRaw = nextCandidate
                    rawIdx++
                } else {
                    break
                }
            }

            tokens.add(
                NameToken(
                    originalText = matchedRaw,
                    normalizedText = norm,
                    position = normIdx
                )
            )
        }

        return tokens
    }
}

