package com.anas.datmatcher.data.database

import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DatabaseBackupManager {

    private const val SQLITE_HEADER = "SQLite format 3"

    /**
     * تصدير نسخة احتياطية من قاعدة البيانات (.db) إلى Uri مخصص يختاره المستخدم عبر SAF
     */
    suspend fun exportBackupToUri(context: Context, targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            AppDatabase.checkpoint(context)
            val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
            if (!dbFile.exists()) {
                return@withContext Result.failure(Exception("قاعدة البيانات غير موجودة"))
            }

            context.contentResolver.openOutputStream(targetUri)?.use { outputStream ->
                FileInputStream(dbFile).use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            } ?: return@withContext Result.failure(Exception("تعذر فتح مسار التصدير المحدد"))

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * تصدير نسخة احتياطية من قاعدة البيانات (.db) إلى مجلد التحميلات
     */
    suspend fun exportBackupToDownloads(context: Context): Result<File> = withContext(Dispatchers.IO) {
        try {
            AppDatabase.checkpoint(context)
            val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
            if (!dbFile.exists()) {
                return@withContext Result.failure(Exception("قاعدة البيانات غير موجودة"))
            }

            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ENGLISH).format(Date())
            val fileName = "DataAuditor_Backup_$timeStamp.db"

            val targetFile = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val backupDir = File(context.getExternalFilesDir(null), "backups").apply { if (!exists()) mkdirs() }
                File(backupDir, fileName)
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) {
                    downloadsDir.mkdirs()
                }
                File(downloadsDir, fileName)
            }

            FileInputStream(dbFile).use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }

            Result.success(targetFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * استيراد واستعادة قاعدة البيانات من ملف .db محدد عبر SAF
     */
    suspend fun restoreBackupFromUri(context: Context, sourceUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // 1. التحقق من صلاحية ملف SQLite
            val headerBytes = ByteArray(16)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val readCount = input.read(headerBytes)
                if (readCount < 15 || !String(headerBytes).startsWith(SQLITE_HEADER)) {
                    return@withContext Result.failure(Exception("الملف المحدد ليس ملف قاعدة بيانات SQLite صالح"))
                }
            } ?: return@withContext Result.failure(Exception("تعذر قراءة ملف النسخة الاحتياطية"))

            // 2. إغلاق اتصال قاعدة البيانات الحالية
            AppDatabase.resetInstance()

            // 3. كتابة الملف المستورد فوق قاعدة البيانات الحالية
            val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
            val dbDir = dbFile.parentFile
            if (dbDir != null && !dbDir.exists()) {
                dbDir.mkdirs()
            }

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dbFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(Exception("تعذر استبدال ملف قاعدة البيانات"))

            // 4. حذف ملفات WAL و SHM السابقة لضمان تطابق البيانات النظيفة
            val walFile = File(dbDir, "${AppDatabase.DATABASE_NAME}-wal")
            val shmFile = File(dbDir, "${AppDatabase.DATABASE_NAME}-shm")
            if (walFile.exists()) walFile.delete()
            if (shmFile.exists()) shmFile.delete()

            // 5. إعادة فتح وتهيئة قاعدة البيانات
            val newDb = AppDatabase.getInstance(context)
            newDb.openHelper.writableDatabase // trigger open and migrations check

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
