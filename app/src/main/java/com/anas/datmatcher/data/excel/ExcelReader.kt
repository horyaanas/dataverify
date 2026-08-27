package com.anas.datmatcher.data.excel

import android.content.Context
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

object ExcelReader {

    data class ParsedWorkbookData(
        val fileName: String,
        val fileSize: Long,
        val sheets: List<ParsedSheetData>
    )

    data class ParsedSheetData(
        val sheetName: String,
        val sheetIndex: Int,
        val columns: List<String>,
        val rows: List<List<String>>
    )

    /**
     * Inspects file structure (sheet names, column headers, estimated rows, and sample rows for grid preview).
     */
    fun inspectFile(
        context: Context,
        uri: Uri,
        fileName: String,
        fileSize: Long
    ): ExcelFileMeta {
        val cachedFile = stageFileLocally(context, uri, fileName)
        val actualSize = if (fileSize > 0) fileSize else cachedFile.length()

        try {
            return if (isZipFile(cachedFile)) {
                inspectXlsxFile(cachedFile, fileName, actualSize)
            } else if (isXmlSpreadsheet2003(cachedFile)) {
                inspectXmlSpreadsheet2003(cachedFile, fileName, actualSize)
            } else if (isHtmlTableFile(cachedFile)) {
                inspectHtmlTable(cachedFile, fileName, actualSize)
            } else {
                inspectTextFile(cachedFile, fileName, actualSize)
            }
        } catch (e: Exception) {
            // إذا كان الملف بتنسيق ZIP/XLSX أو XML وفشل، نطلق استثناءً واضحاً بدل السقوط الصامت للنص المشوه (P2-8)
            if (isZipFile(cachedFile) || isXmlSpreadsheet2003(cachedFile)) {
                throw IllegalStateException("الملف تالف أو تعذر استخراج بيانات Excel منه: ${e.message}", e)
            }
            try {
                return inspectTextFile(cachedFile, fileName, actualSize)
            } catch (fallbackEx: Exception) {
                return ExcelFileMeta(
                    fileName = fileName,
                    fileSizeBytes = actualSize,
                    sheets = listOf(
                        ExcelSheetMeta(
                            sheetIndex = 0,
                            sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" },
                            estimatedRowCount = 0,
                            columnNames = listOf("العمود 1", "العمود 2"),
                            sampleRows = emptyList()
                        )
                    )
                )
            }
        } finally {
            // تنظيف فوري للملف المؤقت بعد انتهاء الفحص (P2-7)
            try { cachedFile.delete() } catch (_: Exception) {}
        }
    }

    /**
     * Reads all selected sheets and columns into ParsedWorkbookData.
     */
    fun readWorkbookFull(
        context: Context,
        uri: Uri,
        fileName: String,
        selectedSheets: Set<Int>? = null,
        selectedColumnsBySheet: Map<Int, Set<Int>>? = null,
        headerRowIndexBySheet: Map<Int, Int>? = null,
        transposeBySheet: Map<Int, Boolean>? = null,
        dateColumnsBySheet: Map<Int, Set<Int>>? = null,
        onProgress: (currentSheet: String, rowsProcessed: Long, totalEstimate: Long) -> Unit = { _, _, _ -> }
    ): ParsedWorkbookData {
        val cachedFile = stageFileLocally(context, uri, fileName)

        val rawData = try {
            if (isZipFile(cachedFile)) {
                readXlsxFileFull(cachedFile, fileName, selectedSheets, selectedColumnsBySheet, headerRowIndexBySheet, dateColumnsBySheet, onProgress)
            } else if (isXmlSpreadsheet2003(cachedFile)) {
                readXmlSpreadsheet2003Full(cachedFile, fileName, selectedSheets, selectedColumnsBySheet, headerRowIndexBySheet, dateColumnsBySheet, onProgress)
            } else if (isHtmlTableFile(cachedFile)) {
                readHtmlTableFull(cachedFile, fileName, selectedColumnsBySheet, headerRowIndexBySheet)
            } else {
                readTextFileFull(cachedFile, fileName, selectedColumnsBySheet, headerRowIndexBySheet)
            }
        } catch (e: Exception) {
            // إذا كان الملف XLSX/XML وفشل تحليله، لا نسقط للنص الثنائي المشوه بل نرمي استثناءً صريحاً (P2-8)
            if (isZipFile(cachedFile) || isXmlSpreadsheet2003(cachedFile)) {
                throw IllegalStateException("تعذر قراءة ملف Excel: الملف تالف أو غير متوافق (${e.message})", e)
            }
            try {
                readTextFileFull(cachedFile, fileName, selectedColumnsBySheet, headerRowIndexBySheet)
            } catch (fallbackEx: Exception) {
                ParsedWorkbookData(
                    fileName = fileName,
                    fileSize = cachedFile.length(),
                    sheets = listOf(
                        ParsedSheetData(
                            sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" },
                            sheetIndex = 0,
                            columns = listOf("البيانات"),
                            rows = emptyList()
                        )
                    )
                )
            }
        } finally {
            // تنظيف فوري للملف المؤقت بعد انتهاء القراءة (P2-7)
            try { cachedFile.delete() } catch (_: Exception) {}
        }

        // Apply Transpose if requested for any sheet
        if (transposeBySheet == null || transposeBySheet.values.none { it }) {
            return rawData
        }

        val modifiedSheets = rawData.sheets.map { sheet ->
            if (transposeBySheet[sheet.sheetIndex] == true) {
                transposeSheet(sheet)
            } else {
                sheet
            }
        }

        return rawData.copy(sheets = modifiedSheets)
    }

    private fun transposeSheet(sheet: ParsedSheetData): ParsedSheetData {
        val allTable = mutableListOf<List<String>>()
        allTable.add(sheet.columns)
        allTable.addAll(sheet.rows)

        if (allTable.isEmpty() || allTable[0].isEmpty()) return sheet

        val rowCount = allTable.size
        val colCount = allTable.maxOfOrNull { it.size } ?: 0

        val newTable = Array(colCount) { colIdx ->
            Array(rowCount) { rowIdx ->
                allTable.getOrNull(rowIdx)?.getOrNull(colIdx) ?: ""
            }.toList()
        }.toList()

        if (newTable.isEmpty()) return sheet

        val newHeaders = newTable.first().mapIndexed { idx, h ->
            if (h.isNotBlank()) h else "العمود ${idx + 1}"
        }
        val newRows = newTable.drop(1)

        return ParsedSheetData(
            sheetName = sheet.sheetName,
            sheetIndex = sheet.sheetIndex,
            columns = newHeaders,
            rows = newRows
        )
    }

    // ==========================================
    // Local File Staging (Collision-Free & Safe)
    // ==========================================

    private fun stageFileLocally(context: Context, uri: Uri, fileName: String): File {
        val cacheDir = File(context.cacheDir, "import_staging").apply { mkdirs() }
        val ext = fileName.substringAfterLast('.', "xlsx").ifBlank { "xlsx" }
        val uniquePrefix = UUID.randomUUID().toString().take(8)
        val targetFile = File(cacheDir, "stage_${uniquePrefix}.$ext")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("تعذر فتح وقراءة ملف الإدخال")

        // تنظيف الملفات المؤقتة القديمة لمنع تراكمها في التخزين الداخلي
        cleanupOldStagedFiles(cacheDir)

        return targetFile
    }

