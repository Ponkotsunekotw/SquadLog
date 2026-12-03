package com.squadlog.app

import java.io.OutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object XlsxExporter {
    private val EXCEL_EPOCH = LocalDate.of(1899, 12, 30)

    private fun toExcelSerial(date: LocalDate): Long {
        return ChronoUnit.DAYS.between(EXCEL_EPOCH, date)
    }

    private fun escapeXml(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun exportTxt(entries: List<LogEntry>, out: OutputStream) {
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        val sb = StringBuilder()
        for (e in entries.filter { it.included }) {
            val uDate = "%d.%d.%d".format(e.uploadDate.year, e.uploadDate.monthValue, e.uploadDate.dayOfMonth)
            val rDate = e.reportDate?.let { "%d/%d".format(it.monthValue, it.dayOfMonth) } ?: " "
            val cleanContent = e.content.replace("\n", " ").trim()
            sb.append(uDate).append(';')
                .append(e.uploadTime).append(';')
                .append(e.speaker).append(';')
                .append(rDate).append(';')
                .append(cleanContent).append('\n')
        }
        out.write(sb.toString().toByteArray(Charsets.UTF_8))
    }

    fun exportXlsx(entries: List<LogEntry>, out: OutputStream) {
        val included = entries.filter { it.included }
        ZipOutputStream(out).use { zip ->
            fun putEntry(name: String, xml: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            putEntry("[Content_Types].xml", CONTENT_TYPES_XML)
            putEntry("_rels/.rels", ROOT_RELS_XML)
            putEntry("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            putEntry("xl/workbook.xml", WORKBOOK_XML)
            putEntry("xl/styles.xml", STYLES_XML)
            putEntry("xl/worksheets/sheet1.xml", buildSheetXml(included))
        }
    }

    private fun buildSheetXml(entries: List<LogEntry>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        sb.append("""<col min="1" max="2" width="12" customWidth="1"/>""")
        sb.append("""<col min="3" max="3" width="10" customWidth="1"/>""")
        sb.append("""<col min="4" max="4" width="16" customWidth="1"/>""")
        sb.append("""<col min="5" max="6" width="12" customWidth="1"/>""")
        sb.append("""<col min="7" max="7" width="60" customWidth="1"/>""")
        sb.append("""<col min="8" max="9" width="12" customWidth="1"/>""")
        sb.append("</cols>")
        sb.append("<sheetData>")

        // Header Row 1
        sb.append("""<row r="1">""")
        val headers = listOf("上傳日期", "上傳日期", "上傳時間", "業務", "回報日期", "回報日期", "內容", "是否超時", "請假")
        headers.forEachIndexed { idx, title ->
            val col = ('A'.code + idx).toChar()
            sb.append("""<c r="${col}1" s="3" t="inlineStr"><is><t>${escapeXml(title)}</t></is></c>""")
        }
        sb.append("</row>")

        // Data Rows
        entries.forEachIndexed { i, e ->
            val r = i + 2
            val uSerial = toExcelSerial(e.uploadDate)
            val rSerial = e.reportDate?.let { toExcelSerial(it) }
            val cleanContent = escapeXml(e.content.replace("\n", " ").trim())
            val leaveFormula = escapeXml(
                """IF(OR(G$r=0,),"休",(IF(COUNTIF(G$r,"*請??支援*"),"呼叫支援",IF(COUNTIF(G$r,"*支援*"),"支援",IF(COUNTIF(G$r,"*下午請假*"),"下午請假",IF(OR(COUNTIF(G$r,"*上午請假*"),COUNTIF(G$r,"*早上請假*")),"上午請假",IF(COUNTIF(G$r,"*請??假*"),"請假",IF(COUNTIF(G$r,"*請假*"),"請假"," "))))))))"""
            )

            sb.append("""<row r="$r">""")
            sb.append("""<c r="A$r" s="1"><v>$uSerial</v></c>""")
            sb.append("""<c r="B$r" s="2"><f>A$r</f><v>$uSerial</v></c>""")
            sb.append("""<c r="C$r" t="inlineStr"><is><t>${escapeXml(e.uploadTime)}</t></is></c>""")
            sb.append("""<c r="D$r" t="inlineStr"><is><t>${escapeXml(e.speaker)}</t></is></c>""")
            if (rSerial != null && e.reportDate != null) {
                val diffDays = ChronoUnit.DAYS.between(e.reportDate, e.uploadDate)
                sb.append("""<c r="E$r" s="1"><v>$rSerial</v></c>""")
                sb.append("""<c r="F$r" s="2"><f>E$r</f><v>$rSerial</v></c>""")
                sb.append("""<c r="G$r" t="inlineStr"><is><t>$cleanContent</t></is></c>""")
                sb.append("""<c r="H$r"><f>A$r-E$r</f><v>$diffDays</v></c>""")
            } else {
                sb.append("""<c r="E$r" t="inlineStr"><is><t></t></is></c>""")
                sb.append("""<c r="F$r" t="inlineStr"><is><t></t></is></c>""")
                sb.append("""<c r="G$r" t="inlineStr"><is><t>$cleanContent</t></is></c>""")
                sb.append("""<c r="H$r" t="inlineStr"><is><t></t></is></c>""")
            }
            sb.append("""<c r="I$r"><f>$leaveFormula</f></c>""")
            sb.append("</row>")
        }

        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="output" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="2">
    <numFmt numFmtId="164" formatCode="yyyy/mm/dd"/>
    <numFmt numFmtId="165" formatCode="mm/dd"/>
  </numFmts>
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1">
    <border><left/><right/><top/><bottom/><diagonal/></border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="4">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
    <xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
}
