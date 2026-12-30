package com.soumen.inventorypro.feature.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.soumen.inventorypro.core.ai.AiActionPreviewLine
import com.soumen.inventorypro.core.ai.AiChatMessage
import com.soumen.inventorypro.core.ai.AiToolNames
import com.soumen.inventorypro.core.ai.GeminiAiService
import com.soumen.inventorypro.core.ai.GeminiParsedResponse
import com.soumen.inventorypro.core.ai.ParsedToolCall
import com.soumen.inventorypro.core.ai.PendingActionStatus
import com.soumen.inventorypro.core.ai.PendingWriteAction
import com.soumen.inventorypro.core.ai.PreviewBatchSlice
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.OutboundLineItemEntity
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.database.PurchaseOrderItemEntity
import com.soumen.inventorypro.core.database.StockInRequest
import com.soumen.inventorypro.core.database.StockOutRequest
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.security.SecureSecretsStore
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.util.FuzzySearch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class AiAssistantUiState(
    val messages: List<AiChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val hasApiKey: Boolean = false,
    val activeModel: String = GeminiAiService.DEFAULT_MODEL
)

class AiAssistantViewModel(
    private val appState: AppStateViewModel,
    private val secretsStore: SecureSecretsStore,
    private val aiService: GeminiAiService = GeminiAiService(),
    private val database: AppDatabase = appState.database,
    private val dao: InventoryDao = appState.dao,
    private val ledgerEngine: LedgerEngine = appState.ledgerEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AiAssistantUiState(
            messages = listOf(
                AiChatMessage(
                    id = "welcome",
                    isUser = false,
                    text = "Ask about low stock, expiring batches, pending orders, or draft a sale, usage log, or purchase order for confirmation."
                )
            ),
            hasApiKey = secretsStore.hasGeminiApiKey(),
            activeModel = secretsStore.getGeminiModel()
        )
    )
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    private val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    fun refreshKeyStatus() {
        _uiState.update {
            it.copy(
                hasApiKey = secretsStore.hasGeminiApiKey(),
                activeModel = secretsStore.getGeminiModel()
            )
        }
    }

    fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _uiState.value.isLoading) return

        val store = appState.activeStore.value ?: return
        val apiKey = secretsStore.getGeminiApiKey()
        val selectedModel = secretsStore.getGeminiModel()
        _uiState.update {
            it.copy(
                hasApiKey = apiKey.isNotBlank(),
                activeModel = selectedModel,
                isLoading = true,
                messages = it.messages + AiChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = true,
                    text = trimmed
                )
            )
        }

        if (apiKey.isBlank()) {
            appendAssistant("Add your Gemini API key in Settings or tap Key above to begin.")
            _uiState.update { it.copy(isLoading = false) }
            return
        }

        viewModelScope.launch {
            val history = _uiState.value.messages
                .dropLast(1)
                .filter { it.id != "welcome" && it.pendingAction == null }
                .takeLast(6)
                .map { (if (it.isUser) "user" else "model") to it.text }

            val parsed = aiService.sendPrompt(
                apiKey = apiKey,
                userMessage = trimmed,
                mode = store.mode,
                storeName = store.name,
                history = history,
                modelOverride = selectedModel
            )
            when (parsed) {
                is GeminiParsedResponse.Text -> appendAssistant(parsed.message)
                is GeminiParsedResponse.Error -> appendAssistant("Error: ${parsed.message}")
                is GeminiParsedResponse.FunctionCall -> handleToolCall(
                    apiKey, selectedModel, trimmed, store.id, store.name, store.mode, parsed.call, parsed.accompanyingText
                )
            }
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    private suspend fun handleToolCall(
        apiKey: String,
        selectedModel: String,
        userPrompt: String,
        storeId: Long,
        storeName: String,
        mode: WorkspaceMode,
        call: ParsedToolCall,
        accompanyingText: String
    ) {
        if (call.name in AiToolNames.READ_ONLY) {
            val resultJson = executeReadOnlyTool(storeId, mode, call)
            val summary = aiService.summarizeToolResult(
                apiKey = apiKey,
                originalUserMessage = userPrompt,
                toolName = call.name,
                toolResultJson = resultJson,
                mode = mode,
                storeName = storeName,
                modelOverride = selectedModel
            )
            appendAssistant(summary)
        } else if (call.name in AiToolNames.WRITE) {
            val preview = buildWritePreview(storeId, mode, call)
            val intro = accompanyingText.ifBlank {
                "Review this draft action below. Nothing is saved until you tap Confirm & Execute."
            }
            _uiState.update {
                it.copy(
                    messages = it.messages + AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = intro,
                        pendingAction = preview
                    )
                )
            }
        } else {
            appendAssistant("Unsupported action: ${call.name}")
        }
    }

    private suspend fun executeReadOnlyTool(storeId: Long, mode: WorkspaceMode, call: ParsedToolCall): String {
        val items = dao.getAllItemsForStore(storeId)
        val now = System.currentTimeMillis()
        return when (call.name) {
            AiToolNames.GET_LOW_STOCK_ITEMS -> {
                val low = items.filter { it.cachedQtyScaled <= it.minQtyScaled }
                buildJsonObject {
                    put("count", low.size)
                    put("items", buildJsonArray {
                        low.take(25).forEach { i ->
                            addJsonObject {
                                put("name", i.name)
                                put("qty", Precision.formatQtyWithUnit(i.cachedQtyScaled, i.baseUnit))
                                put("minQty", Precision.formatQtyWithUnit(i.minQtyScaled, i.baseUnit))
                            }
                        }
                    })
                }.toString()
            }
            AiToolNames.GET_EXPIRING_BATCHES -> {
                val days = call.argsMap["days"]?.toIntOrNull()?.coerceIn(1, 365) ?: 30
                val cutoff = now + days.toLong() * 86_400_000L
                val byId = items.associateBy { it.id }
                val exp = dao.getAllBatchesForStore(storeId).filter {
                    it.remainingQtyScaled > 0L && it.expiryDate != null && it.expiryDate <= cutoff
                }
                buildJsonObject {
                    put("days", days)
                    put("count", exp.size)
                    put("batches", buildJsonArray {
                        exp.take(25).forEach { b ->
                            val itm = byId[b.itemId]
                            addJsonObject {
                                put("item", itm?.name ?: "#${b.itemId}")
                                put("batch", b.batchCode)
                                put("qty", Precision.formatQtyWithUnit(b.remainingQtyScaled, itm?.baseUnit.orEmpty()))
                                put("expiry", b.expiryDate?.let { dateFmt.format(Date(it)) } ?: "")
                            }
                        }
                    })
                }.toString()
            }
            AiToolNames.GET_STOCK_SUMMARY -> {
                val totalVal = items.sumOf {
                    Precision.lineTotalPaise(it.cachedQtyScaled.coerceAtLeast(0L), it.avgCostPaise.coerceAtLeast(0L))
                }
                val pendingPo = dao.getAllPurchaseOrdersForStore(storeId).count {
                    it.status == OrderStatus.PENDING || it.status == OrderStatus.PARTIAL
                }
                val todayStart = now - (now % 86_400_000L)
                val todayMoves = dao.getAllLedgerForStore(storeId).count { it.timestamp >= todayStart }
                buildJsonObject {
                    put("totalSkus", items.size)
                    put("lowStock", items.count { it.cachedQtyScaled <= it.minQtyScaled })
                    put("pendingOrders", pendingPo)
                    put("todayMovements", todayMoves)
                    if (mode == WorkspaceMode.COMMERCIAL) put("valuation", totalVal.formatRupees())
                }.toString()
            }
            AiToolNames.GET_SLOW_MOVING_ITEMS -> {
                val days = call.argsMap["days"]?.toIntOrNull()?.coerceIn(1, 365) ?: 30
                val since = now - days.toLong() * 86_400_000L
                val moved = dao.getAllLedgerForStore(storeId)
                    .filter { it.timestamp >= since && it.creditQtyScaled > 0L }
                    .map { it.itemId }
                    .toSet()
                val slow = items.filter { it.id !in moved && it.cachedQtyScaled > 0L }
                buildJsonObject {
                    put("days", days)
                    put("count", slow.size)
                    put("items", buildJsonArray {
                        slow.take(25).forEach { i ->
                            addJsonObject {
                                put("name", i.name)
                                put("qty", Precision.formatQtyWithUnit(i.cachedQtyScaled, i.baseUnit))
                            }
                        }
                    })
                }.toString()
            }
            AiToolNames.GET_PENDING_ORDERS -> {
                val orders = dao.getAllPurchaseOrdersForStore(storeId).filter {
                    it.status == OrderStatus.PENDING || it.status == OrderStatus.PARTIAL
                }
                buildJsonObject {
                    put("count", orders.size)
                    put("orders", buildJsonArray {
                        orders.take(20).forEach { po ->
                            addJsonObject {
                                put("poNumber", po.poNumber)
                                put("supplier", po.supplierName)
                                put("status", po.status.name)
                                put("total", po.grandTotalPaise.formatRupees())
                            }
                        }
                    })
                }.toString()
            }
            AiToolNames.SEARCH_INVENTORY -> {
                val q = call.argsMap["query"].orEmpty()
                val matched = items.filter { FuzzySearch.matches(q, it.name, it.sku, it.barcode, it.category) }
                    .sortedBy { FuzzySearch.score(q, it.name, it.sku, it.barcode, it.category) }
                buildJsonObject {
                    put("query", q)
                    put("count", matched.size)
                    put("items", buildJsonArray {
                        matched.take(15).forEach { i ->
                            addJsonObject {
                                put("name", i.name)
                                put("sku", i.sku)
                                put("qty", Precision.formatQtyWithUnit(i.cachedQtyScaled, i.baseUnit))
                                put("avgCost", i.avgCostPaise.formatRupees())
                                if (mode == WorkspaceMode.COMMERCIAL) put("price", i.retailPricePaise.formatRupees())
                            }
                        }
                    })
                }.toString()
            }
            else -> "{}"
        }
    }

    private suspend fun buildWritePreview(storeId: Long, mode: WorkspaceMode, call: ParsedToolCall): PendingWriteAction {
        val items = dao.getAllItemsForStore(storeId)
        val isOutbound = call.name == AiToolNames.CREATE_OUTBOUND_ORDER || call.name == AiToolNames.RECORD_USAGE
        val lines = if (call.name == AiToolNames.UPDATE_ITEM_PRICE) {
            val rawName = call.argsMap["itemName"].orEmpty()
            val matched = findBestItem(items, rawName)
            listOf(
                AiActionPreviewLine(
                    rawName = rawName,
                    matchedItemId = matched?.id,
                    matchedItemName = matched?.name ?: "$rawName (Not Found)",
                    qtyScaled = Precision.QTY_SCALE,
                    unitName = matched?.baseUnit ?: "pcs",
                    unitPricePaise = Precision.parseRupeesToPaise(call.argsMap["newPrice"].orEmpty()) ?: matched?.retailPricePaise ?: 0L,
                    unitCostPaise = Precision.parseRupeesToPaise(call.argsMap["newCost"].orEmpty()) ?: matched?.avgCostPaise ?: 0L
                )
            )
        } else {
            call.items.map { arg ->
                val matched = findBestItem(items, arg.name)
                val qtyScaled = Precision.parseQtyToScaled(arg.qtyText) ?: Precision.QTY_SCALE
                val unitName = arg.unit.ifBlank { matched?.baseUnit ?: "pcs" }
                var factor = Precision.QTY_SCALE
                if (matched != null && !unitName.equals(matched.baseUnit, ignoreCase = true)) {
                    dao.getUnitConversionsForItem(matched.id)
                        .firstOrNull { it.unitName.equals(unitName, ignoreCase = true) }
                        ?.let { factor = it.factorToBaseScaled }
                }
                val baseQty = Precision.convertToBaseQtyScaled(qtyScaled, factor)
                val parsedMoney = Precision.parseRupeesToPaise(arg.unitPriceText)
                val pricePaise = if (call.name == AiToolNames.CREATE_OUTBOUND_ORDER) {
                    parsedMoney ?: matched?.retailPricePaise ?: 0L
                } else if (call.name == AiToolNames.RECORD_STOCK_IN || call.name == AiToolNames.CREATE_PURCHASE_ORDER) {
                    parsedMoney ?: matched?.avgCostPaise ?: 0L
                } else 0L
                val costPaise = if (call.name == AiToolNames.RECORD_STOCK_IN || call.name == AiToolNames.CREATE_PURCHASE_ORDER) {
                    parsedMoney ?: matched?.avgCostPaise ?: 0L
                } else matched?.avgCostPaise ?: 0L
                val slices = if (isOutbound && matched != null) previewBatches(matched, storeId, baseQty) else emptyList()
                AiActionPreviewLine(
                    rawName = arg.name,
                    matchedItemId = matched?.id,
                    matchedItemName = matched?.name ?: "${arg.name} [NEW]",
                    qtyScaled = qtyScaled,
                    unitName = unitName,
                    factorToBaseScaled = factor,
                    unitPricePaise = pricePaise,
                    unitCostPaise = costPaise,
                    gstPercentScaled = if (call.name == AiToolNames.CREATE_OUTBOUND_ORDER && mode == WorkspaceMode.COMMERCIAL) {
                        matched?.gstPercentScaled ?: 0L
                    } else 0L,
                    batchCode = arg.batchCode,
                    expiryEpochMillis = runCatching { isoFmt.parse(arg.expiryDate.trim())?.time }.getOrNull(),
                    batchBreakdown = slices
                )
            }
        }
        val pm = when (call.argsMap["paymentMode"]?.uppercase()) {
            "UPI_QR", "UPI" -> PaymentMode.UPI_QR
            "CREDIT_UDHARI", "CREDIT", "UDHARI" -> PaymentMode.CREDIT_UDHARI
            else -> if (call.name == AiToolNames.RECORD_USAGE) PaymentMode.INTERNAL_ISSUE else PaymentMode.CASH
        }
        val (title, target) = when (call.name) {
            AiToolNames.CREATE_OUTBOUND_ORDER -> "Confirm Sales / Outbound" to (call.argsMap["partyName"].orEmpty().ifBlank { "Walk-in" })
            AiToolNames.RECORD_STOCK_IN -> "Confirm Stock In" to (call.argsMap["supplierName"].orEmpty().ifBlank { "Supplier" })
            AiToolNames.RECORD_USAGE -> "Confirm Usage Entry" to (call.argsMap["purpose"].orEmpty().ifBlank { "Daily Use" })
            AiToolNames.CREATE_PURCHASE_ORDER -> "Confirm Purchase Order" to (call.argsMap["supplierName"].orEmpty().ifBlank { "Supplier" })
            AiToolNames.UPDATE_ITEM_PRICE -> "Confirm Price Update" to "Catalog"
            else -> "Confirm Action" to ""
        }
        return PendingWriteAction(UUID.randomUUID().toString(), call.name, title, target, pm, call.argsMap["note"].orEmpty(), lines)
    }

    private suspend fun previewBatches(item: ItemEntity, storeId: Long, needBaseQty: Long): List<PreviewBatchSlice> {
        val list = if (item.costingMethod == CostingMethod.FIFO) {
            dao.getAvailableBatchesFifo(item.id, storeId)
        } else {
            dao.getAvailableBatchesFefo(item.id, storeId)
        }
        var left = needBaseQty
        val out = mutableListOf<PreviewBatchSlice>()
        for (b in list) {
            if (left <= 0L) break
            val take = minOf(left, b.remainingQtyScaled)
            out.add(PreviewBatchSlice(b.batchCode, b.expiryDate?.let { dateFmt.format(Date(it)) } ?: "No expiry", take, b.unitCostPaise))
            left -= take
        }
        return out
    }

    fun updatePendingAction(messageId: String, updated: PendingWriteAction) {
        _uiState.update { st ->
            st.copy(messages = st.messages.map { if (it.id == messageId) it.copy(pendingAction = updated) else it })
        }
    }

    fun cancelPendingAction(messageId: String) {
        _uiState.update { st ->
            st.copy(
                messages = st.messages.map { m ->
                    val pa = m.pendingAction
                    if (m.id == messageId && pa != null) {
                        m.copy(pendingAction = pa.copy(status = PendingActionStatus.CANCELLED, resultMessage = "Cancelled"))
                    } else m
                }
            )
        }
    }

    fun executePendingAction(messageId: String) {
        val action = _uiState.value.messages.firstOrNull { it.id == messageId }?.pendingAction ?: return
        if (action.status != PendingActionStatus.PENDING) return
        val store = appState.activeStore.value ?: return

        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    when (action.toolName) {
                        AiToolNames.CREATE_OUTBOUND_ORDER, AiToolNames.RECORD_USAGE -> commitOutbound(store.id, action)
                        AiToolNames.RECORD_STOCK_IN -> commitStockIn(store.id, action)
                        AiToolNames.CREATE_PURCHASE_ORDER -> commitPo(store.id, action)
                        AiToolNames.UPDATE_ITEM_PRICE -> commitPriceUpdate(action)
                        else -> error("Unsupported action.")
                    }
                }
            }.onSuccess { msg ->
                appState.showMessage(msg)
                _uiState.update { st ->
                    st.copy(
                        messages = st.messages.map { m ->
                            val pa = m.pendingAction
                            if (m.id == messageId && pa != null) {
                                m.copy(pendingAction = pa.copy(status = PendingActionStatus.EXECUTED, resultMessage = msg))
                            } else m
                        }
                    )
                }
            }.onFailure { err ->
                appState.showMessage(err.message ?: "Execution failed.")
            }
        }
    }

    private suspend fun commitOutbound(storeId: Long, action: PendingWriteAction): String {
        val isUsage = action.toolName == AiToolNames.RECORD_USAGE
        val ref = "${if (isUsage) "USE" else "INV"}-${System.currentTimeMillis() % 1_000_000L}"
        val lType = when {
            isUsage && action.partyOrPurpose.contains("wastage", ignoreCase = true) -> LedgerType.WASTAGE_OUT
            isUsage -> LedgerType.CONSUMPTION_OUT
            else -> LedgerType.SALE_OUT
        }
        var subtotal = 0L
        var tax = 0L
        var totalCost = 0L
        val lines = mutableListOf<OutboundLineItemEntity>()
        for (line in action.lines) {
            val id = line.matchedItemId ?: error("Item \"${line.rawName}\" not found.")
            val res = ledgerEngine.recordStockOut(
                StockOutRequest(
                    storeId = storeId, itemId = id, qtyScaled = line.baseQtyScaled, ledgerType = lType,
                    unitPricePaise = if (isUsage) 0L else line.unitPricePaise,
                    referenceId = ref, purposeOrParty = action.partyOrPurpose, note = action.note, createdBy = "AI"
                )
            )
            val ls = if (isUsage) 0L else Precision.lineTotalPaise(line.qtyScaled, line.unitPricePaise)
            val lt = if (isUsage) 0L else Precision.taxAmountPaise(ls, line.gstPercentScaled)
            subtotal += ls; tax += lt; totalCost += res.totalCostPaise
            lines.add(
                OutboundLineItemEntity(
                    transactionId = 0L, itemId = id, itemName = line.matchedItemName, unitName = line.unitName,
                    qtyScaled = line.baseQtyScaled, unitPricePaise = if (isUsage) 0L else line.unitPricePaise,
                    unitCostPaise = line.unitCostPaise, gstPercentScaled = line.gstPercentScaled,
                    lineSubtotalPaise = ls, lineTaxPaise = lt, lineTotalPaise = ls + lt,
                    lineCostPaise = res.totalCostPaise, batchId = res.allocations.firstOrNull()?.batchId
                )
            )
        }
        val txId = dao.insertOutboundTransaction(
            OutboundTransactionEntity(
                storeId = storeId, refNumber = ref, purposeTag = action.partyOrPurpose,
                paymentMode = if (isUsage) PaymentMode.INTERNAL_ISSUE else action.paymentMode,
                subtotalPaise = subtotal, taxPaise = tax, grandTotalPaise = subtotal + tax,
                totalCostPaise = totalCost, note = action.note, createdBy = "AI"
            )
        )
        dao.insertOutboundLineItems(lines.map { it.copy(transactionId = txId) })
        return "Saved $ref"
    }

    private suspend fun commitStockIn(storeId: Long, action: PendingWriteAction): String {
        val ref = "SIN-${System.currentTimeMillis() % 1_000_000L}"
        for (line in action.lines) {
            val itemId = line.matchedItemId ?: dao.insertItem(
                ItemEntity(
                    storeId = storeId, name = line.rawName.trim(), baseUnit = line.unitName.ifBlank { "pcs" },
                    category = "General", avgCostPaise = line.unitCostPaise, retailPricePaise = line.unitPricePaise
                )
            )
            ledgerEngine.recordStockIn(
                StockInRequest(
                    storeId = storeId, itemId = itemId, qtyScaled = line.baseQtyScaled,
                    unitCostPaise = line.unitCostPaise, ledgerType = LedgerType.PURCHASE_IN,
                    referenceId = ref, purposeOrParty = action.partyOrPurpose, note = action.note,
                    batchCode = line.batchCode.ifBlank { null }, expiryDate = line.expiryEpochMillis, createdBy = "AI"
                )
            )
        }
        return "Stocked in $ref"
    }

    private suspend fun commitPo(storeId: Long, action: PendingWriteAction): String {
        val poNo = "PO-${System.currentTimeMillis() % 1_000_000L}"
        val total = action.lines.sumOf { Precision.lineTotalPaise(it.qtyScaled, it.unitCostPaise) }
        val poId = dao.insertPurchaseOrder(
            PurchaseOrderEntity(
                storeId = storeId, poNumber = poNo, supplierName = action.partyOrPurpose,
                status = OrderStatus.PENDING, subtotalPaise = total, grandTotalPaise = total, notes = action.note
            )
        )
        dao.insertPurchaseOrderItems(
            action.lines.map { line ->
                PurchaseOrderItemEntity(
                    purchaseOrderId = poId, itemId = line.matchedItemId, itemName = line.rawName,
                    unitName = line.unitName, orderedQtyScaled = line.qtyScaled, unitCostPaise = line.unitCostPaise,
                    lineTotalPaise = Precision.lineTotalPaise(line.qtyScaled, line.unitCostPaise),
                    batchCode = line.batchCode.ifBlank { null }, expiryDate = line.expiryEpochMillis
                )
            }
        )
        return "Created $poNo"
    }

    private suspend fun commitPriceUpdate(action: PendingWriteAction): String {
        val line = action.lines.firstOrNull() ?: error("Missing item.")
        val existing = dao.getItemById(line.matchedItemId ?: error("Item not found.")) ?: error("Item missing.")
        dao.updateItem(
            existing.copy(
                retailPricePaise = if (line.unitPricePaise > 0L) line.unitPricePaise else existing.retailPricePaise,
                avgCostPaise = if (line.unitCostPaise > 0L) line.unitCostPaise else existing.avgCostPaise
            )
        )
        return "Updated ${existing.name} to ${line.unitPricePaise.formatRupees()}"
    }

    private fun appendAssistant(text: String) {
        _uiState.update {
            it.copy(messages = it.messages + AiChatMessage(UUID.randomUUID().toString(), false, text))
        }
    }

    private fun findBestItem(items: List<ItemEntity>, query: String): ItemEntity? {
        if (query.isBlank()) return null
        items.firstOrNull { it.name.equals(query.trim(), true) || (it.sku.isNotBlank() && it.sku.equals(query.trim(), true)) }
            ?.let { return it }
        return items.filter { FuzzySearch.matches(query, it.name, it.sku, it.barcode, it.category) }
            .minByOrNull { FuzzySearch.score(query, it.name, it.sku, it.barcode, it.category) }
    }

    class Factory(
        private val appState: AppStateViewModel,
        private val secretsStore: SecureSecretsStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AiAssistantViewModel(appState, secretsStore) as T
    }
}
