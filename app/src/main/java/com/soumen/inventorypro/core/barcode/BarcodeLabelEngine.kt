package com.soumen.inventorypro.core.barcode

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.model.formatRupees
import java.io.File
import java.io.FileOutputStream

/**
 * Deterministic barcode bar pattern & compact QR-style matrix generator
 * plus printable PDF label export using Android's native [PdfDocument].
 */
object BarcodeLabelEngine {

    /**
     * Produces a deterministic list of binary bars (true = dark bar, false = space)
     * with standard start/stop guard bars for crisp label rendering.
     */
    fun encodeBarcodeBars(payload: String): List<Boolean> {
        val clean = payload.trim().ifEmpty { "000000" }
        val bars = mutableListOf(true, false, true, false, true) // Start guard
        for (ch in clean) {
            var code = ch.code
            for (bit in 0 until 7) {
                bars.add((code and 1) == 1)
                code = code shr 1
            }
            bars.add(false) // Inter-character separator
        }
        bars.addAll(listOf(true, false, true, true, false, true)) // Stop guard
        return bars
    }

    /**
     * Produces a deterministic 21x21 square matrix with standard finder patterns in 3 corners
     * for clean visual QR label previews and printable PDF labels.
     */
    fun encodeMatrix(payload: String, size: Int = 21): Array<BooleanArray> {
        val matrix = Array(size) { BooleanArray(size) }

        fun drawFinder(top: Int, left: Int) {
            for (r in 0 until 7) {
                for (c in 0 until 7) {
                    val onBorder = r == 0 || r == 6 || c == 0 || c == 6
                    val inCore = r in 2..4 && c in 2..4
                    matrix[top + r][left + c] = onBorder || inCore
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        val bytes = payload.trim().ifEmpty { "INV-PRO" }.toByteArray(Charsets.UTF_8)
        var hash = 0x811c9dc5.toInt()
        var idx = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                val inTopLeft = r < 8 && c < 8
                val inTopRight = r < 8 && c >= size - 8
                val inBottomLeft = r >= size - 8 && c < 8
                if (inTopLeft || inTopRight || inBottomLeft) continue

                val b = bytes[idx % bytes.size].toInt() and 0xFF
                hash = (hash xor b) * 0x01000193
                matrix[r][c] = ((hash ushr (idx % 24)) and 1) == 1
                idx++
            }
        }
        return matrix
    }

    fun generateLabelPdf(
        context: Context,
        item: ItemEntity,
        includePrice: Boolean,
        copies: Int = 1
    ): File {
        val doc = PdfDocument()
        val labelWidth = 280
        val labelHeight = 160
        val codeText = item.barcode.ifBlank { item.sku.ifBlank { "SKU-${item.id}" } }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 9.5f
        }
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.LTGRAY
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        val bars = encodeBarcodeBars(codeText)
        val matrix = encodeMatrix(codeText)

        for (copyIndex in 1..copies.coerceIn(1, 12)) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(labelWidth, labelHeight, copyIndex).create())
            val canvas = page.canvas

            canvas.drawRoundRect(8f, 8f, labelWidth - 8f, labelHeight - 8f, 8f, 8f, borderPaint)
            canvas.drawText(item.name.take(26), 18f, 28f, titlePaint)
            val meta = buildString {
                append(codeText)
                if (includePrice && item.retailPricePaise > 0L) {
                    append("  •  MRP ${item.retailPricePaise.formatRupees()}")
                }
            }
            canvas.drawText(meta, 18f, 44f, bodyPaint)

            // Draw barcode bars
            val barAreaLeft = 18f
            val barAreaTop = 56f
            val barAreaWidth = 162f
            val barAreaHeight = 68f
            val barW = barAreaWidth / bars.size.coerceAtLeast(1)
            bars.forEachIndexed { i, filled ->
                if (filled) {
                    val x = barAreaLeft + i * barW
                    canvas.drawRect(x, barAreaTop, x + barW, barAreaTop + barAreaHeight, darkPaint)
                }
            }
            canvas.drawText(codeText, barAreaLeft + 26f, barAreaTop + barAreaHeight + 14f, bodyPaint)

            // Draw QR matrix on right
            val qrLeft = 194f
            val qrTop = 56f
            val qrSize = 68f
            val cell = qrSize / matrix.size
            for (r in matrix.indices) {
                for (c in matrix[r].indices) {
                    if (matrix[r][c]) {
                        canvas.drawRect(
                            qrLeft + c * cell,
                            qrTop + r * cell,
                            qrLeft + (c + 1) * cell,
                            qrTop + (r + 1) * cell,
                            darkPaint
                        )
                    }
                }
            }

            doc.finishPage(page)
        }

        val dir = File(context.cacheDir, "labels").apply { mkdirs() }
        val file = File(dir, "label_${item.id}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun shareLabelPdf(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Print / Share Barcode Label"))
    }
}
