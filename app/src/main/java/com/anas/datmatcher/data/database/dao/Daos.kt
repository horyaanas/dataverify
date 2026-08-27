package com.anas.datmatcher.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.anas.datmatcher.data.database.entity.ColumnEntity
import com.anas.datmatcher.data.database.entity.ComparisonResultEntity
import com.anas.datmatcher.data.database.entity.RowEntity
import com.anas.datmatcher.data.database.entity.SavedComparisonEntity
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkbookDao {
    @Query("SELECT * FROM workbooks ORDER BY updatedAt DESC")
    fun getAllWorkbooks(): Flow<List<WorkbookEntity>>

    @Query("SELECT * FROM workbooks WHERE id = :id LIMIT 1")
    suspend fun getWorkbookById(id: Long): WorkbookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkbook(workbook: WorkbookEntity): Long

    @Update
    suspend fun updateWorkbook(workbook: WorkbookEntity)

    @Query("UPDATE workbooks SET name = :newName, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameWorkbook(id: Long, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM workbooks WHERE id = :id")
    suspend fun deleteWorkbookById(id: Long)

    @Query("SELECT COUNT(*) FROM workbooks")
    fun getWorkbooksCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(totalRows), 0) FROM workbooks")
    fun getTotalRowsCount(): Flow<Long>
}

@Dao
interface WorksheetDao {
    @Query("SELECT * FROM worksheets WHERE workbookId = :workbookId ORDER BY sheetIndex ASC")
    fun getWorksheetsByWorkbookId(workbookId: Long): Flow<List<WorksheetEntity>>

    @Query("SELECT * FROM worksheets WHERE workbookId = :workbookId ORDER BY sheetIndex ASC")
    suspend fun getWorksheetsByWorkbookIdSync(workbookId: Long): List<WorksheetEntity>

    @Query("SELECT * FROM worksheets WHERE id = :id LIMIT 1")
    suspend fun getWorksheetById(id: Long): WorksheetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorksheet(worksheet: WorksheetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorksheets(worksheets: List<WorksheetEntity>): List<Long>

    @Query("DELETE FROM worksheets WHERE workbookId = :workbookId")
    suspend fun deleteWorksheetsByWorkbookId(workbookId: Long)

    @Query("DELETE FROM worksheets WHERE id = :id")
    suspend fun deleteWorksheetById(id: Long)
}

@Dao
interface ColumnDao {
    @Query("SELECT * FROM columns WHERE worksheetId = :worksheetId ORDER BY columnIndex ASC")
    fun getColumnsByWorksheetId(worksheetId: Long): Flow<List<ColumnEntity>>

    @Query("SELECT * FROM columns WHERE worksheetId = :worksheetId ORDER BY columnIndex ASC")
    suspend fun getColumnsByWorksheetIdSync(worksheetId: Long): List<ColumnEntity>

    @Query("SELECT * FROM columns WHERE worksheetId IN (:worksheetIds) ORDER BY worksheetId ASC, columnIndex ASC")
    suspend fun getColumnsByWorksheetIdsSync(worksheetIds: List<Long>): List<ColumnEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertColumns(columns: List<ColumnEntity>): List<Long>

    @Query("DELETE FROM columns WHERE worksheetId = :worksheetId")
    suspend fun deleteColumnsByWorksheetId(worksheetId: Long)
}

data class GlobalSearchResultRow(
    val rowId: Long,
    val worksheetId: Long,
    val rowIndex: Long,
    val rowDataJson: String,
    val primarySearchText: String,
    val sheetName: String,
    val workbookId: Long,
    val workbookName: String
)

@Dao
interface RowDao {
    @Query("SELECT * FROM data_rows WHERE worksheetId = :worksheetId ORDER BY rowIndex ASC LIMIT :limit OFFSET :offset")
    suspend fun getRowsPaged(worksheetId: Long, limit: Int, offset: Int): List<RowEntity>

    @Query("SELECT * FROM data_rows WHERE id = :id LIMIT 1")
    suspend fun getRowById(id: Long): RowEntity?

    @Query("SELECT * FROM data_rows WHERE worksheetId = :worksheetId ORDER BY rowIndex ASC")
    fun getRowsFlow(worksheetId: Long): Flow<List<RowEntity>>

    @Query("""
        SELECT * FROM data_rows WHERE worksheetId = :worksheetId AND (
            id IN (SELECT docid FROM data_rows_fts WHERE data_rows_fts MATCH :ftsQuery)
            OR primarySearchText LIKE '%' || :likeQuery || '%'
        ) ORDER BY rowIndex ASC LIMIT :limit OFFSET :offset
    """)
    suspend fun searchRowsPaged(worksheetId: Long, ftsQuery: String, likeQuery: String, limit: Int, offset: Int): List<RowEntity>

    @Query("SELECT COUNT(*) FROM data_rows WHERE worksheetId = :worksheetId")
    suspend fun getRowCount(worksheetId: Long): Long

