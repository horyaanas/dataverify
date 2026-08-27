package com.anas.datmatcher.data.repository

import com.anas.datmatcher.data.database.AppDatabase
import com.anas.datmatcher.data.database.entity.ColumnEntity
import com.anas.datmatcher.data.database.entity.RowEntity
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import com.anas.datmatcher.data.excel.ExcelReader
import com.anas.datmatcher.data.excel.ExcelWriter
import com.anas.datmatcher.data.excel.SampleDataGenerator
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class GlobalSearchResultItem(
    val rowId: Long,
    val worksheetId: Long,
    val rowIndex: Long,
    val workbookId: Long,
    val workbookName: String,
    val sheetName: String,
    val rowDataJson: String,
    val columns: List<ColumnEntity>,
    val cells: List<Pair<String, String>>, // (Column Name, Cell Value)
    val primaryTitle: String,
    val secondarySubtitle: String,
    val allValuesSummary: String
)

class WorkbookRepository(private val database: AppDatabase) {

    private val workbookDao = database.workbookDao()
    private val worksheetDao = database.worksheetDao()
    private val columnDao = database.columnDao()
    private val rowDao = database.rowDao()

    val allWorkbooks: Flow<List<WorkbookEntity>> = workbookDao.getAllWorkbooks()
    val totalWorkbooksCount: Flow<Int> = workbookDao.getWorkbooksCount()
    val totalRowsCount: Flow<Long> = workbookDao.getTotalRowsCount()

    suspend fun getWorkbook(id: Long): WorkbookEntity? = withContext(Dispatchers.IO) {
        workbookDao.getWorkbookById(id)
    }

    fun getWorksheets(workbookId: Long): Flow<List<WorksheetEntity>> =
        worksheetDao.getWorksheetsByWorkbookId(workbookId)

    suspend fun getWorksheet(id: Long): WorksheetEntity? = withContext(Dispatchers.IO) {
        worksheetDao.getWorksheetById(id)
    }

    suspend fun getRowById(rowId: Long): RowEntity? = withContext(Dispatchers.IO) {
        rowDao.getRowById(rowId)
    }

    suspend fun getRowOffsetInWorksheet(worksheetId: Long, rowIndex: Long): Int = withContext(Dispatchers.IO) {
        rowDao.countRowsBefore(worksheetId, rowIndex)
    }

    fun getColumns(worksheetId: Long): Flow<List<ColumnEntity>> =
        columnDao.getColumnsByWorksheetId(worksheetId)

    suspend fun getColumnsSync(worksheetId: Long): List<ColumnEntity> = withContext(Dispatchers.IO) {
        columnDao.getColumnsByWorksheetIdSync(worksheetId)
    }

    suspend fun getRowsPaged(worksheetId: Long, limit: Int, offset: Int, searchQuery: String? = null): List<RowEntity> =
        withContext(Dispatchers.IO) {
            if (searchQuery.isNullOrBlank()) {
                rowDao.getRowsPaged(worksheetId, limit, offset)
            } else {
                rowDao.searchRowsPaged(
                    worksheetId = worksheetId,
                    ftsQuery = toFtsQuery(searchQuery),
                    likeQuery = searchQuery.trim(),
                    limit = limit,
                    offset = offset
                )
            }
        }

    suspend fun getRowCount(worksheetId: Long, searchQuery: String? = null): Long = withContext(Dispatchers.IO) {
        if (searchQuery.isNullOrBlank()) {
            rowDao.getRowCount(worksheetId)
        } else {
            rowDao.getSearchCount(
                worksheetId = worksheetId,
                ftsQuery = toFtsQuery(searchQuery),
                likeQuery = searchQuery.trim()
            )
        }
    }

    /**
     * تحويل نص بحث حر إلى عبارة FTS آمنة:
     * تهريب المحارف الخاصة وإضافة الـ prefix wildcard للبحث اللحظي السريع.
     */
    private fun toFtsQuery(query: String): String {
        val clean = query.trim()
            .replace("\"", "")
            .replace("'", "")
            .replace("*", "")
            .replace(":", "")
            .replace("-", "")
            .replace("+", "")
            .replace("(", "")
            .replace(")", "")
        if (clean.isBlank()) return "\"\""
        val words = clean.split("\\s+".toRegex()).filter { it.isNotBlank() }
        return if (words.size == 1) {
            "${words[0]}*"
        } else {
            words.joinToString(" ") { "$it*" }
        }
    }

