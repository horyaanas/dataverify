package com.anas.datmatcher.matching

import com.anas.datmatcher.matching.index.NameSearchIndex
import com.anas.datmatcher.matching.matcher.ArabicNameMatcher
import com.anas.datmatcher.matching.model.MatchClassification
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import com.anas.datmatcher.matching.tokenizer.ArabicNameTokenizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicNameMatcherTest {

    private val config = NormalizationConfig()

    @Test
    fun testDiacriticsRemoval() {
        val raw = "مُحَمَّدٌ خَالِدُ عَبْدِ اللهِ"
        val tokens = ArabicNameTokenizer.tokenize(raw, config).map { it.normalizedText }
        assertEquals(listOf("محمد", "خالد", "عبدالله"), tokens)
    }

    @Test
    fun testAlefAndTaaNormalization() {
        val raw = "إبراهيم أحمد أسامة حمزة"
        val tokens = ArabicNameTokenizer.tokenize(raw, config).map { it.normalizedText }
        assertEquals(listOf("ابراهيم", "احمد", "اسامه", "حمزه"), tokens)
    }

    @Test
    fun testCompoundNamesMerge() {
        val raw1 = "عبد الرحمن سيف الدين عبد الله"
        val tokens1 = ArabicNameTokenizer.tokenize(raw1, config).map { it.normalizedText }
        assertEquals(listOf("عبدالرحمن", "سيفالدين", "عبدالله"), tokens1)
    }

    @Test
    fun testFullFivePartMatch() {
        val source = "محمد أحمد علي صالح حسن"
        val target = "محمد احمد علي صالح حسن"
        val candidates = listOf(Pair(2L, target))
        val result = ArabicNameMatcher.matchSingle(1L, source, candidates, config)

        assertEquals(MatchClassification.FULL_MATCH, result.matchClassification)
        assertEquals(5, result.matchedPartsCount)
        assertEquals(5, result.totalPartsCount)
        assertEquals(1.0f, result.score, 0.01f)
    }

    @Test
    fun testQuadMatchOutOfFive() {
        val source = "محمد أحمد علي صالح حسن"
        val target = "محمد أحمد علي صالح إبراهيم" // 5th part differs, first 4 parts match
        val candidates = listOf(Pair(2L, target))
        val result = ArabicNameMatcher.matchSingle(1L, source, candidates, config)

        assertEquals(MatchClassification.STRONG_MATCH, result.matchClassification)
        assertEquals(4, result.matchedPartsCount)
        assertEquals(5, result.totalPartsCount)
    }

    @Test
    fun testTripleMatchOutOfFive() {
        val source = "عبد الله محمد أحمد علي الكردي"
        val target = "عبدالله محمد احمد عثمان المصري"
        val candidates = listOf(Pair(2L, target))
        val result = ArabicNameMatcher.matchSingle(1L, source, candidates, config)

        assertEquals(MatchClassification.PARTIAL_MATCH, result.matchClassification)
        assertEquals(3, result.matchedPartsCount)
        assertEquals(5, result.totalPartsCount)
    }

    @Test
    fun testUnmatchedReturnsUnmatched() {
        val source = "محمد علي حسن"
        val candidates = listOf(Pair(2L, "فاطمة الزهراء كريمة"))
        val result = ArabicNameMatcher.matchSingle(1L, source, candidates, config)
        assertEquals(MatchClassification.UNMATCHED, result.matchClassification)
    }

    @Test
    fun testEmptyCandidatesReturnsUnmatched() {
        val result = ArabicNameMatcher.matchSingle(1L, "محمد أحمد", emptyList(), config)
        assertEquals(MatchClassification.UNMATCHED, result.matchClassification)
    }

    @Test
    fun testTwoPartNameFullMatch() {
        val source = "محمد أحمد"
        val target = "محمد احمد"
        val candidates = listOf(Pair(1L, target))
        val result = ArabicNameMatcher.matchSingle(1L, source, candidates, config)
        assertEquals(MatchClassification.FULL_MATCH, result.matchClassification)
        assertEquals(2, result.matchedPartsCount)
    }

    @Test
    fun testDiacriticsNormalizationInMatch() {
        // المصدر مع تشكيل، الهدف بدون تشكيل
        val source = "مُحَمَّد أَحْمَد"
        val target = "محمد احمد"
        val candidates = listOf(Pair(1L, target))
        val result = ArabicNameMatcher.matchSingle(1L, source, candidates, config)
        assertEquals(MatchClassification.FULL_MATCH, result.matchClassification)
    }

    @Test
    fun testIndexCandidateSearch() {
        val dbEntries = listOf(
            Pair(1L, "محمد أحمد علي صالح حسن"),
            Pair(2L, "عبد الله خالد عمر بن الخطاب"),
            Pair(3L, "فاطمة الزهراء علي حسن"),
            Pair(4L, "خالد محمد يوسف إبراهيم")
        )

        val index = NameSearchIndex(config)
        index.buildIndex(dbEntries)

        val candidates = index.findCandidates("محمد احمد علي صالح حسن")
        assertTrue(candidates.any { it.first == 1L })
    }
}

