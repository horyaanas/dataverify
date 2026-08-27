package com.anas.datmatcher.matching.normalization

data class NormalizationConfig(
    val removeDiacritics: Boolean = true,
    val normalizeAlef: Boolean = true,
    val normalizeTaaMarbuta: Boolean = true,
    val normalizeYaa: Boolean = true,
    val removeTatweel: Boolean = true,
    val handleCompoundNames: Boolean = true,
    // normalizePrefixes أُدمج داخل handleCompoundNames في ArabicNameNormalizer
    val removePunctuation: Boolean = true,

    // إصلاح P1-3: كان العلم معروضاً في الإعدادات دون أي أثر — الآن يتحكم فعلياً في خوارزمية المطابقة
    // true  = مطابقة بادئة متتالية صارمة (محمد أحمد علي يطابق محمد أحمد سالم لكن ليس محمد سالم أحمد)
    // false = مطابقة تقاطع التوكنات (الترتيب لا يهم، يكفي تعدد الأجزاء المشتركة)
    val strictOrder: Boolean = true,

    /** أدنى درجة تُعتبر بعدها النتيجة «مطابقة» (0..1) — كانت قيمة ثابتة بالكود وأصبحت قابلة للضبط */
    val minMatchThreshold: Float = 0.5f,

    /** فرق الدرجة الأدنى بين أفضل مرشحين لتجنب الغموض (كانت ثابتة 0.05f داخل المحرك) */
    val ambiguityScoreGap: Float = 0.05f,

    /** أدنى درجة للمرشح الثاني كي يُعتبر الغموض قائماً (كانت ثابتة 0.75f داخل المحرك) */
    val ambiguityMinSecondScore: Float = 0.75f,

    val maxCandidatesPerName: Int = 3
)
