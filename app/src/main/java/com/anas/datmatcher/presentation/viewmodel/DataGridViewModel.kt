package com.anas.datmatcher.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anas.datmatcher.data.database.entity.ColumnEntity
import com.anas.datmatcher.data.database.entity.RowEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import com.anas.datmatcher.data.excel.ExcelExportManager
import com.anas.datmatcher.data.excel.ExportResult
import com.anas.datmatcher.data.repository.WorkbookRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

enum class GridDensity(val label: String, val scaleFactor: Float, val rowHeightDp: Int, val fontSizeSp: Int, val headerFontSizeSp: Int) {
    COMPACT("مضغوط (عرض أكثر)", 0.8f, 32, 11, 12),
    NORMAL("افتراضي", 1.0f, 40, 13, 14),
    COMFORTABLE("مريح (كبير)", 1.25f, 48, 15, 16)
}

data class DataGridUiState(
    val worksheet: WorksheetEntity? = null,
    val columns: List<ColumnEntity> = emptyList(),
    val columnWidths: Map<Int, Int> = emptyMap(), // columnIndex to width in Dp
    val rows: List<RowEntity> = emptyList(),
    val totalRowCount: Long = 0L,
    val searchQuery: String = "",
    val sortColumnIndex: Int? = null,
    val sortAscending: Boolean = true,
    val selectedRowIds: Set<Long> = emptySet(),
    val isSelectAll: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isEditingRow: Boolean = false,
    val editingRowId: Long = 0L,
    val editingRowValues: Map<Int, String> = emptyMap(),
    val showDeleteConfirmDialog: Boolean = false,
    val deleteTargetRowId: Long? = null,
    val showExportOptionsDialog: Boolean = false,
    val exportResultDialog: ExportResult? = null,
    val userMessage: String? = null,
    val exportedFile: File? = null,
    val zoomLevel: Float = 1.0f, // Range: 0.6f to 2.2f (pinch-to-zoom)
    val baseFontSize: Float = 13.5f, // Base font size in Sp
    val showGridLines: Boolean = false,
    val scrollToRowIndex: Int? = null, // Index to scroll to on load
    val highlightedRowId: Long? = null
)