    /**
     * يحذف الملفات المؤقتة التي مضى عليها أكثر من 30 دقيقة.
     * يُستدعى تلقائياً بعد كل عملية استيراد.
     */
    private fun cleanupOldStagedFiles(dir: File) {
        val maxAgeMs = 30 * 60 * 1000L // 30 دقيقة
        try {
            dir.listFiles()?.filter { file ->
                file.name.startsWith("stage_") &&
                        (System.currentTimeMillis() - file.lastModified()) > maxAgeMs
            }?.forEach { it.delete() }
        } catch (_: Exception) {
            // تجاهل أخطاء التنظيف — لا تؤثر على عملية الاستيراد
        }
    }

    private fun isZipFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                        (header[2] == 0x03.toByte() || header[2] == 0x05.toByte() || header[2] == 0x07.toByte())
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isXmlSpreadsheet2003(file: File): Boolean {
        if (!file.exists() || file.length() < 10) return false
        return try {
            FileInputStream(file).use { fis ->
                val buf = ByteArray(minOf(2048, file.length().toInt()))
                val read = fis.read(buf)
                if (read > 0) {
                    val str = String(buf, 0, read)
                    str.contains("urn:schemas-microsoft-com:office:spreadsheet") ||
                            (str.contains("<?xml") && str.contains("<Workbook"))
                } else false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isHtmlTableFile(file: File): Boolean {
        if (!file.exists() || file.length() < 10) return false
        return try {
            FileInputStream(file).use { fis ->
                val buf = ByteArray(minOf(2048, file.length().toInt()))
                val read = fis.read(buf)
                if (read > 0) {
                    val str = String(buf, 0, read).lowercase()
                    str.contains("<html") || str.contains("<table") || str.contains("<tr")
                } else false
            }
        } catch (_: Exception) {
            false
        }
    }

    // ==========================================
    // 1. Modern OpenXML (XLSX) Parser
    // ==========================================

    private fun inspectXlsxFile(
        file: File,
        fileName: String,
        fileSize: Long
    ): ExcelFileMeta {
        val zipFile = ZipFile(file)
        try {
            val sharedStrings = loadSharedStrings(zipFile)
            val dateStyles = parseDateStyleIndices(zipFile)
            val sheetTargets = loadSheetDefinitions(zipFile)
            val sheetsMeta = mutableListOf<ExcelSheetMeta>()

            val targets = if (sheetTargets.isNotEmpty()) sheetTargets else {
                findWorksheetEntries(zipFile).mapIndexed { i, path ->
                    SheetDefinition("ورقة ${i + 1}", path)
                }
            }

            targets.forEachIndexed { index, sheetDef ->
                val inspection = inspectWorksheetEntry(zipFile, sheetDef.entryPath, sharedStrings, dateStyles)
                sheetsMeta.add(
                    ExcelSheetMeta(
                        sheetIndex = index,
                        sheetName = sheetDef.name,
                        estimatedRowCount = inspection.estimatedRowCount,
                        columnNames = if (inspection.headers.isNotEmpty()) inspection.headers else listOf("العمود 1", "العمود 2"),
                        sampleRows = inspection.sampleRows
                    )
                )
            }

            if (sheetsMeta.isEmpty()) {
                sheetsMeta.add(
                    ExcelSheetMeta(
                        sheetIndex = 0,
                        sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" },
                        estimatedRowCount = 0,
                        columnNames = listOf("العمود 1"),
                        sampleRows = emptyList()
                    )
                )
            }

            return ExcelFileMeta(
                fileName = fileName,
                fileSizeBytes = fileSize,
                sheets = sheetsMeta
            )
        } finally {
            zipFile.close()
        }
    }

    private fun readXlsxFileFull(
        file: File,
        fileName: String,
        selectedSheets: Set<Int>?,
        selectedColumnsBySheet: Map<Int, Set<Int>>?,
        headerRowIndexBySheet: Map<Int, Int>?,
        dateColumnsBySheet: Map<Int, Set<Int>>?,
        onProgress: (currentSheet: String, rowsProcessed: Long, totalEstimate: Long) -> Unit
    ): ParsedWorkbookData {
        val zipFile = ZipFile(file)
        try {
            val sharedStrings = loadSharedStrings(zipFile)
            val dateStyles = parseDateStyleIndices(zipFile)
            var sheetDefs = loadSheetDefinitions(zipFile)
            if (sheetDefs.isEmpty()) {
                sheetDefs = findWorksheetEntries(zipFile).mapIndexed { i, path ->
                    SheetDefinition("ورقة ${i + 1}", path)
                }
            }

            val parsedSheets = mutableListOf<ParsedSheetData>()

            sheetDefs.forEachIndexed { index, sheetDef ->
                if (selectedSheets == null || selectedSheets.contains(index)) {
                    val colFilter = selectedColumnsBySheet?.get(index)
                    val headerRowOverride = headerRowIndexBySheet?.get(index)
                    val dateCols = dateColumnsBySheet?.get(index)
                    val sheetData = parseWorksheetFull(
                        zipFile = zipFile,
                        entryPath = sheetDef.entryPath,
                        sheetName = sheetDef.name,
                        sheetIndex = index,
                        sharedStrings = sharedStrings,
                        dateStyles = dateStyles,
                        columnFilter = colFilter,
                        headerRowOverride = headerRowOverride,
                        userDateColumns = dateCols,
                        onProgress = onProgress
                    )
                    parsedSheets.add(sheetData)
                }
            }

            return ParsedWorkbookData(
                fileName = fileName,
                fileSize = file.length(),
                sheets = parsedSheets
            )
        } finally {
            zipFile.close()
        }
    }

    private data class SheetDefinition(val name: String, val entryPath: String)

    private fun loadSheetDefinitions(zipFile: ZipFile): List<SheetDefinition> {
        val relsMap = mutableMapOf<String, String>()
        val relsEntry = findEntryIgnoreCase(zipFile, "xl/_rels/workbook.xml.rels")
        if (relsEntry != null) {
            zipFile.getInputStream(relsEntry).use { stream ->
                val parser = Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    if (eventType == XmlPullParser.START_TAG && (parser.name.equals("Relationship", ignoreCase = true) || parser.name.endsWith(":Relationship", ignoreCase = true))) {
                        val id = parser.getAttributeValue(null, "Id")
                        val target = parser.getAttributeValue(null, "Target")
                        if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                            val cleanTarget = if (target.startsWith("/")) target.substring(1)
                            else if (!target.startsWith("xl/")) "xl/$target"
                            else target
                            relsMap[id] = cleanTarget.replace('\\', '/')
                        }
                    }
                    eventType = parser.next()
                }
            }
        }

        val sheetList = mutableListOf<SheetDefinition>()
        val wbEntry = findEntryIgnoreCase(zipFile, "xl/workbook.xml")
        if (wbEntry != null) {
            zipFile.getInputStream(wbEntry).use { stream ->
                val parser = Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                var eventType = parser.eventType
                var sheetCount = 0
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    if (eventType == XmlPullParser.START_TAG && (parser.name.equals("sheet", ignoreCase = true) || parser.name.endsWith(":sheet", ignoreCase = true))) {
                        sheetCount++
                        val name = parser.getAttributeValue(null, "name") ?: "ورقة $sheetCount"
                        val rId = parser.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                            ?: parser.getAttributeValue(null, "r:id")
                            ?: parser.getAttributeValue(null, "id")

                        val resolvedPath = if (rId != null && relsMap.containsKey(rId)) {
                            relsMap[rId]!!
                        } else {
                            "xl/worksheets/sheet$sheetCount.xml"
                        }
                        sheetList.add(SheetDefinition(name, resolvedPath))
                    }
                    eventType = parser.next()
                }
            }
        }

        return sheetList
    }

