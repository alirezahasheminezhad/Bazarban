package ir.bazarban.app.data

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * نویسنده‌ی .xlsx بدون کتابخانه‌ی سنگین: معادل Kotlin تابع xlsx()/sheetXml() در app/history-full.js.
 * عمداً به‌جای Apache POI نوشته شده: POI به java.awt/javax.xml.stream وابسته است که روی اندروید
 * کامل نیست و ممکن است فقط در زمان اجرای واقعی (نه در کامپایل/تست JVM) کرش کند — همان‌جور باگی که
 * Content-Type/Ktor را فقط با تست روی گوشی واقعی پیدا کردیم. این پیاده‌سازی فقط java.util.zip را
 * لازم دارد که بخشی از خود اندروید است، پس این خطر اصلاً وجود ندارد.
 */
enum class XlsxFormat { NONE, INT, DECIMAL, PERCENT }

data class XlsxCol(val header: String, val width: Int = 14, val format: XlsxFormat = XlsxFormat.NONE)
data class XlsxSheet(val name: String, val cols: List<XlsxCol>, val rows: List<List<Any?>>)

private fun xmlEscape(s: String): String = s
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    .replace(Regex("[\\u0000-\\u0008\\u000b\\u000c\\u000e-\\u001f]"), "")

private fun colLetter(n: Int): String {
    var i = n + 1
    var s = ""
    while (i > 0) {
        val m = (i - 1) % 26
        s = ('A' + m) + s
        i = (i - 1) / 26
    }
    return s
}

private fun XlsxFormat.styleIndex(): Int = when (this) {
    XlsxFormat.NONE -> 0
    XlsxFormat.INT -> 2
    XlsxFormat.DECIMAL -> 3
    XlsxFormat.PERCENT -> 4
}

private fun sheetXml(sh: XlsxSheet): String {
    val cols = sh.cols
    val sb = StringBuilder()
    sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
    sb.append("<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>")
    sb.append("<sheetFormatPr defaultRowHeight=\"18\"/>")
    sb.append("<cols>")
    cols.forEachIndexed { i, c -> sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"${c.width}\" customWidth=\"1\"/>") }
    sb.append("</cols><sheetData><row r=\"1\">")
    cols.forEachIndexed { i, c -> sb.append("<c r=\"${colLetter(i)}1\" s=\"1\" t=\"inlineStr\"><is><t>${xmlEscape(c.header)}</t></is></c>") }
    sb.append("</row>")
    sh.rows.forEachIndexed { ri, row ->
        sb.append("<row r=\"${ri + 2}\">")
        row.forEachIndexed { i, v ->
            if (v == null || v == "") return@forEachIndexed
            val ref = colLetter(i) + (ri + 2)
            if (v is Number) {
                sb.append("<c r=\"$ref\" s=\"${cols[i].format.styleIndex()}\"><v>${v}</v></c>")
            } else {
                sb.append("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEscape(v.toString())}</t></is></c>")
            }
        }
        sb.append("</row>")
    }
    sb.append("</sheetData><autoFilter ref=\"A1:${colLetter(cols.size - 1)}${maxOf(1, sh.rows.size + 1)}\"/></worksheet>")
    return sb.toString()
}

/** خروجی .xlsx با همان ساختار OOXML فایل وب؛ هر Sheet یک برگه، ستون اول چسبیده (freeze) و با autoFilter. */
fun buildXlsx(sheets: List<XlsxSheet>): ByteArray {
    val used = HashSet<String>()
    val names = sheets.map { s ->
        var n = s.name.replace(Regex("[\\[\\]:*?/\\\\]"), " ").take(31).ifBlank { "Sheet" }
        var k = n
        var i = 2
        while (!used.add(k)) { k = n.take(28) + " " + i++; }
        k
    }
    val ns = "http://schemas.openxmlformats.org/"
    val header = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    val files = mutableListOf<Pair<String, String>>()
    files += "[Content_Types].xml" to header + "<Types xmlns=\"${ns}package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
        "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
        sheets.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } +
        "</Types>"
    files += "_rels/.rels" to header + "<Relationships xmlns=\"${ns}package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"${ns}officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"
    files += "xl/workbook.xml" to header + "<workbook xmlns=\"${ns}spreadsheetml/2006/main\" xmlns:r=\"${ns}officeDocument/2006/relationships\"><sheets>" +
        names.mapIndexed { i, n -> "<sheet name=\"${xmlEscape(n)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") +
        "</sheets></workbook>"
    files += "xl/_rels/workbook.xml.rels" to header + "<Relationships xmlns=\"${ns}package/2006/relationships\">" +
        sheets.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"${ns}officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } +
        "<Relationship Id=\"rId${sheets.size + 1}\" Type=\"${ns}officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>"
    files += "xl/styles.xml" to header + "<styleSheet xmlns=\"${ns}spreadsheetml/2006/main\">" +
        "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Tahoma\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Tahoma\"/></font></fonts>" +
        "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0B6B4F\"/></patternFill></fill></fills>" +
        "<borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs>" +
        "<cellXfs count=\"5\"><xf/><xf fontId=\"1\" fillId=\"2\" applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>" +
        "<xf numFmtId=\"3\" applyNumberFormat=\"1\"/><xf numFmtId=\"4\" applyNumberFormat=\"1\"/><xf numFmtId=\"10\" applyNumberFormat=\"1\"/></cellXfs>" +
        "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>"
    sheets.forEachIndexed { i, s -> files += "xl/worksheets/sheet${i + 1}.xml" to sheetXml(s) }

    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        files.forEach { (name, xml) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(xml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

/** خروجی CSV ساده برای وقتی اکسل لازم نیست؛ BOM برای باز شدن درست فارسی در اکسل. */
fun buildCsv(sheet: XlsxSheet): String {
    val sb = StringBuilder("\uFEFF")
    fun esc(v: Any?) = "\"" + (v?.toString() ?: "").replace("\"", "\"\"") + "\""
    sb.append(sheet.cols.joinToString(",") { esc(it.header) }).append("\r\n")
    sheet.rows.forEach { row -> sb.append(row.joinToString(",") { esc(it) }).append("\r\n") }
    return sb.toString()
}
