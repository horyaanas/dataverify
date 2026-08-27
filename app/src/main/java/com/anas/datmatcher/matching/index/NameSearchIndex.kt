package com.anas.datmatcher.matching.index

import com.anas.datmatcher.matching.normalization.ArabicNameNormalizer
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import com.anas.datmatcher.matching.tokenizer.ArabicNameTokenizer

class NameSearchIndex(private val config: NormalizationConfig = NormalizationConfig()) {

    // Map: Normalized First Token -> List of (rowId, rawName)
    private val firstTokenIndex = HashMap<String, MutableList<Pair<Long, String>>>()

    // Map: Normalized Exact Full Name -> List of (rowId, rawName)
    private val exactNameIndex = HashMap<String, MutableList<Pair<Long, String>>>()

    // Map: Any Normalized Token -> List of (rowId, rawName)
    private val tokenInvertedIndex = HashMap<String, MutableList<Pair<Long, String>>>()

    private val allEntries = mutableListOf<Pair<Long, String>>()
    private val entryTokensCache = HashMap<Long, List<String>>()

    fun buildIndex(entries: List<Pair<Long, String>>) {
        firstTokenIndex.clear()
        exactNameIndex.clear()
        tokenInvertedIndex.clear()
        allEntries.clear()
        entryTokensCache.clear()
        allEntries.addAll(entries)

        for (entry in entries) {
            val (rowId, rawName) = entry
            val normalizedFull = ArabicNameNormalizer.normalize(rawName, config)
            if (normalizedFull.isNotBlank()) {
                exactNameIndex.getOrPut(normalizedFull) { mutableListOf() }.add(entry)
            }

            val tokens = ArabicNameTokenizer.tokenize(rawName, config)
            if (tokens.isNotEmpty()) {
                val tokenNorms = tokens.map { it.normalizedText }
                entryTokensCache[rowId] = tokenNorms

                val firstTok = tokens[0].normalizedText
                firstTokenIndex.getOrPut(firstTok) { mutableListOf() }.add(entry)

                for (token in tokens) {
                    tokenInvertedIndex.getOrPut(token.normalizedText) { mutableListOf() }.add(entry)
                }
            } else {
                entryTokensCache[rowId] = emptyList()
            }
        }
    }

    /**
     * Retrieves potential candidate records for a source name.
     *
     * إصلاح P2-1: كان الاقتصاص يتم بترتيب إدراج الدلائل — أسماء تتشارك توكناً شائعاً
     * («محمد»...) كانت تُغرق القائمة قبل وصول الهدف الحقيقي فلا يُقيَّم أصلاً.
     * الآن: نجمع مرشحين أوسع ثم نرتبهم بعدد التوكِنات المتقاطعة (تقدير تشابه رخيص)
     * قبل الاقتصاص، فيبقى الأقرب تشابهاً دائماً ضمن القائمة المُقيَّمة.
     */
    fun findCandidates(sourceRawName: String, maxCandidates: Int = 15): List<Pair<Long, String>> {
        val normalizedFull = ArabicNameNormalizer.normalize(sourceRawName, config)
        val tokens = ArabicNameTokenizer.tokenize(sourceRawName, config)

        val candidateSet = LinkedHashSet<Pair<Long, String>>()

        // 1. Exact match candidates
        exactNameIndex[normalizedFull]?.let { candidateSet.addAll(it) }

        // 2. First token matches (strongest signal in Arabic names)
        if (tokens.isNotEmpty()) {
            val firstTok = tokens[0].normalizedText
            firstTokenIndex[firstTok]?.let { candidateSet.addAll(it) }
        }

        // 3. Other token intersections
        if (tokens.size > 1) {
            for (i in 1 until tokens.size) {
                val tok = tokens[i].normalizedText
                tokenInvertedIndex[tok]?.let { list ->
                    candidateSet.addAll(list)
                }
            }
        }

        // Fallback: If index is very small or no candidates found, test with top subset
        if (candidateSet.isEmpty() && allEntries.isNotEmpty()) {
            candidateSet.addAll(allEntries.take(maxCandidates))
            return candidateSet.take(maxCandidates)
        }

        // ترتيب سريع بالتوكِنات المخزنة مسبقاً (O(1) lookup بدلاً من إعادة التقسيم في كل مقارنة)
        val sourceTokenSet = tokens.mapTo(HashSet()) { it.normalizedText }
        val ranked = candidateSet.asSequence()
            .map { entry ->
                val entryTokens = entryTokensCache[entry.first] ?: emptyList()
                var overlap = 0
                val seenTargets = HashSet<String>()
                for (tNorm in entryTokens) {
                    if (sourceTokenSet.contains(tNorm) && seenTargets.add(tNorm)) {
                        overlap++
                    }
                }
                Triple(entry, overlap, entryTokens.size)
            }
            .sortedWith(compareByDescending<Triple<Pair<Long, String>, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
            .take(maxCandidates)
            .toList()

        return ranked
    }
}

