package com.anas.datmatcher.matching.matcher

import com.anas.datmatcher.matching.model.AlternativeCandidate
import com.anas.datmatcher.matching.model.MatchClassification
import com.anas.datmatcher.matching.model.NameMatchResult
import com.anas.datmatcher.matching.model.TokenMatchDetail
import com.anas.datmatcher.matching.normalization.ArabicNameNormalizer
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import com.anas.datmatcher.matching.tokenizer.ArabicNameTokenizer
import com.anas.datmatcher.matching.tokenizer.NameToken
import kotlin.math.max
import kotlin.math.min

object ArabicNameMatcher {

    fun matchSingle(
        sourceRowId: Long,
        sourceRawName: String,
        candidateEntries: List<Pair<Long, String>>, // rowId to rawName
        config: NormalizationConfig = NormalizationConfig()
    ): NameMatchResult {
        if (sourceRawName.isBlank()) {
            return NameMatchResult(
                sourceRowId = sourceRowId,
                matchedRowId = null,
                sourceRawName = sourceRawName,
                matchedRawName = null,
                matchClassification = MatchClassification.UNMATCHED,
                matchedPartsCount = 0,
                totalPartsCount = 0,
                score = 0f,
                matchLevelDescription = "غير مطابق (فارغ)",
                tokenDetails = emptyList()
            )
        }

        val sourceTokens = ArabicNameTokenizer.tokenize(sourceRawName, config)
        if (sourceTokens.isEmpty()) {
            return NameMatchResult(
                sourceRowId = sourceRowId,
                matchedRowId = null,
                sourceRawName = sourceRawName,
                matchedRawName = null,
                matchClassification = MatchClassification.UNMATCHED,
                matchedPartsCount = 0,
                totalPartsCount = 0,
                score = 0f,
                matchLevelDescription = "غير مطابق",
                tokenDetails = emptyList()
            )
        }

        if (candidateEntries.isEmpty()) {
            return NameMatchResult(
                sourceRowId = sourceRowId,
                matchedRowId = null,
                sourceRawName = sourceRawName,
                matchedRawName = null,
                matchClassification = MatchClassification.UNMATCHED,
                matchedPartsCount = 0,
                totalPartsCount = sourceTokens.size,
                score = 0f,
                matchLevelDescription = "0/${sourceTokens.size} — غير مطابق",
                tokenDetails = sourceTokens.map {
                    TokenMatchDetail(
                        sourcePart = it.originalText,
                        targetPart = null,
                        isMatched = false,
                        position = it.position
                    )
                }
            )
        }

        data class ScoredCandidate(
            val rowId: Long,
            val rawName: String,
            val score: Float,
            val matchedParts: Int,
            val totalParts: Int,
            val levelDescription: String,
            val classification: MatchClassification,
            val tokenDetails: List<TokenMatchDetail>
        )

        val scoredList = candidateEntries.map { (targetRowId, targetRawName) ->
            val targetTokens = ArabicNameTokenizer.tokenize(targetRawName, config)
            evaluateTokens(sourceRowId, targetRowId, sourceRawName, targetRawName, sourceTokens, targetTokens, config)
        }.sortedByDescending { it.score }

        val best = scoredList.first()

        // Check for ambiguous match (e.g. 2 candidates have the same high score)
        // الثوابت أصبحت من الإعداد بدل أرقام مدفونة في الكود
        val isAmbiguous = scoredList.size > 1 &&
                scoredList[1].score >= config.ambiguityMinSecondScore &&
                (best.score - scoredList[1].score) < config.ambiguityScoreGap

        val finalClassification = when {
            best.score < config.minMatchThreshold -> MatchClassification.UNMATCHED
            isAmbiguous -> MatchClassification.AMBIGUOUS_MATCH
            else -> best.classification
        }

        val alternatives = scoredList.drop(1).take(config.maxCandidatesPerName).map {
            AlternativeCandidate(
                targetRowId = it.rowId,
                targetRawName = it.rawName,
                score = it.score,
                matchLevelDescription = it.levelDescription
            )
        }

        return NameMatchResult(
            sourceRowId = sourceRowId,
            matchedRowId = if (best.score >= config.minMatchThreshold) best.rowId else null,
            sourceRawName = sourceRawName,
            matchedRawName = if (best.score >= config.minMatchThreshold) best.rawName else null,
            matchClassification = finalClassification,
            matchedPartsCount = best.matchedParts,
            totalPartsCount = best.totalParts,
            score = best.score,
            matchLevelDescription = best.levelDescription,
            tokenDetails = best.tokenDetails,
            alternativeCandidates = alternatives
        )
    }

    private data class CandidateEval(
        val rowId: Long,
        val rawName: String,
        val score: Float,
        val matchedParts: Int,
        val totalParts: Int,
        val levelDescription: String,
        val classification: MatchClassification,
        val tokenDetails: List<TokenMatchDetail>
    )

