package com.anas.datmatcher.data.excel

import com.anas.datmatcher.data.database.entity.ColumnEntity
import com.anas.datmatcher.data.database.entity.RowEntity
import com.anas.datmatcher.data.database.entity.WorkbookEntity
import com.anas.datmatcher.data.database.entity.WorksheetEntity
import org.json.JSONObject

object SampleDataGenerator {

    // First names
    private val firstNames = listOf(
        "محمد", "أحمد", "علي", "عبدالله", "عبدالرحمن", "محمود", "عمر", "خالد", "يوسف", "إبراهيم",
        "حسن", "حسين", "سالم", "سعيد", "سعد", "طارق", "فيصل", "سلطان", "فهد", "عبدالعزيز",
        "عبدالكريم", "مصطفى", "حمزة", "ياسر", "ماجد", "منصور", "بدر", "أنس", "زياد", "أيمن"
    )

    // Father names
    private val fatherNames = listOf(
        "محمد", "أحمد", "علي", "عبدالله", "صالح", "حسن", "إبراهيم", "عثمان", "سليمان", "خالد",
        "محمود", "سالم", "عبدالعزيز", "ناصر", "حمد", "جمال", "فهد", "سعود", "قاسم", "توفيق"
    )

    // Grandfather names
    private val grandNames = listOf(
        "علي", "حسن", "عبدالله", "صالح", "سعيد", "محسن", "إسماعيل", "يحيى", "عبدالرحمن", "مبارك",
        "غانم", "سالم", "عطية", "فرحان", "زايد", "منصور", "عواد", "شريف", "بشير", "داود"
    )

    // Family / Surnames
    private val familyNames = listOf(
        "الغامدي", "العتيبي", "القحطاني", "الشمري", "الدوسري", "القرني", "المالكي", "الشهري",
        "الحربي", "المطيري", "الزهراني", "العنزي", "الخالدي", "السبيعي", "السليمان", "النجار",
        "الخطيب", "المصري", "الهاشمي", "التميمي", "البكري", "العسيري", "الصالح", "الحداد"
    )

    private val departments = listOf(
        "الموارد البشرية", "تقنية المعلومات", "المالية والمحاسبة", "المشتريات والخدمات",
        "التدقيق والمراجعة", "الشؤون القانونية", "التسويق والمبيعات", "إدارة العمليات"
    )

    private val jobTitles = listOf(
        "مدير إدارة", "رئيس قسم", "مهندس نظم", "محلل بيانات", "محاسب رئيسي",
        "أخصائي موارد بشرية", "مبرمج تطبيقات", "مدقق مالي", "مستشار قانوني", "منسق مشاريع"
    )

    fun createSampleWorkbooks(): List<SampleWorkbookBundle> {
        val bundle1 = createMainEmployeesWorkbook()
        val bundle2 = createAuditSourceWorkbook()
        return listOf(bundle1, bundle2)
    }

    data class SampleWorkbookBundle(
        val workbook: WorkbookEntity,
        val worksheets: List<SampleWorksheetBundle>
    )

    data class SampleWorksheetBundle(
        val worksheet: WorksheetEntity,
        val columns: List<ColumnEntity>,
        val rows: List<RowEntity>
    )

