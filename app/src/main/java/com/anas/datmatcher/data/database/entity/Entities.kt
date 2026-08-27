package com.anas.datmatcher.data.database.entity

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "workbooks")
data class WorkbookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val fileName: String,
    val fileSizeBytes: Long = 0L,
    val totalSheets: Int = 1,
    val totalRows: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "worksheets",
    indices = [Index(value = ["workbookId"])]
)
data class WorksheetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workbookId: Long,
    val sheetName: String,
    val sheetIndex: Int = 0,
    val rowCount: Long = 0L,
    val columnCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "columns",
    indices = [Index(value = ["worksheetId", "columnIndex"])]
)
data class ColumnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val worksheetId: Long,
    val columnName: String,
    val columnIndex: Int,
    val dataType: String = "TEXT" // TEXT, NUMBER, DATE, etc.
)

@Entity(
    tableName = "data_rows",
    indices = [
        Index(value = ["worksheetId", "rowIndex"]),
        Index(value = ["worksheetId", "primarySearchText"])
    ]
)
data class RowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val worksheetId: Long,
    val rowIndex: Long,
    val rowDataJson: String, // JSON Map of columnIndex string -> cell text value
    val primarySearchText: String = "" // Fast concatenated search text
)

@Entity(tableName = "data_rows_fts")
@Fts4(contentEntity = RowEntity::class)
data class RowFtsEntity(
    val primarySearchText: String
)

@Entity(tableName = "saved_comparisons")
data class SavedComparisonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceWorkbookName: String,
    val sourceSheetName: String,
    val targetWorkbookName: String,
    val targetSheetName: String,
    val sourceColumnName: String,
    val targetColumnName: String,
    val totalSourceRows: Long,
    val fullMatchCount: Long,
    val partialMatchCount: Long,
    val unmatchedCount: Long,
    val ambiguousCount: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "comparison_results",
    indices = [
        Index(value = ["comparisonId"]),
        Index(value = ["comparisonId", "matchType"])
    ]
)
data class ComparisonResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val comparisonId: Long,
    val sourceRowId: Long,
    val matchedRowId: Long?,
    val sourceName: String,
    val matchedName: String?,
    val matchLevelDescription: String,
    val matchedPartsCount: Int,
    val totalPartsCount: Int,
    val score: Float,
    val matchType: String, // FULL_MATCH, STRONG_MATCH, PARTIAL_MATCH, UNMATCHED, AMBIGUOUS_MATCH
    val tokenDetailsJson: String = "[]",
    val candidateRank: Int = 1,
    // مرشحون آخرون (JSON Array) — يُحفظ الآن ليظهر عند إعادة فتح المقارنة المحفوظة
    val alternativesJson: String = "[]"
)