    suspend fun searchGlobal(query: String, limit: Int = 150): List<GlobalSearchResultItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val ftsQuery = toFtsQuery(query)
        val likeQuery = query.trim()
        val rawResults = try {
            rowDao.globalSearch(ftsQuery = ftsQuery, likeQuery = likeQuery, limit = limit)
        } catch (_: Exception) {
            // Fallback in case of any FTS syntax issues
            rowDao.globalSearch(ftsQuery = "\"\"", likeQuery = likeQuery, limit = limit)
        }
        if (rawResults.isEmpty()) return@withContext emptyList()

        val worksheetIds = rawResults.map { it.worksheetId }.distinct()
        val allColumns = columnDao.getColumnsByWorksheetIdsSync(worksheetIds).groupBy { it.worksheetId }

        rawResults.map { raw ->
            val cols = (allColumns[raw.worksheetId] ?: emptyList()).sortedBy { it.columnIndex }
            val json = try { JSONObject(raw.rowDataJson) } catch (_: Exception) { JSONObject() }

            val cells = cols.map { col ->
                val value = json.optString(col.columnIndex.toString(), "")
                Pair(col.columnName, value)
            }

            val primaryVal = cells.firstOrNull { it.second.isNotBlank() }?.let { "${it.first}: ${it.second}" }
                ?: "سجل #${raw.rowIndex}"
            val secondVal = cells.drop(1).firstOrNull { it.second.isNotBlank() }?.let { "${it.first}: ${it.second}" } ?: ""
            val allSummary = cells.filter { it.second.isNotBlank() }.joinToString(" • ") { "${it.first}: ${it.second}" }

            GlobalSearchResultItem(
                rowId = raw.rowId,
                worksheetId = raw.worksheetId,
                rowIndex = raw.rowIndex,
                workbookId = raw.workbookId,
                workbookName = raw.workbookName,
                sheetName = raw.sheetName,
                rowDataJson = raw.rowDataJson,
                columns = cols,
                cells = cells,
                primaryTitle = primaryVal,
                secondarySubtitle = secondVal,
                allValuesSummary = allSummary
            )
        }
    }

    suspend fun getGlobalSearchCount(query: String): Long = withContext(Dispatchers.IO) {
        if (query.isBlank()) 0L else {
            try {
                rowDao.globalSearchCount(ftsQuery = toFtsQuery(query), likeQuery = query.trim())
            } catch (_: Exception) {
                rowDao.globalSearchCount(ftsQuery = "\"\"", likeQuery = query.trim())
            }
        }
    }

    suspend fun insertOrUpdateRow(
        worksheetId: Long,
        rowId: Long,
        cellValues: Map<Int, String>
    ) = withContext(Dispatchers.IO) {
        val json = JSONObject()
        val searchSb = StringBuilder()
        cellValues.forEach { (k, v) ->
            json.put(k.toString(), v)
            searchSb.append(v).append(" ")
        }

        if (rowId <= 0) {
            val currentCount = rowDao.getRowCount(worksheetId)
            val newRow = RowEntity(
                worksheetId = worksheetId,
                rowIndex = currentCount + 1,
                rowDataJson = json.toString(),
                primarySearchText = searchSb.toString().trim()
            )
            rowDao.insertRow(newRow)
            updateWorksheetCount(worksheetId, currentCount + 1)
        } else {
            val existing = rowDao.getRowById(rowId)
            val rowIndex = existing?.rowIndex ?: 1L
            val updated = RowEntity(
                id = rowId,
                worksheetId = worksheetId,
                rowIndex = rowIndex,
                rowDataJson = json.toString(),
                primarySearchText = searchSb.toString().trim()
            )
            rowDao.updateRow(updated)
        }
    }

    suspend fun deleteRow(rowId: Long, worksheetId: Long) = withContext(Dispatchers.IO) {
        rowDao.deleteRowById(rowId)
        val count = rowDao.getRowCount(worksheetId)
        updateWorksheetCount(worksheetId, count)
    }

    suspend fun deleteRows(rowIds: List<Long>, worksheetId: Long) = withContext(Dispatchers.IO) {
        rowDao.deleteRowsByIds(rowIds)
        val count = rowDao.getRowCount(worksheetId)
        updateWorksheetCount(worksheetId, count)
    }

    suspend fun deleteAllRowsInWorksheet(worksheetId: Long) = withContext(Dispatchers.IO) {
        rowDao.deleteAllRowsByWorksheetId(worksheetId)
        updateWorksheetCount(worksheetId, 0)
    }

    suspend fun renameWorkbook(id: Long, newName: String) = withContext(Dispatchers.IO) {
        workbookDao.renameWorkbook(id, newName)
    }

    suspend fun deleteWorkbook(workbookId: Long) = withContext(Dispatchers.IO) {
        // Transaction: حذف كل الأجزاء المرتبطة ذرياً — لا صفوف يتيمة عند الانقطاع
        database.withTransaction {
            val sheets = worksheetDao.getWorksheetsByWorkbookIdSync(workbookId)
            for (sheet in sheets) {
                rowDao.deleteAllRowsByWorksheetId(sheet.id)
                columnDao.deleteColumnsByWorksheetId(sheet.id)
            }
            worksheetDao.deleteWorksheetsByWorkbookId(workbookId)
            workbookDao.deleteWorkbookById(workbookId)
        }
    }

    suspend fun importParsedWorkbook(
        parsedData: ExcelReader.ParsedWorkbookData,
        onProgress: (current: Int, total: Int, message: String) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val totalRows = parsedData.sheets.sumOf { it.rows.size.toLong() }

        // Transaction: الاستيراد كله ذري — إما مصنف مكتمل أو لا شيء (لا مصنف فارغ عند الانقطاع)
        database.withTransaction {
            val wbEntity = WorkbookEntity(
                name = parsedData.fileName.substringBeforeLast('.'),
                fileName = parsedData.fileName,
                fileSizeBytes = parsedData.fileSize,
                totalSheets = parsedData.sheets.size,
                totalRows = totalRows
            )
            val wbId = workbookDao.insertWorkbook(wbEntity)

            var processedCount = 0
            val totalSheets = parsedData.sheets.size

            parsedData.sheets.forEachIndexed { sIdx, sheetData ->
                onProgress(sIdx + 1, totalSheets, "حفظ ورقة: ${sheetData.sheetName}")

                val wsEntity = WorksheetEntity(
                    workbookId = wbId,
                    sheetName = sheetData.sheetName,
                    sheetIndex = sIdx,
                    rowCount = sheetData.rows.size.toLong(),
                    columnCount = sheetData.columns.size
                )
                val wsId = worksheetDao.insertWorksheet(wsEntity)

                val columnEntities = sheetData.columns.mapIndexed { cIdx, cName ->
                    ColumnEntity(
                        worksheetId = wsId,
                        columnName = cName,
                        columnIndex = cIdx
                    )
                }
                columnDao.insertColumns(columnEntities)

                // Batch insert rows in chunks of 500
                val rowEntitiesChunk = mutableListOf<RowEntity>()
                sheetData.rows.forEachIndexed { rIdx, rowCells ->
                    val json = JSONObject()
                    val searchSb = StringBuilder()
                    rowCells.forEachIndexed { cellIdx, cellVal ->
                        json.put(cellIdx.toString(), cellVal)
                        searchSb.append(cellVal).append(" ")
                    }
                    rowEntitiesChunk.add(
                        RowEntity(
                            worksheetId = wsId,
                            rowIndex = (rIdx + 1).toLong(),
                            rowDataJson = json.toString(),
                            primarySearchText = searchSb.toString().trim()
                        )
                    )

                    if (rowEntitiesChunk.size >= 500) {
                        rowDao.insertRowsBatch(rowEntitiesChunk)
                        rowEntitiesChunk.clear()
                    }
                }
                if (rowEntitiesChunk.isNotEmpty()) {
                    rowDao.insertRowsBatch(rowEntitiesChunk)
                    rowEntitiesChunk.clear()
                }
            }

            wbId
        }
    }

    suspend fun buildWorksheetExportSheets(worksheetId: Long, selectedRowIds: Set<Long>? = null): List<ExcelWriter.ExportSheet> = withContext(Dispatchers.IO) {
        val ws = worksheetDao.getWorksheetById(worksheetId) ?: throw IllegalStateException("Worksheet not found")
        val columns = columnDao.getColumnsByWorksheetIdSync(worksheetId).sortedBy { it.columnIndex }
        val allRows = rowDao.getAllRowsByWorksheetIdSync(worksheetId)
        val filteredRows = if (!selectedRowIds.isNullOrEmpty()) {
            allRows.filter { selectedRowIds.contains(it.id) }
        } else {
            allRows
        }

        val headers = columns.map { it.columnName }
        val dataRows = filteredRows.map { r ->
            val json = JSONObject(r.rowDataJson)
            columns.map { col ->
                json.optString(col.columnIndex.toString(), "")
            }
        }

        val exportSheet = ExcelWriter.ExportSheet(
            sheetName = ws.sheetName,
            headers = headers,
            rows = dataRows
        )
        listOf(exportSheet)
    }

    suspend fun buildWorkbookExportSheets(workbookId: Long): List<ExcelWriter.ExportSheet> = withContext(Dispatchers.IO) {
        val sheets = worksheetDao.getWorksheetsByWorkbookIdSync(workbookId)
        val exportSheets = mutableListOf<ExcelWriter.ExportSheet>()
        for (ws in sheets) {
            val columns = columnDao.getColumnsByWorksheetIdSync(ws.id).sortedBy { it.columnIndex }
            val allRows = rowDao.getAllRowsByWorksheetIdSync(ws.id)
            val headers = columns.map { it.columnName }
            val dataRows = allRows.map { r ->
                val json = JSONObject(r.rowDataJson)
                columns.map { col ->
                    json.optString(col.columnIndex.toString(), "")
                }
            }
            exportSheets.add(ExcelWriter.ExportSheet(sheetName = ws.sheetName, headers = headers, rows = dataRows))
        }
        exportSheets
    }

    suspend fun exportWorksheetToExcel(worksheetId: Long, targetFile: File) = withContext(Dispatchers.IO) {
        val sheets = buildWorksheetExportSheets(worksheetId)
        ExcelWriter.exportToXlsxFile(targetFile, sheets)
    }

    suspend fun exportWorkbookToExcel(workbookId: Long, targetFile: File) = withContext(Dispatchers.IO) {
        val exportSheets = buildWorkbookExportSheets(workbookId)
        ExcelWriter.exportToXlsxFile(targetFile, exportSheets)
    }

    suspend fun loadSampleData() = withContext(Dispatchers.IO) {
        val bundles = SampleDataGenerator.createSampleWorkbooks()
        for (bundle in bundles) {
            val wbId = workbookDao.insertWorkbook(bundle.workbook)
            for (wsBundle in bundle.worksheets) {
                val ws = wsBundle.worksheet.copy(workbookId = wbId)
                val wsId = worksheetDao.insertWorksheet(ws)

                val cols = wsBundle.columns.map { it.copy(worksheetId = wsId) }
                columnDao.insertColumns(cols)

                val rows = wsBundle.rows.map { it.copy(worksheetId = wsId) }
                rowDao.insertRowsBatch(rows)
            }
        }
    }

    suspend fun clearAllData() = withContext(Dispatchers.IO) {
        database.clearAllTables()
    }

    private suspend fun updateWorksheetCount(worksheetId: Long, count: Long) {
        val ws = worksheetDao.getWorksheetById(worksheetId) ?: return
        worksheetDao.insertWorksheet(ws.copy(rowCount = count))
        // update workbook total
        val allSheets = worksheetDao.getWorksheetsByWorkbookIdSync(ws.workbookId)
        val sum = allSheets.sumOf { it.rowCount }
        val wb = workbookDao.getWorkbookById(ws.workbookId) ?: return
        workbookDao.updateWorkbook(wb.copy(totalRows = sum, updatedAt = System.currentTimeMillis()))
    }
}

