package com.anas.datmatcher.data.repository

import com.anas.datmatcher.data.database.AppDatabase
import com.anas.datmatcher.data.database.entity.ColumnEntity
import com.anas.datmatcher.data.database.entity.ComparisonResultEntity
import com.anas.datmatcher.data.database.entity.RowEntity
import com.anas.datmatcher.data.database.entity.SavedComparisonEntity
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import com.anas.datmatcher.data.excel.ExcelWriter
import com.anas.datmatcher.matching.index.NameSearchIndex
import com.anas.datmatcher.matching.matcher.ArabicNameMatcher
import com.anas.datmatcher.matching.model.AlternativeCandidate
import com.anas.datmatcher.matching.model.MatchClassification
import com.anas.datmatcher.matching.model.NameMatchResult
import com.anas.datmatcher.matching.model.TokenMatchDetail
import com.anas.datmatcher.matching.normalization.NormalizationConfig
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ComparisonRepository(private val database: AppDatabase) {

    private val comparisonDao = database.comparisonDao()
    private val rowDao = database.rowDao()
    private val worksheetDao = database.worksheetDao()
    private val workbookDao = database.workbookDao()
    private val columnDao = database.columnDao()

    val savedComparisons: Flow<List<SavedComparisonEntity>> = comparisonDao.getAllSavedComparisons()
    val totalComparisonsCount: Flow<Int> = comparisonDao.getSavedComparisonsCount()

    fun getResultsForComparison(comparisonId: Long): Flow<List<ComparisonResultEntity>> =
        comparisonDao.getResultsByComparisonId(comparisonId)

    suspend fun getSavedComparison(id: Long): SavedComparisonEntity? = withContext(Dispatchers.IO) {
        comparisonDao.getSavedComparisonById(id)
    }

    suspend fun deleteSavedComparison(id: Long) = withContext(Dispatchers.IO) {
        // Transaction: حذف النتائج والعنوان معاً — لا بقايا نتائج يتيمة
        database.withTransaction {
            comparisonDao.deleteResultsByComparisonId(id)
            comparisonDao.deleteSavedComparisonById(id)
        }
    }

    suspend fun runComparison(
        sourceWorksheetId: Long,
        sourceColIndex: Int,
        targetWorksheetId: Long,
        targetColIndex: Int,
        config: NormalizationConfig = NormalizationConfig(),
        onProgress: (processed: Int, total: Int, matchesFound: Int) -> Unit
    ): List<NameMatchResult> = withContext(Dispatchers.Default) {
        // حماية من OutOfMemoryError: افحص العدد أولاً باستعلام COUNT خفيف
        // وارفض مبكراً بدل تحميل كل الصفوف في الذاكرة ثم الاكتشاف
        val MAX_ROWS = 100_000

        val sourceCount = rowDao.getRowCountSync(sourceWorksheetId)
        if (sourceCount > MAX_ROWS) {
            throw IllegalStateException(
                "عدد سجلات كشف المصدر ($sourceCount) يتجاوز الحد الأقصى المدعوم ($MAX_ROWS سجل). " +
                "يرجى تقسيم الملف إلى أجزاء أصغر."
            )
        }
        val targetCount = rowDao.getRowCountSync(targetWorksheetId)
        if (targetCount > MAX_ROWS) {
            throw IllegalStateException(
                "عدد سجلات قاعدة البيانات المرجعية ($targetCount) يتجاوز الحد الأقصى ($MAX_ROWS سجل). " +
                "يرجى تقسيم الملف إلى أجزاء أصغر."
            )
        }

        val sourceRows = rowDao.getAllRowsByWorksheetIdSync(sourceWorksheetId)
        val targetRows = rowDao.getAllRowsByWorksheetIdSync(targetWorksheetId)

        val targetRowsMap = targetRows.associateBy { it.id }

        // إصلاح P2-2: خريطة خلايا الصفوف المستهدفة تُحلَّل مرة واحدة لكل صف
        // بدل إعادة تحليل JSON عند كل مطابقة (كان يصل إلى 100k تحليلاً متكرراً)
        val targetCellsCache = HashMap<Long, Map<Int, String>>()

        // Extract target names for indexing
        val targetEntries = targetRows.mapNotNull { r ->
            val json = JSONObject(r.rowDataJson)
            val nameVal = json.optString(targetColIndex.toString(), "").trim()
            if (nameVal.isNotBlank()) Pair(r.id, nameVal) else null
        }

        // Build fast in-memory index
        val searchIndex = NameSearchIndex(config)
        searchIndex.buildIndex(targetEntries)

        val results = mutableListOf<NameMatchResult>()
        var matchesCount = 0
        val totalSource = sourceRows.size

        sourceRows.forEachIndexed { index, sRow ->
            // نقطة إلغاء تعاونية: توقف فوراً عند إلغاء المستخدم بدل إكمال الحلقة كاملة
            currentCoroutineContext().ensureActive()

            val jsonS = JSONObject(sRow.rowDataJson)
            val sName = jsonS.optString(sourceColIndex.toString(), "").trim()

            val sourceRowMap = mutableMapOf<Int, String>()
            jsonS.keys().forEach { k ->
                val colIdx = k.toIntOrNull()
                if (colIdx != null) sourceRowMap[colIdx] = jsonS.optString(k, "")
            }

            val candidates = searchIndex.findCandidates(sName, maxCandidates = 10)
            val matchRes = ArabicNameMatcher.matchSingle(
                sourceRowId = sRow.id,
                sourceRawName = sName,
                candidateEntries = candidates,
                config = config
            )

            val matchedRow = matchRes.matchedRowId?.let { targetRowsMap[it] }
            val matchedRowMap = matchedRow?.let { tRow ->
                targetCellsCache.getOrPut(tRow.id) {
                    try {
                        val jsonT = JSONObject(tRow.rowDataJson)
                        val map = mutableMapOf<Int, String>()
                        jsonT.keys().forEach { k ->
                            val colIdx = k.toIntOrNull()
                            if (colIdx != null) map[colIdx] = jsonT.optString(k, "")
                        }
                        map
                    } catch (_: Exception) {
                        emptyMap()
                    }
                }
            }

            val enrichedResult = matchRes.copy(
                sourceRowData = sourceRowMap,
                matchedRowData = matchedRowMap
            )

            if (enrichedResult.matchClassification != MatchClassification.UNMATCHED) {
                matchesCount++
            }

            results.add(enrichedResult)

            if ((index + 1) % 50 == 0 || index == totalSource - 1) {
                onProgress(index + 1, totalSource, matchesCount)
            }
        }

        results
    }

    suspend fun saveComparisonRun(
        title: String,
        sourceWorksheetId: Long,
        targetWorksheetId: Long,
        sourceColName: String,
        targetColName: String,
        results: List<NameMatchResult>
    ): Long = withContext(Dispatchers.IO) {
        val sourceWs = worksheetDao.getWorksheetById(sourceWorksheetId)
        val targetWs = worksheetDao.getWorksheetById(targetWorksheetId)
        val sourceWb = sourceWs?.let { workbookDao.getWorkbookById(it.workbookId) }
        val targetWb = targetWs?.let { workbookDao.getWorkbookById(it.workbookId) }

        val fullCount = results.count { it.matchClassification == MatchClassification.FULL_MATCH }.toLong()
        val partialCount = results.count { it.matchClassification == MatchClassification.PARTIAL_MATCH || it.matchClassification == MatchClassification.STRONG_MATCH }.toLong()
        val unmatchedCount = results.count { it.matchClassification == MatchClassification.UNMATCHED }.toLong()
        val ambCount = results.count { it.matchClassification == MatchClassification.AMBIGUOUS_MATCH }.toLong()

        val compEntity = SavedComparisonEntity(
            title = title,
            sourceWorkbookName = sourceWb?.name ?: "كشف المصدر",
            sourceSheetName = sourceWs?.sheetName ?: "ورقة المصدر",
            targetWorkbookName = targetWb?.name ?: "قاعدة البيانات",
            targetSheetName = targetWs?.sheetName ?: "ورقة المرجع",
            sourceColumnName = sourceColName,
            targetColumnName = targetColName,
            totalSourceRows = results.size.toLong(),
            fullMatchCount = fullCount,
            partialMatchCount = partialCount,
            unmatchedCount = unmatchedCount,
            ambiguousCount = ambCount
        )

        database.withTransaction {
            val compId = comparisonDao.insertSavedComparison(compEntity)

            // Batch insert results in chunks of 500
            val resultEntitiesChunk = mutableListOf<ComparisonResultEntity>()
            results.forEach { r ->
                val tokenJsonArr = JSONArray()
                r.tokenDetails.forEach { t ->
                    val tObj = JSONObject().apply {
                        put("sourcePart", t.sourcePart)
                        put("targetPart", t.targetPart ?: "")
                        put("isMatched", t.isMatched)
                        put("position", t.position)
                    }
                    tokenJsonArr.put(tObj)
                }

                // حفظ المرشحين البديلين — كانوا يُفقدون سابقاً عند إعادة فتح المقارنة المحفوظة
                val altJsonArr = JSONArray()
                r.alternativeCandidates.forEach { a ->
                    val aObj = JSONObject().apply {
                        put("targetRowId", a.targetRowId)
                        put("targetRawName", a.targetRawName)
                        put("score", a.score.toDouble())
                        put("matchLevelDescription", a.matchLevelDescription)
                    }
                    altJsonArr.put(aObj)
                }

                resultEntitiesChunk.add(
                    ComparisonResultEntity(
                        comparisonId = compId,
                        sourceRowId = r.sourceRowId,
                        matchedRowId = r.matchedRowId,
                        sourceName = r.sourceRawName,
                        matchedName = r.matchedRawName,
                        matchLevelDescription = r.matchLevelDescription,
                        matchedPartsCount = r.matchedPartsCount,
                        totalPartsCount = r.totalPartsCount,
                        score = r.score,
                        matchType = r.matchClassification.name,
                        tokenDetailsJson = tokenJsonArr.toString(),
                        candidateRank = 1,
                        alternativesJson = altJsonArr.toString()
                    )
                )

                if (resultEntitiesChunk.size >= 500) {
                    comparisonDao.insertResultsBatch(resultEntitiesChunk)
                    resultEntitiesChunk.clear()
                }
            }
            if (resultEntitiesChunk.isNotEmpty()) {
                comparisonDao.insertResultsBatch(resultEntitiesChunk)
                resultEntitiesChunk.clear()
            }

            compId
        }
    }

    suspend fun saveProcessedResultsAsWorkbook(
        title: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Long = withContext(Dispatchers.IO) {
        val safeTitle = title.ifBlank { "نتائج التدقيق ${System.currentTimeMillis() % 10000}" }

        // Transaction: المصنف وأوراقه وصفوفه تُحفظ ذرياً
        database.withTransaction {
            val wbEntity = WorkbookEntity(
                name = safeTitle,
                fileName = "$safeTitle.xlsx",
                fileSizeBytes = 0L,
                totalSheets = 1,
                totalRows = rows.size.toLong(),
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            val wbId = workbookDao.insertWorkbook(wbEntity)

            val wsEntity = WorksheetEntity(
                workbookId = wbId,
                sheetName = "النتائج المعالجة",
                sheetIndex = 0,
                rowCount = rows.size.toLong(),
                columnCount = headers.size,
                createdAt = System.currentTimeMillis()
            )
            val wsId = worksheetDao.insertWorksheet(wsEntity)

            val colEntities = headers.mapIndexed { idx, h ->
                ColumnEntity(
                    worksheetId = wsId,
                    columnName = h,
                    columnIndex = idx,
                    dataType = "TEXT"
                )
            }
            columnDao.insertColumns(colEntities)

            val rowBatch = mutableListOf<RowEntity>()
            rows.forEachIndexed { rIdx, rowList ->
                val json = JSONObject()
                val searchSb = StringBuilder()
                rowList.forEachIndexed { cIdx, cellVal ->
                    json.put(cIdx.toString(), cellVal)
                    searchSb.append(cellVal).append(" ")
                }
                rowBatch.add(
                    RowEntity(
                        worksheetId = wsId,
                        rowIndex = (rIdx + 1).toLong(),
                        rowDataJson = json.toString(),
                        primarySearchText = searchSb.toString().trim()
                    )
                )
                if (rowBatch.size >= 500) {
                    rowDao.insertRowsBatch(rowBatch)
                    rowBatch.clear()
                }
            }
            if (rowBatch.isNotEmpty()) {
                rowDao.insertRowsBatch(rowBatch)
                rowBatch.clear()
            }

            wbId
        }
    }

    fun buildCustomExportSheets(
        sheetTitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ): List<ExcelWriter.ExportSheet> {
        val sheet = ExcelWriter.ExportSheet(
            sheetName = sheetTitle.take(30).ifBlank { "نتائج التدقيق" },
            headers = headers,
            rows = rows
        )
        return listOf(sheet)
    }

    fun buildResultsExportSheets(
        results: List<NameMatchResult>
    ): List<ExcelWriter.ExportSheet> {
        val headers = listOf("الرقم", "اسم المصدر", "أفضل تطابق في القاعدة", "نوع المطابقة", "درجة التطابق", "النسبة %")

        fun mapRows(list: List<NameMatchResult>): List<List<String>> {
            return list.mapIndexed { idx, r ->
                listOf(
                    (idx + 1).toString(),
                    r.sourceRawName,
                    r.matchedRawName ?: "—",
                    r.matchClassification.titleAr,
                    r.matchLevelDescription,
                    "${(r.score * 100).toInt()}%"
                )
            }
        }

        val allSheet = ExcelWriter.ExportSheet("كافة النتائج", headers, mapRows(results))
        val fullSheet = ExcelWriter.ExportSheet("مطابقة تامة", headers, mapRows(results.filter { it.matchClassification == MatchClassification.FULL_MATCH }))
        val partialSheet = ExcelWriter.ExportSheet("مطابقة جزئية", headers, mapRows(results.filter { it.matchClassification == MatchClassification.PARTIAL_MATCH || it.matchClassification == MatchClassification.STRONG_MATCH }))
        val unmatchedSheet = ExcelWriter.ExportSheet("غير مطابق", headers, mapRows(results.filter { it.matchClassification == MatchClassification.UNMATCHED }))
        val ambiguousSheet = ExcelWriter.ExportSheet("مطابقات متعددة", headers, mapRows(results.filter { it.matchClassification == MatchClassification.AMBIGUOUS_MATCH }))

        return listOf(allSheet, fullSheet, partialSheet, unmatchedSheet, ambiguousSheet)
    }

    suspend fun exportCustomResultsToExcel(
        outputFile: File,
        sheetTitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ) = withContext(Dispatchers.IO) {
        val sheets = buildCustomExportSheets(sheetTitle, headers, rows)
        ExcelWriter.exportToXlsxFile(outputFile, sheets)
    }

    suspend fun exportResultsToExcel(
        comparisonTitle: String,
        results: List<NameMatchResult>,
        outputFile: File
    ) = withContext(Dispatchers.IO) {
        val sheets = buildResultsExportSheets(results)
        ExcelWriter.exportToXlsxFile(outputFile, sheets)
    }

    fun parseTokenDetails(json: String): List<TokenMatchDetail> {
        val list = mutableListOf<TokenMatchDetail>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    TokenMatchDetail(
                        sourcePart = obj.optString("sourcePart", ""),
                        targetPart = obj.optString("targetPart", "").ifEmpty { null },
                        isMatched = obj.optBoolean("isMatched", false),
                        position = obj.optInt("position", i)
                    )
                )
            }
        } catch (_: Exception) { }
        return list
    }

    /** يقرأ المرشحين البديلين المحفوظين (v2 وما بعده؛ الملفات القديمة تعيد قائمة فارغة). */
    fun parseAlternatives(json: String?): List<AlternativeCandidate> {
        if (json.isNullOrBlank()) return emptyList()
        val list = mutableListOf<AlternativeCandidate>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    AlternativeCandidate(
                        targetRowId = obj.optLong("targetRowId", 0L),
                        targetRawName = obj.optString("targetRawName", ""),
                        score = obj.optDouble("score", 0.0).toFloat(),
                        matchLevelDescription = obj.optString("matchLevelDescription", "")
                    )
                )
            }
        } catch (_: Exception) { }
        return list
    }
}

