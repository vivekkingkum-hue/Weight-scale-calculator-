package com.example.export

import android.content.Context
import com.example.data.local.CalcTapeEntity
import com.example.data.local.WeightEntryEntity
import com.example.data.model.WeightFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates real Microsoft Excel (.xlsx OpenXML) spreadsheets with live =SUM() formulas
 * plus lightweight CSV exports — zero heavy third-party spreadsheet dependencies.
 */
object ExcelExportEngine {
    suspend fun exportXlsx(
        context: Context,
        businessName: String,
        rangeLabel: String,
        entries: List<WeightEntryEntity>,
        calcTape: List<CalcTapeEntity>
    ): File = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(exportDir, "WeightScaleCalc_${stamp}.xlsx")

        val sheetXml = buildSheetXml(businessName, rangeLabel, entries, calcTape)

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.writeText("[Content_Types].xml", contentTypesXml())
            zip.writeText("_rels/.rels", rootRelsXml())
            zip.writeText("xl/workbook.xml", workbookXml())
            zip.writeText("xl/_rels/workbook.xml.rels", workbookRelsXml())
            zip.writeText("xl/styles.xml", stylesXml())
            zip.writeText("xl/worksheets/sheet1.xml", sheetXml)
        }
        file
    }

    suspend fun exportCsv(
        context: Context,
        businessName: String,
        rangeLabel: String,
        entries: List<WeightEntryEntity>
    ): File = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(exportDir, "WeightScaleCalc_${stamp}.csv")

        val sorted = entries.sortedBy { it.timestamp }
        val sb = StringBuilder()
        sb.appendLine(csvEscape(businessName))
        sb.appendLine("Period,${csvEscape(rangeLabel)},Generated,${csvEscape(WeightFormat.displayDateTime(System.currentTimeMillis()))}")
        sb.appendLine()
        sb.appendLine("Sr No,Date,Time,Original Value,Unit,Gross (kg),Tare (kg),Net (kg),Source,Note,Photo File")

        sorted.forEachIndexed { index, e ->
            val photoName = e.photoPath?.let { File(it).name } ?: ""
            sb.appendLine(
                listOf(
                    (index + 1).toString(),
                    csvEscape(e.dateKey),
                    csvEscape(WeightFormat.displayTime(e.timestamp)),
                    WeightFormat.formatWeight(e.originalValue, e.decimalPlacesUsed),
                    csvEscape(e.originalUnit.lowercase(Locale.US)),
                    WeightFormat.formatWeight(e.weightKg, 3),
                    WeightFormat.formatWeight(e.tareKg, 3),
                    WeightFormat.formatWeight(e.netWeightKg, 3),
                    csvEscape(e.confidence),
                    csvEscape(e.note),
                    csvEscape(photoName)
                ).joinToString(",")
            )
        }

        val totalGross = sorted.sumOf { it.weightKg }
        val totalTare = sorted.sumOf { it.tareKg }
        val totalNet = sorted.sumOf { it.netWeightKg }
        sb.appendLine()
        sb.appendLine(",,,,TOTAL,${WeightFormat.formatWeight(totalGross, 3)},${WeightFormat.formatWeight(totalTare, 3)},${WeightFormat.formatWeight(totalNet, 3)},,,")

        file.writeText(sb.toString())
        file
    }

    private fun buildSheetXml(
        businessName: String,
        rangeLabel: String,
        entries: List<WeightEntryEntity>,
        calcTape: List<CalcTapeEntity>
    ): String {
        val sorted = entries.sortedBy { it.timestamp }
        val rows = StringBuilder()
        var rowNum = 1

        // Title Row
        rows.append(rowXml(rowNum++, listOf(inlineCell("A", rowNum - 1, businessName, style = 1))))
        rows.append(
            rowXml(
                rowNum++,
                listOf(
                    inlineCell("A", rowNum - 1, "Period: $rangeLabel"),
                    inlineCell("D", rowNum - 1, "Entries: ${sorted.size}"),
                    inlineCell("G", rowNum - 1, "Generated: ${WeightFormat.displayDateTime(System.currentTimeMillis())}")
                )
            )
        )
        rowNum++ // blank spacer row

        val headerRow = rowNum++
        val headers = listOf("Sr No", "Date", "Time", "Reading", "Unit", "Gross (kg)", "Tare (kg)", "Net (kg)", "Status", "Note")
        val cols = listOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J")
        rows.append(rowXml(headerRow, headers.mapIndexed { i, title -> inlineCell(cols[i], headerRow, title, style = 2) }))

        val dataStartRow = rowNum
        sorted.forEachIndexed { index, e ->
            val r = rowNum++
            rows.append(
                rowXml(
                    r,
                    listOf(
                        numCell("A", r, (index + 1).toDouble()),
                        inlineCell("B", r, e.dateKey),
                        inlineCell("C", r, WeightFormat.displayTime(e.timestamp)),
                        numCell("D", r, e.originalValue, style = 3),
                        inlineCell("E", r, e.originalUnit.lowercase(Locale.US)),
                        numCell("F", r, e.weightKg, style = 3),
                        numCell("G", r, e.tareKg, style = 3),
                        numCell("H", r, e.netWeightKg, style = 3),
                        inlineCell("I", r, e.confidence),
                        inlineCell("J", r, e.note)
                    )
                )
            )
        }
        val dataEndRow = (rowNum - 1).coerceAtLeast(dataStartRow)

        val totalRow = rowNum++
        if (sorted.isNotEmpty()) {
            rows.append(
                rowXml(
                    totalRow,
                    listOf(
                        inlineCell("E", totalRow, "TOTAL", style = 2),
                        formulaCell("F", totalRow, "SUM(F$dataStartRow:F$dataEndRow)", sorted.sumOf { it.weightKg }, style = 4),
                        formulaCell("G", totalRow, "SUM(G$dataStartRow:G$dataEndRow)", sorted.sumOf { it.tareKg }, style = 4),
                        formulaCell("H", totalRow, "SUM(H$dataStartRow:H$dataEndRow)", sorted.sumOf { it.netWeightKg }, style = 4)
                    )
                )
            )
        }

        if (calcTape.isNotEmpty()) {
            rowNum++
            val tapeTitleRow = rowNum++
            rows.append(rowXml(tapeTitleRow, listOf(inlineCell("A", tapeTitleRow, "Recent Calculations", style = 1))))
            val tapeHeaderRow = rowNum++
            rows.append(
                rowXml(
                    tapeHeaderRow,
                    listOf(
                        inlineCell("A", tapeHeaderRow, "Time", style = 2),
                        inlineCell("B", tapeHeaderRow, "Expression", style = 2),
                        inlineCell("F", tapeHeaderRow, "Result", style = 2),
                        inlineCell("H", tapeHeaderRow, "Source", style = 2)
                    )
                )
            )
            calcTape.take(15).forEach { tape ->
                val r = rowNum++
                rows.append(
                    rowXml(
                        r,
                        listOf(
                            inlineCell("A", r, WeightFormat.displayDateTime(tape.timestamp)),
                            inlineCell("B", r, tape.expression),
                            inlineCell("F", r, tape.result),
                            inlineCell("H", r, tape.sourceLabel)
                        )
                    )
                )
            }
        }

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <cols>
                <col min="1" max="1" width="9" customWidth="1"/>
                <col min="2" max="2" width="14" customWidth="1"/>
                <col min="3" max="3" width="12" customWidth="1"/>
                <col min="4" max="4" width="13" customWidth="1"/>
                <col min="5" max="5" width="9" customWidth="1"/>
                <col min="6" max="8" width="14" customWidth="1"/>
                <col min="9" max="9" width="12" customWidth="1"/>
                <col min="10" max="10" width="28" customWidth="1"/>
              </cols>
              <sheetData>
                $rows
              </sheetData>
            </worksheet>
        """.trimIndent()
    }

    private fun rowXml(rowNum: Int, cells: List<String>): String =
        "<row r=\"$rowNum\">${cells.joinToString("")}</row>"

    private fun inlineCell(col: String, row: Int, value: String, style: Int = 0): String =
        "<c r=\"$col$row\" t=\"inlineStr\" s=\"$style\"><is><t>${xmlEscape(value)}</t></is></c>"

    private fun numCell(col: String, row: Int, value: Double, style: Int = 0): String =
        "<c r=\"$col$row\" s=\"$style\"><v>${WeightFormat.formatCompact(value, 4)}</v></c>"

    private fun formulaCell(col: String, row: Int, formula: String, cached: Double, style: Int = 0): String =
        "<c r=\"$col$row\" s=\"$style\"><f>$formula</f><v>${WeightFormat.formatCompact(cached, 4)}</v></c>"

    private fun contentTypesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Default Extension="xml" ContentType="application/xml"/>
          <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
          <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
          <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
        </Types>
    """.trimIndent()

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun workbookXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
          <sheets>
            <sheet name="Weight Log" sheetId="1" r:id="rId1"/>
          </sheets>
        </workbook>
    """.trimIndent()

    private fun workbookRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
          <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
        </Relationships>
    """.trimIndent()

    private fun stylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
          <numFmts count="1">
            <numFmt numFmtId="164" formatCode="0.000"/>
          </numFmts>
          <fonts count="3">
            <font><sz val="11"/><name val="Calibri"/></font>
            <font><b/><sz val="14"/><color rgb="FF142129"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
          </fonts>
          <fills count="3">
            <fill><patternFill patternType="none"/></fill>
            <fill><patternFill patternType="gray125"/></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF18252D"/></patternFill></fill>
          </fills>
          <borders count="1">
            <border><left/><right/><top/><bottom/><diagonal/></border>
          </borders>
          <cellStyleXfs count="1">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
          </cellStyleXfs>
          <cellXfs count="5">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
            <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
            <xf numFmtId="0" fontId="2" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
            <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
            <xf numFmtId="164" fontId="2" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyNumberFormat="1"/>
          </cellXfs>
        </styleSheet>
    """.trimIndent()

    private fun ZipOutputStream.writeText(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun xmlEscape(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