    private fun evaluateTokens(
        sourceRowId: Long,
        targetRowId: Long,
        sourceRaw: String,
        targetRaw: String,
        sourceTokens: List<NameToken>,
        targetTokens: List<NameToken>,
        config: NormalizationConfig
    ): CandidateEval {
        val totalParts = sourceTokens.size
        val targetSize = targetTokens.size

        if (totalParts == 0 || targetSize == 0) {
            return CandidateEval(
                rowId = targetRowId,
                rawName = targetRaw,
                score = 0f,
                matchedParts = 0,
                totalParts = max(totalParts, 1),
                levelDescription = "غير مطابق",
                classification = MatchClassification.UNMATCHED,
                tokenDetails = emptyList()
            )
        }

        // إصلاح P1-3: خوارزميتان فعليتان حسب strictOrder
        // strict  = بادئة متتالية من البداية (نسب القبيلة تُقارن بالترتيب)
        // relaxed = تعدد الأجزاء المشتركة مهما كان الترتيب
        val matchedCount: Int
        val tokenDetails = mutableListOf<TokenMatchDetail>()

        if (config.strictOrder) {
            val minSize = min(totalParts, targetSize)
            var consecutiveMatches = 0
            for (i in 0 until minSize) {
                if (sourceTokens[i].normalizedText == targetTokens[i].normalizedText) {
                    consecutiveMatches++
                } else {
                    break // Stop on first mismatch to preserve strict order of names
                }
            }
            matchedCount = consecutiveMatches

            for (i in sourceTokens.indices) {
                val sToken = sourceTokens[i]
                val isMatched = i < consecutiveMatches
                val targetPart = if (isMatched) {
                    targetTokens[i].originalText
                } else {
                    targetTokens.getOrNull(i)?.originalText
                }
                tokenDetails.add(
                    TokenMatchDetail(
                        sourcePart = sToken.originalText,
                        targetPart = targetPart,
                        isMatched = isMatched,
                        position = i
                    )
                )
            }
        } else {
            // وضع الترتيب المتساهل: كل توكن مصدر يطابق أول توكن هدف غير مستهلك مساوٍ له
            val consumedTarget = BooleanArray(targetSize)
            var intersectionCount = 0

            for (i in sourceTokens.indices) {
                val sToken = sourceTokens[i]
                var matchedIdx = -1
                for (j in 0 until targetSize) {
                    if (!consumedTarget[j] && targetTokens[j].normalizedText == sToken.normalizedText) {
                        matchedIdx = j
                        break
                    }
                }
                if (matchedIdx >= 0) {
                    consumedTarget[matchedIdx] = true
                    intersectionCount++
                    tokenDetails.add(
                        TokenMatchDetail(
                            sourcePart = sToken.originalText,
                            targetPart = targetTokens[matchedIdx].originalText,
                            isMatched = true,
                            position = i
                        )
                    )
                } else {
                    tokenDetails.add(
                        TokenMatchDetail(
                            sourcePart = sToken.originalText,
                            targetPart = null,
                            isMatched = false,
                            position = i
                        )
                    )
                }
            }
            matchedCount = intersectionCount
        }

        // Calculate score based on strict sequential match length and relative sizes
        val maxParts = max(totalParts, targetSize)
        val baseRatio = matchedCount.toFloat() / maxParts.toFloat()

        val finalScore = when {
            matchedCount == totalParts && totalParts == targetSize -> 1.0f
            matchedCount == totalParts && matchedCount >= 3 -> (matchedCount.toFloat() / maxParts.toFloat()).coerceAtLeast(0.85f)
            matchedCount >= 4 -> (0.85f * baseRatio + 0.15f).coerceIn(0.80f, 0.98f)
            matchedCount == 3 -> (0.75f * baseRatio + 0.10f).coerceIn(0.65f, 0.85f)
            matchedCount == 2 -> (0.50f * baseRatio + 0.05f).coerceIn(0.40f, 0.60f)
            matchedCount == 1 -> (0.20f * baseRatio).coerceIn(0.10f, 0.30f)
            else -> 0.0f
        }.coerceIn(0f, 1f)

        // Describe match level in Arabic: e.g. "4/4 — تطابق تام (رباعي)", "3/4 — تطابق ثلاثي", "2/4 — تطابق ثنائي"
        val arabicCountName = when (matchedCount) {
            1 -> "أحادي"
            2 -> "ثنائي"
            3 -> "ثلاثي"
            4 -> "رباعي"
            5 -> "خماسي"
            6 -> "سداسي"
            7 -> "سباعي"
            8 -> "ثماني"
            else -> "$matchedCount أجزاء"
        }

        val levelDescription = when {
            matchedCount == totalParts && totalParts == targetSize -> "$matchedCount/$totalParts — تطابق تام ($arabicCountName)"
            matchedCount == totalParts -> "$matchedCount/$totalParts — تطابق شامل ($arabicCountName)"
            matchedCount > 0 -> "$matchedCount/$totalParts — تطابق $arabicCountName"
            else -> "0/$totalParts — غير مطابق"
        }

        val classification = when {
            matchedCount == totalParts && totalParts == targetSize -> MatchClassification.FULL_MATCH
            matchedCount >= 4 || (matchedCount == 3 && totalParts <= 3) -> MatchClassification.STRONG_MATCH
            matchedCount >= 2 -> MatchClassification.PARTIAL_MATCH
            else -> MatchClassification.UNMATCHED
        }

        return CandidateEval(
            rowId = targetRowId,
            rawName = targetRaw,
            score = finalScore,
            matchedParts = matchedCount,
            totalParts = totalParts,
            levelDescription = levelDescription,
            classification = classification,
            tokenDetails = tokenDetails
        )
    }
}

