package com.anas.datmatcher.presentation.viewmodel

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anas.datmatcher.data.database.DatabaseBackupManager
import com.anas.datmatcher.data.repository.WorkbookRepository
import com.anas.datmatcher.matching.normalization.MatchingConfigStore
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class AppLanguage {
    SYSTEM, ARABIC, ENGLISH
}

data class SettingsUiState(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val normalizationConfig: NormalizationConfig = NormalizationConfig(),
    val gridFontSize: Float = 14f,
    val showGridlines: Boolean = true,
    val gridFontType: String = "Traditional",
    val userMessage: String? = null
)

class SettingsViewModel(
    application: Application,
    private val workbookRepository: WorkbookRepository
) : AndroidViewModel(application) {

    // استخدام applicationContext بدلاً من Context مباشرة لتجنب تسرب الذاكرة
    private val prefs: SharedPreferences = application.getSharedPreferences("datmatcher_preferences", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(loadInitialSettings())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private fun loadInitialSettings(): SettingsUiState {
        val themeStr = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name
        val themeMode = try { AppThemeMode.valueOf(themeStr) } catch (_: Exception) { AppThemeMode.SYSTEM }

        val langStr = prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.name) ?: AppLanguage.SYSTEM.name
        val language = try { AppLanguage.valueOf(langStr) } catch (_: Exception) { AppLanguage.SYSTEM }

        val normConfig = NormalizationConfig(
            removeDiacritics = prefs.getBoolean(KEY_NORM_DIACRITICS, true),
            normalizeAlef = prefs.getBoolean(KEY_NORM_ALEF, true),
            normalizeTaaMarbuta = prefs.getBoolean(KEY_NORM_TAA, true),
            normalizeYaa = prefs.getBoolean(KEY_NORM_YAA, true),
            handleCompoundNames = prefs.getBoolean(KEY_NORM_COMPOUNDS, true),
            strictOrder = prefs.getBoolean(KEY_NORM_ORDER, true),
            minMatchThreshold = prefs.getFloat(KEY_NORM_THRESHOLD, 0.40f)
        )

        val gridFontSize = prefs.getFloat(KEY_GRID_FONT_SIZE, 14f)
        val showGridlines = prefs.getBoolean(KEY_GRID_SHOW_BORDER, true)
        val gridFontType = prefs.getString(KEY_GRID_FONT_TYPE, "Traditional") ?: "Traditional"

        return SettingsUiState(
            themeMode = themeMode,
            language = language,
            normalizationConfig = normConfig,
            gridFontSize = gridFontSize,
            showGridlines = showGridlines,
            gridFontType = gridFontType
        )
    }

    init {
        // مزامنة مصدر الحقيقة المشترك مع التفضيلات المحفوظة عند الإقلاع
        MatchingConfigStore.update(loadInitialSettings().normalizationConfig)
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
        _uiState.value = _uiState.value.copy(themeMode = mode)
    }

    fun toggleThemeQuick() {
        val nextMode = when (_uiState.value.themeMode) {
            AppThemeMode.LIGHT -> AppThemeMode.DARK
            AppThemeMode.DARK -> AppThemeMode.LIGHT
            AppThemeMode.SYSTEM -> AppThemeMode.DARK
        }
        setThemeMode(nextMode)
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit { putString(KEY_LANGUAGE, language.name) }
        _uiState.value = _uiState.value.copy(language = language)
    }

    fun setGridFontSize(size: Float) {
        val clamped = size.coerceIn(10f, 24f)
        prefs.edit { putFloat(KEY_GRID_FONT_SIZE, clamped) }
        _uiState.value = _uiState.value.copy(gridFontSize = clamped)
    }

    fun toggleGridlines(show: Boolean) {
        prefs.edit { putBoolean(KEY_GRID_SHOW_BORDER, show) }
        _uiState.value = _uiState.value.copy(showGridlines = show)
    }

    fun setGridFontType(fontType: String) {
        prefs.edit { putString(KEY_GRID_FONT_TYPE, fontType) }
        _uiState.value = _uiState.value.copy(gridFontType = fontType)
    }

    fun updateNormalizationConfig(config: NormalizationConfig) {
        saveNormalizationConfig(config)
        // نشر الإعداد للمحرك فوراً
        MatchingConfigStore.update(config)
        _uiState.value = _uiState.value.copy(normalizationConfig = config)
    }

    private fun saveNormalizationConfig(config: NormalizationConfig) {
        prefs.edit {
            putBoolean(KEY_NORM_DIACRITICS, config.removeDiacritics)
            putBoolean(KEY_NORM_ALEF, config.normalizeAlef)
            putBoolean(KEY_NORM_TAA, config.normalizeTaaMarbuta)
            putBoolean(KEY_NORM_YAA, config.normalizeYaa)
            putBoolean(KEY_NORM_COMPOUNDS, config.handleCompoundNames)
            putBoolean(KEY_NORM_ORDER, config.strictOrder)
            putFloat(KEY_NORM_THRESHOLD, config.minMatchThreshold)
        }
    }

    fun toggleDiacritics(enabled: Boolean) {
        val cfg = _uiState.value.normalizationConfig.copy(removeDiacritics = enabled)
        updateNormalizationConfig(cfg)
    }

    fun toggleAlef(enabled: Boolean) {
        val cfg = _uiState.value.normalizationConfig.copy(normalizeAlef = enabled)
        updateNormalizationConfig(cfg)
    }

    fun toggleTaa(enabled: Boolean) {
        val cfg = _uiState.value.normalizationConfig.copy(normalizeTaaMarbuta = enabled)
        updateNormalizationConfig(cfg)
    }

    fun toggleYaa(enabled: Boolean) {
        val cfg = _uiState.value.normalizationConfig.copy(normalizeYaa = enabled)
        updateNormalizationConfig(cfg)
    }

    fun toggleCompounds(enabled: Boolean) {
        val cfg = _uiState.value.normalizationConfig.copy(handleCompoundNames = enabled)
        updateNormalizationConfig(cfg)
    }

    fun togglePreserveOrder(enabled: Boolean) {
        val cfg = _uiState.value.normalizationConfig.copy(strictOrder = enabled)
        updateNormalizationConfig(cfg)
    }

    /** حد أدنى قابل للضبط لنسبة قبول المطابقة، مع حفظ دائم */
    fun setMinMatchThreshold(value: Float) {
        val cfg = _uiState.value.normalizationConfig.copy(
            minMatchThreshold = value.coerceIn(0.1f, 0.9f)
        )
        updateNormalizationConfig(cfg)
    }

    fun backupDatabase(context: Context, targetUri: Uri) {
        viewModelScope.launch {
            val result = DatabaseBackupManager.exportBackupToUri(context, targetUri)
            _uiState.value = _uiState.value.copy(
                userMessage = if (result.isSuccess) "تم إنشاء النسخة الاحتياطية بنجاح" else "فشل إنشاء النسخة الاحتياطية: ${result.exceptionOrNull()?.message}"
            )
        }
    }

    fun restoreDatabase(context: Context, sourceUri: Uri, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val result = DatabaseBackupManager.restoreBackupFromUri(context, sourceUri)
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    userMessage = "تمت استعادة قاعدة البيانات بنجاح"
                )
                onComplete()
            } else {
                _uiState.value = _uiState.value.copy(
                    userMessage = "فشلت الاستعادة: ${result.exceptionOrNull()?.message}"
                )
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            try {
                workbookRepository.clearAllData()
                _uiState.value = _uiState.value.copy(userMessage = "تم مسح جميع البيانات بنجاح")
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل المسح: ${e.message}")
            }
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(userMessage = null)
    }

    companion object {
        private const val KEY_THEME_MODE = "pref_theme_mode"
        private const val KEY_LANGUAGE = "pref_language"
        private const val KEY_NORM_DIACRITICS = "pref_norm_diacritics"
        private const val KEY_NORM_ALEF = "pref_norm_alef"
        private const val KEY_NORM_TAA = "pref_norm_taa"
        private const val KEY_NORM_YAA = "pref_norm_yaa"
        private const val KEY_NORM_COMPOUNDS = "pref_norm_compounds"
        private const val KEY_NORM_ORDER = "pref_norm_order"
        private const val KEY_NORM_THRESHOLD = "pref_norm_threshold"
        private const val KEY_NORM_DATE_STRICT = "pref_norm_date_strict"
        private const val KEY_GRID_FONT_SIZE = "pref_grid_font_size"
        private const val KEY_GRID_SHOW_BORDER = "pref_grid_show_border"
        private const val KEY_GRID_FONT_TYPE = "pref_grid_font_type"
    }
}


