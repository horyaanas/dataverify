package com.anas.datmatcher.data.excel

data class ExcelSheetMeta(
    val sheetIndex: Int,
    val sheetName: String,
    val estimatedRowCount: Long,
    val columnNames: List<String>,
    val sampleRows: List<List<String>> = emptyList(),
    val isSelected: Boolean = true
)

data class ExcelFileMeta(
    val fileName: String,
    val fileSizeBytes: Long,
    val sheets: List<ExcelSheetMeta>
)

data class ImportConfig(
    val selectedSheetIndices: Set<Int>,
    val selectedColumnIndicesBySheet: Map<Int, Set<Int>>, // sheetIndex -> selected column indices
    val maxPreviewRows: Int = 10
)

data class SheetPreviewData(
    val sheetName: String,
    val columns: List<String>,
    val rows: List<List<String>>
)

