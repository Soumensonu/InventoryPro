package com.soumen.inventorypro.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Base64
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Multimodal AI Invoice / Bill OCR parser using Gemini Vision REST API.
 * Supports gallery/camera images (zero-permission Photo Picker) and first page of PDFs via PdfRenderer.
 */
class BillOcrParser(
    private val aiService: GeminiAiService = GeminiAiService()
) {

    suspend fun extractFromUri(
        context: Context,
        apiKey: String,
        uri: Uri,
        model: String = GeminiAiService.DEFAULT_MODEL
    ): Result<OcrInvoicePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val (sendMime, bytes) = if (mimeType.equals("application/pdf", ignoreCase = true) ||
                uri.toString().endsWith(".pdf", ignoreCase = true)
            ) {
                "image/jpeg" to renderPdfFirstPageToJpeg(context, uri)
            } else {
                val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected file.")
                (mimeType.ifBlank { "image/jpeg" }) to raw
            }

            if (bytes.isEmpty()) error("Selected file is empty.")
            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

            val rawJson = aiService.generateMultimodalJson(
                apiKey = apiKey,
                prompt = OCR_PROMPT,
                mimeType = sendMime,
                base64Data = base64,
                modelOverride = model
            ).getOrThrow()

            parseOcrJson(rawJson)
        }
    }

    private fun renderPdfFirstPageToJpeg(context: Context, uri: Uri): ByteArray {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("Could not open PDF document.")
        return pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (renderer.pageCount <= 0) error("PDF has no pages.")
                renderer.openPage(0).use { page ->
                    val width = (page.width * 2).coerceIn(800, 2000)
                    val height = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * width).toInt().coerceIn(800, 2800)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    val out = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    bitmap.recycle()
                    out.toByteArray()
                }
            }
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        private val OCR_PROMPT = """
            Extract this supplier invoice/bill into strict JSON with this exact schema:
            {
              "supplierName": "string",
              "invoiceNumber": "string",
              "invoiceDate": "YYYY-MM-DD or empty",
              "items": [
                {
                  "name": "string",
                  "qty": "decimal string e.g. 2.5",
                  "unit": "string e.g. kg, pcs, box",
                  "unitPrice": "decimal INR string e.g. 120.50",
                  "batchCode": "string or empty",
                  "expiryDate": "YYYY-MM-DD or empty"
                }
              ]
            }
            Use empty string for missing fields. Return only valid JSON.
        """.trimIndent()

        /**
         * Pure parser that cleans optional markdown code fences and decodes [OcrInvoicePayload].
         */
        fun parseOcrJson(rawText: String): OcrInvoicePayload {
            val cleaned = rawText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            val slice = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
            return json.decodeFromString<OcrInvoicePayload>(slice)
        }

        /**
         * Detects duplicate invoices before confirming OCR import.
         * Matches normalized invoiceNumber; if both specify supplierName, checks similarity too.
         */
        fun findDuplicateInvoice(
            invoiceNumber: String,
            supplierName: String,
            existingOrders: List<PurchaseOrderEntity>
        ): PurchaseOrderEntity? {
            val normInv = invoiceNumber.trim().lowercase()
            if (normInv.isEmpty()) return null
            val normSup = supplierName.trim().lowercase()

            return existingOrders.firstOrNull { po ->
                val existingInv = po.invoiceNumber.trim().lowercase()
                if (existingInv.isEmpty() || existingInv != normInv) {
                    false
                } else if (normSup.isEmpty() || po.supplierName.isBlank()) {
                    true
                } else {
                    val exSup = po.supplierName.trim().lowercase()
                    exSup == normSup || exSup.contains(normSup) || normSup.contains(exSup)
                }
            }
        }
    }
}
