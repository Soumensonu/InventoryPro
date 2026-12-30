package com.soumen.inventorypro.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.PaymentMode

@Entity(
    tableName = "purchase_orders",
    indices = [
        Index(value = ["storeId"]),
        Index(value = ["supplierPartyId"]),
        Index(value = ["invoiceNumber"]),
        Index(value = ["status"]),
        Index(value = ["orderDate"])
    ]
)
data class PurchaseOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: Long,
    val poNumber: String,
    val supplierPartyId: Long? = null,
    val supplierName: String = "",
    val invoiceNumber: String = "",
    val invoicePhotoUri: String? = null,
    val status: OrderStatus = OrderStatus.PENDING,
    val subtotalPaise: Long = 0L,
    val taxPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val grandTotalPaise: Long = 0L,
    val notes: String = "",
    val orderDate: Long = System.currentTimeMillis(),
    val receivedDate: Long? = null
)

@Entity(
    tableName = "purchase_order_items",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseOrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseOrderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["purchaseOrderId"]),
        Index(value = ["itemId"])
    ]
)
data class PurchaseOrderItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val purchaseOrderId: Long,
    val itemId: Long? = null,
    val itemName: String,
    val categoryIfNew: String? = null,
    val unitName: String = "pcs",
    val orderedQtyScaled: Long,
    val receivedQtyScaled: Long = 0L,
    val unitCostPaise: Long,
    val gstPercentScaled: Long = 0L,
    val lineTotalPaise: Long = 0L,
    val batchCode: String? = null,
    val expiryDate: Long? = null
)

@Entity(
    tableName = "outbound_transactions",
    indices = [
        Index(value = ["storeId"]),
        Index(value = ["refNumber"], unique = true),
        Index(value = ["partyId"]),
        Index(value = ["paymentMode"]),
        Index(value = ["timestamp"])
    ]
)
data class OutboundTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: Long,
    val refNumber: String,
    val partyId: Long? = null,
    val purposeTag: String = "",
    val paymentMode: PaymentMode = PaymentMode.CASH,
    val isWholesale: Boolean = false,
    val subtotalPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val taxPaise: Long = 0L,
    val grandTotalPaise: Long = 0L,
    val totalCostPaise: Long = 0L,
    val isReversed: Boolean = false,
    val note: String = "",
    val createdBy: String = "System",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "outbound_line_items",
    foreignKeys = [
        ForeignKey(
            entity = OutboundTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["itemId"])
    ]
)
data class OutboundLineItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val transactionId: Long,
    val itemId: Long,
    val itemName: String,
    val unitName: String = "pcs",
    val qtyScaled: Long,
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
