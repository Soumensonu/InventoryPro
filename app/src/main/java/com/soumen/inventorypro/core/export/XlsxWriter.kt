package com.soumen.inventorypro.core.export

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed class XlsxCell {
    data class Text(val value: String) : XlsxCell()
    data class Number(val value: Double) : XlsxCell()
}

data class XlsxSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<List<XlsxCell>>
)

/**
 * Pure-Kotlin minimal OOXML (.xlsx) writer.
 * Produces real ZIP-packaged SpreadsheetML files that open natively in Microsoft Excel,
 * LibreOffice Calc, Google Sheets, and WPS Office without corruption warnings.
 */
object XlsxWriter {

    fun writeToFile(file: File, sheets: List<XlsxSheet>): File {
        val bytes = buildWorkbookBytes(sheets)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { it.write(bytes) }
        return file
    }

    fun buildWorkbookBytes(sheets: List<XlsxSheet>): ByteArray {
        val validSheets = sheets.ifEmpty {
            listOf(XlsxSheet("Sheet1", listOf("No Data"), emptyList()))
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            addEntry(zip, "[Content_Types].xml", contentTypesXml(validSheets.size))
            addEntry(zip, "_rels/.rels", rootRelsXml())
            addEntry(zip, "xl/workbook.xml", workbookXml(validSheets))
            addEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(validSheets.size))
            addEntry(zip, "xl/styles.xml", stylesXml())

            validSheets.forEachIndexed { index, sheet ->
                addEntry(zip, "xl/worksheets/sheet${index + 1}.xml", sheetXml(sheet))
            }
        }
        return out.toByteArray()
    }

    private fun addEntry(zip: ZipOutputStream, name: String, xml: String) {
        val entry = ZipEntry(name)
        zip.putNextEntry(entry)
        zip.write(xml.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun contentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun rootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun workbookXml(sheets: List<XlsxSheet>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { idx, sheet ->
            val safeName = escapeXml(sanitizeSheetName(sheet.name, idx + 1))
            append("""<sheet name="$safeName" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun stylesXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="2">""" +
            """<font><sz val="11"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>""" +
            """</fonts>""" +
            """<fills count="3">""" +
            """<fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FF0F766E"/></patternFill></fill>""" +
            """</fonts>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="2">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>""" +
            """</cellXfs>""" +
            """</styleSheet>"""

    private fun sheetXml(sheet: XlsxSheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("<sheetData>")

        // Header row (style index 1 = bold white on teal)
        append("""<row r="1">""")
        sheet.headers.forEachIndexed { colIdx, header ->
            val ref = "${columnLetter(colIdx)}1"
            append("""<c r="$ref" s="1" t="inlineStr"><is><t>${escapeXml(header)}</t></is></c>""")
        }
        append("</row>")

        // Data rows
        sheet.rows.forEachIndexed { rowIdx, row ->
            val excelRow = rowIdx + 2
            append("""<row r="$excelRow">""")
            row.forEachIndexed { colIdx, cell ->
                val ref = "${columnLetter(colIdx)}$excelRow"
                when (cell) {
                    is XlsxCell.Text -> {
                        append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(cell.value)}</t></is></c>""")
                    }
                    is XlsxCell.Number -> {
                        val safe = if (cell.value.isFinite()) cell.value else 0.0
                        append("""<c r="$ref"><v>$safe</v></c>""")
                    }
                }
            }
            append("</row>")
        }

        append("</sheetData></worksheet>")
    }

    private fun columnLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun sanitizeSheetName(raw: String, fallbackIndex: Int): String {
        val cleaned = raw.replace(Regex("""[\\/*?:\[\]]"""), " ").trim().take(31)
        return cleaned.ifEmpty { "Sheet$fallbackIndex" }
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\n' || ch == '\r' || ch == '\t') append(ch)
            }
        }
    }
}
