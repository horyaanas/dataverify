package com.anas.datmatcher.matching

import com.anas.datmatcher.matching.normalization.ArabicNameNormalizer
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit Tests for ArabicNameNormalizer
 */
class ArabicNameNormalizerTest {

    private val defaultConfig = NormalizationConfig()

    @Test
    fun testRemovesDiacritics() {
        val input = "مُحَمَّدٌ"
        val result = ArabicNameNormalizer.normalize(input, defaultConfig)
        assertFalse("يجب إزالة التشكيل", result.any { it in "َُِ" })
        assertEquals("محمد", result.trim())
    }

    @Test
    fun testNormalizesAlefForms() {
        assertEquals("احمد", ArabicNameNormalizer.normalize("أحمد", defaultConfig).trim())
        assertEquals("ابراهيم", ArabicNameNormalizer.normalize("إبراهيم", defaultConfig).trim())
        assertEquals("ادم", ArabicNameNormalizer.normalize("آدم", defaultConfig).trim())
    }

    @Test
    fun testNormalizesTaaMarbuta() {
        val result = ArabicNameNormalizer.normalize("فاطمة", defaultConfig).trim()
        assertTrue("التاء المربوطة يجب أن تصبح هاء", result.endsWith("ه"))
    }

    @Test
    fun testNormalizesAlefMaqsura() {
        val result = ArabicNameNormalizer.normalize("يحيى", defaultConfig).trim()
        assertFalse("ألف المقصورة يجب أن تصبح ياء", result.contains("ى"))
        assertEquals("يحيي", result)
    }

    @Test
    fun testRemovesTatweel() {
        val result = ArabicNameNormalizer.normalize("محمـد", defaultConfig).trim()
        assertFalse("يجب إزالة الطاطويل", result.contains("ـ"))
        assertEquals("محمد", result)
    }

    @Test
    fun testMergesAbdCompounds() {
        assertEquals("عبدالله", ArabicNameNormalizer.normalize("عبد الله", defaultConfig).trim())
        assertEquals("عبدالرحمن", ArabicNameNormalizer.normalize("عبد الرحمن", defaultConfig).trim())
    }

    @Test
    fun testMergesSaifAlDin() {
        assertEquals("سيفالدين", ArabicNameNormalizer.normalize("سيف الدين", defaultConfig).trim())
    }

    @Test
    fun testEmptyStringReturnsEmpty() {
        assertEquals("", ArabicNameNormalizer.normalize("", defaultConfig).trim())
    }

    @Test
    fun testFullNormalizationPipeline() {
        val input = "عَبْدُ الرَّحْمَنِ مُحَمَّدٌ"
        val result = ArabicNameNormalizer.normalize(input, defaultConfig)
        assertTrue("يجب دمج عبد الرحمن", result.contains("عبدالرحمن"))
        assertFalse("يجب إزالة التشكيل", result.any { it in "َُِّ" })
    }

    @Test
    fun testDisabledAlefNormalization() {
        val config = defaultConfig.copy(normalizeAlef = false)
        val result = ArabicNameNormalizer.normalize("أحمد", config)
        assertEquals("أحمد", result.trim())
    }
}
