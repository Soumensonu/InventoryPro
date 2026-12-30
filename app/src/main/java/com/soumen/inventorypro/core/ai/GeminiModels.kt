package com.soumen.inventorypro.core.ai

import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.Precision
import kotlinx.serialization.Serializable

object AiToolNames {
    // Read-only tools (auto-executed safely)
    const val GET_LOW_STOCK_ITEMS = "getLowStockItems"
    const val GET_EXPIRING_BATCHES = "getExpiringBatches"
    const val GET_STOCK_SUMMARY = "getStockSummary"
    const val GET_SLOW_MOVING_ITEMS = "getSlowMovingItems"
    const val GET_PENDING_ORDERS = "getPendingOrders"
    const val SEARCH_INVENTORY = "searchInventory"

    // Write tools (STRICT Human-in-the-Loop confirmation required)
    const val CREATE_OUTBOUND_ORDER = "createOutboundOrder"
    const val RECORD_STOCK_IN = "recordStockIn"
    const val RECORD_USAGE = "recordUsage"
    const val CREATE_PURCHASE_ORDER = "createPurchaseOrder"
    const val UPDATE_ITEM_PRICE = "updateItemPrice"

    val READ_ONLY = setOf(
        GET_LOW_STOCK_ITEMS,
        GET_EXPIRING_BATCHES,
        GET_STOCK_SUMMARY,
        GET_SLOW_MOVING_ITEMS,
        GET_PENDING_ORDERS,
        SEARCH_INVENTORY
    )

    val WRITE = setOf(
        CREATE_OUTBOUND_ORDER,
        RECORD_STOCK_IN,
        RECORD_USAGE,
        CREATE_PURCHASE_ORDER,
        UPDATE_ITEM_PRICE
    )
}

data class ParsedToolCall(
    val name: String,
    val argsJson: String,
    val argsMap: Map<String, String> = emptyMap(),
    val items: List<AiToolItemArg> = emptyList()
)

data class AiToolItemArg(
    val name: String,
    val qtyText: String,
    val unit: String = "",
    val unitPriceText: String = "",
    val batchCode: String = "",
    val expiryDate: String = ""
)

sealed class GeminiParsedResponse {
    data class Text(val message: String) : GeminiParsedResponse()
    data class FunctionCall(val call: ParsedToolCall, val accompanyingText: String = "") : GeminiParsedResponse()
    data class Error(val message: String) : GeminiParsedResponse()
}

data class PreviewBatchSlice(
    val batchCode: String,
    val expiryLabel: String,
    val takeQtyScaled: Long,
    val unitCostPaise: Long
)

data class AiActionPreviewLine(
    val rawName: String,
    val matchedItemId: Long?,
    val matchedItemName: String,
    val qtyScaled: Long,
    val unitName: String,
    val factorToBaseScaled: Long = Precision.QTY_SCALE,
    val unitPricePaise: Long = 0L,
    val unitCostPaise: Long = 0L,
    val gstPercentScaled: Long = 0L,
    val batchCode: String = "",
    val expiryEpochMillis: Long? = null,
    val batchBreakdown: List<PreviewBatchSlice> = emptyList()
) {
    val baseQtyScaled: Long
        get() = Precision.convertToBaseQtyScaled(qtyScaled, factorToBaseScaled)

    val lineTotalPaise: Long
        get() = Precision.lineTotalPaise(qtyScaled, unitPricePaise.takeIf { it > 0L } ?: unitCostPaise)
}

enum class PendingActionStatus {
    PENDING,
    EXECUTED,
    CANCELLED
}

data class PendingWriteAction(
    val id: String,
    val toolName: String,
    val title: String,
    val partyOrPurpose: String,
    val paymentMode: PaymentMode = PaymentMode.CASH,
    val note: String = "",
    val lines: List<AiActionPreviewLine>,
    val status: PendingActionStatus = PendingActionStatus.PENDING,
    val resultMessage: String? = null
) {
    val estimatedTotalPaise: Long
        get() = lines.sumOf { it.lineTotalPaise }
}

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val pendingAction: PendingWriteAction? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class OcrInvoiceItemRaw(
    val name: String = "",
    val qty: String = "1",
    val unit: String = "pcs",
    val unitPrice: String = "0",
    val batchCode: String = "",
    val expiryDate: String = ""
)

@Serializable
data class OcrInvoicePayload(
    val supplierName: String = "",
    val invoiceNumber: String = "",
    val invoiceDate: String = "",
    val items: List<OcrInvoiceItemRaw> = emptyList()
)

data class OcrReviewLine(
    val id: String,
    val rawName: String,
    val matchedItemId: Long?,
    val categoryIfNew: String,
    val qtyText: String,
    val unit: String,
    val unitCostText: String,
    val batchCode: String,
    val expiryDateText: String,
    val include: Boolean = true
)
