package com.soumen.inventorypro.feature.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.database.PurchaseOrderItemEntity
import com.soumen.inventorypro.core.database.StockInRequest
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.state.AppStateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PoLineDraft(
    val existingItemId: Long?,
    val itemName: String,
    val categoryIfNew: String?,
    val subCategoryIfNew: String? = null,
    val unitName: String,
    val qtyScaled: Long,
    val unitCostPaise: Long,
    val gstPercentScaled: Long = 0L,
    val saveNewToInventoryImmediately: Boolean = false
)

data class PoDeliveryLineDraft(
    val poItem: PurchaseOrderItemEntity,
    val receivedQtyScaled: Long,
    val unitCostPaise: Long,
    val categoryForNew: String,
    val batchCode: String,
    val expiryDate: Long?
)

data class PoWithItems(
    val order: PurchaseOrderEntity,
    val items: List<PurchaseOrderItemEntity>
)

data class OrdersUiState(
    val pendingOrders: List<PoWithItems> = emptyList(),
    val historyOrders: List<PoWithItems> = emptyList(),
    val storeItems: List<ItemEntity> = emptyList(),
    val lowStockSuggestions: List<ItemEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModel(
    private val appState: AppStateViewModel,
    private val database: AppDatabase = appState.database,
    private val dao: InventoryDao = appState.dao,
    private val ledgerEngine: LedgerEngine = appState.ledgerEngine
) : ViewModel() {

    private val _orderReloadTick = MutableStateFlow(0)

    val uiState: StateFlow<OrdersUiState> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) {
                flowOf(OrdersUiState())
            } else {
                combine(
                    dao.observePurchaseOrders(store.id),
                    dao.observeItems(store.id),
                    _orderReloadTick
                ) { orders, items, _ ->
                    val grouped = orders.map { po ->
                        PoWithItems(order = po, items = dao.getPurchaseOrderItems(po.id))
                    }
                    OrdersUiState(
                        pendingOrders = grouped.filter {
                            it.order.status == OrderStatus.PENDING || it.order.status == OrderStatus.PARTIAL
                        },
                        historyOrders = grouped.filter {
                            it.order.status == OrderStatus.DELIVERED || it.order.status == OrderStatus.CANCELLED
                        },
                        storeItems = items,
                        lowStockSuggestions = items.filter { it.cachedQtyScaled <= it.minQtyScaled }
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OrdersUiState())

    fun saveOrder(
        editingPoId: Long?,
        supplierName: String,
        supplierPartyId: Long?,
        invoiceNumber: String,
        notes: String,
        lines: List<PoLineDraft>,
        onResult: (Boolean, String) -> Unit
    ) {
        val store = appState.activeStore.value ?: run {
            onResult(false, "No active store selected.")
            return
        }
        if (lines.isEmpty()) {
            onResult(false, "Add at least one item to the order.")
            return
        }

        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    val subtotalPaise = lines.sumOf { Precision.lineTotalPaise(it.qtyScaled, it.unitCostPaise) }
                    val taxPaise = lines.sumOf {
                        Precision.taxAmountPaise(
                            Precision.lineTotalPaise(it.qtyScaled, it.unitCostPaise),
                            it.gstPercentScaled
                        )
                    }
                    val grandTotalPaise = subtotalPaise + taxPaise

                    if (editingPoId == null) {
                        val existingCount = (uiState.value.pendingOrders.size + uiState.value.historyOrders.size) + 1
                        val poNumber = "PO-${existingCount.toString().padStart(4, '0')}"
                        val poId = dao.insertPurchaseOrder(
                            PurchaseOrderEntity(
                                storeId = store.id,
                                poNumber = poNumber,
                                supplierPartyId = supplierPartyId,
                                supplierName = supplierName.trim(),
                                invoiceNumber = invoiceNumber.trim(),
                                status = OrderStatus.PENDING,
                                subtotalPaise = subtotalPaise,
                                taxPaise = taxPaise,
                                grandTotalPaise = grandTotalPaise,
                                notes = notes.trim()
                            )
                        )
                        dao.insertPurchaseOrderItems(
                            lines.map { line ->
                                val resolvedId = if (line.existingItemId == null && line.saveNewToInventoryImmediately) {
                                    dao.insertItem(
                                        ItemEntity(
                                            storeId = store.id,
                                            name = line.itemName.trim(),
                                            category = line.categoryIfNew?.ifBlank { "General" } ?: "General",
                                            subCategory = line.subCategoryIfNew.orEmpty().trim(),
                                            baseUnit = line.unitName,
                                            avgCostPaise = line.unitCostPaise,
                                            gstPercentScaled = line.gstPercentScaled
                                        )
                                    )
                                } else line.existingItemId

                                PurchaseOrderItemEntity(
                                    purchaseOrderId = poId,
                                    itemId = resolvedId,
                                    itemName = line.itemName.trim(),
                                    categoryIfNew = if (resolvedId == null) line.categoryIfNew ?: "General" else null,
                                    subCategoryIfNew = if (resolvedId == null) line.subCategoryIfNew else null,
                                    unitName = line.unitName,
                                    orderedQtyScaled = line.qtyScaled,
                                    unitCostPaise = line.unitCostPaise,
                                    gstPercentScaled = line.gstPercentScaled,
                                    lineTotalPaise = Precision.lineTotalPaise(line.qtyScaled, line.unitCostPaise)
                                )
                            }
                        )
                        "Created $poNumber"
                    } else {
                        val existing = dao.getPurchaseOrderById(editingPoId)
                            ?: error("Purchase order not found.")
                        dao.updatePurchaseOrder(
                            existing.copy(
                                supplierPartyId = supplierPartyId,
                                supplierName = supplierName.trim(),
                                invoiceNumber = invoiceNumber.trim(),
                                subtotalPaise = subtotalPaise,
                                taxPaise = taxPaise,
                                grandTotalPaise = grandTotalPaise,
                                notes = notes.trim()
                            )
                        )
                        val existingItems = dao.getPurchaseOrderItems(editingPoId)
                        lines.forEach { draft ->
                            val match = existingItems.firstOrNull {
                                (draft.existingItemId != null && it.itemId == draft.existingItemId) ||
                                    it.itemName.equals(draft.itemName, ignoreCase = true)
                            }
                            if (match != null) {
                                dao.updatePurchaseOrderItem(
                                    match.copy(
                                        orderedQtyScaled = draft.qtyScaled,
                                        unitCostPaise = draft.unitCostPaise,
                                        unitName = draft.unitName,
                                        lineTotalPaise = Precision.lineTotalPaise(draft.qtyScaled, draft.unitCostPaise)
                                    )
                                )
                            } else {
                                val resolvedId = if (draft.existingItemId == null && draft.saveNewToInventoryImmediately) {
                                    dao.insertItem(
                                        ItemEntity(
                                            storeId = store.id,
                                            name = draft.itemName.trim(),
                                            category = draft.categoryIfNew?.ifBlank { "General" } ?: "General",
                                            subCategory = draft.subCategoryIfNew.orEmpty().trim(),
                                            baseUnit = draft.unitName,
                                            avgCostPaise = draft.unitCostPaise,
                                            gstPercentScaled = draft.gstPercentScaled
                                        )
                                    )
                                } else draft.existingItemId

                                dao.insertPurchaseOrderItem(
                                    PurchaseOrderItemEntity(
                                        purchaseOrderId = editingPoId,
                                        itemId = resolvedId,
                                        itemName = draft.itemName.trim(),
                                        categoryIfNew = if (resolvedId == null) draft.categoryIfNew ?: "General" else null,
                                        subCategoryIfNew = if (resolvedId == null) draft.subCategoryIfNew else null,
                                        unitName = draft.unitName,
                                        orderedQtyScaled = draft.qtyScaled,
                                        unitCostPaise = draft.unitCostPaise,
                                        gstPercentScaled = draft.gstPercentScaled,
                                        lineTotalPaise = Precision.lineTotalPaise(draft.qtyScaled, draft.unitCostPaise)
                                    )
                                )
                            }
                        }
                        "Updated ${existing.poNumber}"
                    }
                }
            }.onSuccess { msg ->
                _orderReloadTick.value++
                onResult(true, msg)
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to save order.")
            }
        }
    }

    fun confirmDelivery(
        po: PurchaseOrderEntity,
        lines: List<PoDeliveryLineDraft>,
        invoiceNumber: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    var allFull = true
                    var anyReceived = false

                    for (draft in lines) {
                        if (draft.receivedQtyScaled <= 0L) {
                            allFull = false
                            continue
                        }
                        anyReceived = true
                        if (draft.receivedQtyScaled < draft.poItem.orderedQtyScaled) {
                            allFull = false
                        }

                        val resolvedItemId = draft.poItem.itemId ?: dao.insertItem(
                            ItemEntity(
                                storeId = po.storeId,
                                name = draft.poItem.itemName.trim(),
                                category = draft.categoryForNew.ifBlank { "General" },
                                baseUnit = draft.poItem.unitName,
                                avgCostPaise = draft.unitCostPaise,
                                gstPercentScaled = draft.poItem.gstPercentScaled
                            )
                        )

                        val conv = dao.getUnitConversionsForItem(resolvedItemId)
                            .firstOrNull { it.unitName.equals(draft.poItem.unitName, ignoreCase = true) }
                        val baseQtyScaled = if (conv != null) {
                            Precision.convertToBaseQtyScaled(draft.receivedQtyScaled, conv.factorToBaseScaled)
                        } else {
                            draft.receivedQtyScaled
                        }

                        ledgerEngine.recordStockIn(
                            StockInRequest(
                                storeId = po.storeId,
                                itemId = resolvedItemId,
                                qtyScaled = baseQtyScaled,
                                unitCostPaise = draft.unitCostPaise,
                                ledgerType = LedgerType.PURCHASE_IN,
                                referenceId = po.poNumber,
                                purposeOrParty = po.supplierName,
                                note = if (invoiceNumber.isNotBlank()) "Invoice: $invoiceNumber" else "PO Delivery",
                                batchCode = draft.batchCode.trim().takeIf { it.isNotEmpty() },
                                expiryDate = draft.expiryDate
                            )
                        )

                        dao.updatePurchaseOrderItem(
                            draft.poItem.copy(
                                itemId = resolvedItemId,
                                receivedQtyScaled = draft.poItem.receivedQtyScaled + draft.receivedQtyScaled,
                                batchCode = draft.batchCode.trim().takeIf { it.isNotEmpty() },
                                expiryDate = draft.expiryDate
                            )
                        )
                    }

                    if (!anyReceived) {
                        error("Enter received quantity for at least one item.")
                    }

                    val newStatus = if (allFull) OrderStatus.DELIVERED else OrderStatus.PARTIAL
                    dao.updatePurchaseOrder(
                        po.copy(
                            status = newStatus,
                            invoiceNumber = invoiceNumber.trim().ifBlank { po.invoiceNumber },
                            receivedDate = System.currentTimeMillis()
                        )
                    )
                    "${po.poNumber} marked ${newStatus.name}"
                }
            }.onSuccess { msg ->
                _orderReloadTick.value++
                onResult(true, msg)
            }.onFailure { err ->
                onResult(false, err.message ?: "Delivery confirmation failed.")
            }
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OrdersViewModel(appState) as T
        }
    }
}
