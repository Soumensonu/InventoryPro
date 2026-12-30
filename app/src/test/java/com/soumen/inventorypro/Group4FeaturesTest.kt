package com.soumen.inventorypro

import com.soumen.inventorypro.core.ai.AiToolNames
import com.soumen.inventorypro.core.ai.BillOcrParser
import com.soumen.inventorypro.core.ai.GeminiAiService
import com.soumen.inventorypro.core.ai.GeminiParsedResponse
import com.soumen.inventorypro.core.backup.BackupCrypto
import com.soumen.inventorypro.core.backup.BackupPayload
import com.soumen.inventorypro.core.backup.CsvBackupEngine
import com.soumen.inventorypro.core.backup.ItemDto
import com.soumen.inventorypro.core.backup.JsonBackupEngine
import com.soumen.inventorypro.core.backup.StoreDto
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.ota.OtaUpdateManager
import com.soumen.inventorypro.core.security.SecureSecretsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Group4FeaturesTest {

    @Test
    fun backupJsonAndAes256Gcm_roundTripPreservesExactScaledValues() {
        val original = BackupPayload(
            formatVersion = 2,
            exportedAtMillis = 1_700_000_000_000L,
            stores = listOf(StoreDto(id = 1L, name = "Main Store", mode = "COMMERCIAL")),
            items = listOf(
                ItemDto(
                    id = 10L,
                    storeId = 1L,
                    name = "Basmati Rice",
                    sku = "RICE-01",
                    cachedQtyScaled = 12_375L, // 12.375 kg
                    minQtyScaled = 5_000L,
                    avgCostPaise = 8_750L, // ₹87.50
                    retailPricePaise = 11_500L, // ₹115.00
                    gstPercentScaled = 500L // 5.00%
                )
            )
        )

        // Plain JSON round-trip
        val plain = JsonBackupEngine.encodePayload(original, password = null)
        assertFalse(BackupCrypto.isEncrypted(plain))
        val decodedPlain = JsonBackupEngine.decodePayload(plain)
        assertEquals(12_375L, decodedPlain.items.single().cachedQtyScaled)
        assertEquals(8_750L, decodedPlain.items.single().avgCostPaise)

        // Encrypted AES-256-GCM round-trip
        val encrypted = JsonBackupEngine.encodePayload(original, password = "Strong#Password99")
        assertTrue(BackupCrypto.isEncrypted(encrypted))
        assertFalse(encrypted.contains("Basmati Rice"))

        val decodedEnc = JsonBackupEngine.decodePayload(encrypted, password = "Strong#Password99")
        assertEquals("Basmati Rice", decodedEnc.items.single().name)
        assertEquals(12_375L, decodedEnc.items.single().cachedQtyScaled)
        assertEquals(11_500L, decodedEnc.items.single().retailPricePaise)

        // Wrong password must fail
        val wrongResult = runCatching {
            JsonBackupEngine.decodePayload(encrypted, password = "WrongPassword")
        }
        assertTrue(wrongResult.isFailure)
    }

    @Test
    fun backupCrypto_rejectsTamperedCiphertext() {
        val env = BackupCrypto.encrypt("""{"ok":true}""", "secret123")
        val flipped = env.dropLast(2) + (if (env.endsWith("AA")) "BB" else "AA")
        val result = runCatching { BackupCrypto.decrypt(flipped, "secret123") }
        assertTrue(result.isFailure)
    }

    @Test
    fun geminiParser_handlesReadWriteTextAndMalformedJson() {
        // Write tool call with decimal qty array
        val writeJson = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "functionCall": {
                      "name": "createOutboundOrder",
                      "args": {
                        "partyName": "Rahul Traders",
                        "paymentMode": "CREDIT_UDHARI",
                        "items": [
                          {"name": "Sugar", "qty": "2.5", "unit": "kg", "unitPrice": "48.00"}
                        ]
                      }
                    }
                  }]
                }
              }]
            }
        """.trimIndent()

        val writeParsed = GeminiAiService.parseResponse(writeJson)
        assertTrue(writeParsed is GeminiParsedResponse.FunctionCall)
        val call = (writeParsed as GeminiParsedResponse.FunctionCall).call
        assertEquals(AiToolNames.CREATE_OUTBOUND_ORDER, call.name)
        assertEquals("Rahul Traders", call.argsMap["partyName"])
        assertEquals("CREDIT_UDHARI", call.argsMap["paymentMode"])
        assertEquals(1, call.items.size)
        assertEquals("2.5", call.items.first().qtyText)
        assertEquals("kg", call.items.first().unit)

        // Read-only tool call
        val readJson = """
            {"candidates":[{"content":{"parts":[{"functionCall":{"name":"getExpiringBatches","args":{"days":7}}}]}}]}
        """.trimIndent()
        val readParsed = GeminiAiService.parseResponse(readJson) as GeminiParsedResponse.FunctionCall
        assertEquals(AiToolNames.GET_EXPIRING_BATCHES, readParsed.call.name)
        assertEquals("7", readParsed.call.argsMap["days"])

        // Plain text response
        val textJson = """{"candidates":[{"content":{"parts":[{"text":"You have 3 low stock items."}]}}]}"""
        val textParsed = GeminiAiService.parseResponse(textJson) as GeminiParsedResponse.Text
        assertEquals("You have 3 low stock items.", textParsed.message)

        // Malformed JSON safety
        val errParsed = GeminiAiService.parseResponse("{not valid json")
        assertTrue(errParsed is GeminiParsedResponse.Error)
    }

    @Test
    fun billOcrParser_stripsMarkdownAndDetectsDuplicateInvoices() {
        val raw = """
            ```json
            {
              "supplierName": "Metro Wholesale",
              "invoiceNumber": "INV-2026-042",
              "invoiceDate": "2026-12-20",
              "items": [
                {"name": "Cooking Oil", "qty": "5.5", "unit": "L", "unitPrice": "145.50", "batchCode": "B12", "expiryDate": "2027-06-01"}
              ]
            }
            ```
        """.trimIndent()
        val parsed = BillOcrParser.parseOcrJson(raw)
        assertEquals("Metro Wholesale", parsed.supplierName)
        assertEquals("INV-2026-042", parsed.invoiceNumber)
        assertEquals(1, parsed.items.size)
        assertEquals("5.5", parsed.items.first().qty)

        val existing = listOf(
            PurchaseOrderEntity(id = 1L, storeId = 1L, poNumber = "PO-101", supplierName = "Metro Wholesale", invoiceNumber = "inv-2026-042"),
            PurchaseOrderEntity(id = 2L, storeId = 1L, poNumber = "PO-102", supplierName = "Other Vendor", invoiceNumber = "INV-999")
        )
        assertNotNull(BillOcrParser.findDuplicateInvoice("INV-2026-042", "Metro Wholesale", existing))
        assertNull(BillOcrParser.findDuplicateInvoice("INV-2026-043", "Metro Wholesale", existing))
        assertNull(BillOcrParser.findDuplicateInvoice("", "Metro Wholesale", existing))
    }

    @Test
    fun csvParser_handlesQuotedCommas() {
        val cols = CsvBackupEngine.parseCsvLine("1,\"Rice, Basmati\",SKU-1,\"desc \"\"quoted\"\"\",Groceries,kg")
        assertEquals("1", cols[0])
        assertEquals("Rice, Basmati", cols[1])
        assertEquals("desc \"quoted\"", cols[3])
    }

    @Test
    fun otaSemverComparison_ordersVersionsAccurately() {
        assertTrue(OtaUpdateManager.compareSemver("v2.1.0", "2.0.0") > 0)
        assertTrue(OtaUpdateManager.compareSemver("v2.0.1", "2.0.0") > 0)
        assertTrue(OtaUpdateManager.compareSemver("v3.0.0", "2.9.9") > 0)
        assertEquals(0, OtaUpdateManager.compareSemver("v2.0.0", "2.0.0"))
        assertEquals(0, OtaUpdateManager.compareSemver("2.0", "2.0.0"))
        assertTrue(OtaUpdateManager.compareSemver("v2.0.10", "2.0.2") > 0)
        assertTrue(OtaUpdateManager.compareSemver("v1.9.5", "2.0.0") < 0)
        assertEquals(0, OtaUpdateManager.compareSemver("v2.0.0-beta1", "2.0.0"))
        assertEquals("Soumensonu/InventoryPro", SecureSecretsStore.DEFAULT_OTA_REPO)
    }

    @Test
    fun geminiModelHelpers_defaultAndFilterGenerateContentModels() {
        assertEquals("gemini-3.5-flash-lite", GeminiAiService.DEFAULT_MODEL)
        assertTrue("gemini-3.5-flash-lite" in GeminiAiService.RECOMMENDED_MODELS)
        assertTrue("gemini-3.8-flash" in GeminiAiService.RECOMMENDED_MODELS)

        assertEquals("gemini-3.5-flash-lite", GeminiAiService.normalizeModelId("models/gemini-3.5-flash-lite"))
        assertEquals("gemini-3.8-flash", GeminiAiService.normalizeModelId("  gemini-3.8-flash  "))
        assertEquals("gemini-3.5-flash-lite", GeminiAiService.normalizeModelId("   "))
        assertEquals("gemini-3.5-flash-lite", GeminiAiService.normalizeModelId(null))

        val modelsJson = """
            {
              "models": [
                {
                  "name": "models/text-embedding-004",
                  "supportedGenerationMethods": ["embedContent"]
                },
                {
                  "name": "models/gemini-3.8-flash",
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                },
                {
                  "name": "models/gemini-3.5-pro",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-3.5-flash-lite",
                  "supportedGenerationMethods": ["generateContent"]
                }
              ]
            }
        """.trimIndent()

        val parsed = GeminiAiService.parseAvailableModels(modelsJson)
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.5-pro"),
            parsed
        )
        assertTrue(GeminiAiService.parseAvailableModels("{broken").isEmpty())
    }
}
