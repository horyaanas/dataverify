package com.anas.datmatcher.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.database.Cursor

/**
 * كل هجرات قاعدة البيانات في مكان واحد.
 *
 * v2 يجمع تحسينين:
 *  1. عمود alternativesJson في comparison_results — يحفظ «مرشحون آخرون» التي كانت تُفقد
 *     عند إعادة فتح مقارنة محفوظة (P1-6).
 *  2. جدول FTS4 افتراضي فوق primarySearchText — بحث شامل وسريع بدل مسح LIKE كامل للجدول (P2-3).
 */
object AppDatabaseMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {

        override fun migrate(db: SupportSQLiteDatabase) {
            addAlternativesColumn(db)
            rebuildSearchFts(db)
        }

        /**
         * v1 → v2: إضافة عمود alternativesJson مع ترحيل البيانات + إنشاء FTS.
         */
        private fun addAlternativesColumn(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE comparison_results ADD COLUMN alternativesJson TEXT")
            db.execSQL("UPDATE comparison_results SET alternativesJson = '[]' WHERE alternativesJson IS NULL")

            // إعادة بناء الجدول بالتعريف النهائي المطابق للكيان (NOT NULL مع DEFAULT '[]')
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS comparison_results_v2 (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    comparisonId INTEGER NOT NULL,
                    sourceRowId INTEGER NOT NULL,
                    matchedRowId INTEGER,
                    sourceName TEXT NOT NULL,
                    matchedName TEXT,
                    matchLevelDescription TEXT NOT NULL,
                    matchedPartsCount INTEGER NOT NULL,
                    totalPartsCount INTEGER NOT NULL,
                    score REAL NOT NULL,
                    matchType TEXT NOT NULL,
                    tokenDetailsJson TEXT NOT NULL,
                    candidateRank INTEGER NOT NULL,
                    alternativesJson TEXT NOT NULL
                )
            """.trimIndent())

            db.execSQL("""
                INSERT INTO comparison_results_v2 (
                    id, comparisonId, sourceRowId, matchedRowId, sourceName, matchedName,
                    matchLevelDescription, matchedPartsCount, totalPartsCount, score,
                    matchType, tokenDetailsJson, candidateRank, alternativesJson
                )
                SELECT
                    id, comparisonId, sourceRowId, matchedRowId, sourceName, matchedName,
                    matchLevelDescription, matchedPartsCount, totalPartsCount, score,
                    matchType, tokenDetailsJson, candidateRank, alternativesJson
                FROM comparison_results
            """.trimIndent())

            db.execSQL("DROP TABLE comparison_results")
            db.execSQL("ALTER TABLE comparison_results_v2 RENAME TO comparison_results")

            db.execSQL("CREATE INDEX IF NOT EXISTS index_comparison_results_comparisonId ON comparison_results(comparisonId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_comparison_results_comparisonId_matchType ON comparison_results(comparisonId, matchType)")
        }
    }

    val ALL = arrayOf<Migration>(MIGRATION_1_2)

    /**
     * FTS4 افتراضي فوق نص البحث الأساسي. المحتوى خارجي (content=`data_rows`) —
     * لا نسخ للبيانات، والفهرس يُبنى عبر إعادة تعبئة triggers.
     */
    fun rebuildSearchFts(db: SupportSQLiteDatabase) {
        val hasRows = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='data_rows'").use { c ->
            var found = false
            while (c.moveToNext()) found = true
            found
        }
        if (!hasRows) return

        val hasFts = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='data_rows_fts'").use { c ->
            var found = false
            while (c.moveToNext()) found = true
            found
        }
        if (hasFts) return // موجود مسبقاً — لا شيء نفعله

        db.execSQL("""
            CREATE VIRTUAL TABLE IF NOT EXISTS data_rows_fts
            USING FTS4 (
                primarySearchText TEXT NOT NULL,
                content=`data_rows`
            )
        """.trimIndent())

        // Triggers لمزامنة الفهرس تلقائياً مع INSERT / UPDATE / DELETE على data_rows
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_BEFORE_UPDATE
            BEFORE UPDATE ON `data_rows` BEGIN
                DELETE FROM `data_rows_fts` WHERE docid = OLD.`rowid`;
            END
        """.trimIndent())

        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_AFTER_UPDATE
            AFTER UPDATE ON `data_rows` BEGIN
                INSERT INTO `data_rows_fts`(docid, primarySearchText)
                VALUES (NEW.`id`, NEW.`primarySearchText`);
            END
        """.trimIndent())

        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_BEFORE_DELETE
            BEFORE DELETE ON `data_rows` BEGIN
                DELETE FROM `data_rows_fts` WHERE docid = OLD.`rowid`;
            END
        """.trimIndent())

        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_AFTER_INSERT
            AFTER INSERT ON `data_rows` BEGIN
                INSERT INTO `data_rows_fts`(docid, primarySearchText)
                VALUES (NEW.`id`, NEW.`primarySearchText`);
            END
        """.trimIndent())

        // بناء أولي للفهرس من البيانات الحالية — على دفعات لتجنب حجز الذاكرة طويلاً
        var cursor: Cursor? = null
        try {
            cursor = db.query("SELECT COUNT(*) FROM data_rows WHERE id NOT IN (SELECT docid FROM data_rows_fts)")
            cursor!!.moveToFirst()
            var remaining = cursor.getInt(0)
            val batch = 2000
            while (remaining > 0) {
                db.execSQL("""
                    INSERT INTO data_rows_fts(docid, primarySearchText)
                    SELECT id, primarySearchText FROM data_rows
                    WHERE id NOT IN (SELECT docid FROM data_rows_fts)
                    LIMIT $batch
                """.trimIndent())
                cursor = db.query("SELECT COUNT(*) FROM data_rows WHERE id NOT IN (SELECT docid FROM data_rows_fts)")
                cursor!!.use { c2 ->
                    c2.moveToFirst()
                    remaining = c2.getInt(0)
                }
            }
        } finally {
            cursor?.close()
        }
    }

    // ==========================================
    // SQL المشترك بين الهجرة والتثبيت الجديد
    // ==========================================

    val FTS_CREATE_SQL = """
        CREATE VIRTUAL TABLE IF NOT EXISTS data_rows_fts
        USING FTS4 (
            primarySearchText TEXT NOT NULL,
            content=`data_rows`
        )
    """.trimIndent()

    val FTS_TRIGGER_BEFORE_UPDATE = """
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_BEFORE_UPDATE
        BEFORE UPDATE ON `data_rows` BEGIN
            DELETE FROM `data_rows_fts` WHERE docid = OLD.`rowid`;
        END
    """.trimIndent()

    val FTS_TRIGGER_AFTER_UPDATE = """
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_AFTER_UPDATE
        AFTER UPDATE ON `data_rows` BEGIN
            INSERT INTO `data_rows_fts`(docid, primarySearchText)
            VALUES (NEW.`id`, NEW.`primarySearchText`);
        END
    """.trimIndent()

    val FTS_TRIGGER_BEFORE_DELETE = """
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_BEFORE_DELETE
        BEFORE DELETE ON `data_rows` BEGIN
            DELETE FROM `data_rows_fts` WHERE docid = OLD.`rowid`;
        END
    """.trimIndent()

    val FTS_TRIGGER_AFTER_INSERT = """
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_data_rows_AFTER_INSERT
        AFTER INSERT ON `data_rows` BEGIN
            INSERT INTO `data_rows_fts`(docid, primarySearchText)
            VALUES (NEW.`id`, NEW.`primarySearchText`);
        END
    """.trimIndent()

    /** يُستدعى عند onCreate لتثبيت جديد: إنشاء FTS ومحفزاته فوراً. */
    fun createFtsObjects(db: SupportSQLiteDatabase) {
        db.execSQL(FTS_CREATE_SQL)
        db.execSQL(FTS_TRIGGER_BEFORE_UPDATE)
        db.execSQL(FTS_TRIGGER_AFTER_UPDATE)
        db.execSQL(FTS_TRIGGER_BEFORE_DELETE)
        db.execSQL(FTS_TRIGGER_AFTER_INSERT)
    }

    /**
     * شبكة أمان تُنفَّذ على كل فتح لقاعدة البيانات: أي قاعدة قائمة بلا FTS
     * تحصل على الجدول والمحفزات والفهرسة الأولية تلقائياً.
     */
    fun ensureFtsExists(db: SupportSQLiteDatabase) {
        try {
            val hasDataRows = db.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='data_rows'"
            ).use { c -> c.moveToFirst() }
            if (!hasDataRows) return // التثبيت لم يتم بعد — onCreate سيتكفل

            val hasFts = db.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='data_rows_fts'"
            ).use { c -> c.moveToFirst() }
            if (hasFts) return

            createFtsObjects(db)
            rebuildSearchFts(db)
        } catch (_: Exception) {
            // لا نُسقط التطبيق أبداً بسبب الفهرس المساعد — البحث LIKE القديم ليس بديلاً متاحاً الآن،
            // لكن انهيار الفتح أسوأ؛ سيُعاد المحاولة في الفتح التالي
        }
    }
}
