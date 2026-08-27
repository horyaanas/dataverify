package com.anas.datmatcher.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.anas.datmatcher.data.database.dao.ColumnDao
import com.anas.datmatcher.data.database.dao.ComparisonDao
import com.anas.datmatcher.data.database.dao.RowDao
import com.anas.datmatcher.data.database.dao.WorkbookDao
import com.anas.datmatcher.data.database.dao.WorksheetDao
import com.anas.datmatcher.data.database.entity.ColumnEntity
import com.anas.datmatcher.data.database.entity.ComparisonResultEntity
import com.anas.datmatcher.data.database.entity.RowEntity
import com.anas.datmatcher.data.database.entity.RowFtsEntity
import com.anas.datmatcher.data.database.entity.SavedComparisonEntity
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity

@Database(
    entities = [
        WorkbookEntity::class,
        WorksheetEntity::class,
        ColumnEntity::class,
        RowEntity::class,
        RowFtsEntity::class,
        SavedComparisonEntity::class,
        ComparisonResultEntity::class
    ],
    version = 2,
    exportSchema = true // تفعيل تصدير Schema لدعم كتابة Migrations آمنة مستقبلاً
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workbookDao(): WorkbookDao
    abstract fun worksheetDao(): WorksheetDao
    abstract fun columnDao(): ColumnDao
    abstract fun rowDao(): RowDao
    abstract fun comparisonDao(): ComparisonDao

    companion object {
        const val DATABASE_NAME = "data_auditor_db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*AppDatabaseMigrations.ALL)
                    .fallbackToDestructiveMigrationOnDowngrade(true)
                    .addCallback(object : androidx.room.RoomDatabase.Callback() {
                        override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            AppDatabaseMigrations.ensureFtsExists(db)
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }

        fun checkpoint(context: Context) {
            try {
                val db = getInstance(context)
                val cursor = db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)")
                cursor.close()
            } catch (_: Exception) {}
        }

        fun resetInstance() {
            synchronized(this) {
                try {
                    INSTANCE?.close()
                } catch (_: Exception) {}
                INSTANCE = null
            }
        }
    }
}

