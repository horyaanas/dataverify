package com.anas.datmatcher.matching.model

enum class MatchClassification(val titleAr: String, val titleEn: String) {
    FULL_MATCH("مطابقة تامة", "Full Match"),
    STRONG_MATCH("مطابقة قوية", "Strong Match"),
    PARTIAL_MATCH("مطابقة جزئية", "Partial Match"),
    AMBIGUOUS_MATCH("مطابقات متعددة", "Ambiguous Match"),
    UNMATCHED("غير مطابق", "Unmatched"),
    DUPLICATE("مكرر", "Duplicate")
}

data class TokenMatchDetail(
    val sourcePart: String,
    val targetPart: String?,
    val isMatched: Boolean,
    val position: Int
)

data class NameMatchResult(
    val sourceRowId: Long,
    val matchedRowId: Long?,
    val sourceRawName: String,
    val matchedRawName: String?,
    val matchClassification: MatchClassification,
    val matchedPartsCount: Int,
    val totalPartsCount: Int,
    val score: Float, // 0.0f to 1.0f
    val matchLevelDescription: String, // e.g. "5/5 — تطابق كامل" or "4/5 — تطابق رباعي"
    val tokenDetails: List<TokenMatchDetail>,
    val alternativeCandidates: List<AlternativeCandidate> = emptyList(),
    val sourceRowData: Map<Int, String> = emptyMap(),
    val matchedRowData: Map<Int, String>? = null
)

data class AlternativeCandidate(
    val targetRowId: Long,
    val targetRawName: String,
    val score: Float,
    val matchLevelDescription: String
)