    private fun createMainEmployeesWorkbook(): SampleWorkbookBundle {
        val wb = WorkbookEntity(
            name = "قاعدة بيانات الموظفين المركزية 2026",
            fileName = "Employees_Master_2026.xlsx",
            fileSizeBytes = 485000L,
            totalSheets = 2,
            totalRows = 600L
        )

        // Sheet 1: Official Employees (400 rows)
        val colNamesSheet1 = listOf("الرقم الوظيفي", "الاسم الكامل", "القسم", "المسمى الوظيفي", "رقم الهوية", "الهاتف", "تاريخ التعيين")
        val ws1 = WorksheetEntity(
            workbookId = 0,
            sheetName = "الموظفون الرسميون",
            sheetIndex = 0,
            rowCount = 400L,
            columnCount = colNamesSheet1.size
        )

        val columns1 = colNamesSheet1.mapIndexed { idx, name ->
            ColumnEntity(worksheetId = 0, columnName = name, columnIndex = idx)
        }

        val rows1 = mutableListOf<RowEntity>()
        for (i in 1..400) {
            val f = firstNames[i % firstNames.size]
            val fa = fatherNames[(i * 3) % fatherNames.size]
            val g = grandNames[(i * 7) % grandNames.size]
            val sur = familyNames[(i * 11) % familyNames.size]
            val fullName = "$f $fa $g $sur"
            val empId = "EMP-${1000 + i}"
            val dept = departments[i % departments.size]
            val job = jobTitles[i % jobTitles.size]
            val natId = "10${90000000 + i * 17}"
            val phone = "+966 5${(50000000 + i * 13).toString().take(8)}"
            val hireDate = "202${(i % 5) + 1}-0${(i % 9) + 1}-15"

            val json = JSONObject().apply {
                put("0", empId)
                put("1", fullName)
                put("2", dept)
                put("3", job)
                put("4", natId)
                put("5", phone)
                put("6", hireDate)
            }.toString()

            val searchText = "$empId $fullName $dept $job $natId"
            rows1.add(RowEntity(worksheetId = 0, rowIndex = i.toLong(), rowDataJson = json, primarySearchText = searchText))
        }

        // Sheet 2: Contractors (200 rows)
        val colNamesSheet2 = listOf("رقم العقد", "الاسم الرباعي", "الجهة المشرفة", "المشروع", "رقم الهوية", "الحالة")
        val ws2 = WorksheetEntity(
            workbookId = 0,
            sheetName = "المتعاقدون والمستشارون",
            sheetIndex = 1,
            rowCount = 200L,
            columnCount = colNamesSheet2.size
        )
        val columns2 = colNamesSheet2.mapIndexed { idx, name ->
            ColumnEntity(worksheetId = 0, columnName = name, columnIndex = idx)
        }
        val rows2 = mutableListOf<RowEntity>()
        for (i in 1..200) {
            val f = firstNames[(i + 5) % firstNames.size]
            val fa = fatherNames[(i * 2 + 1) % fatherNames.size]
            val g = grandNames[(i * 4 + 2) % grandNames.size]
            val sur = familyNames[(i * 5 + 3) % familyNames.size]
            val fullName = "$f $fa $g $sur"
            val contractId = "CNT-${5000 + i}"
            val supervising = departments[i % departments.size]
            val project = "مشروع التحول الرقمي #${(i % 8) + 1}"
            val natId = "20${80000000 + i * 23}"
            val status = if (i % 5 == 0) "منتهي" else "نشط"

            val json = JSONObject().apply {
                put("0", contractId)
                put("1", fullName)
                put("2", supervising)
                put("3", project)
                put("4", natId)
                put("5", status)
            }.toString()

            rows2.add(RowEntity(worksheetId = 0, rowIndex = i.toLong(), rowDataJson = json, primarySearchText = "$contractId $fullName $project"))
        }

        return SampleWorkbookBundle(
            workbook = wb,
            worksheets = listOf(
                SampleWorksheetBundle(ws1, columns1, rows1),
                SampleWorksheetBundle(ws2, columns2, rows2)
            )
        )
    }

    private fun createAuditSourceWorkbook(): SampleWorkbookBundle {
        val wb = WorkbookEntity(
            name = "كشف تدقيق الرواتب والتأمين (الدفعة الجديدة)",
            fileName = "Payroll_Audit_Batch_2026.xlsx",
            fileSizeBytes = 240000L,
            totalSheets = 1,
            totalRows = 150L
        )

        val colNames = listOf("الرقم", "اسم المستفيد", "المبلغ المستحق", "البنك", "ملاحظات التدقيق")
        val ws = WorksheetEntity(
            workbookId = 0,
            sheetName = "كشف التدقيق الميداني",
            sheetIndex = 0,
            rowCount = 150L,
            columnCount = colNames.size
        )
        val columns = colNames.mapIndexed { idx, name ->
            ColumnEntity(worksheetId = 0, columnName = name, columnIndex = idx)
        }

        // Generate names that test different realistic matching cases:
        // 1. Exact matches (Full 4/4 or 5/5)
        // 2. Diacritics matches (مُحَمَّد vs محمد)
        // 3. Compound matches (عبد الله vs عبدالله)
        // 4. Quad match with different family (4/5)
        // 5. Triple match (3/4)
        // 6. Ambiguous matches
        // 7. Unmatched names
        val rows = mutableListOf<RowEntity>()
        for (i in 1..150) {
            val f = firstNames[i % firstNames.size]
            val fa = fatherNames[(i * 3) % fatherNames.size]
            val g = grandNames[(i * 7) % grandNames.size]
            val sur = familyNames[(i * 11) % familyNames.size]

            val nameVariation = when {
                i % 10 == 1 -> "مُحَمَّد $fa $g $sur" // Diacritics test
                i % 10 == 2 -> "عبد الله $fa $g $sur" // Compound space test
                i % 10 == 3 -> "$f $fa $g الهاشمي" // Partial 3/4 match test
                i % 10 == 4 -> "$f $fa $g" // Missing 4th part test (3/4)
                i % 10 == 5 -> "$f $fa $g $sur التميمي" // 4/5 match test
                i % 10 == 6 -> "زياد بركات فهمي الشنواني" // Completely unmatched test
                i % 10 == 7 -> "$f بن $fa بن $g $sur" // Prefix bin/ibn test
                i % 10 == 8 -> "$f $fa $g $sur" // Exact match
                else -> "$f $fa $g $sur" // Exact match
            }

            val amount = "${(4500 + (i * 125))} ر.س"
            val bank = listOf("مصرف الراجحي", "البنك الأهلي", "بنك الرياض", "مصرف الإنماء")[i % 4]
            val notes = "دفعة شهرية مستحقة"

            val json = JSONObject().apply {
                put("0", i.toString())
                put("1", nameVariation)
                put("2", amount)
                put("3", bank)
                put("4", notes)
            }.toString()

            rows.add(RowEntity(worksheetId = 0, rowIndex = i.toLong(), rowDataJson = json, primarySearchText = "$nameVariation $bank"))
        }

        return SampleWorkbookBundle(
            workbook = wb,
            worksheets = listOf(SampleWorksheetBundle(ws, columns, rows))
        )
    }
}

