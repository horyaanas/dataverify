package com.anas.datmatcher.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DateUtilsTest {

    @Test
    fun `formatExcelDateSerial converts serial dates correctly`() {
        // 1 is 1900-01-01 in Excel epoch
        val d1 = DateUtils.formatExcelDateSerial(1.0)
        assertEquals("01/01/1900", d1)

        // 44561 is 2021-12-31
        val d2 = DateUtils.formatExcelDateSerial(44561.0)
        assertEquals("31/12/2021", d2)

        // 45123.5 includes time (12:00)
        val d3 = DateUtils.formatExcelDateSerial(45123.5)
        assertTrue("يجب أن يحتوي على الوقت والتاريخ", d3.contains("12:00"))
    }

    @Test
    fun `normalizeDateString handles ISO and dash dates`() {
        assertEquals("15/08/2024", DateUtils.normalizeDateString("2024-08-15"))
        assertEquals("15/08/2024", DateUtils.normalizeDateString("2024/08/15"))
        assertEquals("15/08/2024", DateUtils.normalizeDateString("2024-08-15T14:30:00.000Z"))
    }

    @Test
    fun `normalizeDateString distinguishes dayFirst DMY versus MDY`() {
        // 12/05/2024:
        // dayFirst = true -> 12 May 2024 ("12/05/2024")
        // dayFirst = false -> 05 Dec 2024 ("05/12/2024")
        val dmy = DateUtils.normalizeDateString("12/05/2024", dayFirst = true)
        assertEquals("12/05/2024", dmy)

        val mdy = DateUtils.normalizeDateString("12/05/2024", dayFirst = false)
        assertEquals("05/12/2024", mdy)
    }

    @Test
    fun `normalizeDateString converts excel serials only for date columns`() {
        // When column hint is not a date column, serial is kept as numeric string
        val notDate = DateUtils.normalizeDateString("44561", columnHint = "رقم الهوية")
        assertEquals("44561", notDate)

        // When column hint is a date column, serial is converted to dd/MM/yyyy
        val isDate = DateUtils.normalizeDateString("44561", columnHint = "تاريخ الميلاد")
        assertEquals("31/12/2021", isDate)
    }

    @Test
    fun `cleanNumericDisplay removes trailing dot zero`() {
        assertEquals("2023", DateUtils.cleanNumericDisplay("2023.0"))
        assertEquals("-15", DateUtils.cleanNumericDisplay("-15.0"))
        assertEquals("2023.5", DateUtils.cleanNumericDisplay("2023.5"))
        assertEquals("hello", DateUtils.cleanNumericDisplay("hello"))
    }

    @Test
    fun `isDateColumnName detects Arabic and English date columns`() {
        assertTrue(DateUtils.isDateColumnName("تاريخ_الميلاد"))
        assertTrue(DateUtils.isDateColumnName("تاريخ الانضمام"))
        assertTrue(DateUtils.isDateColumnName("birth_date"))
        assertTrue(DateUtils.isDateColumnName("created_at"))
        assertTrue(DateUtils.isDateColumnName("dob"))
        assertFalse(DateUtils.isDateColumnName("الاسم الرباعي"))
        assertFalse(DateUtils.isDateColumnName("phone_number"))
    }
}
