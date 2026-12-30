package com.soumen.inventorypro.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.soumen.inventorypro.core.database.CategoryEntity
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.StockInRequest
import com.soumen.inventorypro.core.database.StockLedgerEntity
import com.soumen.inventorypro.core.database.StockOutRequest
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.util.CategoryHierarchyHelper
import com.soumen.inventorypro.core.util.FuzzySearch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class StockFilterChip {
    ALL,
    LOW_STOCK,
    EXPIRING_SOON
}

data class ItemDetailsSnapshot(
    val lastPurchase: StockLedgerEntity? = null,
    val lastUsage: StockLedgerEntity? = null
)

data class InventoryUiState(
    val allItems: List<ItemEntity> = emptyList(),
    val filteredItems: List<ItemEntity> = emptyList(),
    val expiringItemIds: Set<Long> = emptySet(),
    val categories: List<String> = emptyList(),
    val subCategories: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedChip: StockFilterChip = StockFilterChip.ALL,
    val selectedCategory: String? = null,
    val selectedSubCategory: String? = null,
    val isRefreshing: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryViewModel(
    private val appState: AppStateViewModel,
    private val dao: InventoryDao = appState.dao,
    private val ledgerEngine: LedgerEngine = appState.ledgerEngine
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedChip = MutableStateFlow(StockFilterChip.ALL)
    private val _selectedCategory = MutableStateFlow<String?>(null)
    private val _selectedSubCategory = MutableStateFlow<String?>(null)
    private val _isRefreshing = MutableStateFlow(false)

    val activeItemLedger = MutableStateFlow<List<StockLedgerEntity>>(emptyList())
    val activeItemDetails = MutableStateFlow(ItemDetailsSnapshot())

    private data class StoreSnapshot(
        val items: List<ItemEntity> = emptyList(),
        val expiringIds: Set<Long> = emptySet(),
        val categoryEntities: List<CategoryEntity> = emptyList()
    )

    val uiState: StateFlow<InventoryUiState> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) {
                flowOf(StoreSnapshot())
            } else {
                val cutoff = System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L
                combine(
                    dao.observeItems(store.id),
                    dao.observeExpiringBatches(store.id, cutoff),
                    dao.observeCategoriesForStore(store.id)
                ) { items, batches, catEntities ->
                    StoreSnapshot(
                        items = items,
                        expiringIds = batches.map { it.itemId }.toSet(),
                        categoryEntities = catEntities
                    )
                }
            }
        }
        .combine(_searchQuery) { snap, query -> snap to query }
        .combine(_selectedChip) { pair, chip -> Triple(pair.first, pair.second, chip) }
        .combine(_selectedCategory) { triple, category -> Pair(triple, category) }
        .combine(_selectedSubCategory) { pair, subCategory -> Triple(pair.first, pair.second, subCategory) }
        .combine(_isRefreshing) { data, refreshing ->
            val snap = data.first.first
            val query = data.first.second
            val chip = data.first.third
            val category = data.second
            val subCategory = data.third

            val dbMainNames = CategoryHierarchyHelper.mainCategories(snap.categoryEntities).map { it.name }
            val discoveredCategories = (dbMainNames + appState.config.value.customCategories + snap.items.map { it.category })
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }

            val discoveredSubCategories = if (category != null) {
                val fromDb = CategoryHierarchyHelper.subCategoriesForMainName(snap.categoryEntities, category).map { it.name }
                val fromItems = snap.items
                    .filter { it.category.equals(category, ignoreCase = true) && it.subCategory.isNotBlank() }
                    .map { it.subCategory }
                (fromDb + fromItems).distinctBy { it.lowercase() }
            } else emptyList()

            val byChip = snap.items.filter { item ->
                when (chip) {
                    StockFilterChip.ALL -> true
                    StockFilterChip.LOW_STOCK -> item.cachedQtyScaled <= item.minQtyScaled
                    StockFilterChip.EXPIRING_SOON -> item.id in snap.expiringIds
                }
            }
            val byHierarchy = CategoryHierarchyHelper.filterItemsByHierarchy(byChip, category, subCategory)
            val filtered = byHierarchy
                .filter { item ->
                    FuzzySearch.matches(query, item.name, item.sku, item.barcode, item.category, item.subCategory)
                }
                .let { list ->
                    if (query.isBlank()) list
                    else list.sortedBy { FuzzySearch.score(query, it.name, it.sku, it.barcode, "${it.category} ${it.subCategory}") }
                }

            InventoryUiState(
                allItems = snap.items,
                filteredItems = filtered,
                expiringItemIds = snap.expiringIds,
                categories = discoveredCategories,
                subCategories = discoveredSubCategories,
                searchQuery = query,
                selectedChip = chip,
                selectedCategory = category,
                selectedSubCategory = subCategory,
                isRefreshing = refreshing
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InventoryUiState())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectChip(chip: StockFilterChip) {
        _selectedChip.value = chip
        if (chip != StockFilterChip.ALL) {
            _selectedCategory.value = null
            _selectedSubCategory.value = null
        }
    }

    fun selectCategory(category: String?) {
        val next = if (_selectedCategory.value == category) null else category
        _selectedCategory.value = next
        _selectedSubCategory.value = null
        if (next != null) {
            _selectedChip.value = StockFilterChip.ALL
        }
    }

    fun selectSubCategory(subCategory: String?) {
        _selectedSubCategory.value = if (_selectedSubCategory.value == subCategory) null else subCategory
    }

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            delay(350)
            _isRefreshing.value = false
        }
    }

    fun loadItemHistory(itemId: Long) {
        viewModelScope.launch {
            activeItemDetails.value = ItemDetailsSnapshot(
                lastPurchase = dao.getLastStockInForItem(itemId),
                lastUsage = dao.getLastStockOutForItem(itemId)
            )
            dao.observeLedgerForItem(itemId).collect { entries ->
                activeItemLedger.value = entries.take(20)
            }
        }
    }

    fun saveItem(
        existing: ItemEntity?,
        name: String,
        sku: String,
        barcode: String,
        category: String,
        subCategory: String = "",
        baseUnit: String,
        description: String,
        openingOrCurrentQtyScaled: Long,
        minQtyScaled: Long,
        avgCostPaise: Long,
        retailPricePaise: Long,
        wholesalePricePaise: Long,
        gstPercentScaled: Long,
        costingMethod: CostingMethod,
        trackBatches: Boolean,
        trackSerials: Boolean,
        isQuickUse: Boolean,
        preferredVendorId: Long? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        val storeId = appState.activeStore.value?.id ?: run {
            onResult(false, "No active store selected.")
            return
        }
        val cleanName = name.trim()
        val cleanCategory = category.trim().ifEmpty { "General" }
        val cleanSub = subCategory.trim()
        if (cleanName.isEmpty()) {
            onResult(false, "Item name is required.")
            return
        }

        val duplicate = uiState.value.allItems.any { item ->
            item.id != existing?.id &&
                item.name.equals(cleanName, ignoreCase = true) &&
                item.category.equals(cleanCategory, ignoreCase = true)
        }
        if (duplicate) {
            onResult(false, "\"$cleanName\" already exists in category \"$cleanCategory\".")
            return
        }

        viewModelScope.launch {
            runCatching {
                if (existing == null) {
                    val itemId = dao.insertItem(
                        ItemEntity(
                            storeId = storeId,
                            name = cleanName,
                            sku = sku.trim(),
                            barcode = barcode.trim(),
                            category = cleanCategory,
                            subCategory = cleanSub,
                            baseUnit = baseUnit.trim().ifEmpty { "pcs" },
                            description = description.trim(),
                            cachedQtyScaled = 0L,
                            minQtyScaled = minQtyScaled.coerceAtLeast(0L),
                            avgCostPaise = avgCostPaise.coerceAtLeast(0L),
                            retailPricePaise = retailPricePaise.coerceAtLeast(0L),
                            wholesalePricePaise = wholesalePricePaise.coerceAtLeast(0L),
                            gstPercentScaled = gstPercentScaled.coerceAtLeast(0L),
                            costingMethod = costingMethod,
                            trackBatches = trackBatches,
                            trackSerials = trackSerials,
                            isQuickUse = isQuickUse,
                            preferredVendorId = preferredVendorId
                        )
                    )
                    if (openingOrCurrentQtyScaled > 0L) {
                        ledgerEngine.recordStockIn(
                            StockInRequest(
                                storeId = storeId,
                                itemId = itemId,
                                qtyScaled = openingOrCurrentQtyScaled,
                                unitCostPaise = avgCostPaise.coerceAtLeast(0L),
                                ledgerType = LedgerType.OPENING_STOCK,
                                referenceId = "OPEN-$itemId",
                                purposeOrParty = "Opening Stock"
                            )
                        )
                    }
                    "Added \"$cleanName\""
                } else {
                    dao.updateItem(
                        existing.copy(
                            name = cleanName,
                            sku = sku.trim(),
                            barcode = barcode.trim(),
                            category = cleanCategory,
                            subCategory = cleanSub,
                            baseUnit = baseUnit.trim().ifEmpty { "pcs" },
                            description = description.trim(),
                            minQtyScaled = minQtyScaled.coerceAtLeast(0L),
                            avgCostPaise = avgCostPaise.coerceAtLeast(0L),
                            retailPricePaise = retailPricePaise.coerceAtLeast(0L),
                            wholesalePricePaise = wholesalePricePaise.coerceAtLeast(0L),
                            gstPercentScaled = gstPercentScaled.coerceAtLeast(0L),
                            costingMethod = costingMethod,
                            trackBatches = trackBatches,
                            trackSerials = trackSerials,
                            isQuickUse = isQuickUse,
                            preferredVendorId = preferredVendorId
                        )
                    )
                    "Updated \"$cleanName\""
                }
            }.onSuccess { msg ->
                onResult(true, msg)
            }.onFailure { err ->
                onResult(false, err.message ?: "Could not save item.")
            }
        }
    }

    fun deleteItem(item: ItemEntity, onDone: (String) -> Unit) {
        viewModelScope.launch {
            dao.deleteItem(item)
            onDone("Deleted \"${item.name}\"")
        }
    }

    fun recordUsage(
        item: ItemEntity,
        qtyScaled: Long,
        purpose: String,
        note: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val allowNegative = appState.config.value.fieldVisibility.allowNegativeStock
        viewModelScope.launch {
            runCatching {
                if (!allowNegative && item.cachedQtyScaled < qtyScaled) {
                    error("Insufficient stock: available ${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)}.")
                }
                val isWastage = purpose.contains("Wastage", ignoreCase = true)
                ledgerEngine.recordStockOut(
                    StockOutRequest(
                        storeId = item.storeId,
                        itemId = item.id,
                        qtyScaled = qtyScaled,
                        ledgerType = if (isWastage) LedgerType.WASTAGE_OUT else LedgerType.CONSUMPTION_OUT,
                        referenceId = "USE-${System.currentTimeMillis()}",
                        purposeOrParty = purpose,
                        note = note.trim()
                    )
                )
            }.onSuccess {
                onResult(true, "Recorded ${Precision.formatQtyWithUnit(qtyScaled, item.baseUnit)} for $purpose")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to record usage")
            }
        }
    }

    fun recordPurchase(
        item: ItemEntity,
        qtyScaled: Long,
        unitCostPaise: Long,
        supplier: String,
        batchCode: String,
        expiryDate: Long?,
        note: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                ledgerEngine.recordStockIn(
                    StockInRequest(
                        storeId = item.storeId,
                        itemId = item.id,
                        qtyScaled = qtyScaled,
                        unitCostPaise = unitCostPaise,
                        ledgerType = LedgerType.PURCHASE_IN,
                        referenceId = "IN-${System.currentTimeMillis()}",
                        purposeOrParty = supplier.trim(),
                        note = note.trim(),
                        batchCode = batchCode.trim().takeIf { it.isNotEmpty() },
                        expiryDate = expiryDate
                    )
                )
            }.onSuccess {
                onResult(true, "Restocked +${Precision.formatQtyWithUnit(qtyScaled, item.baseUnit)}")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to record purchase")
            }
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InventoryViewModel(appState) as T
        }
    }
}
