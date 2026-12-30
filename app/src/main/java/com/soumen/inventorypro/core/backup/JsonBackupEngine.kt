package com.soumen.inventorypro.core.backup

import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.BomComponentEntity
import com.soumen.inventorypro.core.database.ItemBatchEntity
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.ItemSerialEntity
import com.soumen.inventorypro.core.database.OutboundLineItemEntity
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.database.PurchaseOrderItemEntity
import com.soumen.inventorypro.core.database.StockApprovalEntity
import com.soumen.inventorypro.core.database.StockLedgerEntity
import com.soumen.inventorypro.core.database.StoreEntity
import com.soumen.inventorypro.core.database.UnitConversionEntity
import com.soumen.inventorypro.core.database.UsagePurposeEntity
import com.soumen.inventorypro.core.model.ApprovalStatus
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.PartyType
import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.WorkspaceMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Full-fidelity JSON backup serializer and 3-mode transactional restore engine.
 * Preserves exact scaled Long quantities and paise Long money with zero rounding drift.
 */
object JsonBackupEngine {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodePayload(payload: BackupPayload, password: String? = null): String {
        val raw = json.encodeToString(payload)
        return if (!password.isNullOrBlank()) BackupCrypto.encrypt(raw, password) else raw
    }

    fun decodePayload(rawOrEncrypted: String, password: String? = null): BackupPayload {
        val plain = if (BackupCrypto.isEncrypted(rawOrEncrypted)) {
            BackupCrypto.decrypt(rawOrEncrypted, password.orEmpty())
        } else rawOrEncrypted
        return json.decodeFromString<BackupPayload>(plain)
    }

