package com.soumen.inventorypro.feature.bom

import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.BomComponentEntity
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.StockInRequest
import com.soumen.inventorypro.core.database.StockOutRequest
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision

data class BomRequirement(
    val component: BomComponentEntity,
    val item: ItemEntity,
    val requiredQtyScaled: Long,
    val availableQtyScaled: Long,
    val estimatedCostPaise: Long
) {
    val hasEnoughStock: Boolean get() = availableQtyScaled >= requiredQtyScaled
}

data class ProductionResult(
    val parentItemId: Long,
    val producedQtyScaled: Long,
    val totalProductionCostPaise: Long,
    val unitCostPaise: Long,
    val referenceId: String
)

/**
 * Pure BOM / kitting cost math and atomic production execution via [LedgerEngine].
 */
class BomEngine(
    private val database: AppDatabase,
    private val dao: InventoryDao = database.inventoryDao(),
    private val ledgerEngine: LedgerEngine = LedgerEngine(database, dao)
) {

    suspend fun produce(
        parentItem: ItemEntity,
        produceQtyScaled: Long,
        note: String = "",
        createdBy: String = "System"
    ): ProductionResult = database.withTransaction {
        require(produceQtyScaled > 0L) { "Production quantity must be positive." }

        val components = dao.getBomComponents(parentItem.id)
        if (components.isEmpty()) {
            throw IllegalStateException("Add at least one component to ${parentItem.name}'s BOM before building.")
        }

        val refId = "PROD-${System.currentTimeMillis() % 1_000_000L}"
        var totalCostPaise = 0L

        // Validate all component stocks upfront before posting any deductions
        val resolved = components.map { comp ->
            val compItem = dao.getItemById(comp.componentItemId)
                ?: throw IllegalStateException("Component item #${comp.componentItemId} not found.")
            val totalNeeded = Precision.convertToBaseQtyScaled(produceQtyScaled, comp.requiredQtyScaled)
            if (compItem.cachedQtyScaled < totalNeeded) {
                throw IllegalStateException(
                    "Insufficient ${compItem.name}: need ${Precision.formatQtyWithUnit(totalNeeded, compItem.baseUnit)}, available ${Precision.formatQtyWithUnit(compItem.cachedQtyScaled, compItem.baseUnit)}."
                )
            }
            compItem to totalNeeded
        }

        for ((compItem, totalNeeded) in resolved) {
            val outResult = ledgerEngine.recordStockOut(
                StockOutRequest(
                    storeId = parentItem.storeId,
                    itemId = compItem.id,
                    qtyScaled = totalNeeded,
                    ledgerType = LedgerType.PRODUCTION_CONSUME,
                    referenceId = refId,
                    purposeOrParty = "BOM Build: ${parentItem.name}",
                    note = note.trim(),
                    createdBy = createdBy
                )
            )
            totalCostPaise = Math.addExact(totalCostPaise, outResult.totalCostPaise)
        }

        val unitCostPaise = computeUnitProductionCostPaise(totalCostPaise, produceQtyScaled)

        ledgerEngine.recordStockIn(
            StockInRequest(
                storeId = parentItem.storeId,
                itemId = parentItem.id,
                qtyScaled = produceQtyScaled,
                unitCostPaise = unitCostPaise,
                ledgerType = LedgerType.PRODUCTION_OUTPUT,
                referenceId = refId,
                purposeOrParty = "Produced from BOM",
                note = note.trim(),
                createdBy = createdBy
            )
        )

        ProductionResult(
            parentItemId = parentItem.id,
            producedQtyScaled = produceQtyScaled,
            totalProductionCostPaise = totalCostPaise,
            unitCostPaise = unitCostPaise,
            referenceId = refId
        )
    }

    companion object {
        /**
         * Exact unit production cost in paise for a batch total cost and produced scaled quantity.
         * Example: totalCost = ₹300.00 (30000L), producedQty = 2.500 (2500L) => ₹120.00 (12000L).
         */
        fun computeUnitProductionCostPaise(totalCostPaise: Long, producedQtyScaled: Long): Long {
            if (producedQtyScaled <= 0L || totalCostPaise <= 0L) return 0L
            return java.math.BigDecimal.valueOf(totalCostPaise)
                .multiply(java.math.BigDecimal.valueOf(Precision.QTY_SCALE))
                .divide(java.math.BigDecimal.valueOf(producedQtyScaled), 0, java.math.RoundingMode.HALF_UP)
                .longValueExact()
        }
    }
}
