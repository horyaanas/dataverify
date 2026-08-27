package com.anas.datmatcher.presentation.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anas.datmatcher.data.database.entity.ColumnEntity
import com.anas.datmatcher.data.database.entity.ComparisonResultEntity
import com.anas.datmatcher.data.database.entity.SavedComparisonEntity
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import com.anas.datmatcher.data.excel.ExcelReader
import com.anas.datmatcher.data.repository.ComparisonRepository
import com.anas.datmatcher.data.repository.WorkbookRepository
import com.anas.datmatcher.matching.model.MatchClassification
import com.anas.datmatcher.matching.model.NameMatchResult
import com.anas.datmatcher.matching.model.TokenMatchDetail
import com.anas.datmatcher.matching.normalization.MatchingConfigStore
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface ComparisonStep {
    object SelectSource : ComparisonStep
    object SelectTarget : ComparisonStep
    object SelectColumns : ComparisonStep
    object Running : ComparisonStep
    object Results : ComparisonStep
    object ProcessResults : ComparisonStep
}

data class ComparisonUiState(
    val currentStep: ComparisonStep = ComparisonStep.SelectSource,
    val workbooks: List<WorkbookEntity> = emptyList(),

    // Source Selection
    val selectedSourceWorkbook: WorkbookEntity? = null,
    val sourceWorksheets: List<WorksheetEntity> = emptyList(),
    val selectedSourceWorksheet: WorksheetEntity? = null,
    val sourceColumns: List<ColumnEntity> = emptyList(),
    val selectedSourceColIndex: Int? = null,
    val isImportingSource: Boolean = false,

    // Target Selection
    val selectedTargetWorkbook: WorkbookEntity? = null,
    val targetWorksheets: List<WorksheetEntity> = emptyList(),
    val selectedTargetWorksheet: WorksheetEntity? = null,
    val targetColumns: List<ColumnEntity> = emptyList(),
    val selectedTargetColIndex: Int? = null,

    // Running state
    val isRunning: Boolean = false,
    val progressProcessed: Int = 0,
    val progressTotal: Int = 0,
    val matchesFound: Int = 0,
    val progressPercent: Float = 0f,

    // Results state
    val rawResults: List<NameMatchResult> = emptyList(),
    val filteredResults: List<NameMatchResult> = emptyList(),
    val selectedFilter: MatchClassification? = null,
    val resultsSearchQuery: String = "",
    val selectedResultDetail: NameMatchResult? = null,

    // Processing & Export Customization
    val selectedMatchTypesForExport: Set<MatchClassification> = setOf(
        MatchClassification.FULL_MATCH,
        MatchClassification.STRONG_MATCH,
        MatchClassification.PARTIAL_MATCH,
        MatchClassification.UNMATCHED,
        MatchClassification.AMBIGUOUS_MATCH
    ),
    val selectedSourceColsForExport: Set<Int> = emptySet(),
    val selectedTargetColsForExport: Set<Int> = emptySet(),
    val includeMatchMetadata: Boolean = true,
    val processedResultHeaders: List<String> = emptyList(),
    val processedResultRows: List<List<String>> = emptyList(),

    val isSaved: Boolean = false,
    val savedComparisonId: Long? = null,
    val savedWorkbookId: Long? = null,
    val showSaveDialog: Boolean = false,
    val saveTitleInput: String = "",
    val showExportOptionsDialog: Boolean = false,
    val exportResultDialog: com.anas.datmatcher.data.excel.ExportResult? = null,
    val userMessage: String? = null,
    val exportedFile: File? = null
)