    suspend fun exportDatabase(
        database: AppDatabase,
        password: String? = null
    ): String {
        val dao = database.inventoryDao()
        val payload = BackupPayload(
            stores = dao.getAllStoresSnapshot().map {
                StoreDto(it.id, it.name, it.location, it.managerName, it.mode.name, it.defaultCostingMethod.name, it.managerPinHash, it.createdAt)
            },
            items = dao.getAllItemsSnapshot().map {
                ItemDto(
                    it.id, it.storeId, it.name, it.sku, it.barcode, it.category, it.baseUnit, it.imageUri,
                    it.description, it.cachedQtyScaled, it.minQtyScaled, it.avgCostPaise, it.retailPricePaise,
                    it.wholesalePricePaise, it.gstPercentScaled, it.costingMethod.name, it.trackBatches,
                    it.trackSerials, it.isQuickUse, it.createdAt
                )
            },
            unitConversions = dao.getAllUnitConversionsSnapshot().map {
                UnitConversionDto(it.id, it.itemId, it.unitName, it.factorToBaseScaled, it.barcode)
            },
            batches = dao.getAllBatchesSnapshot().map {
                ItemBatchDto(it.id, it.itemId, it.storeId, it.batchCode, it.purchaseDate, it.expiryDate, it.unitCostPaise, it.initialQtyScaled, it.remainingQtyScaled)
            },
            serials = dao.getAllSerialsSnapshot().map {
                ItemSerialDto(it.id, it.itemId, it.batchId, it.serialNumber, it.unitCostPaise, it.isSoldOrIssued)
            },
            bomComponents = dao.getAllBomComponentsSnapshot().map {
                BomComponentDto(it.id, it.parentItemId, it.componentItemId, it.requiredQtyScaled)
            },
            parties = dao.getAllPartiesSnapshot().map {
                PartyDto(it.id, it.name, it.type.name, it.phone, it.email, it.address, it.gstNumber, it.creditLimitPaise, it.currentBalancePaise)
            },
            usagePurposes = dao.getAllUsagePurposesSnapshot().map {
                UsagePurposeDto(it.id, it.storeId, it.name, it.isWastage)
            },
            stockLedger = dao.getAllStockLedgerSnapshot().map {
                StockLedgerDto(
                    it.id, it.storeId, it.itemId, it.batchId, it.serialId, it.type.name, it.debitQtyScaled,
                    it.creditQtyScaled, it.unitCostPaise, it.unitPricePaise, it.referenceId, it.purposeOrParty,
                    it.note, it.reversalOfLedgerId, it.createdBy, it.timestamp
                )
            },
            purchaseOrders = dao.getAllPurchaseOrdersSnapshot().map {
                PurchaseOrderDto(
                    it.id, it.storeId, it.poNumber, it.supplierPartyId, it.supplierName, it.invoiceNumber,
                    it.invoicePhotoUri, it.status.name, it.subtotalPaise, it.taxPaise, it.discountPaise,
                    it.grandTotalPaise, it.notes, it.orderDate, it.receivedDate
                )
            },
            purchaseOrderItems = dao.getAllPurchaseOrderItemsSnapshot().map {
                PurchaseOrderItemDto(
                    it.id, it.purchaseOrderId, it.itemId, it.itemName, it.categoryIfNew, it.unitName,
                    it.orderedQtyScaled, it.receivedQtyScaled, it.unitCostPaise, it.gstPercentScaled,
                    it.lineTotalPaise, it.batchCode, it.expiryDate
                )
            },
            outboundTransactions = dao.getAllOutboundTransactionsSnapshot().map {
                OutboundTransactionDto(
                    it.id, it.storeId, it.refNumber, it.partyId, it.purposeTag, it.paymentMode.name,
                    it.isWholesale, it.subtotalPaise, it.discountPaise, it.taxPaise, it.grandTotalPaise,
                    it.totalCostPaise, it.isReversed, it.note, it.createdBy, it.timestamp
                )
            },
            outboundLineItems = dao.getAllOutboundLineItemsSnapshot().map {
                OutboundLineItemDto(
                    it.id, it.transactionId, it.itemId, it.itemName, it.unitName, it.qtyScaled, it.unitPricePaise,
                    it.unitCostPaise, it.gstPercentScaled, it.lineSubtotalPaise, it.lineDiscountPaise,
                    it.lineTaxPaise, it.lineTotalPaise, it.lineCostPaise, it.batchId, it.serialId
                )
            },
            stockApprovals = dao.getAllStockApprovalsSnapshot().map {
                StockApprovalDto(
                    it.id, it.storeId, it.itemId, it.itemName, it.requestedBy, it.deltaQtyScaled,
                    it.reason, it.comment, it.status.name, it.createdAt, it.resolvedAt
                )
            }
        )
        return encodePayload(payload, password)
    }

