package com.soumen.inventorypro.feature.outbound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.OutboundLineItemEntity
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.StockOutRequest
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.state.AppStateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CartLineDraft(
    val item: ItemEntity,
    val qtyScaled: Long,
    val unitName: String,
    val factorToBaseScaled: Long = Precision.QTY_SCALE,
    val unitPricePaise: Long,
    val gstPercentScaled: Long,
    val specificSerialIds: List<Long> = emptyList()
) {
    val baseQtyScaled: Long
        get() = Precision.convertToBaseQtyScaled(qtyScaled, factorToBaseScaled)
}

data class OutboundSummaryRow(
    val transaction: OutboundTransactionEntity,
    val totalQtyScaled: Long,
    val lineCount: Int,
    val partyName: String?
)

data class OutboundUiState(
    val transactions: List<OutboundSummaryRow> = emptyList(),
    val items: List<ItemEntity> = emptyList(),
    val unitConversionsByItem: Map<Long, List<com.soumen.inventorypro.core.database.UnitConversionEntity>> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
class OutboundViewModel(
    private val appState: AppStateViewModel,
    private val database: AppDatabase = appState.database,
    private val dao: InventoryDao = appState.dao,
    private val ledgerEngine: LedgerEngine = appState.ledgerEngine
) : ViewModel() {

    val uiState: StateFlow<OutboundUiState> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) {
                flowOf(OutboundUiState())
            } else {
                combine(
                    dao.observeOutboundTransactions(store.id),
                    dao.observeAllOutboundLineItemsForStore(store.id),
                    dao.observeItems(store.id),
                    dao.observeParties(),
                    dao.observeAllUnitConversionsForStore(store.id)
                ) { txs, lines, items, parties, conversions ->
                    val linesByTx = lines.groupBy { it.transactionId }
                    val partyNames = parties.associate { it.id to it.name }
                    val rows = txs.map { tx ->
                        val txLines = linesByTx[tx.id].orEmpty()
                        OutboundSummaryRow(
                            transaction = tx,
                            totalQtyScaled = txLines.sumOf { it.qtyScaled },
                            lineCount = txLines.size,
                            partyName = tx.partyId?.let { partyNames[it] }
                        )
                    }
                    OutboundUiState(
                        transactions = rows,
                        items = items,
                        unitConversionsByItem = conversions.groupBy { it.itemId }
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OutboundUiState())

    fun checkoutCart(
        mode: WorkspaceMode,
        lines: List<CartLineDraft>,
        partyId: Long?,
        purposeTag: String,
        paymentMode: PaymentMode,
        isWholesale: Boolean,
        discountPaise: Long,
        note: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val store = appState.activeStore.value ?: run {
            onResult(false, "No active store selected.")
            return
        }
        if (lines.isEmpty()) {
            onResult(false, "Add at least one item to the cart.")
            return
        }

        val allowNegative = appState.config.value.fieldVisibility.allowNegativeStock

        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    // Validate stock availability upfront using converted baseQtyScaled
                    for (line in lines) {
                        val fresh = dao.getItemById(line.item.id)
                            ?: error("Item ${line.item.name} no longer exists.")
                        if (!allowNegative && fresh.cachedQtyScaled < line.baseQtyScaled) {
                            error(
                                "Insufficient stock for ${fresh.name}: available ${
                                    Precision.formatQtyWithUnit(fresh.cachedQtyScaled, fresh.baseUnit)
                                }, requested ${Precision.formatQtyWithUnit(line.baseQtyScaled, fresh.baseUnit)}."
                            )
                        }
                    }

                    val prefix = if (mode == WorkspaceMode.COMMERCIAL) "INV" else "USE"
                    val refNumber = "$prefix-${System.currentTimeMillis() % 1_000_000L}"

                    val partyName = partyId?.let { dao.getPartyById(it)?.name }
                    val effectivePurpose = when {
                        mode == WorkspaceMode.CONSUMPTION -> purposeTag.ifBlank { "Daily Use" }
                        !partyName.isNullOrBlank() -> partyName
                        else -> "Walk-in Sale"
                    }

                    var subtotalPaise = 0L
                    var taxPaise = 0L
                    var totalCostPaise = 0L

                    val pendingLineEntities = mutableListOf<OutboundLineItemEntity>()

                    for (line in lines) {
                        val ledgerType = when {
                            mode == WorkspaceMode.COMMERCIAL -> LedgerType.SALE_OUT
                            effectivePurpose.contains("Wastage", ignoreCase = true) -> LedgerType.WASTAGE_OUT
                            else -> LedgerType.CONSUMPTION_OUT
                        }
                        val stockOutResult = ledgerEngine.recordStockOut(
                            StockOutRequest(
                                storeId = store.id,
                                itemId = line.item.id,
                                qtyScaled = line.baseQtyScaled,
                                ledgerType = ledgerType,
                                unitPricePaise = if (mode == WorkspaceMode.COMMERCIAL) line.unitPricePaise else 0L,
                                referenceId = refNumber,
                                purposeOrParty = effectivePurpose,
                                note = note.trim(),
                                specificSerialIds = line.specificSerialIds
                            )
                        )
                        val lineSubtotal = if (mode == WorkspaceMode.COMMERCIAL) {
                            Precision.lineTotalPaise(line.qtyScaled, line.unitPricePaise)
                        } else 0L
                        val lineTax = if (mode == WorkspaceMode.COMMERCIAL) {
                            Precision.taxAmountPaise(lineSubtotal, line.gstPercentScaled)
                        } else 0L

                        subtotalPaise += lineSubtotal
                        taxPaise += lineTax
                        totalCostPaise += stockOutResult.totalCostPaise

                        val avgUnitCostPaise = if (line.baseQtyScaled > 0L) {
                            stockOutResult.totalCostPaise * Precision.QTY_SCALE / line.baseQtyScaled
                        } else line.item.avgCostPaise

                        pendingLineEntities.add(
                            OutboundLineItemEntity(
                                transactionId = 0L, // filled after parent insert
                                itemId = line.item.id,
                                itemName = line.item.name,
                                unitName = line.unitName,
                                qtyScaled = line.baseQtyScaled,
                                unitPricePaise = if (mode == WorkspaceMode.COMMERCIAL) line.unitPricePaise else 0L,
                                unitCostPaise = avgUnitCostPaise,
                                gstPercentScaled = if (mode == WorkspaceMode.COMMERCIAL) line.gstPercentScaled else 0L,
                                lineSubtotalPaise = lineSubtotal,
                                lineDiscountPaise = 0L,
                                lineTaxPaise = lineTax,
                                lineTotalPaise = lineSubtotal + lineTax,
                                lineCostPaise = stockOutResult.totalCostPaise,
                                batchId = stockOutResult.allocations.firstOrNull()?.batchId,
                                serialId = stockOutResult.allocations.firstOrNull()?.serialId
                            )
                        )
                    }

                    val appliedDiscount = if (mode == WorkspaceMode.COMMERCIAL) {
                        discountPaise.coerceIn(0L, subtotalPaise)
                    } else 0L
                    val grandTotalPaise = (subtotalPaise - appliedDiscount + taxPaise).coerceAtLeast(0L)

                    val txId = dao.insertOutboundTransaction(
                        OutboundTransactionEntity(
                            storeId = store.id,
                            refNumber = refNumber,
                            partyId = if (mode == WorkspaceMode.COMMERCIAL) partyId else null,
                            purposeTag = effectivePurpose,
                            paymentMode = if (mode == WorkspaceMode.COMMERCIAL) paymentMode else PaymentMode.INTERNAL_ISSUE,
                            isWholesale = mode == WorkspaceMode.COMMERCIAL && isWholesale,
                            subtotalPaise = subtotalPaise,
                            discountPaise = appliedDiscount,
                            taxPaise = taxPaise,
                            grandTotalPaise = grandTotalPaise,
                            totalCostPaise = totalCostPaise,
                            note = note.trim()
                        )
                    )

                    dao.insertOutboundLineItems(
                        pendingLineEntities.map { it.copy(transactionId = txId) }
                    )

                    if (mode == WorkspaceMode.COMMERCIAL && paymentMode == PaymentMode.CREDIT_UDHARI && partyId != null) {
                        val party = dao.getPartyById(partyId)
                        if (party != null) {
                            dao.updatePartyBalance(party.id, party.currentBalancePaise + grandTotalPaise)
                        }
                    }

                    refNumber
                }
            }.onSuccess { ref ->
                onResult(true, "Saved $ref")
            }.onFailure { err ->
                onResult(false, err.message ?: "Checkout failed.")
            }
        }
    }

    fun reverseTransaction(row: OutboundSummaryRow, onResult: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                ledgerEngine.reverseTransactionByReference(
                    referenceId = row.transaction.refNumber,
                    reason = "Reversed from Outbound history"
                )
                if (row.transaction.paymentMode == PaymentMode.CREDIT_UDHARI && row.transaction.partyId != null) {
                    val party = dao.getPartyById(row.transaction.partyId)
                    if (party != null) {
                        dao.updatePartyBalance(
                            party.id,
                            (party.currentBalancePaise - row.transaction.grandTotalPaise).coerceAtLeast(0L)
                        )
                    }
                }
            }.onSuccess {
                onResult("Reversed ${row.transaction.refNumber}")
            }.onFailure { err ->
                onResult(err.message ?: "Could not reverse transaction.")
            }
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OutboundViewModel(appState) as T
        }
    }
}
