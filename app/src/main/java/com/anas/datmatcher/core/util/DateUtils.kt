package com.anas.datmatcher.core.util

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object DateUtils {

    /**
     * Converts an Excel date serial number (e.g. 44561, 45123.5) to a clean formatted date string "dd/MM/yyyy" (e.g. 01/01/1900)
     * Handles the Excel 1900 leap year bug (epoch starting Dec 30, 1899).
     * Works across all Android API levels (API 21+) without requiring Java 8 desugaring.
     */
    fun formatExcelDateSerial(serial: Double): String {
        return try {
            val wholeDays = serial.toLong()
            val fraction = serial - wholeDays
            val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                if (wholeDays < 60) {
                    set(1899, Calendar.DECEMBER, 31)
                } else {
                    set(1899, Calendar.DECEMBER, 30)
                }
                add(Calendar.DAY_OF_MONTH, wholeDays.toInt())
            }
            val day = calendar.get(Calendar.DAY_OF_MONTH)
            val month = calendar.get(Calendar.MONTH) + 1
            val year = calendar.get(Calendar.YEAR)
            val dateStr = String.format(Locale.US, "%02d/%02d/%04d", day, month, year)

            if (fraction > 0.0001 && fraction < 0.9999) {
                val totalSeconds = (fraction * 86400).toLong()
                val hours = (totalSeconds / 3600) % 24
                val minutes = (totalSeconds % 3600) / 60
                val seconds = totalSeconds % 60
                if (seconds > 0) {
                    String.format(Locale.US, "%s %02d:%02d:%02d", dateStr, hours, minutes, seconds)
                } else if (hours > 0 || minutes > 0) {
                    String.format(Locale.US, "%s %02d:%02d", dateStr, hours, minutes)
                } else {
                    dateStr
                }
            } else {
                dateStr
            }
        } catch (_: Exception) {
            cleanNumericDisplay(serial.toString())
        }
    }

    /**
     * Attempts to normalize any date-like string (ISO 8601, timestamps, Excel serials, YYYY-MM-DD, DD/MM/YYYY) into "dd/MM/yyyy"
     *
     * @param dayFirst تفسير الصيغ الملتبسة مثل 12/05/2024:
     *  - true  = يوم/شهر/سنة (الافتراضي — الملفات الخليجية والعربية)
     *  - false = شهر/يوم/سنة (الملفات الأمريكية) — إصلاح P2-4
     */
    fun normalizeDateString(rawVal: String, columnHint: String? = null, dayFirst: Boolean = true): String {
        val trimmed = rawVal.trim()
        if (trimmed.isEmpty()) return ""

        // 1. Check if column header or value indicates date
        val isDateColumn = columnHint?.let { isDateColumnName(it) } ?: false

        // 2. Check for ISO 8601 or common dash/slash date format e.g. "2024-05-12T00:00:00.000", "2024-05-12", "2024/05/12"
        if (trimmed.length >= 8) {
            val datePart = trimmed.substringBefore('T').substringBefore(' ')
            if (datePart.matches(Regex("""\d{4}[-/]\d{1,2}[-/]\d{1,2}"""))) {
                val parts = datePart.split(Regex("[-/]"))
                val y = parts.getOrNull(0)?.toIntOrNull()
                val m = parts.getOrNull(1)?.toIntOrNull()
                val d = parts.getOrNull(2)?.toIntOrNull()
                if (y != null && m != null && d != null && y in 1800..2200 && m in 1..12 && d in 1..31) {
                    return String.format(Locale.US, "%02d/%02d/%04d", d, m, y)
                }
            } else if (datePart.matches(Regex("""\d{1,2}[-/]\d{1,2}[-/]\d{4}"""))) {
                val parts = datePart.split(Regex("[-/]"))
                val first = parts.getOrNull(0)?.toIntOrNull()   // يوم إن كان dayFirst وإلا شهر
                val second = parts.getOrNull(1)?.toIntOrNull()  // شهر إن كان dayFirst وإلا يوم
                val y = parts.getOrNull(2)?.toIntOrNull()
                val d = if (dayFirst) first else second
                val m = if (dayFirst) second else first
                if (y != null && m != null && d != null && y in 1800..2200 && m in 1..12 && d in 1..31) {
                    return String.format(Locale.US, "%02d/%02d/%04d", d, m, y)
                }
            }
        }

        // 3. Numeric serial handling ONLY if column is explicitly a date column
        val numericVal = trimmed.toDoubleOrNull()
        if (numericVal != null) {
            // Excel serials between serial 1 (1900-01-01) and ~80000 (~2119)
            if (isDateColumn && numericVal in 1.0..85000.0) {
                return formatExcelDateSerial(numericVal)
            }
        }

        // 4. Clean floating integers (e.g., "2023.0" -> "2023")
        return cleanNumericDisplay(trimmed)
    }

    /**
     * Checks if a column name indicates date content (Arabic and English)
     */
    fun isDateColumnName(colName: String): Boolean {
        val lower = colName.lowercase()
        return lower.contains("تاريخ") ||
                lower.contains("ميلاد") ||
                lower.contains("تسجيل") ||
                lower.contains("تخرج") ||
                lower.contains("تعيين") ||
                lower.contains("انضمام") ||
                lower.contains("إصدار") ||
                lower.contains("اصدار") ||
                lower.contains("انتهاء") ||
                lower.contains("date") ||
                lower.contains("dob") ||
                lower.contains("birth") ||
                lower.contains("created") ||
                lower.contains("updated") ||
                lower.contains("time")
    }

    /**
     * Strips unnecessary trailing .0 from integers parsed as double
     */
    fun cleanNumericDisplay(value: String): String {
        val trimmed = value.trim()
        if (trimmed.endsWith(".0") && trimmed.substringBefore(".0").all { it.isDigit() || it == '-' }) {
            return trimmed.substringBefore(".0")
        }
        return trimmed
    }
}

