package com.soumen.inventorypro.feature.approvals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ApprovalsViewModel(
    private val appState: AppStateViewModel,
    private val database: AppDatabase = appState.database,
    private val dao: InventoryDao = appState.dao
) : ViewModel() {

    val approvals: StateFlow<List<StockApprovalEntity>> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) flowOf(emptyList()) else dao.observeApprovals(store.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun approve(approval: StockApprovalEntity, onResult: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    val fresh = dao.getApprovalById(approval.id) ?: error("Approval record missing.")
                    if (fresh.status != ApprovalStatus.PENDING) error("Already resolved.")

                    val item = dao.getItemById(fresh.itemId) ?: error("Item ${fresh.itemName} not found.")
                    val newQty = (item.cachedQtyScaled + fresh.deltaQtyScaled).coerceAtLeast(0L)
                    dao.updateItemQty(item.id, newQty)
                    dao.insertLedgerEntry(
                        StockLedgerEntity(
                            storeId = fresh.storeId,
                            itemId = item.id,
                            type = LedgerType.AUDIT_ADJUSTMENT,
                            debitQtyScaled = if (fresh.deltaQtyScaled > 0L) fresh.deltaQtyScaled else 0L,
                            creditQtyScaled = if (fresh.deltaQtyScaled < 0L) -fresh.deltaQtyScaled else 0L,
                            unitCostPaise = item.avgCostPaise,
                            referenceId = "APR-${fresh.id}",
                            purposeOrParty = "Approved: ${fresh.reason}",
                            note = fresh.comment
                        )
                    )
                    dao.updateApprovalStatus(fresh.id, ApprovalStatus.APPROVED, System.currentTimeMillis())
                    "Approved ${fresh.itemName} (${if (fresh.deltaQtyScaled > 0L) "+" else ""}${Precision.formatQty(fresh.deltaQtyScaled)})"
                }
            }.onSuccess { onResult(it) }
                .onFailure { onResult(it.message ?: "Approval failed.") }
        }
    }

    fun reject(approval: StockApprovalEntity, onResult: (String) -> Unit) {
        viewModelScope.launch {
            dao.updateApprovalStatus(approval.id, ApprovalStatus.REJECTED, System.currentTimeMillis())
            onResult("Rejected request for ${approval.itemName}")
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ApprovalsViewModel(appState) as T
        }
    }
}
