package com.anas.datmatcher.presentation.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anas.datmatcher.data.excel.ExcelFileMeta
import com.anas.datmatcher.data.excel.ExcelReader
import com.anas.datmatcher.data.excel.SheetPreviewData
import com.anas.datmatcher.data.repository.WorkbookRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ImportStep {
    object SelectFileAndSheets : ImportStep
    object SelectColumns : ImportStep // Step 2: Data Grid View & Structure
    object PreviewAndExecute : ImportStep // Step 3: Final confirmation & execution
}

data class ImportWizardUiState(
    val currentStep: ImportStep = ImportStep.SelectFileAndSheets,
    val selectedUri: Uri? = null,
    val fileName: String = "",
    val fileSize: Long = 0L,
    val fileMeta: ExcelFileMeta? = null,
    val selectedSheets: Set<Int> = emptySet(),
    val selectedColumnsBySheet: Map<Int, Set<Int>> = emptyMap(), // sheetIndex -> set of col indices
    val headerRowIndexBySheet: Map<Int, Int> = emptyMap(), // sheetIndex -> header row index (0, 1, 2)
    val transposeBySheet: Map<Int, Boolean> = emptyMap(), // sheetIndex -> whether to transpose rows/cols
    val dateColumnsBySheet: Map<Int, Set<Int>> = emptyMap(), // sheetIndex -> set of explicit date col indices
    val activePreviewSheetIndex: Int = 0,
    val previewSheets: List<SheetPreviewData> = emptyList(),
    val isImporting: Boolean = false,
    val progressPercent: Float = 0f,
    val progressMessage: String = "",
    val isSuccess: Boolean = false,
    val importedWorkbookId: Long? = null,
    val errorMessage: String? = null
)