    @Query("""
        SELECT COUNT(*) FROM data_rows WHERE worksheetId = :worksheetId AND (
            id IN (SELECT docid FROM data_rows_fts WHERE data_rows_fts MATCH :ftsQuery)
            OR primarySearchText LIKE '%' || :likeQuery || '%'
        )
    """)
    suspend fun getSearchCount(worksheetId: Long, ftsQuery: String, likeQuery: String): Long

    @Query("""
        SELECT
            r.id AS rowId,
            r.worksheetId AS worksheetId,
            r.rowIndex AS rowIndex,
            r.rowDataJson AS rowDataJson,
            r.primarySearchText AS primarySearchText,
            ws.sheetName AS sheetName,
            wb.id AS workbookId,
            wb.name AS workbookName
        FROM data_rows r
        INNER JOIN worksheets ws ON r.worksheetId = ws.id
        INNER JOIN workbooks wb ON ws.workbookId = wb.id
        WHERE r.id IN (SELECT docid FROM data_rows_fts WHERE data_rows_fts MATCH :ftsQuery)
           OR r.primarySearchText LIKE '%' || :likeQuery || '%'
           OR ws.sheetName LIKE '%' || :likeQuery || '%'
           OR wb.name LIKE '%' || :likeQuery || '%'
        ORDER BY wb.updatedAt DESC, ws.sheetIndex ASC, r.rowIndex ASC
        LIMIT :limit OFFSET :offset
    """)
    suspend fun globalSearch(ftsQuery: String, likeQuery: String, limit: Int = 100, offset: Int = 0): List<GlobalSearchResultRow>

    @Query("""
        SELECT COUNT(*)
        FROM data_rows r
        INNER JOIN worksheets ws ON r.worksheetId = ws.id
        INNER JOIN workbooks wb ON ws.workbookId = wb.id
        WHERE r.id IN (SELECT docid FROM data_rows_fts WHERE data_rows_fts MATCH :ftsQuery)
           OR r.primarySearchText LIKE '%' || :likeQuery || '%'
           OR ws.sheetName LIKE '%' || :likeQuery || '%'
           OR wb.name LIKE '%' || :likeQuery || '%'
    """)
    suspend fun globalSearchCount(ftsQuery: String, likeQuery: String): Long

    @Query("SELECT COUNT(*) FROM data_rows WHERE worksheetId = :worksheetId AND rowIndex < :rowIndex")
    suspend fun countRowsBefore(worksheetId: Long, rowIndex: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRow(row: RowEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRowsBatch(rows: List<RowEntity>): List<Long>

    @Update
    suspend fun updateRow(row: RowEntity)

    @Query("DELETE FROM data_rows WHERE id = :id")
    suspend fun deleteRowById(id: Long)

    @Query("DELETE FROM data_rows WHERE id IN (:ids)")
    suspend fun deleteRowsByIds(ids: List<Long>)

    @Query("DELETE FROM data_rows WHERE worksheetId = :worksheetId")
    suspend fun deleteAllRowsByWorksheetId(worksheetId: Long)

    @Query("SELECT * FROM data_rows WHERE worksheetId = :worksheetId ORDER BY rowIndex ASC")
    suspend fun getAllRowsByWorksheetIdSync(worksheetId: Long): List<RowEntity>

    @Query("SELECT COUNT(*) FROM data_rows WHERE worksheetId = :worksheetId")
    suspend fun getRowCountSync(worksheetId: Long): Int
}

@Dao
interface ComparisonDao {
    @Query("SELECT * FROM saved_comparisons ORDER BY createdAt DESC")
    fun getAllSavedComparisons(): Flow<List<SavedComparisonEntity>>

    @Query("SELECT * FROM saved_comparisons WHERE id = :id LIMIT 1")
    suspend fun getSavedComparisonById(id: Long): SavedComparisonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedComparison(comparison: SavedComparisonEntity): Long

    @Query("DELETE FROM saved_comparisons WHERE id = :id")
    suspend fun deleteSavedComparisonById(id: Long)

    @Query("SELECT * FROM comparison_results WHERE comparisonId = :comparisonId ORDER BY id ASC")
    fun getResultsByComparisonId(comparisonId: Long): Flow<List<ComparisonResultEntity>>

    @Query("SELECT * FROM comparison_results WHERE comparisonId = :comparisonId ORDER BY id ASC")
    suspend fun getResultsByComparisonIdSync(comparisonId: Long): List<ComparisonResultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResultsBatch(results: List<ComparisonResultEntity>): List<Long>

    @Query("DELETE FROM comparison_results WHERE comparisonId = :comparisonId")
    suspend fun deleteResultsByComparisonId(comparisonId: Long)

    @Query("SELECT COUNT(*) FROM saved_comparisons")
    fun getSavedComparisonsCount(): Flow<Int>
}

