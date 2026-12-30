package com.soumen.inventorypro.core.database

import androidx.room.withTransaction
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision

class InsufficientStockException(message: String) : IllegalStateException(message)

data class StockInRequest(
    val storeId: Long,
    val itemId: Long,
    val qtyScaled: Long,
    val unitCostPaise: Long,
    val ledgerType: LedgerType = LedgerType.PURCHASE_IN,
    val referenceId: String = "",
    val purposeOrParty: String = "",
    val note: String = "",
    val batchCode: String? = null,
    val expiryDate: Long? = null,
    val purchaseDate: Long = System.currentTimeMillis(),
    val serialNumbers: List<String> = emptyList(),
    val createdBy: String = "System",
    val timestamp: Long = System.currentTimeMillis()
)

data class StockInResult(
    val itemId: Long,
    val batchId: Long?,
    val serialIds: List<Long>,
    val ledgerIds: List<Long>,
    val newQtyScaled: Long,
    val newAvgCostPaise: Long
)

data class StockOutRequest(
    val storeId: Long,
    val itemId: Long,
    val qtyScaled: Long,
    val ledgerType: LedgerType = LedgerType.SALE_OUT,
    val unitPricePaise: Long = 0L,
    val referenceId: String = "",
    val purposeOrParty: String = "",
    val note: String = "",
    val costingMethodOverride: CostingMethod? = null,
    val specificSerialIds: List<Long> = emptyList(),
    val createdBy: String = "System",
    val timestamp: Long = System.currentTimeMillis()
)

data class BatchAllocation(
    val batchId: Long?,
    val serialId: Long?,
    val qtyScaled: Long,
    val unitCostPaise: Long,
    val totalCostPaise: Long
)

data class StockOutResult(
    val itemId: Long,
    val ledgerIds: List<Long>,
    val allocations: List<BatchAllocation>,
    val totalCostPaise: Long,
    val remainingQtyScaled: Long
)

data class ReversalResult(
    val referenceId: String,
    val reversedEntryCount: Int,
    val reversalLedgerIds: List<Long>,
    val outboundTransactionMarkedReversed: Boolean
)

/**
 * Transactional double-entry stock ledger engine.
 *
 * Guarantees:
 * - Zero floating-point rounding drift (all quantities are scaled Long, all money is paise Long).
 * - Atomic stock updates, batch creation/deduction, and ledger posting inside [RoomDatabase.withTransaction].
 * - Immutable ledger: reversals append compensating [LedgerType.REVERSAL] entries instead of deleting rows.
 */
