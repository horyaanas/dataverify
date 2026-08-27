package com.anas.datmatcher.data.excel

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExcelRoundTripTest {

    @Test
    fun `export and read back XLSX preserves all sheets, columns, and Arabic content`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempXlsx = File(context.cacheDir, "test_roundtrip.xlsx")

        val sheet1 = ExcelWriter.ExportSheet(
            sheetName = "الموظفين",
            headers = listOf("الرقم", "الاسم الكامل", "القسم", "تاريخ التعيين", "ملاحظات & رموز"),
            rows = listOf(
                listOf("1", "محمد عبد الله إبراهيم", "تقنية المعلومات", "15/01/2020", "ممتاز <100%>"),
                listOf("2", "سارة أحمد بن علي", "الموارد البشرية", "01/05/2021", "«مدير» & مستشار"),
                listOf("3", "خالد يوسف الشمري", "المالية", "20/11/2019", "A & B \"خاص\"")
            )
        )

        val sheet2 = ExcelWriter.ExportSheet(
            sheetName = "الرواتب",
            headers = listOf("الرقم", "الراتب الأساسي", "البدلات"),
            rows = listOf(
                listOf("1", "15000", "3000"),
                listOf("2", "18000", "4500"),
                listOf("3", "12000", "2500")
            )
        )

        // 1. Export
        ExcelWriter.exportToXlsxFile(tempXlsx, listOf(sheet1, sheet2))
        assertTrue("الملف المنشأ يجب أن يكون موجوداً وغير فارغ", tempXlsx.exists() && tempXlsx.length() > 0)

        val uri = Uri.fromFile(tempXlsx)

        // 2. Inspect
        val meta = ExcelReader.inspectFile(context, uri, tempXlsx.name, tempXlsx.length())
        assertEquals(2, meta.sheets.size)
        assertEquals("الموظفين", meta.sheets[0].sheetName)
        assertEquals("الرواتب", meta.sheets[1].sheetName)
        assertEquals(5, meta.sheets[0].columnNames.size)

        // 3. Read Full
        val parsed = ExcelReader.readWorkbookFull(context, uri, tempXlsx.name)
        assertEquals(2, parsed.sheets.size)

        val pSheet1 = parsed.sheets[0]
        assertEquals("الموظفين", pSheet1.sheetName)
        assertEquals(listOf("الرقم", "الاسم الكامل", "القسم", "تاريخ التعيين", "ملاحظات & رموز"), pSheet1.columns)
        assertEquals(3, pSheet1.rows.size)
        assertEquals("محمد عبد الله إبراهيم", pSheet1.rows[0][1])
        assertEquals("ممتاز <100%>", pSheet1.rows[0][4])
        assertEquals("«مدير» & مستشار", pSheet1.rows[1][4])

        val pSheet2 = parsed.sheets[1]
        assertEquals("الرواتب", pSheet2.sheetName)
        assertEquals(3, pSheet2.rows.size)
        assertEquals("15000", pSheet2.rows[0][1])

        tempXlsx.delete()
    }

    @Test
    fun `corrupted zip file throws explicit IllegalStateException instead of silent text fallback`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val corruptXlsx = File(context.cacheDir, "corrupt.xlsx")
        // Write fake zip header (PK\x03\x04) followed by invalid zip content
        corruptXlsx.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x12, 0x34, 0x56, 0x78))

        val uri = Uri.fromFile(corruptXlsx)
        try {
            ExcelReader.readWorkbookFull(context, uri, corruptXlsx.name)
            fail("يجب أن يرمي استثناءً صريحاً عند تلف ملف XLSX")
        } catch (e: IllegalStateException) {
            assertTrue("الرسالة يجب أن توضح تلف الملف", e.message?.contains("تالف") == true)
        } finally {
            corruptXlsx.delete()
        }
    }
}
