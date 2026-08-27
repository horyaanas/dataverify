package com.anas.datmatcher.matching

import com.anas.datmatcher.matching.index.NameSearchIndex
import com.anas.datmatcher.matching.matcher.ArabicNameMatcher
import com.anas.datmatcher.matching.model.MatchClassification
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * إصلاح P2-1: كان الفهرس يقتص المرشحين بترتيب الإدراج، فأسماء تتشارك توكناً شائعاً
 * («محمد»...) تغرق القائمة ولا يُقيَّم الهدف الحقيقي أصلاً.
 */
class NameSearchIndexRecallTest {

    private val config = NormalizationConfig()

    @Test
    fun `target buried under common first name is still retrieved`() {
        // 400 اسم تبدأ بـ «محمد» + هدف واحد مدفون بينها يتشارك معه فقط التوكنات الأخيرة
        val entries = mutableListOf<Pair<Long, String>>()
        val firsts = listOf("محمد", "احمد", "علي", "خالد", "عمر")
        val middles = listOf("عبدالله", "سعيد", "يوسف", "طارق", "بدر", "سالم", "راشد", "فهد")
        val lasts = listOf("الشمري", "العتيبي", "القحطاني", "الدوسري", "الحربي", "الزهراني")

        var id = 1L
        val rnd = Random(42)
        repeat(400) {
            val f = firsts[rnd.nextInt(firsts.size)]
            val m1 = middles[rnd.nextInt(middles.size)]
            val m2 = middles[rnd.nextInt(middles.size)]
            val l = lasts[rnd.nextInt(lasts.size)]
            entries.add(Pair(id++, "$f $m1 $m2 $l"))
        }

        val targetName = "محمد سالم راشد الحربي"
        entries.add(Pair(9999L, targetName))

        val index = NameSearchIndex(config)
        index.buildIndex(entries)

        val candidates = index.findCandidates(targetName, maxCandidates = 15)
        assertTrue(
            "الهدف المدفون تحت اسم أول شائع يجب أن يُسترجع ضمن المرشحين",
            candidates.any { it.first == 9999L }
        )
    }

    @Test
    fun `recall stays high on synthetic corpus`() {
        // مئات الأسماء الاصطناعية: الهدف موجود في الفهرس → يجب أن يصل ضمن المرشحين في الغالبية
        val rnd = Random(7)
        val firsts = listOf("محمد", "احمد", "عبدالله", "علي", "خالد", "سالم", "نور", "فاطمة", "مريم", "سارة")
        val fathers = listOf("ابراهيم", "يوسف", "عمر", "زيد", "بكر", "هلال", "غالب", "ماجد")
        val grandfathers = listOf("عثمان", "عباس", "حمزة", "صالح", "ناصر", "وليد")
        val families = listOf("العنزي", "الشمري", "الغامدي", "السبيعي", "المطيري", "العجمي")

        fun randomName(): String =
            "${firsts[rnd.nextInt(firsts.size)]} ${fathers[rnd.nextInt(fathers.size)]} ${grandfathers[rnd.nextInt(grandfathers.size)]} ${families[rnd.nextInt(families.size)]}"

        val corpus = (1L..500L).associateWith { randomName() }
        val index = NameSearchIndex(config)
        index.buildIndex(corpus.entries.map { it.key to it.value })

        var found = 0
        var total = 0
        for ((id, name) in corpus) {
            if (id % 5 != 0L) continue // عينة كل خمس
            total++
            val candidates = index.findCandidates(name, maxCandidates = 15)
            if (candidates.any { it.first == id }) found++
        }

        val recall = found.toFloat() / total.toFloat()
        assertTrue("recall=$recall أقل من المتوقع — استرجاع الفهرس ضعيف", recall >= 0.95f)
    }
}

/** إصلاح P1-3: strictOrder صار له أثر فعلي في الخوارزمية */
class StrictOrderMatchingTest {

    private val config = NormalizationConfig()

    @Test
    fun `relaxed mode matches reordered parts that strict mode rejects`() {
        val source = "محمد أحمد علي"
        val target = "محمد علي أحمد" // نفس الأجزاء بترتيب مختلف

        val strictResult = ArabicNameMatcher.matchSingle(
            1L, source, listOf(Pair(2L, target)),
            config.copy(strictOrder = true)
        )
        org.junit.Assert.assertNotEquals("الوضع الصارم: الترتيب مخالف → لا تطابق تام",
            MatchClassification.FULL_MATCH, strictResult.matchClassification)

        val relaxedResult = ArabicNameMatcher.matchSingle(
            1L, source, listOf(Pair(2L, target)),
            config.copy(strictOrder = false)
        )
        assertEquals("الوضع المتساهل: نفس الأجزاء مهما كان الترتيب → تطابق تام",
            MatchClassification.FULL_MATCH, relaxedResult.matchClassification)
        assertEquals(3, relaxedResult.matchedPartsCount)
    }

    @Test
    fun `ambiguity constants follow config`() {
        val source = "محمد أحمد علي"
        val c1 = Pair(10L, "محمد أحمد علي صالح")   // قوي
        val c2 = Pair(11L, "محمد أحمد علي حسن")    // قوي بنفس الدرجة تقريباً

        // حد أدنى مرتفع جداً للدرجة الثانية (0.99f) → لا غموض لأن درجة الثاني (0.85) أقل من 0.99
        val noAmb = ArabicNameMatcher.matchSingle(
            1L, source, listOf(c1, c2),
            config.copy(ambiguityMinSecondScore = 0.99f)
        )
        org.junit.Assert.assertNotEquals(MatchClassification.AMBIGUOUS_MATCH, noAmb.matchClassification)

        // حد أدنى معتدل (0.5f) وفجوة تكفي (0.1f) → غموض
        val amb = ArabicNameMatcher.matchSingle(
            1L, source, listOf(c1, c2),
            config.copy(ambiguityMinSecondScore = 0.5f, ambiguityScoreGap = 0.1f)
        )
        assertEquals(MatchClassification.AMBIGUOUS_MATCH, amb.matchClassification)
    }
}