    suspend fun restoreDatabase(
        database: AppDatabase,
        payload: BackupPayload,
        mode: RestoreMode,
        activeStoreId: Long
    ): Pair<Long, String> = database.withTransaction {
        require(payload.stores.isNotEmpty()) { "Backup contains no stores." }
        val dao = database.inventoryDao()
        val sqlDb = database.openHelper.writableDatabase

        when (mode) {
            RestoreMode.ALL_STORES -> {
                val tables = listOf(
                    "outbound_line_items", "outbound_transactions",
                    "purchase_order_items", "purchase_orders",
                    "stock_approvals", "stock_ledger",
                    "bom_components", "item_serials", "item_batches",
                    "unit_conversions", "usage_purposes", "items", "parties", "stores"
                )
                tables.forEach { sqlDb.execSQL("DELETE FROM $it") }

                val partyMap = mutableMapOf<Long, Long>()
                payload.parties.forEach { p ->
                    val newId = dao.insertParty(
                        PartyEntity(
                            name = p.name,
                            type = runCatching { PartyType.valueOf(p.type) }.getOrDefault(PartyType.BOTH),
                            phone = p.phone, email = p.email, address = p.address,
                            gstNumber = p.gstNumber, creditLimitPaise = p.creditLimitPaise,
                            currentBalancePaise = p.currentBalancePaise
                        )
                    )
                    partyMap[p.id] = newId
                }

                var firstStoreId = 1L
                payload.stores.forEachIndexed { idx, s ->
                    val targetId = restoreSingleStore(database, payload, s, null, partyMap, null)
                    if (idx == 0) firstStoreId = targetId
                }
                firstStoreId to "Restored all ${payload.stores.size} store(s) (${payload.items.size} items)."
            }

            RestoreMode.CURRENT_STORE -> {
                val sourceStore = payload.stores.firstOrNull { it.id == activeStoreId } ?: payload.stores.first()
                sqlDb.execSQL("DELETE FROM outbound_line_items WHERE transactionId IN (SELECT id FROM outbound_transactions WHERE storeId = ?)", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM outbound_transactions WHERE storeId = ?", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM purchase_order_items WHERE purchaseOrderId IN (SELECT id FROM purchase_orders WHERE storeId = ?)", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM purchase_orders WHERE storeId = ?", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM stock_approvals WHERE storeId = ?", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM stock_ledger WHERE storeId = ?", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM bom_components WHERE parentItemId IN (SELECT id FROM items WHERE storeId = ?)", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM item_serials WHERE itemId IN (SELECT id FROM items WHERE storeId = ?)", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM item_batches WHERE storeId = ?", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM unit_conversions WHERE itemId IN (SELECT id FROM items WHERE storeId = ?)", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM usage_purposes WHERE storeId = ?", arrayOf(activeStoreId))
                sqlDb.execSQL("DELETE FROM items WHERE storeId = ?", arrayOf(activeStoreId))

                restoreSingleStore(database, payload, sourceStore, activeStoreId, emptyMap(), null)
                activeStoreId to "Replaced current store with \"${sourceStore.name}\" data."
            }

            RestoreMode.NEW_STORE -> {
                val sourceStore = payload.stores.first()
                val newName = "${sourceStore.name} (Imported)"
                val newStoreId = restoreSingleStore(database, payload, sourceStore, null, emptyMap(), newName)
                newStoreId to "Imported \"${newName}\" as a new store."
            }
        }
    }

