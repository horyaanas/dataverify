package com.anas.datmatcher.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anas.datmatcher.data.database.entity.SavedComparisonEntity
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.excel.ExcelExportManager
import com.anas.datmatcher.data.excel.ExportResult
import com.anas.datmatcher.data.repository.ComparisonRepository
import com.anas.datmatcher.data.repository.GlobalSearchResultItem
import com.anas.datmatcher.data.repository.WorkbookRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

data class DashboardUiState(
    val totalWorkbooks: Int = 0,
    val totalRows: Long = 0L,
    val totalComparisons: Int = 0,
    val workbooks: List<WorkbookEntity> = emptyList(),
    val savedComparisons: List<SavedComparisonEntity> = emptyList(),
    val searchQuery: String = "",
    val globalSearchResults: List<GlobalSearchResultItem> = emptyList(),
    val isSearching: Boolean = false,
    val selectedSearchRecord: GlobalSearchResultItem? = null,
    val editingRecord: GlobalSearchResultItem? = null,
    val editingFieldValues: Map<Int, String> = emptyMap(),
    val showExportOptions: Boolean = false,
    val exportTargetWorkbook: WorkbookEntity? = null,
    val exportResultDialog: ExportResult? = null,
    val isLoading: Boolean = false,
    val userMessage: String? = null
)