class DataGridViewModel(
    private val workbookRepository: WorkbookRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DataGridUiState())
    val uiState: StateFlow<DataGridUiState> = _uiState.asStateFlow()

    private var currentWorksheetId: Long = 0L
    private val PAGE_SIZE = 500

    fun loadWorksheet(worksheetId: Long, targetRowId: Long? = null) {
        currentWorksheetId = worksheetId
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                searchQuery = "",
                sortColumnIndex = null,
                selectedRowIds = emptySet(),
                isSelectAll = false,
                scrollToRowIndex = null,
                highlightedRowId = targetRowId
            )
            try {
                val ws = workbookRepository.getWorksheet(worksheetId)
                val cols = workbookRepository.getColumnsSync(worksheetId)
                val count = workbookRepository.getRowCount(worksheetId)

                // If navigating to a specific target row, find its offset and ensure sufficient limit is loaded
                var initialLimit = PAGE_SIZE
                var targetIndexInList: Int? = null

                if (targetRowId != null && targetRowId > 0) {
                    val targetRow = workbookRepository.getRowById(targetRowId)
                    if (targetRow != null) {
                        val offset = workbookRepository.getRowOffsetInWorksheet(worksheetId, targetRow.rowIndex)
                        if (offset >= initialLimit) {
                            // Expand the initial load to include this row with padding
                            initialLimit = ((offset / PAGE_SIZE) + 1) * PAGE_SIZE
                        }
                        targetIndexInList = offset
                    }
                }

                val initialRows = workbookRepository.getRowsPaged(worksheetId, limit = initialLimit, offset = 0)
                val colWidths = calculateColumnWidths(cols, initialRows)

                _uiState.value = _uiState.value.copy(
                    worksheet = ws,
                    columns = cols,
                    columnWidths = colWidths,
                    rows = initialRows,
                    totalRowCount = count,
                    scrollToRowIndex = targetIndexInList,
                    isLoading = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    userMessage = "فشل تحميل الورقة: ${e.message}"
                )
            }
        }
    }

    /**
     * Dynamically calculates optimal column width based on column title and sample cell contents
     */
    private fun calculateColumnWidths(columns: List<ColumnEntity>, rows: List<RowEntity>): Map<Int, Int> {
        val maxLens = columns.associate { it.columnIndex to it.columnName.length }.toMutableMap()
        val sampleRows = rows.take(60)
        for (row in sampleRows) {
            try {
                val json = JSONObject(row.rowDataJson)
                val keys = json.keys()
                while (keys.hasNext()) {
                    val keyStr = keys.next()
                    val colIdx = keyStr.toIntOrNull() ?: continue
                    val v = json.optString(keyStr, "")
                    val currentMax = maxLens[colIdx] ?: 0
                    if (v.length > currentMax) {
                        maxLens[colIdx] = v.length
                    }
                }
            } catch (_: Exception) {}
        }
        return columns.associate { col ->
            val maxLen = maxLens[col.columnIndex] ?: col.columnName.length
            val calculatedDp = (maxLen * 9 + 36).coerceIn(95, 340)
            col.columnIndex to calculatedDp
        }
    }

    fun onPinchZoom(zoomMultiplier: Float) {
        val currentZoom = _uiState.value.zoomLevel
        val newZoom = (currentZoom * zoomMultiplier).coerceIn(0.55f, 2.3f)
        _uiState.value = _uiState.value.copy(zoomLevel = newZoom)
    }

    fun setZoomLevel(zoom: Float) {
        _uiState.value = _uiState.value.copy(zoomLevel = zoom.coerceIn(0.55f, 2.3f))
    }

    fun toggleGridLines() {
        // Strikethrough/Gridlines toggle removed per user specification
    }

    fun zoomIn() {
        val newZoom = (_uiState.value.zoomLevel + 0.15f).coerceAtMost(2.3f)
        _uiState.value = _uiState.value.copy(zoomLevel = newZoom)
    }

    fun zoomOut() {
        val newZoom = (_uiState.value.zoomLevel - 0.15f).coerceAtLeast(0.55f)
        _uiState.value = _uiState.value.copy(zoomLevel = newZoom)
    }

    fun resetZoom() {
        _uiState.value = _uiState.value.copy(zoomLevel = 1.0f, baseFontSize = 13.5f)
    }

    fun clearScrollToTarget() {
        _uiState.value = _uiState.value.copy(scrollToRowIndex = null)
    }

    fun loadMoreRows() {
        val currentState = _uiState.value
        if (currentState.isLoadingMore || currentState.rows.size >= currentState.totalRowCount) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingMore = true)
            try {
                val currentCount = _uiState.value.rows.size
                val query = _uiState.value.searchQuery
                val nextBatch = workbookRepository.getRowsPaged(
                    worksheetId = currentWorksheetId,
                    limit = PAGE_SIZE,
                    offset = currentCount,
                    searchQuery = query
                )

                val combined = _uiState.value.rows + nextBatch
                val sorted = applySort(combined, _uiState.value.sortColumnIndex, _uiState.value.sortAscending)

                _uiState.value = _uiState.value.copy(
                    rows = sorted,
                    isLoadingMore = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoadingMore = false,
                    userMessage = "فشل تحميل السجلات الإضافية: ${e.message}"
                )
            }
        }
    }

    fun loadAllRemainingRows() {
        val currentState = _uiState.value
        if (currentState.isLoadingMore || currentState.rows.size >= currentState.totalRowCount) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingMore = true)
            try {
                val currentCount = _uiState.value.rows.size
                val remaining = (currentState.totalRowCount - currentCount).toInt().coerceAtLeast(0)
                val query = _uiState.value.searchQuery
                val allRemaining = workbookRepository.getRowsPaged(
                    worksheetId = currentWorksheetId,
                    limit = remaining,
                    offset = currentCount,
                    searchQuery = query
                )

                val combined = _uiState.value.rows + allRemaining
                val sorted = applySort(combined, _uiState.value.sortColumnIndex, _uiState.value.sortAscending)

                _uiState.value = _uiState.value.copy(
                    rows = sorted,
                    isLoadingMore = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoadingMore = false,
                    userMessage = "فشل تحميل كافة السجلات: ${e.message}"
                )
            }
        }
    }

    private var searchJob: kotlinx.coroutines.Job? = null

    fun onSearchQueryChanged(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) {
                kotlinx.coroutines.delay(120)
            }
            refreshRows(resetOffset = true)
        }
    }

    fun onSortColumn(colIndex: Int) {
        val currentCol = _uiState.value.sortColumnIndex
        val currentAsc = _uiState.value.sortAscending
        val newAsc = if (currentCol == colIndex) !currentAsc else true
        val sorted = applySort(_uiState.value.rows, colIndex, newAsc)
        _uiState.value = _uiState.value.copy(
            sortColumnIndex = colIndex,
            sortAscending = newAsc,
            rows = sorted
        )
    }

    private fun applySort(rows: List<RowEntity>, sortCol: Int?, asc: Boolean): List<RowEntity> {
        if (sortCol == null) return rows
        // إصلاح P2-2: مفتاح فرز يُحلَّل مرة واحدة لكل صف (O(n)) مع دعم الترتيب الرقمي الذكي
        val sortKeyCache = HashMap<Long, String>(rows.size * 2)
        fun keyOf(r: RowEntity): String = sortKeyCache.getOrPut(r.id) {
            try {
                JSONObject(r.rowDataJson).optString(sortCol.toString(), "")
            } catch (_: Exception) {
                ""
            }
        }
        return rows.sortedWith { r1, r2 ->
            val k1 = keyOf(r1)
            val k2 = keyOf(r2)
            val n1 = k1.toDoubleOrNull()
            val n2 = k2.toDoubleOrNull()
            val cmp = if (n1 != null && n2 != null) {
                n1.compareTo(n2)
            } else {
                k1.compareTo(k2)
            }
            if (asc) cmp else -cmp
        }
    }

    fun toggleRowSelection(rowId: Long) {
        val set = _uiState.value.selectedRowIds.toMutableSet()
        if (set.contains(rowId)) set.remove(rowId) else set.add(rowId)
        _uiState.value = _uiState.value.copy(
            selectedRowIds = set,
            isSelectAll = set.size == _uiState.value.rows.size && set.isNotEmpty()
        )
    }

    fun toggleSelectAll() {
        val willSelectAll = !_uiState.value.isSelectAll
        val set = if (willSelectAll) {
            _uiState.value.rows.map { it.id }.toSet()
        } else {
            emptySet()
        }
        _uiState.value = _uiState.value.copy(
            selectedRowIds = set,
            isSelectAll = willSelectAll
        )
    }

    fun openAddRowDialog() {
        val initialMap = _uiState.value.columns.associate { it.columnIndex to "" }
        _uiState.value = _uiState.value.copy(
            isEditingRow = true,
            editingRowId = 0L,
            editingRowValues = initialMap
        )
    }

    fun openEditRowDialog(row: RowEntity) {
        val json = JSONObject(row.rowDataJson)
        val map = _uiState.value.columns.associate { col ->
            col.columnIndex to json.optString(col.columnIndex.toString(), "")
        }
        _uiState.value = _uiState.value.copy(
            isEditingRow = true,
            editingRowId = row.id,
            editingRowValues = map
        )
    }

    fun onCellValueChanged(colIndex: Int, value: String) {
        val map = _uiState.value.editingRowValues.toMutableMap()
        map[colIndex] = value
        _uiState.value = _uiState.value.copy(editingRowValues = map)
    }

    fun saveRow() {
        val wsId = currentWorksheetId
        val rowId = _uiState.value.editingRowId
        val values = _uiState.value.editingRowValues
        viewModelScope.launch {
            try {
                workbookRepository.insertOrUpdateRow(wsId, rowId, values)
                _uiState.value = _uiState.value.copy(
                    isEditingRow = false,
                    userMessage = if (rowId <= 0) "تمت إضافة السجل بنجاح" else "تم تعديل السجل بنجاح"
                )
                refreshRows(resetOffset = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل الحفظ: ${e.message}")
            }
        }
    }

    fun closeEditDialog() {
        _uiState.value = _uiState.value.copy(isEditingRow = false)
    }

    fun confirmDeleteRow(rowId: Long) {
        _uiState.value = _uiState.value.copy(
            showDeleteConfirmDialog = true,
            deleteTargetRowId = rowId
        )
    }

    fun confirmDeleteSelected() {
        _uiState.value = _uiState.value.copy(
            showDeleteConfirmDialog = true,
            deleteTargetRowId = null
        )
    }

    fun executeDelete() {
        val targetId = _uiState.value.deleteTargetRowId
        viewModelScope.launch {
            try {
                if (targetId != null) {
                    workbookRepository.deleteRow(targetId, currentWorksheetId)
                } else if (_uiState.value.selectedRowIds.isNotEmpty()) {
                    workbookRepository.deleteRows(_uiState.value.selectedRowIds.toList(), currentWorksheetId)
                }
                _uiState.value = _uiState.value.copy(
                    showDeleteConfirmDialog = false,
                    selectedRowIds = emptySet(),
                    isSelectAll = false,
                    userMessage = "تم الحذف بنجاح"
                )
                refreshRows(resetOffset = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    showDeleteConfirmDialog = false,
                    userMessage = "فشل الحذف: ${e.message}"
                )
            }
        }
    }

    fun dismissDeleteDialog() {
        _uiState.value = _uiState.value.copy(showDeleteConfirmDialog = false)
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

    fun exportToDownloads(context: Context) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(showExportOptionsDialog = false)
            try {
                val wsName = _uiState.value.worksheet?.sheetName ?: "Worksheet"
                val selectedIds = _uiState.value.selectedRowIds.takeIf { it.isNotEmpty() }
                val sheets = workbookRepository.buildWorksheetExportSheets(currentWorksheetId, selectedIds)
                val suffix = if (selectedIds != null) "_selected_${selectedIds.size}" else ""
                val cleanName = "Export_${wsName.replace(Regex("[\\\\/:*?\"<>|]"), "_")}$suffix"
                val result = ExcelExportManager.exportToDownloads(context, cleanName, sheets)
                val countMsg = if (selectedIds != null) " (المحدد: ${selectedIds.size} سجل)" else ""
                _uiState.value = _uiState.value.copy(
                    exportResultDialog = result,
                    userMessage = if (result.success) "تم تصدير البيانات بنجاح إلى التحميلات$countMsg" else "تعذر التصدير: ${result.errorMessage}"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${e.message}")
            }
        }
    }

    fun exportToCustomUri(context: Context, targetUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(showExportOptionsDialog = false)
            try {
                val selectedIds = _uiState.value.selectedRowIds.takeIf { it.isNotEmpty() }
                val sheets = workbookRepository.buildWorksheetExportSheets(currentWorksheetId, selectedIds)
                val result = ExcelExportManager.exportToCustomUri(context, targetUri, sheets)
                val countMsg = if (selectedIds != null) " (المحدد: ${selectedIds.size} سجل)" else ""
                _uiState.value = _uiState.value.copy(
                    exportResultDialog = result,
                    userMessage = if (result.success) "تم حفظ الملف بنجاح في المكان المحدد$countMsg" else "تعذر التصدير: ${result.errorMessage}"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل التصدير: ${e.message}")
            }
        }
    }

    fun exportAndShare(context: Context) {
        val wsName = _uiState.value.worksheet?.sheetName ?: "Worksheet"
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(showExportOptionsDialog = false)
            try {
                val selectedIds = _uiState.value.selectedRowIds.takeIf { it.isNotEmpty() }
                val sheets = workbookRepository.buildWorksheetExportSheets(currentWorksheetId, selectedIds)
                val suffix = if (selectedIds != null) "_selected" else ""
                val result = ExcelExportManager.exportToCacheForSharing(context, "Export_${wsName}$suffix", sheets)
                if (result.success && result.uri != null) {
                    ExcelExportManager.shareFile(context, result.uri, "مشاركة ورقة العمل $wsName")
                }
                _uiState.value = _uiState.value.copy(
                    exportResultDialog = result,
                    userMessage = if (result.success) "تم تجهيز الملف للمشاركة" else "تعذر تجهيز الملف: ${result.errorMessage}"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(userMessage = "فشل مشاركة الملف: ${e.message}")
            }
        }
    }

    private fun refreshRows(resetOffset: Boolean = false) {
        viewModelScope.launch {
            val query = _uiState.value.searchQuery
            val currentLoadedSize = if (resetOffset) PAGE_SIZE else _uiState.value.rows.size.coerceAtLeast(PAGE_SIZE)
            val rawRows = workbookRepository.getRowsPaged(
                worksheetId = currentWorksheetId,
                limit = currentLoadedSize,
                offset = 0,
                searchQuery = query
            )
            val count = workbookRepository.getRowCount(currentWorksheetId, searchQuery = query)
            val sorted = applySort(rawRows, _uiState.value.sortColumnIndex, _uiState.value.sortAscending)

            val colWidths = calculateColumnWidths(_uiState.value.columns, sorted)

            _uiState.value = _uiState.value.copy(
                rows = sorted,
                columnWidths = colWidths,
                totalRowCount = count
            )
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(userMessage = null)
    }
}