class ComparisonViewModel(
    private val workbookRepository: WorkbookRepository,
    private val comparisonRepository: ComparisonRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ComparisonUiState())
    val uiState: StateFlow<ComparisonUiState> = _uiState.asStateFlow()

    val savedComparisons: StateFlow<List<SavedComparisonEntity>> = comparisonRepository.savedComparisons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var comparisonJob: Job? = null

    init {
        loadWorkbooks()
    }

    private var loadWorkbooksJob: kotlinx.coroutines.Job? = null

    fun loadWorkbooks() {
        loadWorkbooksJob?.cancel()
        loadWorkbooksJob = viewModelScope.launch {
            workbookRepository.allWorkbooks.collect { wbs ->
                _uiState.value = _uiState.value.copy(workbooks = wbs)
            }
        }
    }

    fun importSourceFileFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isImportingSource = true, userMessage = "جاري قراءة واستيراد ملف المصدر...")
            try {
                var fileName = "كشف_المصدر.xlsx"
                var fileSize = 0L
                try {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIdx != -1) {
                                val name = cursor.getString(nameIdx)
                                if (!name.isNullOrBlank()) fileName = name
                            }
                            if (sizeIdx != -1) fileSize = cursor.getLong(sizeIdx)
                        }
                    }
                } catch (_: Exception) {
                    fileName = uri.lastPathSegment ?: "كشف_المصدر.xlsx"
                }

                val parsed = ExcelReader.readWorkbookFull(
                    context = context,
                    uri = uri,
                    fileName = fileName
                )

                val wbId = workbookRepository.importParsedWorkbook(parsed) { _, _, _ -> }
                val newWb = workbookRepository.getWorkbook(wbId)
                if (newWb != null) {
                    selectSourceWorkbook(newWb)
                    _uiState.value = _uiState.value.copy(
                        isImportingSource = false,
                        userMessage = "تم استيراد ${newWb.name} بنجاح ككشف مصدر!"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        isImportingSource = false,
                        userMessage = "تعذر تحميل الكشف بعد الحفظ"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isImportingSource = false,
                    userMessage = "فشل استيراد الملف: ${e.localizedMessage ?: e.message}"
                )
            }
        }
    }

    fun loadDemoSourceFile(context: Context) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isImportingSource = true, userMessage = "جاري إنشاء كشف المصدر النموذجي...")
            try {
                val demoDir = File(context.cacheDir, "demo_compare").apply { mkdirs() }
                val demoFile = File(demoDir, "كشف_مطابقة_المرشحين_2026.xlsx")
                val sheet = com.anas.datmatcher.data.excel.ExcelWriter.ExportSheet(
                    sheetName = "كشف المرشحين للمطابقة",
                    headers = listOf("الرقم", "اسم المرشح الكامل", "الجهة", "تاريخ الطلب", "الحالة"),
                    rows = listOf(
                        listOf("1", "محمد عبدالله القحطاني", "فرع الرياض", "2026-03-01", "قيد التدقيق"),
                        listOf("2", "احمد ابراهيم الشهري", "فرع جدة", "2026-03-02", "قيد التدقيق"),
                        listOf("3", "فاطمة على العتيبي", "فرع الدمام", "2026-03-03", "قيد التدقيق"),
                        listOf("4", "سارة خالد السبيعي", "فرع الرياض", "2026-03-04", "قيد التدقيق"),
                        listOf("5", "عبد الرحمن فهد الدوسري", "فرع مكة", "2026-03-05", "قيد التدقيق"),
                        listOf("6", "مريم يوسف ناصر", "فرع المدينة", "2026-03-06", "قيد التدقيق"),
                        listOf("7", "خالد وليد الشمرى", "فرع تبوك", "2026-03-07", "قيد التدقيق"),
                        listOf("8", "نوره سلطان العمري", "فرع أبها", "2026-03-08", "قيد التدقيق"),
                        listOf("9", "طارق زياد بن منصور السعدي", "فرع الرياض", "2026-03-09", "قيد التدقيق"),
                        listOf("10", "ياسر محمود العبداللات", "فرع الشرقية", "2026-03-10", "قيد التدقيق")
                    )
                )
                com.anas.datmatcher.data.excel.ExcelWriter.exportToXlsxFile(demoFile, listOf(sheet))

                val parsed = ExcelReader.readWorkbookFull(
                    context = context,
                    uri = Uri.fromFile(demoFile),
                    fileName = demoFile.name
                )
                val wbId = workbookRepository.importParsedWorkbook(parsed) { _, _, _ -> }
                val newWb = workbookRepository.getWorkbook(wbId)
                if (newWb != null) {
                    selectSourceWorkbook(newWb)
                    _uiState.value = _uiState.value.copy(
                        isImportingSource = false,
                        userMessage = "تم إنشاء واستيراد كشف المرشحين النموذجي بنجاح!"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isImportingSource = false,
                    userMessage = "فشل إنشاء الملف النموذجي: ${e.message}"
                )
            }
        }
    }

    fun selectSourceWorkbook(wb: WorkbookEntity) {
        viewModelScope.launch {
            // استخدام first() بدلاً من collect {} لتجنب تسرب الـ Flow:
            // collect {} يُبقي الـ coroutine حياً للأبد مما يُسبب تراكم subscriptions
            val sList = workbookRepository.getWorksheets(wb.id).first()
            _uiState.value = _uiState.value.copy(
                selectedSourceWorkbook = wb,
                sourceWorksheets = sList,
                selectedSourceWorksheet = sList.firstOrNull()
            )
            sList.firstOrNull()?.let { selectSourceWorksheet(it) }
        }
    }

    fun selectSourceWorksheet(ws: WorksheetEntity) {
        viewModelScope.launch {
            val cols = workbookRepository.getColumnsSync(ws.id)
            val defaultNameCol = cols.find { it.columnName.contains("اسم") || it.columnName.contains("name", ignoreCase = true) }?.columnIndex
                ?: cols.firstOrNull()?.columnIndex

            _uiState.value = _uiState.value.copy(
                selectedSourceWorksheet = ws,
                sourceColumns = cols,
                selectedSourceColIndex = defaultNameCol,
                selectedSourceColsForExport = cols.map { it.columnIndex }.toSet()
            )
        }
    }

    fun selectSourceColumn(colIndex: Int) {
        _uiState.value = _uiState.value.copy(selectedSourceColIndex = colIndex)
    }

    fun proceedToSelectTarget() {
        if (_uiState.value.selectedSourceWorksheet == null) {
            _uiState.value = _uiState.value.copy(userMessage = "يرجى اختيار ورقة كشف المصدر أولاً")
            return
        }
        // If target workbook not chosen yet, auto-select a different workbook if available
        if (_uiState.value.selectedTargetWorkbook == null) {
            val otherWb = _uiState.value.workbooks.find { it.id != _uiState.value.selectedSourceWorkbook?.id }
                ?: _uiState.value.workbooks.firstOrNull()
            if (otherWb != null) {
                selectTargetWorkbook(otherWb)
            }
        }
        _uiState.value = _uiState.value.copy(
            currentStep = ComparisonStep.SelectTarget,
            userMessage = null
        )
    }

    fun selectTargetWorkbook(wb: WorkbookEntity) {
        viewModelScope.launch {
            // استخدام first() بدلاً من collect {} لتجنب تسرب الـ Flow
            val sList = workbookRepository.getWorksheets(wb.id).first()
            _uiState.value = _uiState.value.copy(
                selectedTargetWorkbook = wb,
                targetWorksheets = sList,
                selectedTargetWorksheet = sList.firstOrNull()
            )
            sList.firstOrNull()?.let { selectTargetWorksheet(it) }
        }
    }

    fun selectTargetWorksheet(ws: WorksheetEntity) {
        viewModelScope.launch {
            val cols = workbookRepository.getColumnsSync(ws.id)
            val defaultNameCol = cols.find { it.columnName.contains("اسم") || it.columnName.contains("name", ignoreCase = true) }?.columnIndex
                ?: cols.firstOrNull()?.columnIndex

            _uiState.value = _uiState.value.copy(
                selectedTargetWorksheet = ws,
                targetColumns = cols,
                selectedTargetColIndex = defaultNameCol,
                selectedTargetColsForExport = cols.map { it.columnIndex }.toSet()
            )
        }
    }

    fun selectTargetColumn(colIndex: Int) {
        _uiState.value = _uiState.value.copy(selectedTargetColIndex = colIndex)
    }

    fun proceedToSelectColumns() {
        if (_uiState.value.selectedTargetWorksheet == null) {
            _uiState.value = _uiState.value.copy(userMessage = "يرجى اختيار ورقة قاعدة البيانات للمقارنة")
            return
        }
        _uiState.value = _uiState.value.copy(
            currentStep = ComparisonStep.SelectColumns,
            userMessage = null
        )
    }

    fun startComparison() {
        val sWs = _uiState.value.selectedSourceWorksheet ?: return
        val sCol = _uiState.value.selectedSourceColIndex ?: return
        val tWs = _uiState.value.selectedTargetWorksheet ?: return
        val tCol = _uiState.value.selectedTargetColIndex ?: return

        // إصلاح P1-2: استخدام إعداد المستخدم الفعلي من شاشة الإعدادات
        // بدل القيم الافتراضية التي كانت تُتجاهل تفضيلاته تماماً
        val config = MatchingConfigStore.current()

        _uiState.value = _uiState.value.copy(
            currentStep = ComparisonStep.Running,
            isRunning = true,
            progressProcessed = 0,
            progressTotal = 0,
            matchesFound = 0,
            progressPercent = 0f,
            userMessage = null
        )

        comparisonJob = viewModelScope.launch {
            try {
                val results = comparisonRepository.runComparison(
                    sourceWorksheetId = sWs.id,
                    sourceColIndex = sCol,
                    targetWorksheetId = tWs.id,
                    targetColIndex = tCol,
                    config = config
                ) { processed, total, matches ->
                    val pct = if (total > 0) processed.toFloat() / total.toFloat() else 0f
                    _uiState.value = _uiState.value.copy(
                        progressProcessed = processed,
                        progressTotal = total,
                        matchesFound = matches,
                        progressPercent = pct
                    )
                }

                _uiState.value = _uiState.value.copy(
                    isRunning = false,
                    currentStep = ComparisonStep.Results,
                    rawResults = results,
                    filteredResults = results,
                    saveTitleInput = "مطابقة ${_uiState.value.selectedSourceWorkbook?.name ?: "المصدر"} مع ${_uiState.value.selectedTargetWorkbook?.name ?: "القاعدة"}",
                    selectedSourceColsForExport = _uiState.value.sourceColumns.map { it.columnIndex }.toSet(),
                    selectedTargetColsForExport = _uiState.value.targetColumns.map { it.columnIndex }.toSet()
                )
                recomputeProcessedPreview()
            } catch (e: kotlinx.coroutines.CancellationException) {
                // إلغاء مشروع من المستخدم — لا يُعتبر فشلاً ولا يُبتلع
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isRunning = false,
                    currentStep = ComparisonStep.SelectColumns,
                    userMessage = "فشل تنفيذ المقارنة: ${e.message}"
                )
            }
        }
    }

    fun cancelComparison() {
        comparisonJob?.cancel()
        _uiState.value = _uiState.value.copy(
            isRunning = false,
            currentStep = ComparisonStep.SelectColumns,
            userMessage = "تم إلغاء المقارنة"
        )
    }

    fun onResultsFilterChanged(filter: MatchClassification?) {
        _uiState.value = _uiState.value.copy(selectedFilter = filter)
        applyResultsFilter()
    }

    fun onResultsSearchChanged(query: String) {
        _uiState.value = _uiState.value.copy(resultsSearchQuery = query)
        applyResultsFilter()
    }

    private fun applyResultsFilter() {
        val filter = _uiState.value.selectedFilter
        val query = _uiState.value.resultsSearchQuery.trim()

        var list = _uiState.value.rawResults
        if (filter != null) {
            list = list.filter { it.matchClassification == filter }
        }
        if (query.isNotBlank()) {
            list = list.filter {
                it.sourceRawName.contains(query, ignoreCase = true) ||
                        (it.matchedRawName?.contains(query, ignoreCase = true) == true)
            }
        }
        _uiState.value = _uiState.value.copy(filteredResults = list)
    }

    fun openResultDetail(result: NameMatchResult) {
        _uiState.value = _uiState.value.copy(selectedResultDetail = result)
    }

    fun closeResultDetail() {
        _uiState.value = _uiState.value.copy(selectedResultDetail = null)
    }

    fun goToProcessResults() {
        recomputeProcessedPreview()
        _uiState.value = _uiState.value.copy(currentStep = ComparisonStep.ProcessResults)
    }

    fun toggleExportMatchType(type: MatchClassification) {
        val current = _uiState.value.selectedMatchTypesForExport.toMutableSet()
        if (current.contains(type)) {
            if (current.size > 1) current.remove(type)
        } else {
            current.add(type)
        }
        _uiState.value = _uiState.value.copy(selectedMatchTypesForExport = current)
        recomputeProcessedPreview()
    }

    fun toggleExportSourceCol(colIndex: Int) {
        val current = _uiState.value.selectedSourceColsForExport.toMutableSet()
        if (current.contains(colIndex)) {
            current.remove(colIndex)
        } else {
            current.add(colIndex)
        }
        _uiState.value = _uiState.value.copy(selectedSourceColsForExport = current)
        recomputeProcessedPreview()
    }

    fun toggleAllSourceCols(selectAll: Boolean) {
        val all = if (selectAll) _uiState.value.sourceColumns.map { it.columnIndex }.toSet() else emptySet()
        _uiState.value = _uiState.value.copy(selectedSourceColsForExport = all)
        recomputeProcessedPreview()
    }

    fun toggleExportTargetCol(colIndex: Int) {
        val current = _uiState.value.selectedTargetColsForExport.toMutableSet()
        if (current.contains(colIndex)) {
            current.remove(colIndex)
        } else {
            current.add(colIndex)
        }
        _uiState.value = _uiState.value.copy(selectedTargetColsForExport = current)
        recomputeProcessedPreview()
    }

    fun toggleAllTargetCols(selectAll: Boolean) {
        val all = if (selectAll) _uiState.value.targetColumns.map { it.columnIndex }.toSet() else emptySet()
        _uiState.value = _uiState.value.copy(selectedTargetColsForExport = all)
        recomputeProcessedPreview()
    }

    fun toggleIncludeMatchMetadata(include: Boolean) {
        _uiState.value = _uiState.value.copy(includeMatchMetadata = include)
        recomputeProcessedPreview()
    }

    private fun recomputeProcessedPreview() {
        val st = _uiState.value
        val sourceCols = st.sourceColumns.filter { st.selectedSourceColsForExport.contains(it.columnIndex) }
        val targetCols = st.targetColumns.filter { st.selectedTargetColsForExport.contains(it.columnIndex) }

        val headers = mutableListOf<String>()
        headers.add("م")

        sourceCols.forEach { sc ->
            headers.add("[المصدر] ${sc.columnName}")
        }

        if (st.includeMatchMetadata) {
            headers.add("نوع المطابقة")
            headers.add("نسبة التطابق")
            headers.add("درجة التدقيق")
        }

        targetCols.forEach { tc ->
            headers.add("[القاعدة] ${tc.columnName}")
        }

        val filteredByTypes = st.rawResults.filter { st.selectedMatchTypesForExport.contains(it.matchClassification) }

        val rows = filteredByTypes.mapIndexed { idx, item ->
            val row = mutableListOf<String>()
            row.add((idx + 1).toString())

            // Source cells
            sourceCols.forEach { sc ->
                val cell = item.sourceRowData?.get(sc.columnIndex)
                    ?: if (sc.columnIndex == st.selectedSourceColIndex) item.sourceRawName else ""
                row.add(cell)
            }

            // Match metadata
            if (st.includeMatchMetadata) {
                row.add(item.matchClassification.titleAr)
                row.add("${(item.score * 100).toInt()}%")
                row.add(item.matchLevelDescription)
            }

            // Target cells
            targetCols.forEach { tc ->
                val cell = item.matchedRowData?.get(tc.columnIndex)
                    ?: if (tc.columnIndex == st.selectedTargetColIndex) (item.matchedRawName ?: "") else ""
                row.add(cell)
            }

            row
        }

        _uiState.value = _uiState.value.copy(
            processedResultHeaders = headers,
            processedResultRows = rows
        )
    }

    fun openSaveDialog() {
        _uiState.value = _uiState.value.copy(showSaveDialog = true)
    }

    fun onSaveTitleInputChanged(title: String) {
        _uiState.value = _uiState.value.copy(saveTitleInput = title)
    }

    fun executeSaveProcessedToDatabase() {
        val title = _uiState.value.saveTitleInput.trim().ifEmpty { "نتائج المقارنة ${System.currentTimeMillis() % 10000}" }
        val headers = _uiState.value.processedResultHeaders
        val rows = _uiState.value.processedResultRows

        if (headers.isEmpty() || rows.isEmpty()) {
            _uiState.value = _uiState.value.copy(userMessage = "لا توجد نتائج لحفظها!")
            return
        }

        viewModelScope.launch {
            try {
                val newWbId = comparisonRepository.saveProcessedResultsAsWorkbook(
                    title = title,
                    headers = headers,
                    rows = rows
                )
                _uiState.value = _uiState.value.copy(
                    showSaveDialog = false,
                    isSaved = true,
                    savedWorkbookId = newWbId,
                    userMessage = "تم حفظ النتائج المعالجة في قاعدة بيانات التطبيق بنجاح!"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    showSaveDialog = false,
                    userMessage = "فشل حفظ النتائج في قاعدة البيانات: ${e.message}"
                )
            }
        }
    }

    fun openExportOptionsDialog() {
        _uiState.value = _uiState.value.copy(showExportOptionsDialog = true)
    }

    fun dismissExportOptionsDialog() {
        _uiState.value = _uiState.value.copy(showExportOptionsDialog = false)
    }

    fun dismissExportResultDialog() {
        _uiState.value = _uiState.value.copy(exportResultDialog = null)
    }

    fun exportProcessedToDownloads(context: android.content.Context) {
        val title = _uiState.value.saveTitleInput.trim().ifEmpty { "نتائج_المطابقة" }
        val headers = _uiState.value.processedResultHeaders
        val rows = _uiState.value.processedResultRows

        if (headers.isEmpty() || rows.isEmpty()) {
            _uiState.value = _uiState.value.copy(userMessage = "لا توجد نتائج لتصديرها!")
            return
        }

        viewModelScope.launch {
            try {
                val sheets = comparisonRepository.buildCustomExportSheets(title, headers, rows)
                val result = com.anas.datmatcher.data.excel.ExcelExportManager.exportToDownloads(context, title, sheets)
                if (result.success) {
                    _uiState.value = _uiState.value.copy(
                        exportResultDialog = result,
                        userMessage = "تم تصدير الملف بنجاح إلى التحميلات (${rows.size} سجل)"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${result.errorMessage}")
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير إلى Excel: ${e.message}")
            }
        }
    }

    fun exportProcessedToCustomUri(context: android.content.Context, targetUri: android.net.Uri) {
        val title = _uiState.value.saveTitleInput.trim().ifEmpty { "نتائج_المطابقة" }
        val headers = _uiState.value.processedResultHeaders
        val rows = _uiState.value.processedResultRows

        if (headers.isEmpty() || rows.isEmpty()) {
            _uiState.value = _uiState.value.copy(userMessage = "لا توجد نتائج لتصديرها!")
            return
        }

        viewModelScope.launch {
            try {
                val sheets = comparisonRepository.buildCustomExportSheets(title, headers, rows)
                val result = com.anas.datmatcher.data.excel.ExcelExportManager.exportToCustomUri(context, targetUri, sheets)
                if (result.success) {
                    _uiState.value = _uiState.value.copy(
                        exportResultDialog = result,
                        userMessage = "تم حفظ الملف بنجاح في المسار المحدد"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${result.errorMessage}")
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${e.message}")
            }
        }
    }

    fun exportProcessedAndShare(context: android.content.Context) {
        val title = _uiState.value.saveTitleInput.trim().ifEmpty { "نتائج_المطابقة" }
        val headers = _uiState.value.processedResultHeaders
        val rows = _uiState.value.processedResultRows

        if (headers.isEmpty() || rows.isEmpty()) {
            _uiState.value = _uiState.value.copy(userMessage = "لا توجد نتائج لتصديرها!")
            return
        }

        viewModelScope.launch {
            try {
                val sheets = comparisonRepository.buildCustomExportSheets(title, headers, rows)
                val result = com.anas.datmatcher.data.excel.ExcelExportManager.exportToDownloads(context, title, sheets)
                if (result.success && result.uri != null) {
                    com.anas.datmatcher.data.excel.ExcelExportManager.shareFile(context, result.uri)
                } else {
                    _uiState.value = _uiState.value.copy(userMessage = "فشل إنشاء الملف للمشاركة")
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل المشاركة: ${e.message}")
            }
        }
    }

    fun exportRawResultsToDownloads(context: android.content.Context) {
        val results = _uiState.value.rawResults
        if (results.isEmpty()) {
            _uiState.value = _uiState.value.copy(userMessage = "لا توجد نتائج لتصديرها!")
            return
        }
        val title = _uiState.value.saveTitleInput.trim().ifEmpty { "نتائج_المقارنة_الشاملة" }

        viewModelScope.launch {
            try {
                val sheets = comparisonRepository.buildResultsExportSheets(results)
                val result = com.anas.datmatcher.data.excel.ExcelExportManager.exportToDownloads(context, title, sheets)
                if (result.success) {
                    _uiState.value = _uiState.value.copy(
                        exportResultDialog = result,
                        userMessage = "تم تصدير ملف النتائج إلى التحميلات"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${result.errorMessage}")
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${e.message}")
            }
        }
    }

    fun exportRawResultsToCustomUri(context: android.content.Context, targetUri: android.net.Uri) {
        val results = _uiState.value.rawResults
        if (results.isEmpty()) return
        val sheets = comparisonRepository.buildResultsExportSheets(results)
        viewModelScope.launch {
            try {
                val result = com.anas.datmatcher.data.excel.ExcelExportManager.exportToCustomUri(context, targetUri, sheets)
                if (result.success) {
                    _uiState.value = _uiState.value.copy(
                        exportResultDialog = result,
                        userMessage = "تم حفظ الملف بنجاح"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${result.errorMessage}")
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${e.message}")
            }
        }
    }

    fun exportRawResultsAndShare(context: android.content.Context) {
        val results = _uiState.value.rawResults
        if (results.isEmpty()) return
        val title = _uiState.value.saveTitleInput.trim().ifEmpty { "نتائج_المقارنة" }
        viewModelScope.launch {
            try {
                val sheets = comparisonRepository.buildResultsExportSheets(results)
                val result = com.anas.datmatcher.data.excel.ExcelExportManager.exportToDownloads(context, title, sheets)
                if (result.success && result.uri != null) {
                    com.anas.datmatcher.data.excel.ExcelExportManager.shareFile(context, result.uri)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل المشاركة: ${e.message}")
            }
        }
    }

    fun exportProcessedToExcel(cacheDir: File) {
        val title = _uiState.value.saveTitleInput.trim().ifEmpty { "نتائج_المطابقة" }
        val headers = _uiState.value.processedResultHeaders
        val rows = _uiState.value.processedResultRows

        if (headers.isEmpty() || rows.isEmpty()) {
            _uiState.value = _uiState.value.copy(userMessage = "لا توجد نتائج لتصديرها!")
            return
        }

        viewModelScope.launch {
            try {
                val cleanFileName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                val file = File(cacheDir, "${cleanFileName}_${System.currentTimeMillis()}.xlsx")
                comparisonRepository.exportCustomResultsToExcel(
                    outputFile = file,
                    sheetTitle = title,
                    headers = headers,
                    rows = rows
                )
                _uiState.value = _uiState.value.copy(
                    exportedFile = file,
                    userMessage = "تم تصدير ملف Excel بنجاح (${rows.size} سجل)"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير إلى Excel: ${e.message}")
            }
        }
    }

    fun dismissSaveDialog() {
        _uiState.value = _uiState.value.copy(showSaveDialog = false)
    }

    fun stepBack() {
        when (_uiState.value.currentStep) {
            ComparisonStep.ProcessResults -> _uiState.value = _uiState.value.copy(currentStep = ComparisonStep.Results)
            ComparisonStep.Results -> _uiState.value = _uiState.value.copy(currentStep = ComparisonStep.SelectColumns)
            ComparisonStep.Running -> cancelComparison()
            ComparisonStep.SelectColumns -> _uiState.value = _uiState.value.copy(currentStep = ComparisonStep.SelectTarget)
            ComparisonStep.SelectTarget -> _uiState.value = _uiState.value.copy(currentStep = ComparisonStep.SelectSource)
            ComparisonStep.SelectSource -> {}
        }
    }

    fun loadSavedComparison(comparisonId: Long) {
        viewModelScope.launch {
            val saved = comparisonRepository.getSavedComparison(comparisonId)
            // استخدام take(1) لقراءة النتائج مرة واحدة فقط:
            // collect {} بدون قيد سيظل يستمع للتغييرات حتى بعد مغادرة الشاشة
            comparisonRepository.getResultsForComparison(comparisonId)
                .take(1)
                .collect { entities ->
                val results = entities.map { e ->
                    val tokenList = mutableListOf<TokenMatchDetail>()
                    try {
                        val arr = org.json.JSONArray(e.tokenDetailsJson)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            tokenList.add(
                                TokenMatchDetail(
                                    sourcePart = obj.optString("sourcePart"),
                                    targetPart = obj.optString("targetPart").ifBlank { null },
                                    isMatched = obj.optBoolean("isMatched"),
                                    position = obj.optInt("position")
                                )
                            )
                        }
                    } catch (_: Exception) {}

                    val classification = try {
                        MatchClassification.valueOf(e.matchType)
                    } catch (_: Exception) {
                        MatchClassification.UNMATCHED
                    }

                    NameMatchResult(
                        sourceRowId = e.sourceRowId,
                        matchedRowId = e.matchedRowId,
                        sourceRawName = e.sourceName,
                        matchedRawName = e.matchedName,
                        matchClassification = classification,
                        score = e.score,
                        matchLevelDescription = e.matchLevelDescription,
                        matchedPartsCount = e.matchedPartsCount,
                        totalPartsCount = e.totalPartsCount,
                        tokenDetails = tokenList,
                        alternativeCandidates = comparisonRepository.parseAlternatives(e.alternativesJson)
                    )
                }

                _uiState.value = _uiState.value.copy(
                    currentStep = ComparisonStep.Results,
                    rawResults = results,
                    filteredResults = results,
                    saveTitleInput = saved?.title ?: "المقارنة المحفوظة",
                    isSaved = true,
                    savedComparisonId = comparisonId
                )
                recomputeProcessedPreview()
            }
        }
    }

    fun resetToStart() {
        _uiState.value = ComparisonUiState(workbooks = _uiState.value.workbooks)
    }

    fun reset() = resetToStart()

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(userMessage = null)
    }
}

