package com.soumen.inventorypro.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.StockLedgerEntity
import com.soumen.inventorypro.core.database.StockOutRequest
import com.soumen.inventorypro.core.model.ApprovalStatus
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.state.AppStateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class PurposeUsageSummary(
    val purpose: String,
    val entryCount: Int,
    val totalQtyScaled: Long,
    val totalCostPaise: Long
)

data class MonthlyTrendPoint(
    val label: String,
    val inboundPaise: Long,
    val outboundPaise: Long
)

data class DashboardUiState(
    val storeId: Long = 1L,
    val storeName: String = "Main Store",
    val totalItems: Int = 0,
    val lowStockCount: Int = 0,
    val expiringCount: Int = 0,
    val pendingApprovalsCount: Int = 0,
    val stockValuationPaise: Long = 0L,
    val todaysSalesPaise: Long = 0L,
    val todaysProfitPaise: Long = 0L,
    val todaysOutboundCount: Int = 0,
    val quickUseItems: List<ItemEntity> = emptyList(),
    val todaysUsageByPurpose: List<PurposeUsageSummary> = emptyList(),
    val todaysLedger: List<StockLedgerEntity> = emptyList(),
    val monthlyTrend: List<MonthlyTrendPoint> = emptyList(),
    val itemNamesById: Map<Long, String> = emptyMap(),
    val itemUnitsById: Map<Long, String> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val appState: AppStateViewModel,
    private val dao: InventoryDao = appState.dao,
    private val ledgerEngine: LedgerEngine = appState.ledgerEngine
) : ViewModel() {

    private val monthLabels = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    val uiState: StateFlow<DashboardUiState> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) {
                flowOf(DashboardUiState())
            } else {
                val now = System.currentTimeMillis()
                val expiryCutoff = now + 30L * 24L * 60L * 60L * 1000L
                val sixMonthsAgo = Calendar.getInstance().apply {
                    add(Calendar.MONTH, -5)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                combine(
                    dao.observeItems(store.id),
                    dao.observeExpiringBatches(store.id, expiryCutoff),
                    dao.observeApprovalsByStatus(store.id, ApprovalStatus.PENDING),
                    dao.observeLedgerSince(store.id, sixMonthsAgo),
                    dao.observeOutboundTransactions(store.id)
                ) { items, expiringBatches, pendingApprovals, ledgerEntries, outboundTxs ->
                    val startOfDay = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis

                    val valuationPaise = items.fold(0L) { acc, item ->
                        acc + Precision.lineTotalPaise(
                            item.cachedQtyScaled.coerceAtLeast(0L),
                            item.avgCostPaise.coerceAtLeast(0L)
                        )
                    }

                    val activeTodayOutbound = outboundTxs.filter { !it.isReversed && it.timestamp >= startOfDay }
                    val todaysSalesPaise = activeTodayOutbound.sumOf { it.grandTotalPaise }
                    val todaysCostPaise = activeTodayOutbound.sumOf { it.totalCostPaise }

                    val todaysLedger = ledgerEntries.filter { it.timestamp >= startOfDay }
                    val todaysUsageEntries = todaysLedger.filter {
                        it.type == LedgerType.CONSUMPTION_OUT ||
                            it.type == LedgerType.WASTAGE_OUT ||
                            it.type == LedgerType.SALE_OUT ||
                            it.type == LedgerType.PRODUCTION_CONSUME
                    }

                    val usageByPurpose = todaysUsageEntries
                        .groupBy { it.purposeOrParty.ifBlank { "General Use" } }
                        .map { (purpose, list) ->
                            PurposeUsageSummary(
                                purpose = purpose,
                                entryCount = list.size,
                                totalQtyScaled = list.sumOf { it.creditQtyScaled },
                                totalCostPaise = list.sumOf {
                                    Precision.lineTotalPaise(it.creditQtyScaled, it.unitCostPaise)
                                }
                            )
                        }
                        .sortedByDescending { it.totalQtyScaled }

                    val trends = buildSixMonthTrend(ledgerEntries)

                    DashboardUiState(
                        storeId = store.id,
                        storeName = store.name,
                        totalItems = items.size,
                        lowStockCount = items.count { it.cachedQtyScaled <= it.minQtyScaled },
                        expiringCount = expiringBatches.size,
                        pendingApprovalsCount = pendingApprovals.size,
                        stockValuationPaise = valuationPaise,
                        todaysSalesPaise = todaysSalesPaise,
                        todaysProfitPaise = todaysSalesPaise - todaysCostPaise,
                        todaysOutboundCount = activeTodayOutbound.size,
                        quickUseItems = items.filter { it.isQuickUse },
                        todaysUsageByPurpose = usageByPurpose,
                        todaysLedger = todaysLedger,
                        monthlyTrend = trends,
                        itemNamesById = items.associate { it.id to it.name },
                        itemUnitsById = items.associate { it.id to it.baseUnit }
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    private fun buildSixMonthTrend(entries: List<StockLedgerEntity>): List<MonthlyTrendPoint> {
        val buckets = LinkedHashMap<Pair<Int, Int>, Pair<Long, Long>>()
        val cal = Calendar.getInstance()
        val seedCal = Calendar.getInstance().apply { add(Calendar.MONTH, -5) }
        repeat(6) {
            val key = seedCal.get(Calendar.YEAR) to seedCal.get(Calendar.MONTH)
            buckets[key] = 0L to 0L
            seedCal.add(Calendar.MONTH, 1)
        }

        for (entry in entries) {
            cal.timeInMillis = entry.timestamp
            val key = cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
            val current = buckets[key] ?: continue
            val valuePaise = when {
                entry.debitQtyScaled > 0L -> Precision.lineTotalPaise(entry.debitQtyScaled, entry.unitCostPaise)
                entry.creditQtyScaled > 0L -> {
                    val unitVal = if (entry.unitPricePaise > 0L) entry.unitPricePaise else entry.unitCostPaise
                    Precision.lineTotalPaise(entry.creditQtyScaled, unitVal)
                }
                else -> 0L
            }
            buckets[key] = when (entry.type) {
                LedgerType.PURCHASE_IN, LedgerType.OPENING_STOCK, LedgerType.PRODUCTION_OUTPUT, LedgerType.TRANSFER_IN ->
                    (current.first + valuePaise) to current.second
                LedgerType.SALE_OUT, LedgerType.CONSUMPTION_OUT, LedgerType.WASTAGE_OUT, LedgerType.PRODUCTION_CONSUME, LedgerType.TRANSFER_OUT ->
                    current.first to (current.second + valuePaise)
                else -> current
            }
        }

        return buckets.map { (yearMonth, pair) ->
            MonthlyTrendPoint(
                label = monthLabels[yearMonth.second],
                inboundPaise = pair.first,
                outboundPaise = pair.second
            )
        }
    }

    fun recordQuickConsumption(
        item: ItemEntity,
        qtyScaled: Long,
        purpose: String,
        note: String,
        onDone: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                val isWastage = purpose.contains("Wastage", ignoreCase = true)
                ledgerEngine.recordStockOut(
                    StockOutRequest(
                        storeId = item.storeId,
                        itemId = item.id,
                        qtyScaled = qtyScaled,
                        ledgerType = if (isWastage) LedgerType.WASTAGE_OUT else LedgerType.CONSUMPTION_OUT,
                        referenceId = "USE-${System.currentTimeMillis()}",
                        purposeOrParty = purpose,
                        note = note
                    )
                )
            }.onSuccess {
                onDone(true, "Recorded ${Precision.formatQtyWithUnit(qtyScaled, item.baseUnit)} for $purpose")
            }.onFailure { err ->
                onDone(false, err.message ?: "Failed to record usage")
            }
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(appState) as T
        }
    }
}