class LedgerEngine(
    private val database: AppDatabase,
    private val dao: InventoryDao = database.inventoryDao()
) {

    suspend fun recordStockIn(request: StockInRequest): StockInResult =
        database.withTransaction {
            require(request.qtyScaled > 0L) {
                "Stock-in quantity must be positive."
            }
            require(request.unitCostPaise >= 0L) {
                "Unit cost cannot be negative."
            }

            val item = dao.getItemById(request.itemId)
                ?: throw IllegalArgumentException("Item ${request.itemId} not found.")
            require(item.storeId == request.storeId) {
                "Item ${item.id} does not belong to store ${request.storeId}."
            }

            val newQtyScaled = Math.addExact(item.cachedQtyScaled, request.qtyScaled)
            val newAvgCostPaise = Precision.weightedAvgCostPaise(
                currentQtyScaled = item.cachedQtyScaled,
                currentAvgCostPaise = item.avgCostPaise,
                incomingQtyScaled = request.qtyScaled,
                incomingUnitCostPaise = request.unitCostPaise
            )

            val shouldCreateBatch = item.trackBatches ||
                !request.batchCode.isNullOrBlank() ||
                request.expiryDate != null

            val batchId: Long? = if (shouldCreateBatch) {
                val resolvedCode = request.batchCode?.takeIf { it.isNotBlank() }
                    ?: "BATCH-${item.id}-${request.purchaseDate}"
                dao.insertBatch(
                    ItemBatchEntity(
                        itemId = item.id,
                        storeId = request.storeId,
                        batchCode = resolvedCode,
                        purchaseDate = request.purchaseDate,
                        expiryDate = request.expiryDate,
                        unitCostPaise = request.unitCostPaise,
                        initialQtyScaled = request.qtyScaled,
                        remainingQtyScaled = request.qtyScaled
                    )
                )
            } else {
                null
            }

            val ledgerIds = mutableListOf<Long>()
            val serialIds = mutableListOf<Long>()

            if (request.serialNumbers.isNotEmpty()) {
                val expectedSerialCount = request.qtyScaled / Precision.QTY_SCALE
                require(request.qtyScaled % Precision.QTY_SCALE == 0L && request.serialNumbers.size.toLong() == expectedSerialCount) {
                    "Serial count (${request.serialNumbers.size}) must match whole unit quantity (${Precision.formatQty(request.qtyScaled)})."
                }
                for (rawSerial in request.serialNumbers) {
                    val trimmed = rawSerial.trim()
                    require(trimmed.isNotEmpty()) { "Serial number cannot be blank." }
                    val serialId = dao.insertSerial(
                        ItemSerialEntity(
                            itemId = item.id,
                            batchId = batchId,
                            serialNumber = trimmed,
                            unitCostPaise = request.unitCostPaise,
                            isSoldOrIssued = false
                        )
                    )
                    serialIds.add(serialId)
                    ledgerIds.add(
                        dao.insertLedgerEntry(
                            StockLedgerEntity(
                                storeId = request.storeId,
                                itemId = item.id,
                                batchId = batchId,
                                serialId = serialId,
                                type = request.ledgerType,
                                debitQtyScaled = Precision.QTY_SCALE,
                                creditQtyScaled = 0L,
                                unitCostPaise = request.unitCostPaise,
                                unitPricePaise = 0L,
                                referenceId = request.referenceId,
                                purposeOrParty = request.purposeOrParty,
                                note = request.note,
                                createdBy = request.createdBy,
                                timestamp = request.timestamp
                            )
                        )
                    )
                }
            } else {
                ledgerIds.add(
                    dao.insertLedgerEntry(
                        StockLedgerEntity(
                            storeId = request.storeId,
                            itemId = item.id,
                            batchId = batchId,
                            serialId = null,
                            type = request.ledgerType,
                            debitQtyScaled = request.qtyScaled,
                            creditQtyScaled = 0L,
                            unitCostPaise = request.unitCostPaise,
                            unitPricePaise = 0L,
                            referenceId = request.referenceId,
                            purposeOrParty = request.purposeOrParty,
                            note = request.note,
                            createdBy = request.createdBy,
                            timestamp = request.timestamp
                        )
                    )
                )
            }

            dao.updateItemStockAndCost(
                itemId = item.id,
                newQtyScaled = newQtyScaled,
                newAvgCostPaise = newAvgCostPaise
            )

            StockInResult(
                itemId = item.id,
                batchId = batchId,
                serialIds = serialIds,
                ledgerIds = ledgerIds,
                newQtyScaled = newQtyScaled,
                newAvgCostPaise = newAvgCostPaise
            )
        }

    suspend fun recordStockOut(request: StockOutRequest): StockOutResult =
        database.withTransaction {
            require(request.qtyScaled > 0L) {
                "Stock-out quantity must be positive."
            }

            val item = dao.getItemById(request.itemId)
                ?: throw IllegalArgumentException("Item ${request.itemId} not found.")
            require(item.storeId == request.storeId) {
                "Item ${item.id} does not belong to store ${request.storeId}."
            }
            if (item.cachedQtyScaled < request.qtyScaled) {
                throw InsufficientStockException(
                    "Insufficient stock for ${item.name}: available ${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)}, requested ${Precision.formatQtyWithUnit(request.qtyScaled, item.baseUnit)}."
                )
            }

            val effectiveMethod = request.costingMethodOverride ?: item.costingMethod
            val allocations = mutableListOf<BatchAllocation>()
            val ledgerIds = mutableListOf<Long>()
            var totalCostPaise = 0L

            if (effectiveMethod == CostingMethod.SPECIFIC_ID || request.specificSerialIds.isNotEmpty()) {
                val expectedCount = request.qtyScaled / Precision.QTY_SCALE
                require(request.qtyScaled % Precision.QTY_SCALE == 0L && request.specificSerialIds.size.toLong() == expectedCount) {
                    "Select exactly $expectedCount serial number(s) for ${item.name}."
                }
                for (serialId in request.specificSerialIds) {
                    val serial = dao.getSerialById(serialId)
                        ?: throw IllegalArgumentException("Serial ID $serialId not found.")
                    require(serial.itemId == item.id) {
                        "Serial ${serial.serialNumber} does not belong to ${item.name}."
                    }
                    require(!serial.isSoldOrIssued) {
                        "Serial ${serial.serialNumber} has already been sold or issued."
                    }
                    dao.updateSerialStatus(serial.id, isSoldOrIssued = true)
                    serial.batchId?.let { bId ->
                        val batch = dao.getBatchById(bId)
                        if (batch != null && batch.remainingQtyScaled >= Precision.QTY_SCALE) {
                            dao.updateBatchRemainingQty(batch.id, batch.remainingQtyScaled - Precision.QTY_SCALE)
                        }
                    }
                    val lineCost = serial.unitCostPaise
                    totalCostPaise = Math.addExact(totalCostPaise, lineCost)
                    allocations.add(
                        BatchAllocation(
                            batchId = serial.batchId,
                            serialId = serial.id,
                            qtyScaled = Precision.QTY_SCALE,
                            unitCostPaise = serial.unitCostPaise,
                            totalCostPaise = lineCost
                        )
                    )
                    ledgerIds.add(
                        dao.insertLedgerEntry(
                            StockLedgerEntity(
                                storeId = request.storeId,
                                itemId = item.id,
                                batchId = serial.batchId,
                                serialId = serial.id,
                                type = request.ledgerType,
                                debitQtyScaled = 0L,
                                creditQtyScaled = Precision.QTY_SCALE,
                                unitCostPaise = serial.unitCostPaise,
                                unitPricePaise = request.unitPricePaise,
                                referenceId = request.referenceId,
                                purposeOrParty = request.purposeOrParty,
                                note = request.note,
                                createdBy = request.createdBy,
                                timestamp = request.timestamp
                            )
                        )
                    )
                }
            } else {
                var remainingToDeduct = request.qtyScaled

                val candidateBatches: List<ItemBatchEntity> = when (effectiveMethod) {
                    CostingMethod.FEFO -> dao.getAvailableBatchesFefo(item.id, request.storeId)
                    CostingMethod.FIFO -> dao.getAvailableBatchesFifo(item.id, request.storeId)
                    CostingMethod.WEIGHTED_AVG -> emptyList()
                    CostingMethod.SPECIFIC_ID -> emptyList()
                }

                for (batch in candidateBatches) {
                    if (remainingToDeduct <= 0L) break
                    val takeQty = minOf(remainingToDeduct, batch.remainingQtyScaled)
                    if (takeQty <= 0L) continue

                    val updatedRemaining = batch.remainingQtyScaled - takeQty
                    dao.updateBatchRemainingQty(batch.id, updatedRemaining)

                    val cost = Precision.lineTotalPaise(takeQty, batch.unitCostPaise)
                    totalCostPaise = Math.addExact(totalCostPaise, cost)
                    remainingToDeduct -= takeQty

                    allocations.add(
                        BatchAllocation(
                            batchId = batch.id,
                            serialId = null,
                            qtyScaled = takeQty,
                            unitCostPaise = batch.unitCostPaise,
                            totalCostPaise = cost
                        )
                    )
                    ledgerIds.add(
                        dao.insertLedgerEntry(
                            StockLedgerEntity(
                                storeId = request.storeId,
                                itemId = item.id,
                                batchId = batch.id,
                                serialId = null,
                                type = request.ledgerType,
                                debitQtyScaled = 0L,
                                creditQtyScaled = takeQty,
                                unitCostPaise = batch.unitCostPaise,
                                unitPricePaise = request.unitPricePaise,
                                referenceId = request.referenceId,
                                purposeOrParty = request.purposeOrParty,
                                note = request.note,
                                createdBy = request.createdBy,
                                timestamp = request.timestamp
                            )
                        )
                    )
                }

                // Fallback to moving weighted average cost for unbatched stock or WEIGHTED_AVG items.
                if (remainingToDeduct > 0L) {
                    val cost = Precision.lineTotalPaise(remainingToDeduct, item.avgCostPaise)
                    totalCostPaise = Math.addExact(totalCostPaise, cost)
                    allocations.add(
                        BatchAllocation(
                            batchId = null,
                            serialId = null,
                            qtyScaled = remainingToDeduct,
                            unitCostPaise = item.avgCostPaise,
                            totalCostPaise = cost
                        )
                    )
                    ledgerIds.add(
                        dao.insertLedgerEntry(
                            StockLedgerEntity(
                                storeId = request.storeId,
                                itemId = item.id,
                                batchId = null,
                                serialId = null,
                                type = request.ledgerType,
                                debitQtyScaled = 0L,
                                creditQtyScaled = remainingToDeduct,
                                unitCostPaise = item.avgCostPaise,
                                unitPricePaise = request.unitPricePaise,
                                referenceId = request.referenceId,
                                purposeOrParty = request.purposeOrParty,
                                note = request.note,
                                createdBy = request.createdBy,
                                timestamp = request.timestamp
                            )
                        )
                    )
                }
            }

            val remainingQtyScaled = item.cachedQtyScaled - request.qtyScaled
            dao.updateItemQty(item.id, remainingQtyScaled)

            StockOutResult(
                itemId = item.id,
                ledgerIds = ledgerIds,
                allocations = allocations,
                totalCostPaise = totalCostPaise,
                remainingQtyScaled = remainingQtyScaled
            )
        }

    suspend fun reverseTransactionByReference(
        referenceId: String,
        reason: String = "Transaction reversed",
        reversedBy: String = "System",
        timestamp: Long = System.currentTimeMillis()
    ): ReversalResult = database.withTransaction {
        require(referenceId.isNotBlank()) { "Reference ID cannot be blank." }

        val outbound = dao.getOutboundByRefNumber(referenceId)
        if (outbound != null && outbound.isReversed) {
            throw IllegalStateException("Transaction $referenceId is already reversed.")
        }

        val entries = dao.getLedgerEntriesByReference(referenceId)
            .filter { it.type != LedgerType.REVERSAL }

        if (entries.isEmpty()) {
            throw IllegalArgumentException("No reversible ledger entries found for reference $referenceId.")
        }

        val reversalLedgerIds = mutableListOf<Long>()

        for (original in entries) {
            // Idempotency check per ledger row
            if (dao.countReversalsForLedgerId(original.id) > 0) {
                continue
            }

            val item = dao.getItemById(original.itemId)
                ?: throw IllegalStateException("Item ${original.itemId} no longer exists for reversal.")

            // Swap debit/credit to produce an exact compensating entry
            val compensatingDebit = original.creditQtyScaled
            val compensatingCredit = original.debitQtyScaled
            val delta = compensatingDebit - compensatingCredit
            val updatedItemQty = item.cachedQtyScaled + delta

            if (updatedItemQty < 0L) {
                throw InsufficientStockException(
                    "Cannot reverse $referenceId: stock for ${item.name} would go negative (${Precision.formatQtyWithUnit(updatedItemQty, item.baseUnit)})."
                )
            }

            dao.updateItemQty(item.id, updatedItemQty)

            original.batchId?.let { batchId ->
                val batch = dao.getBatchById(batchId)
                if (batch != null) {
                    val updatedBatchQty = (batch.remainingQtyScaled + delta).coerceAtLeast(0L)
                    dao.updateBatchRemainingQty(batch.id, updatedBatchQty)
                }
            }

            original.serialId?.let { serialId ->
                val shouldBeIssued = original.debitQtyScaled > 0L
                dao.updateSerialStatus(serialId, isSoldOrIssued = shouldBeIssued)
            }

            val reversalId = dao.insertLedgerEntry(
                StockLedgerEntity(
                    storeId = original.storeId,
                    itemId = original.itemId,
                    batchId = original.batchId,
                    serialId = original.serialId,
                    type = LedgerType.REVERSAL,
                    debitQtyScaled = compensatingDebit,
                    creditQtyScaled = compensatingCredit,
                    unitCostPaise = original.unitCostPaise,
                    unitPricePaise = original.unitPricePaise,
                    referenceId = referenceId,
                    purposeOrParty = original.purposeOrParty,
                    note = reason,
                    reversalOfLedgerId = original.id,
                    createdBy = reversedBy,
                    timestamp = timestamp
                )
            )
            reversalLedgerIds.add(reversalId)
        }

        if (reversalLedgerIds.isEmpty()) {
            throw IllegalStateException("All ledger entries for reference $referenceId have already been reversed.")
        }

        val markedOutbound = if (outbound != null) {
            dao.markOutboundReversed(outbound.id, isReversed = true)
            true
        } else {
            false
        }

        ReversalResult(
            referenceId = referenceId,
            reversedEntryCount = reversalLedgerIds.size,
            reversalLedgerIds = reversalLedgerIds,
            outboundTransactionMarkedReversed = markedOutbound
        )
    }
}
