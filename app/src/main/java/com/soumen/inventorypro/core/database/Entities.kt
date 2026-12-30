package com.soumen.inventorypro.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.soumen.inventorypro.core.model.ApprovalStatus
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.PartyType
import com.soumen.inventorypro.core.model.WorkspaceMode

@Entity(tableName = "stores")
data class StoreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val location: String = "",
    val managerName: String = "",
    val mode: WorkspaceMode = WorkspaceMode.COMMERCIAL,
    val defaultCostingMethod: CostingMethod = CostingMethod.WEIGHTED_AVG,
    val managerPinHash: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(
            entity = StoreEntity::class,
            parentColumns = ["id"],
            childColumns = ["storeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["storeId"]),
        Index(value = ["parentId"])
    ]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: Long,
    val name: String,
    val parentId: Long? = null,
    val sortOrder: Int = 0,
    val iconName: String = "category"
)

@Entity(
    tableName = "items",
    foreignKeys = [
        ForeignKey(
            entity = StoreEntity::class,
            parentColumns = ["id"],
            childColumns = ["storeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["storeId"]),
        Index(value = ["sku"]),
        Index(value = ["barcode"]),
        Index(value = ["category"])
    ]
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: Long,
    val name: String,
    val sku: String = "",
    val barcode: String = "",
    val category: String = "General",
    val subCategory: String = "",
    val preferredVendorId: Long? = null,
    val baseUnit: String = "pcs",
    val imageUri: String? = null,
    val description: String = "",
    val cachedQtyScaled: Long = 0L,
    val minQtyScaled: Long = 0L,
    val avgCostPaise: Long = 0L,
    val retailPricePaise: Long = 0L,
    val wholesalePricePaise: Long = 0L,
    val gstPercentScaled: Long = 0L,
    val costingMethod: CostingMethod = CostingMethod.WEIGHTED_AVG,
    val trackBatches: Boolean = false,
    val trackSerials: Boolean = false,
    val isQuickUse: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "unit_conversions",
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["itemId"]),
        Index(value = ["barcode"])
    ]
)
data class UnitConversionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val itemId: Long,
    val unitName: String,
    val factorToBaseScaled: Long,
    val barcode: String = ""
)

@Entity(
    tableName = "item_batches",
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["itemId"]),
        Index(value = ["storeId"]),
        Index(value = ["expiryDate"]),
        Index(value = ["batchCode"])
    ]
)
data class ItemBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val itemId: Long,
    val storeId: Long,
    val batchCode: String,
    val purchaseDate: Long = System.currentTimeMillis(),
    val expiryDate: Long? = null,
    val unitCostPaise: Long,
    val initialQtyScaled: Long,
    val remainingQtyScaled: Long
)

@Entity(
    tableName = "item_serials",
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ItemBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["itemId"]),
        Index(value = ["batchId"]),
        Index(value = ["serialNumber"], unique = true)
    ]
)
data class ItemSerialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val itemId: Long,
    val batchId: Long? = null,
    val serialNumber: String,
    val unitCostPaise: Long,
    val isSoldOrIssued: Boolean = false
)

@Entity(
    tableName = "bom_components",
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["parentItemId"]),
        Index(value = ["componentItemId"])
    ]
)
data class BomComponentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val parentItemId: Long,
    val componentItemId: Long,
    val requiredQtyScaled: Long
)

@Entity(
    tableName = "parties",
    indices = [
        Index(value = ["type"]),
        Index(value = ["phone"]),
        Index(value = ["gstNumber"])
    ]
)
data class PartyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: PartyType = PartyType.BOTH,
    val contactPerson: String = "",
    val phone: String = "",
    val whatsappNumber: String = "",
    val email: String = "",
    val address: String = "",
    val gstNumber: String = "",
    val suppliedCategoriesCsv: String = "",
    val paymentTerms: String = "Cash",
    val creditLimitPaise: Long = 0L,
    val currentBalancePaise: Long = 0L
)

@Entity(
    tableName = "usage_purposes",
    foreignKeys = [
        ForeignKey(
            entity = StoreEntity::class,
            parentColumns = ["id"],
            childColumns = ["storeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["storeId"])
    ]
)
data class UsagePurposeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: Long,
    val name: String,
    val isWastage: Boolean = false
)

/**
 * Immutable double-entry stock movement ledger.
 * Rows must NEVER be updated or deleted; corrections are recorded as compensating [LedgerType.REVERSAL] entries.
 */
@Entity(
    tableName = "stock_ledger",
    indices = [
        Index(value = ["storeId"]),
        Index(value = ["itemId"]),
        Index(value = ["batchId"]),
        Index(value = ["referenceId"]),
        Index(value = ["reversalOfLedgerId"]),
        Index(value = ["timestamp"])
    ]
)
data class StockLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: Long,
    val itemId: Long,
    val batchId: Long? = null,
    val serialId: Long? = null,
    val type: LedgerType,
    val debitQtyScaled: Long = 0L,
    val creditQtyScaled: Long = 0L,
    val unitCostPaise: Long = 0L,
    val unitPricePaise: Long = 0L,
    val referenceId: String = "",
    val purposeOrParty: String = "",
    val note: String = "",
    val reversalOfLedgerId: Long? = null,
    val createdBy: String = "System",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "stock_approvals",
    indices = [
        Index(value = ["storeId"]),
        Index(value = ["itemId"]),
        Index(value = ["status"])
    ]
)
data class StockApprovalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: Long,
    val itemId: Long,
    val itemName: String,
    val requestedBy: String,
    val deltaQtyScaled: Long,
    val reason: String,
    val comment: String = "",
    val status: ApprovalStatus = ApprovalStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
)