class ImportViewModel(
    private val workbookRepository: WorkbookRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportWizardUiState())
    val uiState: StateFlow<ImportWizardUiState> = _uiState.asStateFlow()

    fun onFileSelectError(msg: String) {
        _uiState.value = _uiState.value.copy(errorMessage = msg)
    }

    fun onFileSelected(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                var fileName = "imported_file.xlsx"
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
                    fileName = uri.lastPathSegment ?: "imported_file.xlsx"
                }

                val meta = ExcelReader.inspectFile(context, uri, fileName, fileSize)
                val allSheetIndices = meta.sheets.map { it.sheetIndex }.toSet()
                val defaultColsBySheet = meta.sheets.associate { sheet ->
                    sheet.sheetIndex to sheet.columnNames.indices.toSet()
                }
                // Detect initial date columns based on column names (e.g. contains "تاريخ", "date")
                val initialDateColsBySheet = meta.sheets.associate { sheet ->
                    val dateCols = sheet.columnNames.mapIndexedNotNull { idx, name ->
                        if (com.anas.datmatcher.core.util.DateUtils.isDateColumnName(name)) idx else null
                    }.toSet()
                    sheet.sheetIndex to dateCols
                }
                val initialActiveSheet = meta.sheets.firstOrNull()?.sheetIndex ?: 0

                _uiState.value = _uiState.value.copy(
                    selectedUri = uri,
                    fileName = fileName,
                    fileSize = fileSize,
                    fileMeta = meta,
                    selectedSheets = allSheetIndices,
                    selectedColumnsBySheet = defaultColsBySheet,
                    dateColumnsBySheet = initialDateColsBySheet,
                    headerRowIndexBySheet = emptyMap(),
                    transposeBySheet = emptyMap(),
                    activePreviewSheetIndex = initialActiveSheet,
                    errorMessage = null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "فشل فحص ملف Excel: ${e.localizedMessage ?: "تنسيق غير مدعوم أو تعذر قراءة الملف"}"
                )
            }
        }
    }

    fun loadDemoFileIntoWizard(context: Context) {
        viewModelScope.launch {
            try {
                val sampleDir = java.io.File(context.cacheDir, "demo_imports").apply { mkdirs() }
                val sampleFile = java.io.File(sampleDir, "قوائم_الطلاب_والموظفين_2026.xlsx")
                
                val demoSheet1 = com.anas.datmatcher.data.excel.ExcelWriter.ExportSheet(
                    sheetName = "سجل الطلاب 2026",
                    headers = listOf("الرقم الجامعي", "الاسم الكامل", "الكلية", "التخصص", "المعدل التراكمي", "الحالة"),
                    rows = listOf(
                        listOf("441001", "محمد عبدالله أحمد القحطاني", "الهندسة", "هندسة برمجيات", "4.85", "منتظم"),
                        listOf("441002", "أحمد إبراهيم محمد الشهري", "علوم الحاسب", "ذكاء اصطناعي", "4.70", "منتظم"),
                        listOf("441003", "فاطمة علي حسن العتيبي", "إدارة الأعمال", "محاسبة", "4.92", "منتظم"),
                        listOf("441004", "سارة خالد عبدالرحمن السبيعي", "الطب", "طب وجراحة", "4.95", "منتظم"),
                        listOf("441005", "عبدالرحمن سعد فهد الدوسري", "الهندسة", "هندسة كهربائية", "4.40", "منتظم"),
                        listOf("441006", "مريم يوسف ناصر المطيري", "العلوم", "كيمياء تطبيقية", "4.65", "منتظم"),
                        listOf("441007", "خالد وليد عثمان الشمري", "علوم الحاسب", "أمن سيبراني", "4.78", "منتظم"),
                        listOf("441008", "نورة سلطان منصور العمري", "التربية", "لغة إنجليزية", "4.88", "منتظم")
                    )
                )
                val demoSheet2 = com.anas.datmatcher.data.excel.ExcelWriter.ExportSheet(
                    sheetName = "الموظفين والرواتب",
                    headers = listOf("الرقم الوظيفي", "اسم الموظف", "القسم", "المسمى الوظيفي", "الراتب الأساسي"),
                    rows = listOf(
                        listOf("E101", "محمد عبد الله احمد القحطاني", "تقنية المعلومات", "مهندس نظم أول", "18500"),
                        listOf("E102", "فاطمه على حسن العتيبى", "المالية", "مدير حسابات", "21000"),
                        listOf("E103", "خالد وليد الشمري", "الأمن السيبراني", "أخصائي أمن معلومات", "16500"),
                        listOf("E104", "ياسر فهد سليمان التميمي", "الموارد البشرية", "أخصائي توظيف", "13500")
                    )
                )

                com.anas.datmatcher.data.excel.ExcelWriter.exportToXlsxFile(sampleFile, listOf(demoSheet1, demoSheet2))

                val fileUri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    sampleFile
                )

                onFileSelected(context, fileUri)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "فشل توليد الملف التجريبي: ${e.localizedMessage}"
                )
            }
        }
    }

    fun toggleSheetSelection(sheetIndex: Int) {
        val current = _uiState.value.selectedSheets.toMutableSet()
        if (current.contains(sheetIndex)) {
            current.remove(sheetIndex)
        } else {
            current.add(sheetIndex)
        }
        val newActive = if (current.contains(_uiState.value.activePreviewSheetIndex)) {
            _uiState.value.activePreviewSheetIndex
        } else {
            current.firstOrNull() ?: 0
        }
        _uiState.value = _uiState.value.copy(
            selectedSheets = current,
            activePreviewSheetIndex = newActive
        )
    }

    fun selectAllSheets(select: Boolean) {
        val all = if (select) {
            _uiState.value.fileMeta?.sheets?.map { it.sheetIndex }?.toSet() ?: emptySet()
        } else emptySet()
        val newActive = all.firstOrNull() ?: 0
        _uiState.value = _uiState.value.copy(
            selectedSheets = all,
            activePreviewSheetIndex = newActive
        )
    }

    fun setActivePreviewSheet(sheetIndex: Int) {
        _uiState.value = _uiState.value.copy(activePreviewSheetIndex = sheetIndex)
    }

    fun toggleTranspose(sheetIndex: Int) {
        val currentMap = _uiState.value.transposeBySheet.toMutableMap()
        val currentVal = currentMap[sheetIndex] ?: false
        currentMap[sheetIndex] = !currentVal
        _uiState.value = _uiState.value.copy(transposeBySheet = currentMap)
    }

    fun setHeaderRowIndex(sheetIndex: Int, rowIndex: Int) {
        val currentMap = _uiState.value.headerRowIndexBySheet.toMutableMap()
        currentMap[sheetIndex] = rowIndex
        _uiState.value = _uiState.value.copy(headerRowIndexBySheet = currentMap)
    }

    fun toggleColumnSelection(sheetIndex: Int, colIndex: Int) {
        val currentMap = _uiState.value.selectedColumnsBySheet.toMutableMap()
        val currentCols = (currentMap[sheetIndex] ?: emptySet()).toMutableSet()
        if (currentCols.contains(colIndex)) {
            currentCols.remove(colIndex)
        } else {
            currentCols.add(colIndex)
        }
        currentMap[sheetIndex] = currentCols
        _uiState.value = _uiState.value.copy(selectedColumnsBySheet = currentMap)
    }

    fun toggleDateColumn(sheetIndex: Int, colIndex: Int) {
        val currentMap = _uiState.value.dateColumnsBySheet.toMutableMap()
        val currentDates = (currentMap[sheetIndex] ?: emptySet()).toMutableSet()
        if (currentDates.contains(colIndex)) {
            currentDates.remove(colIndex)
        } else {
            currentDates.add(colIndex)
        }
        currentMap[sheetIndex] = currentDates
        _uiState.value = _uiState.value.copy(dateColumnsBySheet = currentMap)
    }

    fun selectAllColumnsForSheet(sheetIndex: Int, select: Boolean) {
        val sheetMeta = _uiState.value.fileMeta?.sheets?.find { it.sheetIndex == sheetIndex }
        val currentMap = _uiState.value.selectedColumnsBySheet.toMutableMap()
        if (select && sheetMeta != null) {
            currentMap[sheetIndex] = sheetMeta.columnNames.indices.toSet()
        } else {
            currentMap[sheetIndex] = emptySet()
        }
        _uiState.value = _uiState.value.copy(selectedColumnsBySheet = currentMap)
    }

    fun proceedToStep2() {
        if (_uiState.value.selectedSheets.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "يرجى تحديد ورقة واحدة على الأقل للاستيراد")
            return
        }
        val firstSelected = _uiState.value.selectedSheets.firstOrNull() ?: 0
        _uiState.value = _uiState.value.copy(
            currentStep = ImportStep.SelectColumns,
            activePreviewSheetIndex = firstSelected,
            errorMessage = null
        )
    }

    fun proceedToStep3(context: Context) {
        val uri = _uiState.value.selectedUri ?: return
        viewModelScope.launch {
            try {
                // Generate preview with full options (transpose, date columns & header overrides)
                val previewParsed = ExcelReader.readWorkbookFull(
                    context = context,
                    uri = uri,
                    fileName = _uiState.value.fileName,
                    selectedSheets = _uiState.value.selectedSheets,
                    selectedColumnsBySheet = _uiState.value.selectedColumnsBySheet,
                    headerRowIndexBySheet = _uiState.value.headerRowIndexBySheet,
                    transposeBySheet = _uiState.value.transposeBySheet,
                    dateColumnsBySheet = _uiState.value.dateColumnsBySheet
                )

                val previews = previewParsed.sheets.map { sheet ->
                    SheetPreviewData(
                        sheetName = sheet.sheetName,
                        columns = sheet.columns,
                        rows = sheet.rows.take(8)
                    )
                }

                _uiState.value = _uiState.value.copy(
                    currentStep = ImportStep.PreviewAndExecute,
                    previewSheets = previews,
                    errorMessage = null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "فشل تجهيز المعاينة: ${e.message}"
                )
            }
        }
    }

    fun executeImport(context: Context) {
        val uri = _uiState.value.selectedUri ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isImporting = true,
                progressPercent = 0.1f,
                progressMessage = "جارٍ قراءة وتجهيز بيانات الملف..."
            )
            try {
                val parsed = ExcelReader.readWorkbookFull(
                    context = context,
                    uri = uri,
                    fileName = _uiState.value.fileName,
                    selectedSheets = _uiState.value.selectedSheets,
                    selectedColumnsBySheet = _uiState.value.selectedColumnsBySheet,
                    headerRowIndexBySheet = _uiState.value.headerRowIndexBySheet,
                    transposeBySheet = _uiState.value.transposeBySheet,
                    dateColumnsBySheet = _uiState.value.dateColumnsBySheet
                ) { _, rowsDone, _ ->
                    _uiState.value = _uiState.value.copy(
                        progressMessage = "تمت معالجة $rowsDone سجل بنجاح..."
                    )
                }

                val wbId = workbookRepository.importParsedWorkbook(parsed) { curr, tot, msg ->
                    val pct = (curr.toFloat() / tot.toFloat()).coerceIn(0.1f, 0.95f)
                    _uiState.value = _uiState.value.copy(
                        progressPercent = pct,
                        progressMessage = msg
                    )
                }

                _uiState.value = _uiState.value.copy(
                    isImporting = false,
                    isSuccess = true,
                    progressPercent = 1.0f,
                    importedWorkbookId = wbId,
                    progressMessage = "تم استيراد وحفظ البيانات بنجاح!"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isImporting = false,
                    errorMessage = "حدث خطأ أثناء الاستيراد: ${e.message}"
                )
            }
        }
    }

    fun stepBack() {
        when (_uiState.value.currentStep) {
            ImportStep.PreviewAndExecute -> _uiState.value = _uiState.value.copy(currentStep = ImportStep.SelectColumns)
            ImportStep.SelectColumns -> _uiState.value = _uiState.value.copy(currentStep = ImportStep.SelectFileAndSheets)
            ImportStep.SelectFileAndSheets -> {}
        }
    }

    fun resetWizard() {
        _uiState.value = ImportWizardUiState()
    }
}

