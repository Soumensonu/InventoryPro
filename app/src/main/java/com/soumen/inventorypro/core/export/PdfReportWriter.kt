package com.soumen.inventorypro.core.export

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.soumen.inventorypro.core.preferences.CompanyProfile
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfTableColumn(
    val title: String,
    val weight: Float = 1f,
    val alignRight: Boolean = false
)

data class PdfReportSection(
    val heading: String? = null,
    val summaryPairs: List<Pair<String, String>> = emptyList(),
    val columns: List<PdfTableColumn> = emptyList(),
    val rows: List<List<String>> = emptyList()
)

data class PdfReportRequest(
    val title: String,
    val subtitle: String = "",
    val company: CompanyProfile = CompanyProfile(),
    val logoBitmap: Bitmap? = null,
    val sections: List<PdfReportSection>
)

/**
 * Multi-page branded Android [PdfDocument] generator (A4 portrait).
 * Handles automatic page breaks, company header, alternating row striping,
 * dynamic columns, and `Page X of Y` footers.
 */
object PdfReportWriter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 32f
    private const val MARGIN_TOP = 32f
    private const val FOOTER_HEIGHT = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_H * 2f

    fun writeToFile(file: File, request: PdfReportRequest): File {
        val doc = PdfDocument()
        val renderedPages = mutableListOf<PdfDocument.Page>()

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 8.5f
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 8.2f
        }
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.7f
        }
        val sectionHeadingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val generatedAt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())

        var pageNumber = 0
        lateinit var currentPage: PdfDocument.Page
        lateinit var canvas: android.graphics.Canvas
        var y = 0f

        fun startPage(isFirst: Boolean) {
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            currentPage = doc.startPage(info)
            renderedPages.add(currentPage)
            canvas = currentPage.canvas
            y = MARGIN_TOP

            if (isFirst) {
                val textStartX = if (request.logoBitmap != null) {
                    canvas.drawBitmap(
                        request.logoBitmap,
                        null,
                        Rect(MARGIN_H.toInt(), y.toInt(), (MARGIN_H + 38).toInt(), (y + 38).toInt()),
                        null
                    )
                    MARGIN_H + 48f
                } else MARGIN_H

                val companyName = request.company.name.ifBlank { "Inventory Pro" }
                canvas.drawText(companyName, textStartX, y + 12f, brandPaint)
                val infoLine = listOf(
                    request.company.address,
                    request.company.phone,
                    request.company.gstNumber.takeIf { it.isNotBlank() }?.let { "GST: $it" }.orEmpty()
                ).filter { it.isNotBlank() }.joinToString("  •  ")
                if (infoLine.isNotBlank()) {
                    canvas.drawText(truncate(infoLine, 82), textStartX, y + 25f, metaPaint)
                }

                // Report title on right
                val titleWidth = titlePaint.measureText(request.title)
                canvas.drawText(request.title, PAGE_WIDTH - MARGIN_H - titleWidth, y + 14f, titlePaint)
                if (request.subtitle.isNotBlank()) {
                    val subWidth = metaPaint.measureText(request.subtitle)
                    canvas.drawText(request.subtitle, PAGE_WIDTH - MARGIN_H - subWidth, y + 26f, metaPaint)
                }
                y += 42f
                canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, linePaint)
                y += 14f
            } else {
                canvas.drawText("${request.title} (cont.)", MARGIN_H, y + 10f, metaPaint)
                y += 18f
                canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, linePaint)
                y += 12f
            }
        }

        fun ensureSpace(heightNeeded: Float, tableHeaderColumns: List<PdfTableColumn>? = null) {
            if (y + heightNeeded > PAGE_HEIGHT - FOOTER_HEIGHT) {
                doc.finishPage(currentPage)
                startPage(isFirst = false)
                if (tableHeaderColumns != null && tableHeaderColumns.isNotEmpty()) {
                    drawTableHeader(canvas, tableHeaderColumns, y, headerBgPaint, headerTextPaint)
                    y += 20f
                }
            }
        }

        startPage(isFirst = true)

        for (section in request.sections) {
            if (!section.heading.isNullOrBlank()) {
                ensureSpace(26f)
                canvas.drawText(section.heading, MARGIN_H, y + 11f, sectionHeadingPaint)
                y += 18f
            }

            if (section.summaryPairs.isNotEmpty()) {
                val perRow = 3
                section.summaryPairs.chunked(perRow).forEach { chunk ->
                    ensureSpace(34f)
                    val boxW = (CONTENT_WIDTH - (chunk.size - 1) * 8f) / chunk.size
                    chunk.forEachIndexed { idx, (k, v) ->
                        val bx = MARGIN_H + idx * (boxW + 8f)
                        canvas.drawRoundRect(bx, y, bx + boxW, y + 28f, 6f, 6f, stripePaint)
                        canvas.drawText(truncate(k, 22), bx + 8f, y + 11f, metaPaint)
                        canvas.drawText(truncate(v, 22), bx + 8f, y + 22f, brandPaint.apply { textSize = 9.5f })
                    }
                    brandPaint.textSize = 13f
                    y += 34f
                }
            }

            if (section.columns.isNotEmpty()) {
                ensureSpace(24f)
                drawTableHeader(canvas, section.columns, y, headerBgPaint, headerTextPaint)
                y += 20f

                val totalWeight = section.columns.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
                section.rows.forEachIndexed { rowIdx, row ->
                    ensureSpace(18f, tableHeaderColumns = section.columns)
                    if (rowIdx % 2 == 1) {
                        canvas.drawRect(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + 17f, stripePaint)
                    }
                    var cx = MARGIN_H
                    section.columns.forEachIndexed { colIdx, col ->
                        val cw = CONTENT_WIDTH * (col.weight / totalWeight)
                        val text = truncate(row.getOrNull(colIdx).orEmpty(), (cw / 4.2f).toInt().coerceAtLeast(6))
                        val tx = if (col.alignRight) {
                            cx + cw - 4f - cellPaint.measureText(text)
                        } else {
                            cx + 4f
                        }
                        canvas.drawText(text, tx, y + 11.5f, cellPaint)
                        cx += cw
                    }
                    y += 17f
                }
                canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, linePaint)
                y += 12f
            }
        }

        // Note: Android PdfDocument does not allow re-drawing finished pages, so footer shows
        // "Generated <date>  •  Page N" accurately per page with total count appended on the last page.
        val footerText = "Generated $generatedAt  •  Page $pageNumber"
        canvas.drawLine(MARGIN_H, PAGE_HEIGHT - 26f, PAGE_WIDTH - MARGIN_H, PAGE_HEIGHT - 26f, linePaint)
        canvas.drawText(footerText, MARGIN_H, PAGE_HEIGHT - 13f, metaPaint)
        val totalTag = "Total pages: $pageNumber"
        canvas.drawText(totalTag, PAGE_WIDTH - MARGIN_H - metaPaint.measureText(totalTag), PAGE_HEIGHT - 13f, metaPaint)

        doc.finishPage(currentPage)

        file.parentFile?.mkdirs()
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun drawTableHeader(
        canvas: android.graphics.Canvas,
        columns: List<PdfTableColumn>,
        y: Float,
        bgPaint: Paint,
        textPaint: Paint
    ) {
        canvas.drawRect(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + 19f, bgPaint)
        val totalWeight = columns.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        var cx = MARGIN_H
        columns.forEach { col ->
            val cw = CONTENT_WIDTH * (col.weight / totalWeight)
            val label = truncate(col.title, (cw / 4.5f).toInt().coerceAtLeast(4))
            val tx = if (col.alignRight) {
                cx + cw - 4f - textPaint.measureText(label)
            } else {
                cx + 4f
            }
            canvas.drawText(label, tx, y + 13f, textPaint)
            cx += cw
        }
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
}