    private fun findWorksheetEntries(zipFile: ZipFile): List<String> {
        val entries = mutableListOf<String>()
        val en = zipFile.entries()
        while (en.hasMoreElements()) {
            val entry = en.nextElement()
            val normalized = entry.name.replace('\\', '/')
            if (normalized.matches(Regex("(?i)xl/worksheets/sheet.*\\.xml"))) {
                entries.add(normalized)
            }
        }
        return entries.sorted()
    }

    private fun loadSharedStrings(zipFile: ZipFile): List<String> {
        val strings = mutableListOf<String>()
        val entry = findEntryIgnoreCase(zipFile, "xl/sharedStrings.xml") ?: return strings

        zipFile.getInputStream(entry).use { stream ->
            val parser = Xml.newPullParser()
            parser.setInput(stream, "UTF-8")
            var eventType = parser.eventType
            val currentText = StringBuilder()
            var inT = false

            while (eventType != XmlPullParser.END_DOCUMENT) {
                val tagName = parser.name ?: ""
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (tagName.equals("si", ignoreCase = true) || tagName.endsWith(":si", ignoreCase = true)) {
                            currentText.setLength(0)
                        } else if (tagName.equals("t", ignoreCase = true) || tagName.endsWith(":t", ignoreCase = true)) {
                            inT = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inT) {
                            currentText.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (tagName.equals("t", ignoreCase = true) || tagName.endsWith(":t", ignoreCase = true)) {
                            inT = false
                        } else if (tagName.equals("si", ignoreCase = true) || tagName.endsWith(":si", ignoreCase = true)) {
                            strings.add(currentText.toString())
                        }
                    }
                }
                eventType = parser.next()
            }
        }
        return strings
    }

    private fun parseDateStyleIndices(zipFile: ZipFile): Set<Int> {
        val entry = findEntryIgnoreCase(zipFile, "xl/styles.xml") ?: return emptySet()
        val customDateNumFmts = mutableSetOf<Int>()
        val standardDateFmts = setOf(14, 15, 16, 17, 18, 19, 20, 21, 22, 45, 46, 47, 58)
        val dateStyles = mutableSetOf<Int>()

        try {
            zipFile.getInputStream(entry).use { stream ->
                val parser = Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                var eventType = parser.eventType
                var inCellXfs = false
                var currentXfIndex = 0

                while (eventType != XmlPullParser.END_DOCUMENT) {
                    val tagName = parser.name ?: ""
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            if (tagName.equals("numFmt", ignoreCase = true) || tagName.endsWith(":numFmt", ignoreCase = true)) {
                                val idStr = parser.getAttributeValue(null, "numFmtId")
                                val code = parser.getAttributeValue(null, "formatCode")?.lowercase() ?: ""
                                val id = idStr?.toIntOrNull()
                                if (id != null) {
                                    if (code.contains("yy") || code.contains("dd") || code.contains("mmm") ||
                                        code.contains("d/m") || code.contains("m/d") || code.contains("yyyy") ||
                                        code.contains("تاريخ") || code.contains("hh:") || code.contains(":ss") ||
                                        code.contains("date") || code.contains("mm-dd")) {
                                        customDateNumFmts.add(id)
                                    }
                                }
                            } else if (tagName.equals("cellXfs", ignoreCase = true) || tagName.endsWith(":cellXfs", ignoreCase = true)) {
                                inCellXfs = true
                                currentXfIndex = 0
                            } else if (inCellXfs && (tagName.equals("xf", ignoreCase = true) || tagName.endsWith(":xf", ignoreCase = true))) {
                                val numFmtIdStr = parser.getAttributeValue(null, "numFmtId")
                                val numFmtId = numFmtIdStr?.toIntOrNull() ?: 0
                                if (standardDateFmts.contains(numFmtId) || customDateNumFmts.contains(numFmtId)) {
                                    dateStyles.add(currentXfIndex)
                                }
                                currentXfIndex++
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (tagName.equals("cellXfs", ignoreCase = true) || tagName.endsWith(":cellXfs", ignoreCase = true)) {
                                inCellXfs = false
                            }
                        }
                    }
                    eventType = parser.next()
                }
            }
        } catch (_: Exception) { }
        return dateStyles
    }

    data class SheetInspectionResult(
        val headers: List<String>,
        val estimatedRowCount: Long,
        val sampleRows: List<List<String>>
    )

    private fun inspectWorksheetEntry(
        zipFile: ZipFile,
        entryPath: String,
        sharedStrings: List<String>,
        dateStyles: Set<Int> = emptySet()
    ): SheetInspectionResult {
        val entry = findEntryIgnoreCase(zipFile, entryPath)
            ?: return SheetInspectionResult(emptyList(), 0L, emptyList())

        val sampleRowsCollected = mutableListOf<List<String>>()
        var totalRowCount = 0L

        zipFile.getInputStream(entry).use { stream ->
            val parser = Xml.newPullParser()
            parser.setInput(stream, "UTF-8")
            var eventType = parser.eventType
            var currentCellCol = -1
            var currentCellType: String? = null
            var currentCellIsDate = false
            val currentCellValue = StringBuilder()
            var inValue = false
            val currentRowMap = mutableMapOf<Int, String>()
            var maxRowCol = 0

            while (eventType != XmlPullParser.END_DOCUMENT) {
                val tagName = parser.name ?: ""
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (tagName.equals("row", ignoreCase = true) || tagName.endsWith(":row", ignoreCase = true)) {
                            currentRowMap.clear()
                            currentCellCol = -1
                            maxRowCol = 0
                        } else if (tagName.equals("c", ignoreCase = true) || tagName.endsWith(":c", ignoreCase = true)) {
                            val rCoord = parser.getAttributeValue(null, "r")
                            currentCellCol = if (rCoord != null) parseColumnIndex(rCoord) else (currentCellCol + 1)
                            if (currentCellCol > maxRowCol) maxRowCol = currentCellCol
                            currentCellType = parser.getAttributeValue(null, "t")
                            val sAttr = parser.getAttributeValue(null, "s")?.toIntOrNull()
                            currentCellIsDate = sAttr != null && dateStyles.contains(sAttr)
                            currentCellValue.setLength(0)
                        } else if (tagName.equals("v", ignoreCase = true) || tagName.equals("t", ignoreCase = true)) {
                            inValue = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inValue) {
                            currentCellValue.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (tagName.equals("v", ignoreCase = true) || tagName.equals("t", ignoreCase = true)) {
                            inValue = false
                        } else if (tagName.equals("c", ignoreCase = true) || tagName.endsWith(":c", ignoreCase = true)) {
                            val cellStr = resolveCellValue(currentCellValue.toString(), currentCellType, sharedStrings, currentCellIsDate)
                            if (cellStr.isNotBlank()) {
                                currentRowMap[currentCellCol] = cellStr
                            }
                        } else if (tagName.equals("row", ignoreCase = true) || tagName.endsWith(":row", ignoreCase = true)) {
                            totalRowCount++
                            if (sampleRowsCollected.size < 25) {
                                val colLimit = maxOf(maxRowCol + 1, currentRowMap.keys.maxOrNull()?.plus(1) ?: 0)
                                val rowList = (0 until colLimit).map { i -> currentRowMap[i] ?: "" }
                                if (rowList.any { it.isNotBlank() }) {
                                    sampleRowsCollected.add(rowList)
                                }
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        }

        if (sampleRowsCollected.isEmpty()) {
            return SheetInspectionResult(listOf("العمود 1"), 0L, emptyList())
        }

        // Smart Header Selection:
        val headerRowIndex = detectHeaderRowIndex(sampleRowsCollected)
        val rawHeaders = sampleRowsCollected[headerRowIndex]
        val maxCols = maxOf(rawHeaders.size, sampleRowsCollected.maxOfOrNull { it.size } ?: 0)

        val headers = (0 until maxCols).map { i ->
            val h = rawHeaders.getOrNull(i)?.trim()
            if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
        }

        val sampleDataRows = sampleRowsCollected.drop(headerRowIndex + 1).take(15).map { row ->
            (0 until maxCols).map { i -> row.getOrNull(i) ?: "" }
        }

        val estimatedDataRows = maxOf(0L, totalRowCount - (headerRowIndex + 1))

        return SheetInspectionResult(
            headers = headers,
            estimatedRowCount = estimatedDataRows,
            sampleRows = sampleDataRows
        )
    }

    private fun detectHeaderRowIndex(sampleRows: List<List<String>>): Int {
        if (sampleRows.isEmpty()) return 0
        if (sampleRows.size == 1) return 0

        val row0Count = sampleRows[0].count { it.isNotBlank() }
        val row1Count = sampleRows[1].count { it.isNotBlank() }

        // If row 0 has at least 2 non-empty values, it is very likely the header row
        if (row0Count >= 2 && row0Count >= (row1Count / 2)) {
            return 0
        }

        // If row 0 has only 1 item (e.g. title) and row 1 has more columns, row 1 is headers
        if (row0Count <= 1 && row1Count >= 2) {
            return 1
        }

        // Otherwise choose the row with highest non-empty count in first 3 rows
        var bestIndex = 0
        var maxCount = 0
        for (i in 0 until minOf(3, sampleRows.size)) {
            val c = sampleRows[i].count { it.isNotBlank() }
            if (c > maxCount) {
                maxCount = c
                bestIndex = i
            }
        }
        return bestIndex
    }

    private fun parseWorksheetFull(
        zipFile: ZipFile,
        entryPath: String,
        sheetName: String,
        sheetIndex: Int,
        sharedStrings: List<String>,
        dateStyles: Set<Int> = emptySet(),
        columnFilter: Set<Int>?,
        headerRowOverride: Int?,
        userDateColumns: Set<Int>? = null,
        onProgress: (currentSheet: String, rowsProcessed: Long, totalEstimate: Long) -> Unit
    ): ParsedSheetData {
        val entry = findEntryIgnoreCase(zipFile, entryPath)
            ?: return ParsedSheetData(sheetName, sheetIndex, emptyList(), emptyList())

        val columns = mutableListOf<String>()
        val rawRows = mutableListOf<List<String>>()

        zipFile.getInputStream(entry).use { stream ->
            val parser = Xml.newPullParser()
            parser.setInput(stream, "UTF-8")
            var eventType = parser.eventType
            var rowIdx = 0L
            var currentCellCol = -1
            var currentCellType: String? = null
            var currentCellIsDate = false
            val currentCellValue = StringBuilder()
            var inValue = false
            val currentRowMap = mutableMapOf<Int, String>()
            var maxRowCol = 0

            while (eventType != XmlPullParser.END_DOCUMENT) {
                val tagName = parser.name ?: ""
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (tagName.equals("row", ignoreCase = true) || tagName.endsWith(":row", ignoreCase = true)) {
                            currentRowMap.clear()
                            currentCellCol = -1
                            maxRowCol = 0
                        } else if (tagName.equals("c", ignoreCase = true) || tagName.endsWith(":c", ignoreCase = true)) {
                            val rCoord = parser.getAttributeValue(null, "r")
                            currentCellCol = if (rCoord != null) parseColumnIndex(rCoord) else (currentCellCol + 1)
                            if (currentCellCol > maxRowCol) maxRowCol = currentCellCol
                            currentCellType = parser.getAttributeValue(null, "t")
                            val sAttr = parser.getAttributeValue(null, "s")?.toIntOrNull()
                            currentCellIsDate = sAttr != null && dateStyles.contains(sAttr)
                            currentCellValue.setLength(0)
                        } else if (tagName.equals("v", ignoreCase = true) || tagName.equals("t", ignoreCase = true)) {
                            inValue = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inValue) {
                            currentCellValue.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (tagName.equals("v", ignoreCase = true) || tagName.equals("t", ignoreCase = true)) {
                            inValue = false
                        } else if (tagName.equals("c", ignoreCase = true) || tagName.endsWith(":c", ignoreCase = true)) {
                            val isUserExplicitDate = userDateColumns?.contains(currentCellCol) == true
                            val cellStr = resolveCellValue(
                                rawVal = currentCellValue.toString(),
                                cellType = currentCellType,
                                sharedStrings = sharedStrings,
                                isDateStyle = currentCellIsDate || isUserExplicitDate,
                                isExplicitDateCol = isUserExplicitDate
                            )
                            if (cellStr.isNotBlank()) {
                                currentRowMap[currentCellCol] = cellStr
                            }
                        } else if (tagName.equals("row", ignoreCase = true) || tagName.endsWith(":row", ignoreCase = true)) {
                            val colLimit = maxOf(maxRowCol + 1, currentRowMap.keys.maxOrNull()?.plus(1) ?: 0)
                            val rowList = (0 until colLimit).map { i -> currentRowMap[i] ?: "" }
                            if (rowList.any { it.isNotBlank() }) {
                                rawRows.add(rowList)
                                rowIdx++
                                if (rowIdx % 500 == 0L) {
                                    onProgress(sheetName, rowIdx, rowIdx + 500)
                                }
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        }

        if (rawRows.isEmpty()) {
            return ParsedSheetData(sheetName, sheetIndex, listOf("العمود 1"), emptyList())
        }

        val headerRowIndex = headerRowOverride ?: detectHeaderRowIndex(rawRows)
        val rawHeaders = rawRows.getOrNull(headerRowIndex) ?: rawRows.first()
        val maxCols = maxOf(rawHeaders.size, rawRows.maxOfOrNull { it.size } ?: 0)

        val fullHeaders = (0 until maxCols).map { i ->
            val h = rawHeaders.getOrNull(i)?.trim()
            if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
        }

        val filteredHeaders = if (columnFilter != null) {
            fullHeaders.filterIndexed { idx, _ -> columnFilter.contains(idx) }
        } else {
            fullHeaders
        }
        columns.addAll(if (filteredHeaders.isNotEmpty()) filteredHeaders else listOf("العمود 1"))

        val dataRows = mutableListOf<List<String>>()
        for (rIdx in (headerRowIndex + 1) until rawRows.size) {
            val r = rawRows[rIdx]
            val paddedRow = (0 until maxCols).map { i -> r.getOrNull(i) ?: "" }
            val filteredRow = if (columnFilter != null) {
                paddedRow.filterIndexed { idx, _ -> columnFilter.contains(idx) }
            } else {
                paddedRow
            }
            if (filteredRow.any { it.isNotBlank() }) {
                dataRows.add(filteredRow)
            }
        }

        return ParsedSheetData(
            sheetName = sheetName,
            sheetIndex = sheetIndex,
            columns = columns,
            rows = dataRows
        )
    }

    private fun findEntryIgnoreCase(zipFile: ZipFile, targetPath: String): ZipEntry? {
        val exact = zipFile.getEntry(targetPath)
        if (exact != null) return exact

        val normalizedTarget = targetPath.replace('\\', '/').lowercase()
        val en = zipFile.entries()
        while (en.hasMoreElements()) {
            val entry = en.nextElement()
            if (entry.name.replace('\\', '/').lowercase() == normalizedTarget) {
                return entry
            }
        }
        return null
    }

    fun parseColumnIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return if (col > 0) col - 1 else 0
    }

    private fun resolveCellValue(
        rawVal: String,
        cellType: String?,
        sharedStrings: List<String>,
        isDateStyle: Boolean = false,
        isExplicitDateCol: Boolean = false
    ): String {
        return when (cellType) {
            "s" -> {
                val index = rawVal.toIntOrNull() ?: return if (isExplicitDateCol) com.anas.datmatcher.core.util.DateUtils.normalizeDateString(rawVal) else com.anas.datmatcher.core.util.DateUtils.cleanNumericDisplay(rawVal)
                val text = sharedStrings.getOrNull(index) ?: rawVal
                if (isExplicitDateCol) com.anas.datmatcher.core.util.DateUtils.normalizeDateString(text) else com.anas.datmatcher.core.util.DateUtils.cleanNumericDisplay(text)
            }
            "b" -> {
                if (rawVal == "1") "صحيح" else if (rawVal == "0") "خطأ" else rawVal
            }
            "inlineStr", "str" -> {
                if (isExplicitDateCol) com.anas.datmatcher.core.util.DateUtils.normalizeDateString(rawVal) else com.anas.datmatcher.core.util.DateUtils.cleanNumericDisplay(rawVal)
            }
            else -> {
                val num = rawVal.toDoubleOrNull()
                if (isDateStyle && num != null) {
                    com.anas.datmatcher.core.util.DateUtils.formatExcelDateSerial(num)
                } else {
                    com.anas.datmatcher.core.util.DateUtils.cleanNumericDisplay(rawVal)
                }
            }
        }
    }

    // ==========================================
    // 2. Microsoft XML Spreadsheet 2003 (.xml / .xls)
    // ==========================================

    private fun inspectXmlSpreadsheet2003(file: File, fileName: String, fileSize: Long): ExcelFileMeta {
        val sheets = mutableListOf<ExcelSheetMeta>()
        FileInputStream(file).use { fis ->
            val parser = Xml.newPullParser()
            parser.setInput(fis, "UTF-8")
            var eventType = parser.eventType
            var sheetIdx = 0
            var currentSheetName = "ورقة 1"
            val sampleRows = mutableListOf<List<String>>()
            val currentRow = mutableMapOf<Int, String>()
            var currentCol = 0
            var rowCount = 0L
            var inWorksheet = false
            var inData = false
            val cellData = StringBuilder()

            while (eventType != XmlPullParser.END_DOCUMENT) {
                val name = parser.name ?: ""
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (name.equals("Worksheet", ignoreCase = true) || name.endsWith(":Worksheet", ignoreCase = true)) {
                            currentSheetName = parser.getAttributeValue(null, "ss:Name")
                                ?: parser.getAttributeValue("urn:schemas-microsoft-com:office:spreadsheet", "Name")
                                ?: "ورقة ${sheetIdx + 1}"
                            sampleRows.clear()
                            rowCount = 0L
                            inWorksheet = true
                        } else if (name.equals("Row", ignoreCase = true) || name.endsWith(":Row", ignoreCase = true)) {
                            currentRow.clear()
                            currentCol = 0
                        } else if (name.equals("Cell", ignoreCase = true) || name.endsWith(":Cell", ignoreCase = true)) {
                            val idxAttr = parser.getAttributeValue(null, "ss:Index")
                                ?: parser.getAttributeValue("urn:schemas-microsoft-com:office:spreadsheet", "Index")
                            if (idxAttr != null) {
                                val idx = idxAttr.toIntOrNull()
                                if (idx != null && idx > 0) currentCol = idx - 1
                            }
                        } else if (name.equals("Data", ignoreCase = true) || name.endsWith(":Data", ignoreCase = true)) {
                            inData = true
                            cellData.setLength(0)
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inData) cellData.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> {
                        if (name.equals("Data", ignoreCase = true) || name.endsWith(":Data", ignoreCase = true)) {
                            inData = false
                            val v = cellData.toString().trim()
                            if (v.isNotBlank()) {
                                currentRow[currentCol] = v
                            }
                            currentCol++
                        } else if (name.equals("Row", ignoreCase = true) || name.endsWith(":Row", ignoreCase = true)) {
                            if (inWorksheet) {
                                rowCount++
                                if (sampleRows.size < 20) {
                                    val maxCol = currentRow.keys.maxOrNull()?.plus(1) ?: 0
                                    val rList = (0 until maxCol).map { i -> currentRow[i] ?: "" }
                                    if (rList.any { it.isNotBlank() }) {
                                        sampleRows.add(rList)
                                    }
                                }
                            }
                        } else if (name.equals("Worksheet", ignoreCase = true) || name.endsWith(":Worksheet", ignoreCase = true)) {
                            val headerIdx = detectHeaderRowIndex(sampleRows)
                            val rawHeaders = sampleRows.getOrNull(headerIdx) ?: emptyList()
                            val maxCols = maxOf(rawHeaders.size, sampleRows.maxOfOrNull { it.size } ?: 0)
                            val headers = (0 until maxCols).map { i ->
                                val h = rawHeaders.getOrNull(i)?.trim()
                                if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
                            }
                            val sampleData = sampleRows.drop(headerIdx + 1).take(15)

                            sheets.add(
                                ExcelSheetMeta(
                                    sheetIndex = sheetIdx,
                                    sheetName = currentSheetName,
                                    estimatedRowCount = maxOf(0L, rowCount - (headerIdx + 1)),
                                    columnNames = if (headers.isNotEmpty()) headers else listOf("العمود 1"),
                                    sampleRows = sampleData
                                )
                            )
                            sheetIdx++
                            inWorksheet = false
                        }
                    }
                }
                eventType = parser.next()
            }
        }

        if (sheets.isEmpty()) {
            sheets.add(
                ExcelSheetMeta(
                    sheetIndex = 0,
                    sheetName = fileName.substringBeforeLast('.'),
                    estimatedRowCount = 0,
                    columnNames = listOf("العمود 1"),
                    sampleRows = emptyList()
                )
            )
        }

        return ExcelFileMeta(fileName = fileName, fileSizeBytes = fileSize, sheets = sheets)
    }

    private fun readXmlSpreadsheet2003Full(
        file: File,
        fileName: String,
        selectedSheets: Set<Int>?,
        selectedColumnsBySheet: Map<Int, Set<Int>>?,
        headerRowIndexBySheet: Map<Int, Int>?,
        dateColumnsBySheet: Map<Int, Set<Int>>? = null,
        onProgress: (currentSheet: String, rowsProcessed: Long, totalEstimate: Long) -> Unit
    ): ParsedWorkbookData {
        val parsedSheets = mutableListOf<ParsedSheetData>()

        FileInputStream(file).use { fis ->
            val parser = Xml.newPullParser()
            parser.setInput(fis, "UTF-8")
            var eventType = parser.eventType
            var sheetIdx = 0
            var currentSheetName = "ورقة 1"
            val allRows = mutableListOf<List<String>>()
            val currentRow = mutableMapOf<Int, String>()
            var currentCol = 0
            var inData = false
            val cellData = StringBuilder()

            while (eventType != XmlPullParser.END_DOCUMENT) {
                val name = parser.name ?: ""
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (name.equals("Worksheet", ignoreCase = true) || name.endsWith(":Worksheet", ignoreCase = true)) {
                            currentSheetName = parser.getAttributeValue(null, "ss:Name")
                                ?: parser.getAttributeValue("urn:schemas-microsoft-com:office:spreadsheet", "Name")
                                ?: "ورقة ${sheetIdx + 1}"
                            allRows.clear()
                        } else if (name.equals("Row", ignoreCase = true) || name.endsWith(":Row", ignoreCase = true)) {
                            currentRow.clear()
                            currentCol = 0
                        } else if (name.equals("Cell", ignoreCase = true) || name.endsWith(":Cell", ignoreCase = true)) {
                            val idxAttr = parser.getAttributeValue(null, "ss:Index")
                                ?: parser.getAttributeValue("urn:schemas-microsoft-com:office:spreadsheet", "Index")
                            if (idxAttr != null) {
                                val idx = idxAttr.toIntOrNull()
                                if (idx != null && idx > 0) currentCol = idx - 1
                            }
                        } else if (name.equals("Data", ignoreCase = true) || name.endsWith(":Data", ignoreCase = true)) {
                            inData = true
                            cellData.setLength(0)
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inData) cellData.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> {
                        if (name.equals("Data", ignoreCase = true) || name.endsWith(":Data", ignoreCase = true)) {
                            inData = false
                            val isDateCol = dateColumnsBySheet?.get(sheetIdx)?.contains(currentCol) == true
                            val rawText = cellData.toString().trim()
                            val v = if (isDateCol) {
                                com.anas.datmatcher.core.util.DateUtils.normalizeDateString(rawText)
                            } else {
                                com.anas.datmatcher.core.util.DateUtils.cleanNumericDisplay(rawText)
                            }
                            if (v.isNotBlank()) {
                                currentRow[currentCol] = v
                            }
                            currentCol++
                        } else if (name.equals("Row", ignoreCase = true) || name.endsWith(":Row", ignoreCase = true)) {
                            val maxCol = currentRow.keys.maxOrNull()?.plus(1) ?: 0
                            val rList = (0 until maxCol).map { i -> currentRow[i] ?: "" }
                            if (rList.any { it.isNotBlank() }) {
                                allRows.add(rList)
                                if (allRows.size % 500 == 0) {
                                    onProgress(currentSheetName, allRows.size.toLong(), allRows.size.toLong() + 500)
                                }
                            }
                        } else if (name.equals("Worksheet", ignoreCase = true) || name.endsWith(":Worksheet", ignoreCase = true)) {
                            if (selectedSheets == null || selectedSheets.contains(sheetIdx)) {
                                val headerIdx = headerRowIndexBySheet?.get(sheetIdx) ?: detectHeaderRowIndex(allRows)
                                val rawHeaders = allRows.getOrNull(headerIdx) ?: emptyList()
                                val maxCols = maxOf(rawHeaders.size, allRows.maxOfOrNull { it.size } ?: 0)
                                val fullHeaders = (0 until maxCols).map { i ->
                                    val h = rawHeaders.getOrNull(i)?.trim()
                                    if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
                                }

                                val colFilter = selectedColumnsBySheet?.get(sheetIdx)
                                val finalHeaders = if (colFilter != null) fullHeaders.filterIndexed { i, _ -> colFilter.contains(i) } else fullHeaders
                                val dataRows = mutableListOf<List<String>>()

                                for (rIdx in (headerIdx + 1) until allRows.size) {
                                    val r = allRows[rIdx]
                                    val padded = (0 until maxCols).map { i -> r.getOrNull(i) ?: "" }
                                    val filtered = if (colFilter != null) padded.filterIndexed { i, _ -> colFilter.contains(i) } else padded
                                    if (filtered.any { it.isNotBlank() }) {
                                        dataRows.add(filtered)
                                    }
                                }

                                parsedSheets.add(
                                    ParsedSheetData(
                                        sheetName = currentSheetName,
                                        sheetIndex = sheetIdx,
                                        columns = if (finalHeaders.isNotEmpty()) finalHeaders else listOf("العمود 1"),
                                        rows = dataRows
                                    )
                                )
                            }
                            sheetIdx++
                        }
                    }
                }
                eventType = parser.next()
            }
        }

        return ParsedWorkbookData(
            fileName = fileName,
            fileSize = file.length(),
            sheets = parsedSheets
        )
    }

    // ==========================================
    // 3. HTML Table Export (.xls / .html)
    // ==========================================

    private fun inspectHtmlTable(file: File, fileName: String, fileSize: Long): ExcelFileMeta {
        val (headers, sampleRows, totalCount) = parseHtmlTableStructure(file)
        val sheet = ExcelSheetMeta(
            sheetIndex = 0,
            sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" },
            estimatedRowCount = totalCount,
            columnNames = if (headers.isNotEmpty()) headers else listOf("العمود 1", "العمود 2"),
            sampleRows = sampleRows
        )
        return ExcelFileMeta(fileName = fileName, fileSizeBytes = fileSize, sheets = listOf(sheet))
    }

    private fun readHtmlTableFull(
        file: File,
        fileName: String,
        selectedColumnsBySheet: Map<Int, Set<Int>>?,
        headerRowIndexBySheet: Map<Int, Int>?
    ): ParsedWorkbookData {
        val (headers, allRows) = parseHtmlTableAll(file, headerRowIndexBySheet?.get(0))
        val colFilter = selectedColumnsBySheet?.get(0)
        val finalHeaders = if (colFilter != null) headers.filterIndexed { i, _ -> colFilter.contains(i) } else headers
        val finalRows = allRows.map { r ->
            if (colFilter != null) r.filterIndexed { i, _ -> colFilter.contains(i) } else r
        }

        return ParsedWorkbookData(
            fileName = fileName,
            fileSize = file.length(),
            sheets = listOf(
                ParsedSheetData(
                    sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" },
                    sheetIndex = 0,
                    columns = if (finalHeaders.isNotEmpty()) finalHeaders else listOf("العمود 1"),
                    rows = finalRows
                )
            )
        )
    }

    data class HtmlTableInspection(
        val headers: List<String>,
        val sampleRows: List<List<String>>,
        val totalRowCount: Long
    )

    private fun parseHtmlTableStructure(file: File): HtmlTableInspection {
        val (_, lines) = readSampleLinesWithEncoding(file, maxLines = 500)
        val html = lines.joinToString(" ")
        val trRegex = Regex("(?i)<tr[^>]*>(.*?)</tr>")
        val cellRegex = Regex("(?i)<(td|th)[^>]*>(.*?)</(td|th)>")

        val trMatches = trRegex.findAll(html).toList()
        if (trMatches.isEmpty()) return HtmlTableInspection(emptyList(), emptyList(), 0L)

        val allRows = trMatches.map { match ->
            cellRegex.findAll(match.groupValues[1]).map {
                it.groupValues[2].replace(Regex("<[^>]*>"), "").trim()
            }.toList()
        }.filter { it.any { cell -> cell.isNotBlank() } }

        val headerIdx = detectHeaderRowIndex(allRows)
        val rawHeaders = allRows.getOrNull(headerIdx) ?: emptyList()
        val maxCols = maxOf(rawHeaders.size, allRows.maxOfOrNull { it.size } ?: 0)
        val headers = (0 until maxCols).map { i ->
            val h = rawHeaders.getOrNull(i)?.trim()
            if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
        }
        val sampleRows = allRows.drop(headerIdx + 1).take(15)

        return HtmlTableInspection(
            headers = headers,
            sampleRows = sampleRows,
            totalRowCount = maxOf(0L, (allRows.size - (headerIdx + 1)).toLong())
        )
    }

    private fun parseHtmlTableAll(file: File, headerOverride: Int?): Pair<List<String>, List<List<String>>> {
        val (_, lines) = readSampleLinesWithEncoding(file, maxLines = 20000)
        val html = lines.joinToString(" ")
        val trRegex = Regex("(?i)<tr[^>]*>(.*?)</tr>")
        val cellRegex = Regex("(?i)<(td|th)[^>]*>(.*?)</(td|th)>")

        val trMatches = trRegex.findAll(html).toList()
        if (trMatches.isEmpty()) return Pair(emptyList(), emptyList())

        val allRows = trMatches.map { match ->
            cellRegex.findAll(match.groupValues[1]).map {
                it.groupValues[2].replace(Regex("<[^>]*>"), "").trim()
            }.toList()
        }.filter { it.any { cell -> cell.isNotBlank() } }

        val headerIdx = headerOverride ?: detectHeaderRowIndex(allRows)
        val rawHeaders = allRows.getOrNull(headerIdx) ?: emptyList()
        val maxCols = maxOf(rawHeaders.size, allRows.maxOfOrNull { it.size } ?: 0)
        val headers = (0 until maxCols).map { i ->
            val h = rawHeaders.getOrNull(i)?.trim()
            if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
        }

        val rows = mutableListOf<List<String>>()
        for (i in (headerIdx + 1) until allRows.size) {
            val cells = (0 until maxCols).map { col -> allRows[i].getOrNull(col) ?: "" }
            if (cells.any { it.isNotBlank() }) {
                rows.add(cells)
            }
        }

        return Pair(headers, rows)
    }

    // ==========================================
    // 4. CSV / TSV / Text Support
    // ==========================================

    private fun inspectTextFile(
        file: File,
        fileName: String,
        fileSize: Long
    ): ExcelFileMeta {
        val (charset, lines) = readSampleLinesWithEncoding(file, maxLines = 100)
        val delimiter = detectDelimiter(lines)

        val parsedLines = lines.map { parseCsvLine(it, delimiter) }.filter { it.any { c -> c.isNotBlank() } }
        val headerIdx = detectHeaderRowIndex(parsedLines)
        val rawHeaders = parsedLines.getOrNull(headerIdx) ?: emptyList()
        val maxCols = maxOf(rawHeaders.size, parsedLines.maxOfOrNull { it.size } ?: 0)

        val columns = (0 until maxCols).map { i ->
            val h = rawHeaders.getOrNull(i)?.trim()
            if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
        }

        val sampleRows = parsedLines.drop(headerIdx + 1).take(15).map { row ->
            (0 until maxCols).map { i -> row.getOrNull(i) ?: "" }
        }

        var totalLines = 0L
        FileInputStream(file).use { fis ->
            BufferedReader(InputStreamReader(fis, charset)).use { reader ->
                while (reader.readLine() != null) {
                    totalLines++
                }
            }
        }

        val sheet = ExcelSheetMeta(
            sheetIndex = 0,
            sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" },
            estimatedRowCount = maxOf(0L, totalLines - (headerIdx + 1)),
            columnNames = if (columns.isNotEmpty()) columns else listOf("العمود 1"),
            sampleRows = sampleRows
        )

        return ExcelFileMeta(
            fileName = fileName,
            fileSizeBytes = fileSize,
            sheets = listOf(sheet)
        )
    }

    private fun readTextFileFull(
        file: File,
        fileName: String,
        selectedColumnsBySheet: Map<Int, Set<Int>>? = null,
        headerRowOverride: Map<Int, Int>? = null
    ): ParsedWorkbookData {
        val (charset, sampleLines) = readSampleLinesWithEncoding(file, maxLines = 20)
        val delimiter = detectDelimiter(sampleLines)
        val columns = mutableListOf<String>()
        val rows = mutableListOf<List<String>>()
        val colFilter = selectedColumnsBySheet?.get(0)

        val allLines = mutableListOf<List<String>>()
        FileInputStream(file).use { fis ->
            BufferedReader(InputStreamReader(fis, charset)).use { reader ->
                var l = reader.readLine()
                while (l != null) {
                    if (l.isNotBlank()) {
                        allLines.add(parseCsvLine(l, delimiter))
                    }
                    l = reader.readLine()
                }
            }
        }

        val headerIdx = headerRowOverride?.get(0) ?: detectHeaderRowIndex(allLines)
        val rawHeaders = allLines.getOrNull(headerIdx) ?: emptyList()
        val maxCols = maxOf(rawHeaders.size, allLines.maxOfOrNull { it.size } ?: 0)

        val fullHeaders = (0 until maxCols).map { i ->
            val h = rawHeaders.getOrNull(i)?.trim()
            if (!h.isNullOrBlank()) h else "العمود ${i + 1}"
        }

        val filteredHeaders = if (colFilter != null) fullHeaders.filterIndexed { i, _ -> colFilter.contains(i) } else fullHeaders
        columns.addAll(filteredHeaders)

        for (i in (headerIdx + 1) until allLines.size) {
            val lineCells = (0 until maxCols).map { col -> allLines[i].getOrNull(col) ?: "" }
            val filtered = if (colFilter != null) lineCells.filterIndexed { idx, _ -> colFilter.contains(idx) } else lineCells
            if (filtered.any { it.isNotBlank() }) {
                rows.add(filtered)
            }
        }

        return ParsedWorkbookData(
            fileName = fileName,
            fileSize = file.length(),
            sheets = listOf(
                ParsedSheetData(
                    sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" },
                    sheetIndex = 0,
                    columns = if (columns.isNotEmpty()) columns else listOf("العمود 1"),
                    rows = rows
                )
            )
        )
    }

    private fun readSampleLinesWithEncoding(file: File, maxLines: Int): Pair<Charset, List<String>> {
        // المنطق القديم كان يعتمد على أن InputStreamReader سيرمي استثناءً مع الترميز الخطأ،
        // لكنه في الواقع يستبدل البايتات غير الصالحة بـ U+FFFD ويكمل — لذا كان UTF-8 يفوز دائماً
        // وملفات windows-1256 العربية تظهر مشوهة. الآن نفكك عينة بايتات ونقيس محارف الاستبدال.
        val sample = readByteSample(file)
        val charset = detectCharsetFromSample(sample)
        return Pair(charset, decodeLinesWithCharset(file, charset, maxLines))
    }

    /**
     * اختيار ترميز الملف من عينة بايتات (دالة نقية قابلة للاختبار):
     * 1) BOM له الأولوية المطلقة.
     * 2) ملفات UTF-16 بدون BOM (شائعة في تصدير Excel العربي) تكشفها نسبة البايتات الصفرية.
     * 3) أول ترميز يفكك العينة دون أي محرف استبدال U+FFFD هو المفسر الأرجح.
     */
    internal fun detectCharsetFromSample(sample: ByteArray): Charset {
        bomCharset(sample)?.let { return it }

        val zeroRatio = if (sample.isEmpty()) 0f
            else sample.count { it == 0.toByte() }.toFloat() / sample.size
        val candidates = if (zeroRatio > 0.10f) {
            // UTF-16 بلا BOM: كلا الاتجاهين يُفكَّك «بصلاحية» (محارف خاطئة لكن بلا U+FFFD)،
            // لذا نرجّح Endian بموضع الأصفار: أغلب أحرف BMP تجعل البايت العالي صفراً —
            // أصفار أكثر في مواضع زوجية تعني BE، وفي فردية تعني LE
            val zerosAtEven = sample.foldIndexed(0) { i, acc, b -> if (i % 2 == 0 && b == 0.toByte()) acc + 1 else acc }
            val zerosAtOdd = sample.count { it == 0.toByte() } - zerosAtEven
            val firstGuess = if (zerosAtEven > zerosAtOdd) Charsets.UTF_16BE else Charsets.UTF_16LE
            listOf(
                firstGuess,
                if (firstGuess == Charsets.UTF_16LE) Charsets.UTF_16BE else Charsets.UTF_16LE,
                Charsets.UTF_8,
                Charset.forName("windows-1256")
            )
        } else {
            listOf(Charsets.UTF_8, Charset.forName("windows-1256"), Charsets.UTF_16LE, Charsets.UTF_16BE)
        }

        for (charset in candidates) {
            if (decodesWithoutReplacementChars(sample, charset)) return charset
        }
        return Charsets.UTF_8
    }

    private const val ENCODING_SAMPLE_BYTES = 64 * 1024

    private fun readByteSample(file: File): ByteArray {
        if (!file.exists() || file.length() <= 0L) return ByteArray(0)
        FileInputStream(file).use { fis ->
            val buf = ByteArray(minOf(ENCODING_SAMPLE_BYTES.toLong(), file.length()).toInt())
            var read = 0
            while (read < buf.size) {
                val n = fis.read(buf, read, buf.size - read)
                if (n < 0) break
                read += n
            }
            return if (read == buf.size) buf else buf.copyOf(read)
        }
    }

    private fun bomCharset(b: ByteArray): Charset? = when {
        b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte() -> Charsets.UTF_8
        b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> Charsets.UTF_16LE
        b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> Charsets.UTF_16BE
        else -> null
    }

    /**
     * يتسامح مع محرف استبدال واحد في نهاية العينة (قصّ عشوائي في منتصف محرف متعدد البايتات)،
     * لكن أي U+FFFD داخل النص تعني ترميزاً خاطئاً.
     */
    private fun decodesWithoutReplacementChars(sample: ByteArray, charset: Charset): Boolean {
        if (sample.isEmpty()) return true
        var end = sample.size
        repeat(5) {
            if (end <= 0) return false
            val decoded = String(sample, 0, end, charset)
            if (!decoded.contains('\uFFFD')) return true
            end -= 1
        }
        return false
    }

    private fun decodeLinesWithCharset(file: File, charset: Charset, maxLines: Int): List<String> {
        val lines = mutableListOf<String>()
        FileInputStream(file).use { fis ->
            BufferedReader(InputStreamReader(fis, charset)).use { reader ->
                var l = reader.readLine()
                var first = true
                while (l != null && lines.size < maxLines) {
                    if (first) {
                        l = l.removePrefix("\uFEFF") // إزالة BOM من أول سطر إن وُجد
                        first = false
                    }
                    lines.add(l)
                    l = reader.readLine()
                }
            }
        }
        return lines
    }

    private fun detectDelimiter(lines: List<String>): Char {
        if (lines.isEmpty()) return ','
        val sample = lines.take(5).joinToString("\n")
        val tabs = sample.count { it == '\t' }
        val semicolons = sample.count { it == ';' }
        val commas = sample.count { it == ',' }
        val pipes = sample.count { it == '|' }
        val arabicCommas = sample.count { it == '،' }

        return when {
            tabs >= commas && tabs >= semicolons && tabs > 0 -> '\t'
            semicolons > commas && semicolons > 0 -> ';'
            arabicCommas > commas && arabicCommas > 0 -> '،'
            pipes > commas && pipes > 0 -> '|'
            else -> ','
        }
    }

    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false

        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    sb.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == delimiter && !inQuotes) {
                tokens.add(sb.toString().trim())
                sb.setLength(0)
            } else {
                sb.append(c)
            }
            i++
        }
        tokens.add(sb.toString().trim())
        return tokens
    }
}

