package com.anas.datmatcher.data.excel

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportResult(
    val success: Boolean,
    val uri: Uri? = null,
    val file: File? = null,
    val fileName: String = "",
    val displayPath: String = "",
    val errorMessage: String? = null
)

object ExcelExportManager {

    private const val MIME_TYPE_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun exportToDownloads(
        context: Context,
        baseFileName: String,
        sheets: List<ExcelWriter.ExportSheet>
    ): ExportResult {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val cleanBaseName = baseFileName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val finalFileName = "${cleanBaseName}_$timeStamp.xlsx"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportViaMediaStoreQ(context, finalFileName, sheets)
            } else {
                exportLegacyDownloads(context, finalFileName, sheets)
            }
        } catch (e: Exception) {
            // Fallback to internal/external cache if direct storage fails
            tryFallbackCache(context, finalFileName, sheets, e.message)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exportViaMediaStoreQ(
        context: Context,
        fileName: String,
        sheets: List<ExcelWriter.ExportSheet>
    ): ExportResult {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE_XLSX)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            ?: throw IllegalStateException("تعذر إنشاء ملف في مجلد التحميلات عبر MediaStore")

        try {
            resolver.openOutputStream(uri)?.use { os ->
                ExcelWriter.exportToStream(os, sheets)
            } ?: throw IllegalStateException("تعذر فتح مجرى الكتابة للملف")

            contentValues.clear()
            contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, contentValues, null, null)
        } catch (e: Exception) {
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            throw e
        }

        return ExportResult(
            success = true,
            uri = uri,
            fileName = fileName,
            displayPath = "مجلد التحميلات (Downloads)/$fileName"
        )
    }

    private fun exportLegacyDownloads(
        context: Context,
        fileName: String,
        sheets: List<ExcelWriter.ExportSheet>
    ): ExportResult {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadsDir.exists()) {
            downloadsDir.mkdirs()
        }

        val targetFile = File(downloadsDir, fileName)
        ExcelWriter.exportToXlsxFile(targetFile, sheets)

        // استخدام FileProvider فقط — Uri.fromFile لا يمنح صلاحيات للتطبيقات الأخرى
        // وسيُسبب SecurityException عند المشاركة في Android 7+
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)

        return ExportResult(
            success = true,
            uri = uri,
            file = targetFile,
            fileName = fileName,
            displayPath = "مجلد التحميلات (Downloads)/$fileName"
        )
    }

    fun exportToCacheForSharing(
        context: Context,
        baseFileName: String,
        sheets: List<ExcelWriter.ExportSheet>
    ): ExportResult {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val cleanBaseName = baseFileName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val finalFileName = "${cleanBaseName}_$timeStamp.xlsx"

        return try {
            val cacheDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
            val targetFile = File(cacheDir, finalFileName)
            ExcelWriter.exportToXlsxFile(targetFile, sheets)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
            ExportResult(
                success = true,
                uri = uri,
                file = targetFile,
                fileName = finalFileName,
                displayPath = finalFileName
            )
        } catch (e: Exception) {
            ExportResult(
                success = false,
                errorMessage = "فشل إنشاء ملف للمشاركة: ${e.message}"
            )
        }
    }

    fun exportToCustomUri(
        context: Context,
        targetUri: Uri,
        sheets: List<ExcelWriter.ExportSheet>
    ): ExportResult {
        return try {
            context.contentResolver.openOutputStream(targetUri)?.use { os ->
                ExcelWriter.exportToStream(os, sheets)
            } ?: throw IllegalStateException("تعذر فتح مجرى الحفظ في المسار المختار")

            ExportResult(
                success = true,
                uri = targetUri,
                fileName = "ملف_مخصص.xlsx",
                displayPath = "المجلد المختار"
            )
        } catch (e: Exception) {
            ExportResult(
                success = false,
                errorMessage = "فشل الحفظ في المسار المحدد: ${e.message}"
            )
        }
    }

    private fun tryFallbackCache(
        context: Context,
        fileName: String,
        sheets: List<ExcelWriter.ExportSheet>,
        originalError: String?
    ): ExportResult {
        return try {
            val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir
            val targetFile = File(fallbackDir, fileName)
            ExcelWriter.exportToXlsxFile(targetFile, sheets)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
            ExportResult(
                success = true,
                uri = uri,
                file = targetFile,
                fileName = fileName,
                displayPath = "ذاكرة التطبيق / $fileName"
            )
        } catch (e: Exception) {
            ExportResult(
                success = false,
                errorMessage = originalError ?: e.message
            )
        }
    }

    fun openFile(context: Context, uri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, MIME_TYPE_XLSX)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "فتح ملف Excel بواسطة"))
        } catch (_: Exception) {
            // If no handler, try generic chooser
            try {
                val genericIntent = Intent(Intent.ACTION_VIEW).apply {
                    data = uri
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(genericIntent, "فتح الملف"))
            } catch (_: Exception) {}
        }
    }

    fun shareFile(context: Context, uri: Uri, title: String = "مشاركة ملف Excel") {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = MIME_TYPE_XLSX
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, title))
        } catch (_: Exception) {}
    }
}