    private suspend fun restoreSingleStore(
        database: AppDatabase,
        payload: BackupPayload,
        sourceStore: StoreDto,
        existingTargetStoreId: Long?,
        partyIdMap: Map<Long, Long>,
        overrideName: String?
    ): Long {
        val dao = database.inventoryDao()
        val targetStoreId = existingTargetStoreId ?: dao.insertStore(
            StoreEntity(
                name = overrideName ?: sourceStore.name,
                location = sourceStore.location,
                managerName = sourceStore.managerName,
                mode = runCatching { WorkspaceMode.valueOf(sourceStore.mode) }.getOrDefault(WorkspaceMode.COMMERCIAL),
                defaultCostingMethod = runCatching { CostingMethod.valueOf(sourceStore.defaultCostingMethod) }.getOrDefault(CostingMethod.WEIGHTED_AVG),
                managerPinHash = sourceStore.managerPinHash,
                createdAt = sourceStore.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        )

        payload.usagePurposes.filter { it.storeId == sourceStore.id }.forEach { up ->
            dao.insertUsagePurpose(UsagePurposeEntity(storeId = targetStoreId, name = up.name, isWastage = up.isWastage))
        }

        val itemMap = mutableMapOf<Long, Long>()
        payload.items.filter { it.storeId == sourceStore.id }.forEach { i ->
            val newId = dao.insertItem(
                ItemEntity(
                    storeId = targetStoreId, name = i.name, sku = i.sku, barcode = i.barcode,
                    category = i.category, baseUnit = i.baseUnit, imageUri = i.imageUri,
                    description = i.description, cachedQtyScaled = i.cachedQtyScaled, minQtyScaled = i.minQtyScaled,
                    avgCostPaise = i.avgCostPaise, retailPricePaise = i.retailPricePaise,
                    wholesalePricePaise = i.wholesalePricePaise, gstPercentScaled = i.gstPercentScaled,
                    costingMethod = runCatching { CostingMethod.valueOf(i.costingMethod) }.getOrDefault(CostingMethod.WEIGHTED_AVG),
                    trackBatches = i.trackBatches, trackSerials = i.trackSerials, isQuickUse = i.isQuickUse,
                    createdAt = i.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            )
            itemMap[i.id] = newId
        }

        payload.unitConversions.forEach { uc ->
            val mappedItem = itemMap[uc.itemId] ?: return@forEach
            dao.insertUnitConversion(UnitConversionEntity(itemId = mappedItem, unitName = uc.unitName, factorToBaseScaled = uc.factorToBaseScaled, barcode = uc.barcode))
        }

        val batchMap = mutableMapOf<Long, Long>()
        payload.batches.filter { it.storeId == sourceStore.id }.forEach { b ->
            val mappedItem = itemMap[b.itemId] ?: return@forEach
            val newId = dao.insertBatch(
                ItemBatchEntity(
                    itemId = mappedItem, storeId = targetStoreId, batchCode = b.batchCode,
                    purchaseDate = b.purchaseDate, expiryDate = b.expiryDate,
                    unitCostPaise = b.unitCostPaise, initialQtyScaled = b.initialQtyScaled,
                    remainingQtyScaled = b.remainingQtyScaled
                )
            )
            batchMap[b.id] = newId
        }

        val serialMap = mutableMapOf<Long, Long>()
        payload.serials.forEach { s ->
            val mappedItem = itemMap[s.itemId] ?: return@forEach
            val uniqueSerial = if (existingTargetStoreId == null && dao.getSerialByNumber(s.serialNumber) != null) {
                "${s.serialNumber}-$targetStoreId"
            } else s.serialNumber
            runCatching {
                val newId = dao.insertSerial(
                    ItemSerialEntity(
                        itemId = mappedItem, batchId = s.batchId?.let { batchMap[it] },
                        serialNumber = uniqueSerial, unitCostPaise = s.unitCostPaise, isSoldOrIssued = s.isSoldOrIssued
                    )
                )
                serialMap[s.id] = newId
            }
        }

        payload.bomComponents.forEach { bc ->
            val parent = itemMap[bc.parentItemId] ?: return@forEach
            val comp = itemMap[bc.componentItemId] ?: return@forEach
            dao.insertBomComponent(BomComponentEntity(parentItemId = parent, componentItemId = comp, requiredQtyScaled = bc.requiredQtyScaled))
        }

        payload.stockLedger.filter { it.storeId == sourceStore.id }.forEach { l ->
            val mappedItem = itemMap[l.itemId] ?: return@forEach
            dao.insertLedgerEntry(
                StockLedgerEntity(
                    storeId = targetStoreId, itemId = mappedItem,
                    batchId = l.batchId?.let { batchMap[it] },
                    serialId = l.serialId?.let { serialMap[it] },
                    type = runCatching { LedgerType.valueOf(l.type) }.getOrDefault(LedgerType.AUDIT_ADJUSTMENT),
                    debitQtyScaled = l.debitQtyScaled, creditQtyScaled = l.creditQtyScaled,
                    unitCostPaise = l.unitCostPaise, unitPricePaise = l.unitPricePaise,
                    referenceId = l.referenceId, purposeOrParty = l.purposeOrParty, note = l.note,
                    reversalOfLedgerId = null, createdBy = l.createdBy, timestamp = l.timestamp
                )
            )
        }

        val poMap = mutableMapOf<Long, Long>()
        payload.purchaseOrders.filter { it.storeId == sourceStore.id }.forEach { po ->
            val newId = dao.insertPurchaseOrder(
                PurchaseOrderEntity(
                    storeId = targetStoreId, poNumber = po.poNumber,
                    supplierPartyId = po.supplierPartyId?.let { partyIdMap[it] },
                    supplierName = po.supplierName, invoiceNumber = po.invoiceNumber,
                    invoicePhotoUri = po.invoicePhotoUri,
                    status = runCatching { OrderStatus.valueOf(po.status) }.getOrDefault(OrderStatus.PENDING),
                    subtotalPaise = po.subtotalPaise, taxPaise = po.taxPaise, discountPaise = po.discountPaise,
                    grandTotalPaise = po.grandTotalPaise, notes = po.notes,
                    orderDate = po.orderDate, receivedDate = po.receivedDate
                )
            )
            poMap[po.id] = newId
        }
        payload.purchaseOrderItems.forEach { poi ->
            val mappedPo = poMap[poi.purchaseOrderId] ?: return@forEach
            dao.insertPurchaseOrderItem(
                PurchaseOrderItemEntity(
                    purchaseOrderId = mappedPo, itemId = poi.itemId?.let { itemMap[it] },
                    itemName = poi.itemName, categoryIfNew = poi.categoryIfNew, unitName = poi.unitName,
                    orderedQtyScaled = poi.orderedQtyScaled, receivedQtyScaled = poi.receivedQtyScaled,
                    unitCostPaise = poi.unitCostPaise, gstPercentScaled = poi.gstPercentScaled,
                    lineTotalPaise = poi.lineTotalPaise, batchCode = poi.batchCode, expiryDate = poi.expiryDate
                )
            )
        }

        val txMap = mutableMapOf<Long, Long>()
        payload.outboundTransactions.filter { it.storeId == sourceStore.id }.forEach { tx ->
            val uniqueRef = if (dao.getOutboundByRefNumber(tx.refNumber) != null) "${tx.refNumber}-S$targetStoreId" else tx.refNumber
            val newId = dao.insertOutboundTransaction(
                OutboundTransactionEntity(
                    storeId = targetStoreId, refNumber = uniqueRef,
                    partyId = tx.partyId?.let { partyIdMap[it] },
                    purposeTag = tx.purposeTag,
                    paymentMode = runCatching { PaymentMode.valueOf(tx.paymentMode) }.getOrDefault(PaymentMode.CASH),
                    isWholesale = tx.isWholesale, subtotalPaise = tx.subtotalPaise, discountPaise = tx.discountPaise,
                    taxPaise = tx.taxPaise, grandTotalPaise = tx.grandTotalPaise, totalCostPaise = tx.totalCostPaise,
                    isReversed = tx.isReversed, note = tx.note, createdBy = tx.createdBy, timestamp = tx.timestamp
                )
            )
            txMap[tx.id] = newId
        }
        payload.outboundLineItems.forEach { oli ->
            val mappedTx = txMap[oli.transactionId] ?: return@forEach
            val mappedItem = itemMap[oli.itemId] ?: return@forEach
            dao.insertOutboundLineItems(
                listOf(
                    OutboundLineItemEntity(
                        transactionId = mappedTx, itemId = mappedItem, itemName = oli.itemName,
                        unitName = oli.unitName, qtyScaled = oli.qtyScaled, unitPricePaise = oli.unitPricePaise,
                        unitCostPaise = oli.unitCostPaise, gstPercentScaled = oli.gstPercentScaled,
                        lineSubtotalPaise = oli.lineSubtotalPaise, lineDiscountPaise = oli.lineDiscountPaise,
                        lineTaxPaise = oli.lineTaxPaise, lineTotalPaise = oli.lineTotalPaise,
                        lineCostPaise = oli.lineCostPaise, batchId = oli.batchId?.let { batchMap[it] },
                        serialId = oli.serialId?.let { serialMap[it] }
                    )
                )
            )
        }

        payload.stockApprovals.filter { it.storeId == sourceStore.id }.forEach { sa ->
            val mappedItem = itemMap[sa.itemId] ?: return@forEach
            dao.insertApproval(
                StockApprovalEntity(
                    storeId = targetStoreId, itemId = mappedItem, itemName = sa.itemName,
                    requestedBy = sa.requestedBy, deltaQtyScaled = sa.deltaQtyScaled,
                    reason = sa.reason, comment = sa.comment,
                    status = runCatching { ApprovalStatus.valueOf(sa.status) }.getOrDefault(ApprovalStatus.PENDING),
                    createdAt = sa.createdAt, resolvedAt = sa.resolvedAt
                )
            )
        }

        return targetStoreId
    }
}
