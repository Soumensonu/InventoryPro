package com.soumen.inventorypro.core.ai

import com.soumen.inventorypro.core.model.WorkspaceMode
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Lightweight Gemini REST API client using HttpURLConnection + kotlinx.serialization.
 * API keys are transmitted strictly in the `x-goog-api-key` header (never in URLs).
 */
class GeminiAiService(
    private val model: String = DEFAULT_MODEL
) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun testApiKey(
        apiKey: String,
        modelOverride: String = model
    ): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a Gemini API key first."))
        val activeModel = normalizeModelId(modelOverride)
        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", "Reply with exactly: OK") }
                    }
                }
            }
        }
        runCatching {
            val raw = postGenerateContent(key, body.toString(), activeModel)
            when (val parsed = parseResponse(raw)) {
                is GeminiParsedResponse.Error -> throw IllegalStateException(parsed.message)
                is GeminiParsedResponse.Text -> "Connected ($activeModel)"
                is GeminiParsedResponse.FunctionCall -> "Connected ($activeModel)"
            }
        }
    }

    suspend fun listModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a Gemini API key first."))
        }
        runCatching {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-goog-api-key", key)
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
                if (code !in 200..299) {
                    val errMsg = extractApiErrorMessage(text) ?: "HTTP $code from Gemini Models API"
                    throw IllegalStateException(errMsg)
                }
                parseAvailableModels(text)
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun sendPrompt(
        apiKey: String,
        userMessage: String,
        mode: WorkspaceMode,
        storeName: String,
        history: List<Pair<String, String>> = emptyList(),
        modelOverride: String = model
    ): GeminiParsedResponse = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return@withContext GeminiParsedResponse.Error("Gemini API key not configured. Add it in Settings → AI Configuration.")
        }

        val requestBody = buildJsonObject {
            putJsonObject("system_instruction") {
                putJsonArray("parts") {
                    addJsonObject { put("text", buildSystemPrompt(mode, storeName)) }
                }
            }
            putJsonArray("contents") {
                history.takeLast(8).forEach { (role, text) ->
                    addJsonObject {
                        put("role", role)
                        putJsonArray("parts") {
                            addJsonObject { put("text", text) }
                        }
                    }
                }
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", userMessage) }
                    }
                }
            }
            putJsonArray("tools") {
                addJsonObject {
                    put("function_declarations", buildFunctionDeclarations())
                }
            }
        }

        runCatching {
            val raw = postGenerateContent(key, requestBody.toString(), modelOverride)
            parseResponse(raw)
        }.getOrElse { err ->
            GeminiParsedResponse.Error(err.message ?: "Failed to reach Gemini API.")
        }
    }

    suspend fun summarizeToolResult(
        apiKey: String,
        originalUserMessage: String,
        toolName: String,
        toolResultJson: String,
        mode: WorkspaceMode,
        storeName: String,
        modelOverride: String = model
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext toolResultJson

        val requestBody = buildJsonObject {
            putJsonObject("system_instruction") {
                putJsonArray("parts") {
                    addJsonObject {
                        put(
                            "text",
                            "You are Inventory Pro AI assistant for \"$storeName\" (${mode.name} mode). " +
                                "Summarize the tool result clearly, concisely, and accurately using exact decimals and INR (₹) values. " +
                                "Do not invent items or numbers."
                        )
                    }
                }
            }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", originalUserMessage) }
                    }
                }
                addJsonObject {
                    put("role", "model")
                    putJsonArray("parts") {
                        addJsonObject {
                            putJsonObject("functionCall") {
                                put("name", toolName)
                                putJsonObject("args") {}
                            }
                        }
                    }
                }
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject {
                            putJsonObject("functionResponse") {
                                put("name", toolName)
                                putJsonObject("response") {
                                    put("result", toolResultJson)
                                }
                            }
                        }
                    }
                }
            }
        }

        runCatching {
            val raw = postGenerateContent(key, requestBody.toString(), modelOverride)
            when (val parsed = parseResponse(raw)) {
                is GeminiParsedResponse.Text -> parsed.message
                else -> toolResultJson
            }
        }.getOrElse { toolResultJson }
    }

    suspend fun generateMultimodalJson(
        apiKey: String,
        prompt: String,
        mimeType: String,
        base64Data: String,
        modelOverride: String = model
    ): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key not configured."))
        }

        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", prompt) }
                        addJsonObject {
                            putJsonObject("inline_data") {
                                put("mime_type", mimeType)
                                put("data", base64Data)
                            }
                        }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
            }
        }

        runCatching {
            val raw = postGenerateContent(key, body.toString(), modelOverride)
            when (val parsed = parseResponse(raw)) {
                is GeminiParsedResponse.Text -> parsed.message
                is GeminiParsedResponse.Error -> throw IllegalStateException(parsed.message)
                is GeminiParsedResponse.FunctionCall -> parsed.call.argsJson
            }
        }
    }

    private fun postGenerateContent(
        apiKey: String,
        jsonBody: String,
        modelOverride: String = model
    ): String {
        val activeModel = normalizeModelId(modelOverride)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$activeModel:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                val errMsg = extractApiErrorMessage(text) ?: "HTTP $code from Gemini API"
                throw IllegalStateException(errMsg)
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun extractApiErrorMessage(raw: String): String? = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    private fun buildSystemPrompt(mode: WorkspaceMode, storeName: String): String = """
        You are the Inventory Pro assistant for the store "$storeName" currently in ${mode.name} mode.
        - In COMMERCIAL mode: support sales, POS, GST, parties/customers, credit limit (Udhari), prices, and profit.
        - In CONSUMPTION mode: focus on internal store/kitchen/site usage (Guest Meal, Staff Meal, Wastage, Daily Use), restock, expiry, and closing audits.
        - Always call the provided read-only functions for inventory lookups.
        - For ANY stock deduction, stock-in, order creation, usage entry, or price update, call the appropriate write function so the app can show a Human-in-the-Loop confirmation card. Never claim a write has already been saved.
        - Preserve exact decimal quantities (e.g., 2.5 kg, 0.125 L) and INR currency (₹).
    """.trimIndent()

    private fun buildFunctionDeclarations(): JsonArray = buildJsonArray {
        add(toolDecl(AiToolNames.GET_LOW_STOCK_ITEMS, "List items at or below minimum stock level."))
        add(
            toolDecl(
                AiToolNames.GET_EXPIRING_BATCHES,
                "List active item batches expiring within the specified number of days.",
                mapOf("days" to prop("integer", "Lookahead window in days, default 30"))
            )
        )
        add(toolDecl(AiToolNames.GET_STOCK_SUMMARY, "Get total SKU count, low stock count, valuation, and today's movement count."))
        add(
            toolDecl(
                AiToolNames.GET_SLOW_MOVING_ITEMS,
                "Find items with no outbound movement in the given number of days.",
                mapOf("days" to prop("integer", "Inactivity window in days, default 30"))
            )
        )
        add(toolDecl(AiToolNames.GET_PENDING_ORDERS, "List pending or partially delivered purchase orders."))
        add(
            toolDecl(
                AiToolNames.SEARCH_INVENTORY,
                "Search items by name, SKU, barcode, or category.",
                mapOf("query" to prop("string", "Search query text")),
                required = listOf("query")
            )
        )
        add(
            toolDecl(
                AiToolNames.CREATE_OUTBOUND_ORDER,
                "Prepare a commercial sales/outbound bill preview for user confirmation.",
                mapOf(
                    "partyName" to prop("string", "Customer or party name"),
                    "paymentMode" to prop("string", "CASH, UPI_QR, or CREDIT_UDHARI"),
                    "note" to prop("string", "Optional note"),
                    "items" to itemsArrayProp()
                ),
                required = listOf("items")
            )
        )
        add(
            toolDecl(
                AiToolNames.RECORD_STOCK_IN,
                "Prepare a stock-in / purchase receipt preview for user confirmation.",
                mapOf(
                    "supplierName" to prop("string", "Supplier name"),
                    "note" to prop("string", "Optional reference or note"),
                    "items" to itemsArrayProp()
                ),
                required = listOf("items")
            )
        )
        add(
            toolDecl(
                AiToolNames.RECORD_USAGE,
                "Prepare an internal consumption or wastage usage preview for user confirmation.",
                mapOf(
                    "purpose" to prop("string", "Usage purpose e.g. Guest Meal, Staff Meal, Wastage, Daily Use"),
                    "note" to prop("string", "Optional note"),
                    "items" to itemsArrayProp()
                ),
                required = listOf("purpose", "items")
            )
        )
        add(
            toolDecl(
                AiToolNames.CREATE_PURCHASE_ORDER,
                "Prepare a pending purchase order preview for user confirmation.",
                mapOf(
                    "supplierName" to prop("string", "Supplier name"),
                    "note" to prop("string", "Optional note"),
                    "items" to itemsArrayProp()
                ),
                required = listOf("items")
            )
        )
        add(
            toolDecl(
                AiToolNames.UPDATE_ITEM_PRICE,
                "Prepare an item retail/cost price update preview for user confirmation.",
                mapOf(
                    "itemName" to prop("string", "Item name"),
                    "newPrice" to prop("string", "New retail price in INR (e.g. 120.50)"),
                    "newCost" to prop("string", "Optional new average cost in INR")
                ),
                required = listOf("itemName")
            )
        )
    }

    private fun toolDecl(
        name: String,
        description: String,
        properties: Map<String, JsonObject> = emptyMap(),
        required: List<String> = emptyList()
    ): JsonObject = buildJsonObject {
        put("name", name)
        put("description", description)
        if (properties.isNotEmpty()) {
            putJsonObject("parameters") {
                put("type", "OBJECT")
                putJsonObject("properties") {
                    properties.forEach { (k, v) -> put(k, v) }
                }
                if (required.isNotEmpty()) {
                    putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
                }
            }
        }
    }

    private fun prop(type: String, description: String): JsonObject = buildJsonObject {
        put("type", type.uppercase())
        put("description", description)
    }

    private fun itemsArrayProp(): JsonObject = buildJsonObject {
        put("type", "ARRAY")
        put("description", "Line items with name, decimal qty, unit, and optional unitPrice/batchCode/expiryDate")
        putJsonObject("items") {
            put("type", "OBJECT")
            putJsonObject("properties") {
                put("name", prop("string", "Item name"))
                put("qty", prop("string", "Decimal quantity e.g. 2.5"))
                put("unit", prop("string", "Unit name e.g. kg, pcs, carton"))
                put("unitPrice", prop("string", "Optional unit price/cost in INR"))
                put("batchCode", prop("string", "Optional batch code"))
                put("expiryDate", prop("string", "Optional expiry date YYYY-MM-DD"))
            }
            putJsonArray("required") {
                add(JsonPrimitive("name"))
                add(JsonPrimitive("qty"))
            }
        }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

        val RECOMMENDED_MODELS: List<String> = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash"
        )

        private val parserJson = Json { ignoreUnknownKeys = true }

        /**
         * Normalizes user-entered or API-returned model IDs (strips optional "models/" prefix).
         */
        fun normalizeModelId(raw: String?): String =
            raw?.trim()
                ?.removePrefix("models/")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: DEFAULT_MODEL

        /**
         * Pure parser for `GET /v1beta/models` response.
         * Keeps only models supporting `generateContent`, strips `models/`, and orders recommended models first.
         */
        fun parseAvailableModels(rawJson: String): List<String> = runCatching {
            val root = parserJson.parseToJsonElement(rawJson).jsonObject
            val modelsArray = root["models"]?.jsonArray ?: return emptyList()
            val found = linkedSetOf<String>()
            for (el in modelsArray) {
                val obj = el as? JsonObject ?: continue
                val methods = obj["supportedGenerationMethods"]?.jsonArray
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()
                if ("generateContent" !in methods) continue
                val rawName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val normalized = rawName.trim().removePrefix("models/").trim()
                if (normalized.isNotEmpty()) {
                    found.add(normalized)
                }
            }
            val prioritized = mutableListOf<String>()
            RECOMMENDED_MODELS.forEach { rec ->
                if (rec in found) prioritized.add(rec)
            }
            found.sorted().forEach { id ->
                if (id !in prioritized) prioritized.add(id)
            }
            prioritized
        }.getOrDefault(emptyList())

        /**
         * Pure parser turning a raw Gemini REST JSON response into a typed [GeminiParsedResponse].
         * Safe against malformed JSON, missing candidates, or partial tool arguments.
         */
        fun parseResponse(rawJson: String): GeminiParsedResponse {
            return runCatching {
                val root = parserJson.parseToJsonElement(rawJson).jsonObject
                root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull?.let {
                    return GeminiParsedResponse.Error(it)
                }
                val candidates = root["candidates"]?.jsonArray
                val parts = candidates?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray
                    ?: return GeminiParsedResponse.Error("Empty response from Gemini.")

                val textChunks = mutableListOf<String>()
                for (part in parts) {
                    val obj = part.jsonObject
                    obj["text"]?.jsonPrimitive?.contentOrNull?.let {
                        if (it.isNotBlank()) textChunks.add(it.trim())
                    }
                    val fnObj = obj["functionCall"]?.jsonObject
                    if (fnObj != null) {
                        val name = fnObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val argsObj = fnObj["args"]?.jsonObject ?: JsonObject(emptyMap())
                        val simpleArgs = mutableMapOf<String, String>()
                        val parsedItems = mutableListOf<AiToolItemArg>()
                        argsObj.forEach { (k, v) ->
                            if (k == "items" && v is JsonArray) {
                                v.forEach { el ->
                                    val itemObj = el as? JsonObject ?: return@forEach
                                    parsedItems.add(
                                        AiToolItemArg(
                                            name = itemObj.str("name"),
                                            qtyText = itemObj.str("qty", "1"),
                                            unit = itemObj.str("unit"),
                                            unitPriceText = itemObj.str("unitPrice"),
                                            batchCode = itemObj.str("batchCode"),
                                            expiryDate = itemObj.str("expiryDate")
                                        )
                                    )
                                }
                            } else {
                                simpleArgs[k] = elementToString(v)
                            }
                        }
                        if (name.isNotBlank()) {
                            return GeminiParsedResponse.FunctionCall(
                                call = ParsedToolCall(
                                    name = name,
                                    argsJson = argsObj.toString(),
                                    argsMap = simpleArgs,
                                    items = parsedItems
                                ),
                                accompanyingText = textChunks.joinToString("\n")
                            )
                        }
                    }
                }
                if (textChunks.isNotEmpty()) {
                    GeminiParsedResponse.Text(textChunks.joinToString("\n"))
                } else {
                    GeminiParsedResponse.Error("Gemini returned no text or tool action.")
                }
            }.getOrElse { err ->
                GeminiParsedResponse.Error("Could not parse Gemini response: ${err.message}")
            }
        }

        private fun JsonObject.str(key: String, fallback: String = ""): String =
            this[key]?.let { elementToString(it) }?.ifBlank { fallback } ?: fallback

        private fun elementToString(el: JsonElement): String = when (el) {
            is JsonPrimitive -> el.contentOrNull.orEmpty()
            else -> el.toString()
        }
    }
}
