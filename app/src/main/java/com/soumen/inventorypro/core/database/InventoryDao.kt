package com.soumen.inventorypro.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.soumen.inventorypro.core.model.ApprovalStatus
import com.soumen.inventorypro.core.model.MrStatus
import com.soumen.inventorypro.core.model.OrderStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {

    // --- Stores ---
    @Query("SELECT * FROM stores ORDER BY createdAt ASC, id ASC")
    fun observeStores(): Flow<List<StoreEntity>>

    @Query("SELECT * FROM stores WHERE id = :storeId LIMIT 1")
    fun observeStoreById(storeId: Long): Flow<StoreEntity?>

    @Query("SELECT * FROM stores WHERE id = :storeId LIMIT 1")
    suspend fun getStoreById(storeId: Long): StoreEntity?

    @Query("SELECT COUNT(*) FROM stores")
    suspend fun getStoreCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStore(store: StoreEntity): Long

    @Update
    suspend fun updateStore(store: StoreEntity)

    @Delete
    suspend fun deleteStore(store: StoreEntity)

    // --- Categories (2-Level Hierarchy: Main -> Sub) ---
    @Query("SELECT * FROM categories WHERE storeId = :storeId ORDER BY CASE WHEN parentId IS NULL THEN 0 ELSE 1 END, sortOrder ASC, name ASC")
    fun observeCategoriesForStore(storeId: Long): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE storeId = :storeId ORDER BY CASE WHEN parentId IS NULL THEN 0 ELSE 1 END, sortOrder ASC, name ASC")
    suspend fun getCategoriesForStore(storeId: Long): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: Long): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories WHERE storeId = :storeId")
    suspend fun getCategoryCount(storeId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategories(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE parentId = :parentId")
    suspend fun deleteSubCategories(parentId: Long)

    @Query("UPDATE items SET category = :newName WHERE storeId = :storeId AND category = :oldName")
    suspend fun renameItemMainCategory(storeId: Long, oldName: String, newName: String)

    @Query("UPDATE items SET subCategory = :newName WHERE storeId = :storeId AND subCategory = :oldName")
    suspend fun renameItemSubCategory(storeId: Long, oldName: String, newName: String)

    // --- Items ---
    @Query("SELECT * FROM items WHERE storeId = :storeId ORDER BY name ASC")
    fun observeItems(storeId: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE storeId = :storeId AND isQuickUse = 1 ORDER BY name ASC")
    fun observeQuickUseItems(storeId: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE storeId = :storeId AND cachedQtyScaled <= minQtyScaled ORDER BY name ASC")
    fun observeLowStockItems(storeId: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :itemId LIMIT 1")
    fun observeItemById(itemId: Long): Flow<ItemEntity?>

    @Query("SELECT * FROM items WHERE id = :itemId LIMIT 1")
    suspend fun getItemById(itemId: Long): ItemEntity?

    @Query("SELECT * FROM items WHERE storeId = :storeId AND (barcode = :code OR sku = :code) LIMIT 1")
    suspend fun findItemByCode(storeId: Long, code: String): ItemEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItem(item: ItemEntity): Long

    @Update
    suspend fun updateItem(item: ItemEntity)

    @Delete
    suspend fun deleteItem(item: ItemEntity)

    @Query("UPDATE items SET cachedQtyScaled = :newQtyScaled, avgCostPaise = :newAvgCostPaise WHERE id = :itemId")
    suspend fun updateItemStockAndCost(itemId: Long, newQtyScaled: Long, newAvgCostPaise: Long)

    @Query("UPDATE items SET cachedQtyScaled = :newQtyScaled WHERE id = :itemId")
    suspend fun updateItemQty(itemId: Long, newQtyScaled: Long)

    // --- Unit Conversions ---
    @Query("SELECT * FROM unit_conversions WHERE itemId = :itemId ORDER BY factorToBaseScaled ASC")
    fun observeUnitConversions(itemId: Long): Flow<List<UnitConversionEntity>>

    @Query("SELECT * FROM unit_conversions WHERE barcode = :barcode LIMIT 1")
    suspend fun findUnitConversionByBarcode(barcode: String): UnitConversionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUnitConversion(conversion: UnitConversionEntity): Long

    @Delete
    suspend fun deleteUnitConversion(conversion: UnitConversionEntity)

    // --- Batches ---
    @Query("SELECT * FROM item_batches WHERE itemId = :itemId ORDER BY CASE WHEN expiryDate IS NULL THEN 1 ELSE 0 END, expiryDate ASC, purchaseDate ASC, id ASC")
    fun observeBatchesForItem(itemId: Long): Flow<List<ItemBatchEntity>>

    @Query("SELECT * FROM item_batches WHERE storeId = :storeId AND remainingQtyScaled > 0 AND expiryDate IS NOT NULL AND expiryDate <= :cutoffEpochMillis ORDER BY expiryDate ASC")
    fun observeExpiringBatches(storeId: Long, cutoffEpochMillis: Long): Flow<List<ItemBatchEntity>>

    @Query("SELECT * FROM item_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatchById(batchId: Long): ItemBatchEntity?

    @Query("SELECT * FROM item_batches WHERE itemId = :itemId AND storeId = :storeId AND remainingQtyScaled > 0 ORDER BY CASE WHEN expiryDate IS NULL THEN 1 ELSE 0 END, expiryDate ASC, purchaseDate ASC, id ASC")
    suspend fun getAvailableBatchesFefo(itemId: Long, storeId: Long): List<ItemBatchEntity>

    @Query("SELECT * FROM item_batches WHERE itemId = :itemId AND storeId = :storeId AND remainingQtyScaled > 0 ORDER BY purchaseDate ASC, id ASC")
    suspend fun getAvailableBatchesFifo(itemId: Long, storeId: Long): List<ItemBatchEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBatch(batch: ItemBatchEntity): Long

    @Query("UPDATE item_batches SET remainingQtyScaled = :remainingQtyScaled WHERE id = :batchId")
    suspend fun updateBatchRemainingQty(batchId: Long, remainingQtyScaled: Long)

    // --- Serials ---
    @Query("SELECT * FROM item_serials WHERE itemId = :itemId ORDER BY isSoldOrIssued ASC, id ASC")
    fun observeSerialsForItem(itemId: Long): Flow<List<ItemSerialEntity>>

    @Query("SELECT * FROM item_serials WHERE id = :serialId LIMIT 1")
    suspend fun getSerialById(serialId: Long): ItemSerialEntity?

    @Query("SELECT * FROM item_serials WHERE serialNumber = :serialNumber LIMIT 1")
    suspend fun getSerialByNumber(serialNumber: String): ItemSerialEntity?

    @Query("SELECT * FROM item_serials WHERE itemId = :itemId AND isSoldOrIssued = 0 ORDER BY id ASC")
    suspend fun getAvailableSerials(itemId: Long): List<ItemSerialEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSerial(serial: ItemSerialEntity): Long

    @Query("UPDATE item_serials SET isSoldOrIssued = :isSoldOrIssued WHERE id = :serialId")
    suspend fun updateSerialStatus(serialId: Long, isSoldOrIssued: Boolean)

    // --- BOM Components ---
    @Query("SELECT * FROM bom_components WHERE parentItemId = :parentItemId ORDER BY id ASC")
    fun observeBomComponents(parentItemId: Long): Flow<List<BomComponentEntity>>

    @Query("SELECT * FROM bom_components WHERE parentItemId = :parentItemId ORDER BY id ASC")
    suspend fun getBomComponents(parentItemId: Long): List<BomComponentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBomComponent(component: BomComponentEntity): Long

    @Delete
    suspend fun deleteBomComponent(component: BomComponentEntity)

    // --- Parties ---
    @Query("SELECT * FROM parties ORDER BY name ASC")
    fun observeParties(): Flow<List<PartyEntity>>

    @Query("SELECT * FROM parties WHERE id = :partyId LIMIT 1")
    suspend fun getPartyById(partyId: Long): PartyEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertParty(party: PartyEntity): Long

    @Update
    suspend fun updateParty(party: PartyEntity)

    @Delete
    suspend fun deleteParty(party: PartyEntity)

    @Query("UPDATE parties SET currentBalancePaise = :balancePaise WHERE id = :partyId")
    suspend fun updatePartyBalance(partyId: Long, balancePaise: Long)

    // --- Usage Purposes ---
    @Query("SELECT * FROM usage_purposes WHERE storeId = :storeId ORDER BY isWastage ASC, name ASC")
    fun observeUsagePurposes(storeId: Long): Flow<List<UsagePurposeEntity>>

    @Query("SELECT COUNT(*) FROM usage_purposes WHERE storeId = :storeId")
    suspend fun getUsagePurposeCount(storeId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUsagePurpose(purpose: UsagePurposeEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUsagePurposes(purposes: List<UsagePurposeEntity>)

    @Delete
    suspend fun deleteUsagePurpose(purpose: UsagePurposeEntity)

    // --- Immutable Stock Ledger (INSERT + READ ONLY; NO UPDATE / NO DELETE) ---
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedgerEntry(entry: StockLedgerEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedgerEntries(entries: List<StockLedgerEntity>): List<Long>

    @Query("SELECT * FROM stock_ledger WHERE storeId = :storeId ORDER BY timestamp DESC, id DESC")
    fun observeLedger(storeId: Long): Flow<List<StockLedgerEntity>>

    @Query("SELECT * FROM stock_ledger WHERE itemId = :itemId ORDER BY timestamp DESC, id DESC")
    fun observeLedgerForItem(itemId: Long): Flow<List<StockLedgerEntity>>

    @Query("SELECT * FROM stock_ledger WHERE referenceId = :referenceId ORDER BY id ASC")
    suspend fun getLedgerEntriesByReference(referenceId: String): List<StockLedgerEntity>

    @Query("SELECT COUNT(*) FROM stock_ledger WHERE reversalOfLedgerId = :ledgerId")
    suspend fun countReversalsForLedgerId(ledgerId: Long): Int

    // --- Purchase Orders ---
    @Query("SELECT * FROM purchase_orders WHERE storeId = :storeId ORDER BY orderDate DESC, id DESC")
    fun observePurchaseOrders(storeId: Long): Flow<List<PurchaseOrderEntity>>

    @Query("SELECT * FROM purchase_orders WHERE id = :poId LIMIT 1")
    suspend fun getPurchaseOrderById(poId: Long): PurchaseOrderEntity?

    @Query("SELECT * FROM purchase_orders WHERE storeId = :storeId AND invoiceNumber = :invoiceNumber AND invoiceNumber != ''")
    suspend fun findPurchaseOrdersByInvoice(storeId: Long, invoiceNumber: String): List<PurchaseOrderEntity>

    @Query("SELECT * FROM purchase_order_items WHERE purchaseOrderId = :poId ORDER BY id ASC")
    fun observePurchaseOrderItems(poId: Long): Flow<List<PurchaseOrderItemEntity>>

    @Query("SELECT * FROM purchase_order_items WHERE purchaseOrderId = :poId ORDER BY id ASC")
    suspend fun getPurchaseOrderItems(poId: Long): List<PurchaseOrderItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseOrder(order: PurchaseOrderEntity): Long

    @Update
    suspend fun updatePurchaseOrder(order: PurchaseOrderEntity)

    @Query("UPDATE purchase_orders SET status = :status, receivedDate = :receivedDate WHERE id = :poId")
    suspend fun updatePurchaseOrderStatus(poId: Long, status: OrderStatus, receivedDate: Long?)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseOrderItem(item: PurchaseOrderItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseOrderItems(items: List<PurchaseOrderItemEntity>)

    @Update
    suspend fun updatePurchaseOrderItem(item: PurchaseOrderItemEntity)

    @Query("SELECT * FROM purchase_orders WHERE storeId = :storeId AND (supplierPartyId = :vendorId OR LOWER(supplierName) = LOWER(:vendorName)) ORDER BY orderDate DESC, id DESC")
    suspend fun getPurchaseOrdersForVendor(storeId: Long, vendorId: Long, vendorName: String): List<PurchaseOrderEntity>

    @Query("SELECT * FROM purchase_order_items WHERE purchaseOrderId IN (SELECT id FROM purchase_orders WHERE storeId = :storeId) ORDER BY id DESC")
    suspend fun getAllPurchaseOrderItemsForStore(storeId: Long): List<PurchaseOrderItemEntity>

    // --- Material Requisitions (MR) ---
    @Query("SELECT * FROM material_requisitions WHERE storeId = :storeId ORDER BY createdAt DESC, id DESC")
    fun observeMaterialRequisitions(storeId: Long): Flow<List<MaterialRequisitionEntity>>

    @Query("SELECT * FROM material_requisitions WHERE storeId = :storeId ORDER BY createdAt DESC, id DESC")
    suspend fun getAllMaterialRequisitionsForStore(storeId: Long): List<MaterialRequisitionEntity>

    @Query("SELECT * FROM material_requisitions WHERE storeId = :storeId AND status = :status ORDER BY createdAt DESC, id DESC")
    fun observeMaterialRequisitionsByStatus(storeId: Long, status: MrStatus): Flow<List<MaterialRequisitionEntity>>

    @Query("SELECT * FROM material_requisitions WHERE id = :mrId LIMIT 1")
    suspend fun getMaterialRequisitionById(mrId: Long): MaterialRequisitionEntity?

    @Query("SELECT COUNT(*) FROM material_requisitions WHERE storeId = :storeId")
    suspend fun getMaterialRequisitionCount(storeId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMaterialRequisition(mr: MaterialRequisitionEntity): Long

    @Update
    suspend fun updateMaterialRequisition(mr: MaterialRequisitionEntity)

    @Delete
    suspend fun deleteMaterialRequisition(mr: MaterialRequisitionEntity)

    @Query("SELECT * FROM material_requisition_items WHERE mrId = :mrId ORDER BY id ASC")
    fun observeMrItems(mrId: Long): Flow<List<MaterialRequisitionItemEntity>>

    @Query("SELECT * FROM material_requisition_items WHERE mrId = :mrId ORDER BY id ASC")
    suspend fun getMrItems(mrId: Long): List<MaterialRequisitionItemEntity>

    @Query("SELECT * FROM material_requisition_items WHERE mrId IN (SELECT id FROM material_requisitions WHERE storeId = :storeId) ORDER BY id ASC")
    fun observeAllMrItemsForStore(storeId: Long): Flow<List<MaterialRequisitionItemEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMrItem(item: MaterialRequisitionItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMrItems(items: List<MaterialRequisitionItemEntity>)

    @Update
    suspend fun updateMrItem(item: MaterialRequisitionItemEntity)

    @Delete
    suspend fun deleteMrItem(item: MaterialRequisitionItemEntity)

    @Query("DELETE FROM material_requisition_items WHERE mrId = :mrId")
    suspend fun clearMrItems(mrId: Long)

    // --- Outbound Transactions ---
    @Query("SELECT * FROM outbound_transactions WHERE storeId = :storeId ORDER BY timestamp DESC, id DESC")
    fun observeOutboundTransactions(storeId: Long): Flow<List<OutboundTransactionEntity>>

    @Query("SELECT * FROM outbound_transactions WHERE id = :transactionId LIMIT 1")
    suspend fun getOutboundTransactionById(transactionId: Long): OutboundTransactionEntity?

    @Query("SELECT * FROM outbound_transactions WHERE refNumber = :refNumber LIMIT 1")
    suspend fun getOutboundByRefNumber(refNumber: String): OutboundTransactionEntity?

    @Query("SELECT * FROM outbound_line_items WHERE transactionId = :transactionId ORDER BY id ASC")
    fun observeOutboundLineItems(transactionId: Long): Flow<List<OutboundLineItemEntity>>

    @Query("SELECT * FROM outbound_line_items WHERE transactionId = :transactionId ORDER BY id ASC")
    suspend fun getOutboundLineItems(transactionId: Long): List<OutboundLineItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOutboundTransaction(transaction: OutboundTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOutboundLineItems(items: List<OutboundLineItemEntity>)

    @Query("UPDATE outbound_transactions SET isReversed = :isReversed WHERE id = :transactionId")
    suspend fun markOutboundReversed(transactionId: Long, isReversed: Boolean)

    // --- Stock Approvals ---
    @Query("SELECT * FROM stock_approvals WHERE storeId = :storeId ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END, createdAt DESC")
    fun observeApprovals(storeId: Long): Flow<List<StockApprovalEntity>>

    @Query("SELECT * FROM stock_approvals WHERE storeId = :storeId AND status = :status ORDER BY createdAt DESC")
    fun observeApprovalsByStatus(storeId: Long, status: ApprovalStatus): Flow<List<StockApprovalEntity>>

    @Query("SELECT * FROM stock_approvals WHERE id = :approvalId LIMIT 1")
    suspend fun getApprovalById(approvalId: Long): StockApprovalEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertApproval(approval: StockApprovalEntity): Long

    @Query("SELECT * FROM stock_ledger WHERE itemId = :itemId AND type IN ('PURCHASE_IN', 'OPENING_STOCK') ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun getLastStockInForItem(itemId: Long): StockLedgerEntity?

    @Query("SELECT * FROM stock_ledger WHERE itemId = :itemId AND type IN ('SALE_OUT', 'CONSUMPTION_OUT', 'WASTAGE_OUT', 'PRODUCTION_CONSUME', 'TRANSFER_OUT') ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun getLastStockOutForItem(itemId: Long): StockLedgerEntity?

    @Query("SELECT * FROM item_batches WHERE storeId = :storeId ORDER BY CASE WHEN expiryDate IS NULL THEN 1 ELSE 0 END, expiryDate ASC, purchaseDate ASC, id ASC")
    fun observeAllBatchesForStore(storeId: Long): Flow<List<ItemBatchEntity>>

    @Query("SELECT * FROM item_batches WHERE storeId = :storeId ORDER BY CASE WHEN expiryDate IS NULL THEN 1 ELSE 0 END, expiryDate ASC")
    suspend fun getAllBatchesForStore(storeId: Long): List<ItemBatchEntity>

    @Query("SELECT * FROM unit_conversions WHERE itemId IN (SELECT id FROM items WHERE storeId = :storeId) ORDER BY factorToBaseScaled ASC")
    fun observeAllUnitConversionsForStore(storeId: Long): Flow<List<UnitConversionEntity>>

    @Query("SELECT * FROM unit_conversions WHERE itemId = :itemId ORDER BY factorToBaseScaled ASC")
    suspend fun getUnitConversionsForItem(itemId: Long): List<UnitConversionEntity>

    @Query("SELECT * FROM bom_components WHERE parentItemId IN (SELECT id FROM items WHERE storeId = :storeId)")
    fun observeAllBomComponentsForStore(storeId: Long): Flow<List<BomComponentEntity>>

    @Query("SELECT * FROM items WHERE storeId = :storeId ORDER BY name ASC")
    suspend fun getAllItemsForStore(storeId: Long): List<ItemEntity>

    @Query("SELECT * FROM stock_ledger WHERE storeId = :storeId ORDER BY timestamp DESC, id DESC")
    suspend fun getAllLedgerForStore(storeId: Long): List<StockLedgerEntity>

    @Query("SELECT * FROM purchase_orders WHERE storeId = :storeId ORDER BY orderDate DESC, id DESC")
    suspend fun getAllPurchaseOrdersForStore(storeId: Long): List<PurchaseOrderEntity>

    @Query("SELECT * FROM outbound_transactions WHERE storeId = :storeId ORDER BY timestamp DESC, id DESC")
    suspend fun getAllOutboundTransactionsForStore(storeId: Long): List<OutboundTransactionEntity>

    @Query("SELECT * FROM outbound_line_items WHERE transactionId IN (SELECT id FROM outbound_transactions WHERE storeId = :storeId)")
    suspend fun getAllOutboundLineItemsForStore(storeId: Long): List<OutboundLineItemEntity>

    @Query("SELECT * FROM stock_ledger WHERE storeId = :storeId AND timestamp >= :sinceMillis ORDER BY timestamp DESC, id DESC")
    fun observeLedgerSince(storeId: Long, sinceMillis: Long): Flow<List<StockLedgerEntity>>

    @Query("SELECT * FROM outbound_line_items WHERE transactionId IN (SELECT id FROM outbound_transactions WHERE storeId = :storeId)")
    fun observeAllOutboundLineItemsForStore(storeId: Long): Flow<List<OutboundLineItemEntity>>

    @Query("UPDATE stock_approvals SET status = :status, resolvedAt = :resolvedAt WHERE id = :approvalId")
    suspend fun updateApprovalStatus(approvalId: Long, status: ApprovalStatus, resolvedAt: Long)

    @Query("UPDATE stores SET managerPinHash = :pinHash WHERE id = :storeId")
    suspend fun updateStorePinHash(storeId: Long, pinHash: String?)

    // --- Backup Snapshot Read Queries ---
    @Query("SELECT * FROM stores ORDER BY id ASC")
    suspend fun getAllStoresSnapshot(): List<StoreEntity>

    @Query("SELECT * FROM items ORDER BY id ASC")
    suspend fun getAllItemsSnapshot(): List<ItemEntity>

    @Query("SELECT * FROM unit_conversions ORDER BY id ASC")
    suspend fun getAllUnitConversionsSnapshot(): List<UnitConversionEntity>

    @Query("SELECT * FROM item_batches ORDER BY id ASC")
    suspend fun getAllBatchesSnapshot(): List<ItemBatchEntity>

    @Query("SELECT * FROM item_serials ORDER BY id ASC")
    suspend fun getAllSerialsSnapshot(): List<ItemSerialEntity>

    @Query("SELECT * FROM bom_components ORDER BY id ASC")
    suspend fun getAllBomComponentsSnapshot(): List<BomComponentEntity>

    @Query("SELECT * FROM parties ORDER BY id ASC")
    suspend fun getAllPartiesSnapshot(): List<PartyEntity>

    @Query("SELECT * FROM usage_purposes ORDER BY id ASC")
    suspend fun getAllUsagePurposesSnapshot(): List<UsagePurposeEntity>

    @Query("SELECT * FROM stock_ledger ORDER BY id ASC")
    suspend fun getAllStockLedgerSnapshot(): List<StockLedgerEntity>

    @Query("SELECT * FROM purchase_orders ORDER BY id ASC")
    suspend fun getAllPurchaseOrdersSnapshot(): List<PurchaseOrderEntity>

    @Query("SELECT * FROM purchase_order_items ORDER BY id ASC")
    suspend fun getAllPurchaseOrderItemsSnapshot(): List<PurchaseOrderItemEntity>

    @Query("SELECT * FROM outbound_transactions ORDER BY id ASC")
    suspend fun getAllOutboundTransactionsSnapshot(): List<OutboundTransactionEntity>

    @Query("SELECT * FROM outbound_line_items ORDER BY id ASC")
    suspend fun getAllOutboundLineItemsSnapshot(): List<OutboundLineItemEntity>

    @Query("SELECT * FROM stock_approvals ORDER BY id ASC")
    suspend fun getAllStockApprovalsSnapshot(): List<StockApprovalEntity>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAllCategoriesSnapshot(): List<CategoryEntity>

    @Query("SELECT * FROM material_requisitions ORDER BY id ASC")
    suspend fun getAllMaterialRequisitionsSnapshot(): List<MaterialRequisitionEntity>

    @Query("SELECT * FROM material_requisition_items ORDER BY id ASC")
    suspend fun getAllMrItemsSnapshot(): List<MaterialRequisitionItemEntity>
}
