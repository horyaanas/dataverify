package com.anas.datmatcher.data.excel

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.Charset

/**
 * اختبارات كشف ترميز الملفات النصية (CSV/TSV).
 * الخلفية: كان المنطق القديم يعتمد على الاستثناءات التي لا تحدث فعلياً،
 * فكان UTF-8 يفوز دائماً وملفات windows-1256 العربية تظهر مشوهة.
 */
class EncodingDetectionTest {

    private val arabicText = "الاسم,العمر\nمحمد أحمد,30\nفاطمة الزهراء,25"

    @Test
    fun `utf8 arabic without bom is detected as utf8`() {
        val bytes = arabicText.toByteArray(Charsets.UTF_8)
        assertEquals(Charsets.UTF_8, ExcelReader.detectCharsetFromSample(bytes))
    }

    @Test
    fun `windows1256 arabic is detected not utf8`() {
        // في windows-1256 الحروف العربية بايت واحد؛ لو فُسِّرت UTF-8 لظهرت U+FFFD
        val bytes = arabicText.toByteArray(Charset.forName("windows-1256"))
        val detected = ExcelReader.detectCharsetFromSample(bytes)
        assertEquals("windows-1256", detected.name())
    }

    @Test
    fun `utf16le with bom is detected via bom`() {
        val bytes = arabicText.toByteArray(Charsets.UTF_16LE)
        assertEquals(Charsets.UTF_16LE, ExcelReader.detectCharsetFromSample(bytes))
    }

    @Test
    fun `utf16be with bom is detected via bom`() {
        // ملاحظة: toByteArray(UTF_16BE) في Kotlin لا يكتب BOM — نضيفه يدوياً كما تفعل أدوات التصدير
        val body = arabicText.toByteArray(Charsets.UTF_16BE)
        val bytes = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + body
        assertEquals(Charsets.UTF_16BE, ExcelReader.detectCharsetFromSample(bytes))
    }

    @Test
    fun `utf16be without bom is detected via zero byte positions`() {
        val bytes = "اسم الطالب;الكلية;المعدل\r\nمحمد أحمد;الهندسة;3.7".toByteArray(Charsets.UTF_16BE)
        assertEquals(Charsets.UTF_16BE, ExcelReader.detectCharsetFromSample(bytes))
    }

    @Test
    fun `utf16le without bom is detected via zero byte ratio`() {
        var body = "اسم الطالب;الكلية;المعدل".toByteArray(Charsets.UTF_16LE)
        body = body + "\r\nمحمد أحمد;الهندسة;3.7".toByteArray(Charsets.UTF_16LE)
        val detected = ExcelReader.detectCharsetFromSample(body)
        assertEquals(Charsets.UTF_16LE, detected)
    }

    @Test
    fun `invalid utf8 falls back instead of mojibake`() {
        // بايتة غير صالحة في UTF-8 داخل نص لاتيني: يجب ألا يختار UTF-8
        val text = "name,age\njohn,30"
        val bytes = text.toByteArray(Charsets.ISO_8859_1)
            .mapIndexed { i, b -> if (i == 8) 0xC4.toByte() else b }
            .toByteArray()
        val detected = ExcelReader.detectCharsetFromSample(bytes)
        // المهم أنه لا يعيد UTF-8 (الذي سينتج U+FFFD) — أي مفسر آخر مقبول هنا
        org.junit.Assert.assertNotEquals(Charsets.UTF_8.name(), detected.name())
    }

    @Test
    fun `empty sample defaults to utf8`() {
        assertEquals(Charsets.UTF_8, ExcelReader.detectCharsetFromSample(ByteArray(0)))
    }

    @Test
    fun `ascii stays utf8`() {
        val bytes = "id,name\n1,alice\n2,bob".toByteArray(Charsets.US_ASCII)
        assertEquals(Charsets.UTF_8, ExcelReader.detectCharsetFromSample(bytes))
    }
}
