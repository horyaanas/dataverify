package com.anas.datmatcher

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testParseColumnIndex() {
    assertEquals(0, com.anas.datmatcher.data.excel.ExcelReader.parseColumnIndex("A1"))
    assertEquals(1, com.anas.datmatcher.data.excel.ExcelReader.parseColumnIndex("B5"))
    assertEquals(25, com.anas.datmatcher.data.excel.ExcelReader.parseColumnIndex("Z10"))
    assertEquals(26, com.anas.datmatcher.data.excel.ExcelReader.parseColumnIndex("AA1"))
    assertEquals(27, com.anas.datmatcher.data.excel.ExcelReader.parseColumnIndex("AB20"))
  }
}

