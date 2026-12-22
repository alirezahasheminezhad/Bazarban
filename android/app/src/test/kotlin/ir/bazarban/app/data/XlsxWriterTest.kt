package ir.bazarban.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class XlsxWriterTest {
    @Test
    fun producesAValidZipWithWellFormedSheetXml() {
        val sheet = XlsxSheet(
            name = "نرخ‌ها",
            cols = listOf(XlsxCol("تاریخ"), XlsxCol("مقدار", format = XlsxFormat.DECIMAL)),
            rows = listOf(listOf("۱۴۰۵/۰۹/۳۰", 99758.25), listOf("۱۴۰۵/۰۹/۲۹", null)),
        )
        val bytes = buildXlsx(listOf(sheet))

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                entries[e.name] = zip.readBytes()
                e = zip.nextEntry
            }
        }
        assertTrue("sheet1.xml missing", entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue("workbook.xml missing", entries.containsKey("xl/workbook.xml"))

        // اگر XML درست نباشد (تگ بسته‌نشده، کاراکتر escape‌نشده و ...)، همین‌جا پارس شکست می‌خورد.
        val factory = DocumentBuilderFactory.newInstance()
        for (xml in entries.values) {
            factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        }
    }

    @Test
    fun truncatesAndDeduplicatesSheetNames() {
        val longName = "ی".repeat(40)
        val sheets = listOf(
            XlsxSheet(longName, listOf(XlsxCol("a")), emptyList()),
            XlsxSheet(longName, listOf(XlsxCol("a")), emptyList()),
        )
        val bytes = buildXlsx(sheets)
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) { names.add(e.name); e = zip.nextEntry }
        }
        assertTrue(names.contains("xl/worksheets/sheet1.xml"))
        assertTrue(names.contains("xl/worksheets/sheet2.xml"))
    }

    @Test
    fun csvEscapesQuotesAndKeepsBom() {
        val sheet = XlsxSheet("s", listOf(XlsxCol("نام")), listOf(listOf("a\"b")))
        val csv = buildCsv(sheet)
        assertEquals('\uFEFF', csv[0])
        assertTrue(csv.contains("\"a\"\"b\""))
    }
}