class DashboardViewModel(
    private val workbookRepository: WorkbookRepository,
    private val comparisonRepository: ComparisonRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _globalSearchResults = MutableStateFlow<List<GlobalSearchResultItem>>(emptyList())
    private val _isSearching = MutableStateFlow(false)

    private val _selectedSearchRecord = MutableStateFlow<GlobalSearchResultItem?>(null)
    private val _editingRecord = MutableStateFlow<GlobalSearchResultItem?>(null)
    private val _editingFieldValues = MutableStateFlow<Map<Int, String>>(emptyMap())

    private val _showExportOptions = MutableStateFlow(false)
    private val _exportTargetWorkbook = MutableStateFlow<WorkbookEntity?>(null)
    private val _exportResultDialog = MutableStateFlow<ExportResult?>(null)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private var searchJob: Job? = null

    // Base flows
    private val dataFlow = combine(
        workbookRepository.allWorkbooks,
        workbookRepository.totalWorkbooksCount,
        workbookRepository.totalRowsCount,
        comparisonRepository.savedComparisons,
        comparisonRepository.totalComparisonsCount
    ) { workbooks, wbCount, rowsCount, comparisons, compCount ->
        Triple(workbooks, Pair(wbCount, rowsCount), Pair(comparisons, compCount))
    }

    private val searchStateFlow = combine(
        _searchQuery,
        _globalSearchResults,
        _isSearching,
        _selectedSearchRecord,
        _editingRecord
    ) { query, results, searching, selected, editing ->
        SearchControls(query, results, searching, selected, editing)
    }

    private val exportStateFlow = combine(
        _editingFieldValues,
        _showExportOptions,
        _exportTargetWorkbook,
        _exportResultDialog,
        _isLoading
    ) { editValues, showExport, exportTarget, exportResult, loading ->
        ExportControls(editValues, showExport, exportTarget, exportResult, loading)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        dataFlow,
        searchStateFlow,
        exportStateFlow,
        _userMessage
    ) { data, search, export, msg ->
        val (workbooks, counts, compData) = data
        val (wbCount, rowsCount) = counts
        val (comparisons, compCount) = compData

        DashboardUiState(
            totalWorkbooks = wbCount,
            totalRows = rowsCount,
            totalComparisons = compCount,
            workbooks = workbooks,
            savedComparisons = comparisons,
            searchQuery = search.query,
            globalSearchResults = search.results,
            isSearching = search.isSearching,
            selectedSearchRecord = search.selectedRecord,
            editingRecord = search.editingRecord,
            editingFieldValues = export.editingValues,
            showExportOptions = export.showExport,
            exportTargetWorkbook = export.exportTarget,
            exportResultDialog = export.exportResult,
            isLoading = export.isLoading,
            userMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState()
    )

    fun onSearchQueryChanged(newQuery: String) {
        _searchQuery.value = newQuery
        searchJob?.cancel()

        if (newQuery.isBlank()) {
            _globalSearchResults.value = emptyList()
            _isSearching.value = false
            return
        }

        searchJob = viewModelScope.launch {
            _isSearching.value = true
            delay(150) // Small debounce for smooth UI typing
            try {
                val results = workbookRepository.searchGlobal(newQuery, limit = 200)
                _globalSearchResults.value = results
            } catch (_: Exception) {
                _globalSearchResults.value = emptyList()
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun clearSearch() {
        _searchQuery.value = ""
        _globalSearchResults.value = emptyList()
        _isSearching.value = false
    }

    fun selectSearchRecord(record: GlobalSearchResultItem) {
        _selectedSearchRecord.value = record
    }

    fun dismissSearchRecord() {
        _selectedSearchRecord.value = null
    }

    fun startEditingRecord(record: GlobalSearchResultItem) {
        _editingRecord.value = record
        val initialMap = mutableMapOf<Int, String>()
        val json = try { JSONObject(record.rowDataJson) } catch (_: Exception) { JSONObject() }
        record.columns.forEach { col ->
            initialMap[col.columnIndex] = json.optString(col.columnIndex.toString(), "")
        }
        _editingFieldValues.value = initialMap
    }

    fun updateEditingFieldValue(colIndex: Int, value: String) {
        val current = _editingFieldValues.value.toMutableMap()
        current[colIndex] = value
        _editingFieldValues.value = current
    }

    fun cancelEditingRecord() {
        _editingRecord.value = null
        _editingFieldValues.value = emptyMap()
    }

    fun saveEditingRecord() {
        val record = _editingRecord.value ?: return
        val values = _editingFieldValues.value
        viewModelScope.launch {
            try {
                workbookRepository.insertOrUpdateRow(record.worksheetId, record.rowId, values)
                _userMessage.value = "تم تعديل السجل بنجاح"
                _editingRecord.value = null
                _editingFieldValues.value = emptyMap()

                // Refresh current search results and selected detail
                val currentQuery = _searchQuery.value
                if (currentQuery.isNotBlank()) {
                    val updatedResults = workbookRepository.searchGlobal(currentQuery, limit = 200)
                    _globalSearchResults.value = updatedResults
                    val updatedSelected = updatedResults.firstOrNull { it.rowId == record.rowId }
                    if (updatedSelected != null) {
                        _selectedSearchRecord.value = updatedSelected
                    }
                }
            } catch (e: Exception) {
                _userMessage.value = "فشل حفظ التعديل: ${e.message}"
            }
        }
    }

    // Export methods
    fun openExportWorkbook(workbook: WorkbookEntity) {
        _exportTargetWorkbook.value = workbook
        _showExportOptions.value = true
    }

    fun dismissExportOptions() {
        _showExportOptions.value = false
    }

    fun exportToDownloads(context: Context) {
        val wb = _exportTargetWorkbook.value ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _showExportOptions.value = false
            try {
                val sheets = workbookRepository.buildWorkbookExportSheets(wb.id)
                val result = ExcelExportManager.exportToDownloads(context, wb.name, sheets)
                _exportResultDialog.value = result
            } catch (e: Exception) {
                _exportResultDialog.value = ExportResult(success = false, errorMessage = e.message)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun exportToCustomUri(context: Context, uri: Uri) {
        val wb = _exportTargetWorkbook.value ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _showExportOptions.value = false
            try {
                val sheets = workbookRepository.buildWorkbookExportSheets(wb.id)
                val result = ExcelExportManager.exportToCustomUri(context, uri, sheets)
                _exportResultDialog.value = result
            } catch (e: Exception) {
                _exportResultDialog.value = ExportResult(success = false, errorMessage = e.message)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun exportAndShare(context: Context) {
        val wb = _exportTargetWorkbook.value ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _showExportOptions.value = false
            try {
                val sheets = workbookRepository.buildWorkbookExportSheets(wb.id)
                val result = ExcelExportManager.exportToCacheForSharing(context, wb.name, sheets)
                if (result.success && result.uri != null) {
                    ExcelExportManager.shareFile(context, result.uri, "مشاركة ملف ${wb.name}")
                }
                _exportResultDialog.value = result
            } catch (e: Exception) {
                _exportResultDialog.value = ExportResult(success = false, errorMessage = e.message)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun dismissExportResult() {
        _exportResultDialog.value = null
        _exportTargetWorkbook.value = null
    }

    fun loadSampleData() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                workbookRepository.loadSampleData()
                _userMessage.value = "تم تحميل البيانات التجريبية بنجاح!"
            } catch (e: Exception) {
                _userMessage.value = "فشل تحميل البيانات: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun renameWorkbook(workbookId: Long, newName: String) {
        viewModelScope.launch {
            try {
                workbookRepository.renameWorkbook(workbookId, newName)
                _userMessage.value = "تمت إعادة التسمية بنجاح"
            } catch (e: Exception) {
                _userMessage.value = "فشل تعديل الاسم: ${e.message}"
            }
        }
    }

    fun deleteWorkbook(workbookId: Long) {
        viewModelScope.launch {
            try {
                workbookRepository.deleteWorkbook(workbookId)
                _userMessage.value = "تم حذف ملف Excel بنجاح"
            } catch (e: Exception) {
                _userMessage.value = "فشل الحذف: ${e.message}"
            }
        }
    }

    fun deleteSavedComparison(id: Long) {
        viewModelScope.launch {
            try {
                comparisonRepository.deleteSavedComparison(id)
                _userMessage.value = "تم حذف نتيجة المقارنة"
            } catch (e: Exception) {
                _userMessage.value = "فشل الحذف: ${e.message}"
            }
        }
    }

    fun clearMessage() {
        _userMessage.value = null
    }

    private data class SearchControls(
        val query: String,
        val results: List<GlobalSearchResultItem>,
        val isSearching: Boolean,
        val selectedRecord: GlobalSearchResultItem?,
        val editingRecord: GlobalSearchResultItem?
    )

    private data class ExportControls(
        val editingValues: Map<Int, String>,
        val showExport: Boolean,
        val exportTarget: WorkbookEntity?,
        val exportResult: ExportResult?,
        val isLoading: Boolean
    )
}

