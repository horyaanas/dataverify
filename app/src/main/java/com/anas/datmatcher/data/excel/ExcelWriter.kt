package com.anas.datmatcher.data.excel

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ExcelWriter {

    data class ExportSheet(
        val sheetName: String,
        val headers: List<String>,
        val rows: List<List<String>>
    )

    fun exportToXlsxFile(
        outputFile: File,
        sheets: List<ExportSheet>
    ) {
        FileOutputStream(outputFile).use { fos ->
            exportToStream(fos, sheets)
        }
    }

    fun exportToUri(
        context: Context,
        uri: Uri,
        sheets: List<ExportSheet>
    ) {
        context.contentResolver.openOutputStream(uri)?.use { os ->
            exportToStream(os, sheets)
        } ?: throw IllegalStateException("Cannot open output stream for URI")
    }

    fun exportToStream(outputStream: OutputStream, sheets: List<ExportSheet>) {
        ZipOutputStream(outputStream).use { zos ->
            // 1. [Content_Types].xml
            zos.putNextEntry(ZipEntry("[Content_Types].xml"))
            zos.write(buildContentTypesXml(sheets.size).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // 2. _rels/.rels
            zos.putNextEntry(ZipEntry("_rels/.rels"))
            zos.write(buildRootRelsXml().toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // 3. xl/workbook.xml
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write(buildWorkbookXml(sheets).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // 4. xl/_rels/workbook.xml.rels
            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write(buildWorkbookRelsXml(sheets.size).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // 5. xl/styles.xml
            zos.putNextEntry(ZipEntry("xl/styles.xml"))
            zos.write(buildStylesXml().toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // 6. Each worksheet xml: xl/worksheets/sheetN.xml
            sheets.forEachIndexed { index, sheet ->
                val sheetNumber = index + 1
                zos.putNextEntry(ZipEntry("xl/worksheets/sheet$sheetNumber.xml"))
                zos.write(buildWorksheetXml(sheet, isFirstSheet = (index == 0)).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    private fun buildContentTypesXml(sheetCount: Int): String {
        val count = maxOf(sheetCount, 1)
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        sb.append("""<Default Extension="xml" ContentType="application/xml"/>""")
        sb.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        sb.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..count) {
            sb.append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        sb.append("""</Types>""")
        return sb.toString()
    }

    private fun buildRootRelsXml(): String {
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
    }

    private fun buildWorkbookXml(sheets: List<ExportSheet>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("""<sheets>""")
        val usedNames = mutableSetOf<String>()
        val effectiveSheets = if (sheets.isEmpty()) listOf(ExportSheet("ورقة 1", emptyList(), emptyList())) else sheets
        effectiveSheets.forEachIndexed { index, sheet ->
            var rawName = sheet.sheetName.trim().replace(Regex("[\\\\/:*?\\[\\]]"), "_")
            if (rawName.isEmpty()) rawName = "ورقة ${index + 1}"
            rawName = rawName.take(30)
            var finalName = rawName
            var count = 1
            while (usedNames.contains(finalName)) {
                val suffix = "_$count"
                finalName = (rawName.take(30 - suffix.length)) + suffix
                count++
            }
            usedNames.add(finalName)
            val safeName = escapeXml(finalName)
            val sheetId = index + 1
            sb.append("""<sheet name="$safeName" sheetId="$sheetId" r:id="rId$sheetId"/>""")
        }
        sb.append("""</sheets>""")
        sb.append("""</workbook>""")
        return sb.toString()
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String {
        val count = maxOf(sheetCount, 1)
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..count) {
            sb.append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        val stylesRelId = count + 1
        sb.append("""<Relationship Id="rId$stylesRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        sb.append("""</Relationships>""")
        return sb.toString()
    }

    private fun buildStylesXml(): String {
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><name val="Calibri"/><sz val="11"/><color rgb="FF1F2937"/></font>
    <font><name val="Calibri"/><sz val="11"/><b/><color rgb="FFFFFFFF"/></font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F766E"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/></border>
    <border>
      <left style="thin"><color rgb="FFE2E8F0"/></left>
      <right style="thin"><color rgb="FFE2E8F0"/></right>
      <top style="thin"><color rgb="FFE2E8F0"/></top>
      <bottom style="thin"><color rgb="FFE2E8F0"/></bottom>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="3">
    <!-- 0: Standard Body Cell -->
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1">
      <alignment horizontal="center" vertical="center" readingOrder="2"/>
    </xf>
    <!-- 1: Header Cell -->
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1">
      <alignment horizontal="center" vertical="center" readingOrder="2"/>
    </xf>
    <!-- 2: Zebra Row Cell -->
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1">
      <alignment horizontal="center" vertical="center" readingOrder="2"/>
    </xf>
  </cellXfs>
</styleSheet>"""
    }

    private fun buildWorksheetXml(sheet: ExportSheet, isFirstSheet: Boolean = true): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetPr><pageSetUpPr rtl="true"/></sheetPr>""")
        if (isFirstSheet) {
            sb.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0" rightToLeft="1"/></sheetViews>""")
        } else {
            sb.append("""<sheetViews><sheetView workbookViewId="0" rightToLeft="1"/></sheetViews>""")
        }
        sb.append("""<sheetFormatPr defaultRowHeight="22" baseColWidth="18"/>""")

        val colCount = maxOf(sheet.headers.size, sheet.rows.maxOfOrNull { it.size } ?: 1)
        sb.append("""<cols>""")
        for (i in 1..colCount) {
            sb.append("""<col min="$i" max="$i" width="22" customWidth="1"/>""")
        }
        sb.append("""</cols>""")

        sb.append("""<sheetData>""")

        var rowNum = 1

        // 1. Headers (styled)
        if (sheet.headers.isNotEmpty()) {
            sb.append("""<row r="$rowNum" ht="28" customHeight="1">""")
            sheet.headers.forEachIndexed { colIdx, header ->
                val colLetter = getColumnLetter(colIdx)
                val cellRef = "$colLetter$rowNum"
                sb.append("""<c r="$cellRef" t="inlineStr" s="1"><is><t>${escapeXml(header)}</t></is></c>""")
            }
            sb.append("""</row>""")
            rowNum++
        }

        // 2. Data rows
        sheet.rows.forEachIndexed { rIdx, row ->
            val styleIdx = if (rIdx % 2 == 1) 2 else 0
            sb.append("""<row r="$rowNum" ht="22" customHeight="1">""")
            row.forEachIndexed { colIdx, cellVal ->
                val colLetter = getColumnLetter(colIdx)
                val cellRef = "$colLetter$rowNum"
                sb.append("""<c r="$cellRef" t="inlineStr" s="$styleIdx"><is><t>${escapeXml(cellVal)}</t></is></c>""")
            }
            sb.append("""</row>""")
            rowNum++
        }

        sb.append("""</sheetData>""")
        sb.append("""</worksheet>""")
        return sb.toString()
    }

    private fun getColumnLetter(index: Int): String {
        var temp = index
        val sb = StringBuilder()
        while (temp >= 0) {
            val rem = temp % 26
            sb.insert(0, ('A'.code + rem).toChar())
            temp = (temp / 26) - 1
        }
        return sb.toString()
    }

    private fun escapeXml(str: String): String {
        // أولاً: إزالة محارف التحكم غير الصالحة في XML 1.0
        // المعيار لا يسمح بـ \u0000-\u0008, \u000B-\u000C, \u000E-\u001F
        val cleaned = str
            .replace("\u0000", "") // Null character
            .replace(Regex("[\u0001-\u0008\u000B\u000C\u000E-\u001F]"), "") // Control chars
            .replace("\u007F", "") // DEL character

        // ثانياً: الهروب من المحارف الخاصة في XML
        return cleaned
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}

