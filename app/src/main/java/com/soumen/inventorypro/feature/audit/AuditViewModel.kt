package com.soumen.inventorypro.feature.audit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.StockApprovalEntity
import com.soumen.inventorypro.core.database.StockLedgerEntity
import com.soumen.inventorypro.core.model.ApprovalStatus
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.state.AppStateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AuditDraftEntry(
    val itemId: Long,
    val physicalQtyScaled: Long,
    val note: String
)

data class AuditUiState(
    val items: List<ItemEntity> = emptyList(),
    val lowStockItems: List<ItemEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class AuditViewModel(
    private val appState: AppStateViewModel,
    private val database: AppDatabase = appState.database,
    private val dao: InventoryDao = appState.dao
) : ViewModel() {

    val uiState: StateFlow<AuditUiState> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) flowOf(emptyList()) else dao.observeItems(store.id)
        }
        .map { items ->
            AuditUiState(
                items = items,
                lowStockItems = items.filter { it.cachedQtyScaled <= it.minQtyScaled }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuditUiState())

    fun applyAuditAdjustments(
        entries: List<AuditDraftEntry>,
        sendForApproval: Boolean,
        requestedBy: String = "Staff",
        onResult: (Boolean, String) -> Unit
    ) {
        val storeId = appState.activeStore.value?.id ?: run {
            onResult(false, "No active store selected.")
            return
        }
        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    val itemsById = dao.getAllItemsForStore(storeId).associateBy { it.id }
                    val nonZero = entries.mapNotNull { draft ->
                        val item = itemsById[draft.itemId] ?: return@mapNotNull null
                        val delta = Precision.varianceScaled(draft.physicalQtyScaled, item.cachedQtyScaled)
                        if (delta == 0L) null else Triple(item, delta, draft.note.trim())
                    }
                    if (nonZero.isEmpty()) {
                        error("No non-zero variances to apply.")
                    }

                    val refId = "AUD-${System.currentTimeMillis() % 1_000_000L}"
                    if (sendForApproval) {
                        nonZero.forEach { (item, delta, note) ->
                            dao.insertApproval(
                                StockApprovalEntity(
                                    storeId = storeId,
                                    itemId = item.id,
                                    itemName = item.name,
                                    requestedBy = requestedBy,
                                    deltaQtyScaled = delta,
                                    reason = "Closing Stock Audit",
                                    comment = note,
                                    status = ApprovalStatus.PENDING
                                )
                            )
                        }
                        "Sent ${nonZero.size} variance(s) to Approvals"
                    } else {
                        nonZero.forEach { (item, delta, note) ->
                            val newQty = (item.cachedQtyScaled + delta).coerceAtLeast(0L)
                            dao.updateItemQty(item.id, newQty)
                            dao.insertLedgerEntry(
                                StockLedgerEntity(
                                    storeId = storeId,
                                    itemId = item.id,
                                    type = LedgerType.AUDIT_ADJUSTMENT,
                                    debitQtyScaled = if (delta > 0L) delta else 0L,
                                    creditQtyScaled = if (delta < 0L) -delta else 0L,
                                    unitCostPaise = item.avgCostPaise,
                                    referenceId = refId,
                                    purposeOrParty = "Closing Stock Audit",
                                    note = note.ifBlank { "Physical count adjustment" }
                                )
                            )
                        }
                        "Applied ${nonZero.size} audit adjustment(s) ($refId)"
                    }
                }
            }.onSuccess { onResult(true, it) }
                .onFailure { onResult(false, it.message ?: "Audit adjustment failed.") }
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AuditViewModel(appState) as T
        }
    }
}
