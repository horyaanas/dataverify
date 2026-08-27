package com.anas.datmatcher.matching.normalization

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * مصدر الحقيقة الوحيد لإعدادات محرك المطابقة.
 *
 * الخلفية (P1-2): كان SettingsViewModel يحفظ NormalizationConfig في SharedPreferences،
 * لكن startComparison() كانت تُستدعى دائماً بالقيم الافتراضية — ما يفعله المستخدم
 * في شاشة الإعدادات لم يكن يؤثر على نتائج المقارنة إطلاقاً.
 *
 * الاستخدام:
 *  - SettingsViewModel يكتب عبر [update] بعد كل تغيير (وبذلك تبقى SharedPreferences للتفضيلات الدائمة).
 *  - ComparisonViewModel.startComparison() يقرأ [config] الحالية بدل الافتراضي.
 */
object MatchingConfigStore {

    private val _config = MutableStateFlow(NormalizationConfig())

    /** الإعداد الفعّال حالياً — يُقرأ عند بدء كل مقارنة. */
    val config: StateFlow<NormalizationConfig> = _config.asStateFlow()

    /** القيمة اللحظية (للاستخدام المتزامن داخل دوال non-suspend). */
    fun current(): NormalizationConfig = _config.value

    /** يستدعيه SettingsViewModel بعد أي تعديل من المستخدم أو عند تحميل التفضيلات المحفوظة. */
    fun update(config: NormalizationConfig) {
        _config.value = config
    }
}
