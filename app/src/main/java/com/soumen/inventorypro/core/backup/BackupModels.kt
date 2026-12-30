package com.soumen.inventorypro.core.backup

import kotlinx.serialization.Serializable

enum class RestoreMode(val label: String, val description: String) {
    ALL_STORES("All Stores (Wipe & Replace)", "Replaces all local stores, items, orders, and ledger entries with this backup."),
    CURRENT_STORE("Current Store Only", "Replaces only the active store's items, orders, batches, and ledger."),
    NEW_STORE("Import as New Store", "Imports the backed-up store safely as a brand new store profile.")
}

@Serializable
data class BackupPayload(
    val formatVersion: Int = 2,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val stores: List<StoreDto> = emptyList(),
    val items: List<ItemDto> = emptyList(),
    val unitConversions: List<UnitConversionDto> = emptyList(),
    val batches: List<ItemBatchDto> = emptyList(),
    val serials: List<ItemSerialDto> = emptyList(),
    val bomComponents: List<BomComponentDto> = emptyList(),
    val parties: List<PartyDto> = emptyList(),
    val usagePurposes: List<UsagePurposeDto> = emptyList(),
    val stockLedger: List<StockLedgerDto> = emptyList(),
    val purchaseOrders: List<PurchaseOrderDto> = emptyList(),
    val purchaseOrderItems: List<PurchaseOrderItemDto> = emptyList(),
    val outboundTransactions: List<OutboundTransactionDto> = emptyList(),
    val outboundLineItems: List<OutboundLineItemDto> = emptyList(),
    val stockApprovals: List<StockApprovalDto> = emptyList()
)

@Serializable
data class StoreDto(
    val id: Long,
    val name: String,
    val location: String = "",
    val managerName: String = "",
    val mode: String = "COMMERCIAL",
    val defaultCostingMethod: String = "WEIGHTED_AVG",
    val managerPinHash: String? = null,
    val createdAt: Long = 0L
)

@Serializable
data class ItemDto(
    val id: Long,
    val storeId: Long,
    val name: String,
    val sku: String = "",
    val barcode: String = "",
    val category: String = "General",
    val baseUnit: String = "pcs",
    val imageUri: String? = null,
    val description: String = "",
    val cachedQtyScaled: Long = 0L,
    val minQtyScaled: Long = 0L,
    val avgCostPaise: Long = 0L,
    val retailPricePaise: Long = 0L,
    val wholesalePricePaise: Long = 0L,
    val gstPercentScaled: Long = 0L,
    val costingMethod: String = "WEIGHTED_AVG",
    val trackBatches: Boolean = false,
    val trackSerials: Boolean = false,
    val isQuickUse: Boolean = false,
    val createdAt: Long = 0L
)

@Serializable
data class UnitConversionDto(
    val id: Long,
    val itemId: Long,
    val unitName: String,
    val factorToBaseScaled: Long,
    val barcode: String = ""
)

@Serializable
data class ItemBatchDto(
    val id: Long,
    val itemId: Long,
    val storeId: Long,
    val batchCode: String,
    val purchaseDate: Long = 0L,
    val expiryDate: Long? = null,
    val unitCostPaise: Long = 0L,
    val initialQtyScaled: Long = 0L,
    val remainingQtyScaled: Long = 0L
)

@Serializable
data class ItemSerialDto(
    val id: Long,
    val itemId: Long,
    val batchId: Long? = null,
    val serialNumber: String,
    val unitCostPaise: Long = 0L,
    val isSoldOrIssued: Boolean = false
)

@Serializable
data class BomComponentDto(
    val id: Long,
    val parentItemId: Long,
    val componentItemId: Long,
    val requiredQtyScaled: Long
)

@Serializable
data class PartyDto(
    val id: Long,
    val name: String,
    val type: String = "BOTH",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstNumber: String = "",
    val creditLimitPaise: Long = 0L,
    val currentBalancePaise: Long = 0L
)

@Serializable
data class UsagePurposeDto(
    val id: Long,
    val storeId: Long,
    val name: String,
    val isWastage: Boolean = false
)

@Serializable
data class StockLedgerDto(
    val id: Long,
    val storeId: Long,
    val itemId: Long,
    val batchId: Long? = null,
    val serialId: Long? = null,
    val type: String,
    val debitQtyScaled: Long = 0L,
    val creditQtyScaled: Long = 0L,
    val unitCostPaise: Long = 0L,
    val unitPricePaise: Long = 0L,
    val referenceId: String = "",
    val purposeOrParty: String = "",
    val note: String = "",
    val reversalOfLedgerId: Long? = null,
    val createdBy: String = "System",
    val timestamp: Long = 0L
)

@Serializable
data class PurchaseOrderDto(
    val id: Long,
    val storeId: Long,
    val poNumber: String,
    val supplierPartyId: Long? = null,
    val supplierName: String = "",
    val invoiceNumber: String = "",
    val invoicePhotoUri: String? = null,
    val status: String = "PENDING",
    val subtotalPaise: Long = 0L,
    val taxPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val grandTotalPaise: Long = 0L,
    val notes: String = "",
    val orderDate: Long = 0L,
    val receivedDate: Long? = null
)

@Serializable
data class PurchaseOrderItemDto(
    val id: Long,
    val purchaseOrderId: Long,
    val itemId: Long? = null,
    val itemName: String,
    val categoryIfNew: String? = null,
    val unitName: String = "pcs",
    val orderedQtyScaled: Long = 0L,
    val receivedQtyScaled: Long = 0L,
    val unitCostPaise: Long = 0L,
    val gstPercentScaled: Long = 0L,
    val lineTotalPaise: Long = 0L,
    val batchCode: String? = null,
    val expiryDate: Long? = null
)

@Serializable
data class OutboundTransactionDto(
    val id: Long,
    val storeId: Long,
    val refNumber: String,
    val partyId: Long? = null,
    val purposeTag: String = "",
    val paymentMode: String = "CASH",
    val isWholesale: Boolean = false,
    val subtotalPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val taxPaise: Long = 0L,
    val grandTotalPaise: Long = 0L,
    val totalCostPaise: Long = 0L,
    val isReversed: Boolean = false,
    val note: String = "",
    val createdBy: String = "System",
    val timestamp: Long = 0L
)

@Serializable
data class OutboundLineItemDto(
    val id: Long,
    val transactionId: Long,
    val itemId: Long,
    val itemName: String,
    val unitName: String = "pcs",
    val qtyScaled: Long = 0L,
    val unitPricePaise: Long = 0L,
    val unitCostPaise: Long = 0L,
    val gstPercentScaled: Long = 0L,
    val lineSubtotalPaise: Long = 0L,
    val lineDiscountPaise: Long = 0L,
    val lineTaxPaise: Long = 0L,
    val lineTotalPaise: Long = 0L,
    val lineCostPaise: Long = 0L,
    val batchId: Long? = null,
    val serialId: Long? = null
)

@Serializable
data class StockApprovalDto(
    val id: Long,
    val storeId: Long,
    val itemId: Long,
    val itemName: String,
    val requestedBy: String,
    val deltaQtyScaled: Long,
    val reason: String,
    val comment: String = "",
    val status: String = "PENDING",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null
)
