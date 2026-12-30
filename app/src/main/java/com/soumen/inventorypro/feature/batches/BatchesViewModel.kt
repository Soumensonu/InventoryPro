package com.soumen.inventorypro.feature.batches

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemBatchEntity
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.StockLedgerEntity
import com.soumen.inventorypro.core.model.LedgerType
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

enum class BatchFilter(val label: String) {
    ALL_ACTIVE("All Active"),
    EXPIRING_7("Expiring 7d"),
    EXPIRING_30("Expiring 30d"),
    EXPIRED("Expired"),
    DEPLETED("Depleted")
}

data class BatchRow(
    val batch: ItemBatchEntity,
    val item: ItemEntity?
)

data class BatchesUiState(
    val selectedFilter: BatchFilter = BatchFilter.ALL_ACTIVE,
    val rows: List<BatchRow> = emptyList(),
    val totalBatchCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class BatchesViewModel(
    private val appState: AppStateViewModel,
    private val database: AppDatabase = appState.database,
    private val dao: InventoryDao = appState.dao
) : ViewModel() {

    private val _filter = MutableStateFlow(BatchFilter.ALL_ACTIVE)

    val uiState: StateFlow<BatchesUiState> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) {
                flowOf(emptyList<BatchRow>())
            } else {
                combine(
                    dao.observeAllBatchesForStore(store.id),
                    dao.observeItems(store.id)
                ) { batches, items ->
                    val map = items.associateBy { it.id }
                    batches.map { BatchRow(it, map[it.itemId]) }
                }
            }
        }
        .combine(_filter) { allRows, filter ->
            val now = System.currentTimeMillis()
            val sevenDays = now + 7L * 24L * 60L * 60L * 1000L
            val thirtyDays = now + 30L * 24L * 60L * 60L * 1000L

            val filtered = when (filter) {
                BatchFilter.ALL_ACTIVE -> allRows.filter { it.batch.remainingQtyScaled > 0L }
                BatchFilter.EXPIRING_7 -> allRows.filter {
                    val exp = it.batch.expiryDate
                    it.batch.remainingQtyScaled > 0L && exp != null && exp in now..sevenDays
                }
                BatchFilter.EXPIRING_30 -> allRows.filter {
                    val exp = it.batch.expiryDate
                    it.batch.remainingQtyScaled > 0L && exp != null && exp in now..thirtyDays
                }
                BatchFilter.EXPIRED -> allRows.filter {
                    val exp = it.batch.expiryDate
                    it.batch.remainingQtyScaled > 0L && exp != null && exp < now
                }
                BatchFilter.DEPLETED -> allRows.filter { it.batch.remainingQtyScaled <= 0L }
            }

            BatchesUiState(
                selectedFilter = filter,
                rows = filtered,
                totalBatchCount = allRows.size
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BatchesUiState())

    fun selectFilter(filter: BatchFilter) {
        _filter.value = filter
    }

    fun markWastageExpired(row: BatchRow, note: String, onResult: (String) -> Unit) {
        val batch = row.batch
        if (batch.remainingQtyScaled <= 0L) return
        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    val freshBatch = dao.getBatchById(batch.id) ?: error("Batch not found.")
                    val deductQty = freshBatch.remainingQtyScaled
                    if (deductQty <= 0L) error("Batch is already depleted.")

                    val item = dao.getItemById(freshBatch.itemId) ?: error("Item not found.")
                    dao.updateBatchRemainingQty(freshBatch.id, 0L)
                    dao.updateItemQty(item.id, (item.cachedQtyScaled - deductQty).coerceAtLeast(0L))
                    dao.insertLedgerEntry(
                        StockLedgerEntity(
                            storeId = freshBatch.storeId,
                            itemId = item.id,
                            batchId = freshBatch.id,
                            type = LedgerType.WASTAGE_OUT,
                            debitQtyScaled = 0L,
                            creditQtyScaled = deductQty,
                            unitCostPaise = freshBatch.unitCostPaise,
                            referenceId = "EXP-${freshBatch.batchCode}",
                            purposeOrParty = "Wastage / Expired",
                            note = note.trim().ifBlank { "Marked expired from Batches & Expiry" }
                        )
                    )
                    "Marked ${Precision.formatQtyWithUnit(deductQty, item.baseUnit)} as wastage"
                }
            }.onSuccess { onResult(it) }
                .onFailure { onResult(it.message ?: "Could not mark wastage.") }
        }
    }

    fun adjustBatchQty(row: BatchRow, newQtyScaled: Long, note: String, onResult: (Boolean, String) -> Unit) {
        if (newQtyScaled < 0L) {
            onResult(false, "Quantity cannot be negative.")
            return
        }
        viewModelScope.launch {
            runCatching {
                database.withTransaction {
                    val freshBatch = dao.getBatchById(row.batch.id) ?: error("Batch not found.")
                    val delta = newQtyScaled - freshBatch.remainingQtyScaled
                    if (delta == 0L) error("No change in batch quantity.")

                    val item = dao.getItemById(freshBatch.itemId) ?: error("Item not found.")
                    val newItemQty = item.cachedQtyScaled + delta
                    if (newItemQty < 0L) error("Adjustment would make total item stock negative.")

                    dao.updateBatchRemainingQty(freshBatch.id, newQtyScaled)
                    dao.updateItemQty(item.id, newItemQty)
                    dao.insertLedgerEntry(
                        StockLedgerEntity(
                            storeId = freshBatch.storeId,
                            itemId = item.id,
                            batchId = freshBatch.id,
                            type = LedgerType.AUDIT_ADJUSTMENT,
                            debitQtyScaled = if (delta > 0L) delta else 0L,
                            creditQtyScaled = if (delta < 0L) -delta else 0L,
                            unitCostPaise = freshBatch.unitCostPaise,
                            referenceId = "BADJ-${freshBatch.batchCode}",
                            purposeOrParty = "Batch Adjustment",
                            note = note.trim().ifBlank { "Manual batch adjustment" }
                        )
                    )
                    "Updated ${freshBatch.batchCode} to ${Precision.formatQtyWithUnit(newQtyScaled, item.baseUnit)}"
                }
            }.onSuccess { onResult(true, it) }
                .onFailure { onResult(false, it.message ?: "Adjustment failed.") }
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BatchesViewModel(appState) as T
        }
    }
}
