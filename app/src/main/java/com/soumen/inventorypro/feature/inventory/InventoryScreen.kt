package com.soumen.inventorypro.feature.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedConfirmDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    viewModel: InventoryViewModel,
    appState: AppStateViewModel,
    onReorderItem: (ItemEntity) -> Unit,
    openAddDialogSignal: Int = 0,
    onOpenCategories: () -> Unit = {},
    onOpenBillOcr: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val purposes by appState.usagePurposes.collectAsStateWithLifecycle()
    val parties by appState.parties.collectAsStateWithLifecycle()
    val categoryEntities by appState.categories.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val mode = activeStore?.mode ?: WorkspaceMode.COMMERCIAL
    val visibility = config.fieldVisibility

    var editingItem by remember { mutableStateOf<ItemEntity?>(null) }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ItemEntity?>(null) }
    var actionSheetItem by remember { mutableStateOf<ItemEntity?>(null) }
    var actionSheetInitialTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(openAddDialogSignal) {
        if (openAddDialogSignal > 0) {
            editingItem = null
            showAddEditDialog = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Search Bar with Levenshtein fuzzy search
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text(strings.searchItems) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            // Visible Filter Chips (outside dropdowns)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = state.selectedChip == StockFilterChip.ALL && state.selectedCategory == null,
                        onClick = {
                            viewModel.selectChip(StockFilterChip.ALL)
                            viewModel.selectCategory(null)
                        },
                        label = { Text("${strings.filterAll} (${state.allItems.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = state.selectedChip == StockFilterChip.LOW_STOCK,
                        onClick = { viewModel.selectChip(StockFilterChip.LOW_STOCK) },
                        label = { Text(strings.lowStock) }
                    )
                }
                item {
                    FilterChip(
                        selected = state.selectedChip == StockFilterChip.EXPIRING_SOON,
                        onClick = { viewModel.selectChip(StockFilterChip.EXPIRING_SOON) },
                        label = { Text(strings.expiringSoon) }
                    )
                }
                items(state.categories, key = { "cat_$it" }) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(cat) }
                    )
                }
            }

            if (state.subCategories.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.subCategories, key = { "sub_$it" }) { sub ->
                        FilterChip(
                            selected = state.selectedSubCategory == sub,
                            onClick = { viewModel.selectSubCategory(sub) },
                            label = { Text(sub) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (state.filteredItems.isEmpty()) {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Inventory2,
                                title = if (state.allItems.isEmpty()) "No items in stock yet" else "No matching items",
                                subtitle = if (state.allItems.isEmpty()) {
                                    "Add your first item manually, load an industry category pack, or scan a supplier bill."
                                } else {
                                    "Try clearing your filter chips or adjusting the search."
                                },
                                actionLabel = if (state.allItems.isEmpty()) strings.addItem else null,
                                onAction = if (state.allItems.isEmpty()) {
                                    {
                                        editingItem = null
                                        showAddEditDialog = true
                                    }
                                } else null,
                                secondaryActions = if (state.allItems.isEmpty()) {
                                    listOf(
                                        "Load Industry Categories" to onOpenCategories,
                                        "Scan Bill OCR" to onOpenBillOcr
                                    )
                                } else emptyList()
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.filteredItems, key = { it.id }) { item ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    when (value) {
                                        SwipeToDismissBoxValue.StartToEnd -> {
                                            editingItem = item
                                            showAddEditDialog = true
                                            false
                                        }
                                        SwipeToDismissBoxValue.EndToStart -> {
                                            deleteTarget = item
                                            false
                                        }
                                        SwipeToDismissBoxValue.Settled -> false
                                    }
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                backgroundContent = {
                                    val isEdit = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                                    val bgColor = if (isEdit) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        SemanticDangerContainer
                                    }
                                    val icon = if (isEdit) Icons.Default.Edit else Icons.Default.Delete
                                    val tint = if (isEdit) MaterialTheme.colorScheme.onPrimaryContainer else SemanticDanger
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(bgColor)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = if (isEdit) Alignment.CenterStart else Alignment.CenterEnd
                                    ) {
                                        Icon(icon, contentDescription = null, tint = tint)
                                    }
                                }
                            ) {
                                InventoryItemCard(
                                    item = item,
                                    isExpiring = item.id in state.expiringItemIds,
                                    mode = mode,
                                    showSku = visibility.showSku,
                                    showPrice = visibility.showPrice && mode == WorkspaceMode.COMMERCIAL,
                                    showMinStock = visibility.showMinStock,
                                    onCardClick = {
                                        actionSheetItem = item
                                        actionSheetInitialTab = 0
                                    },
                                    onRecordUse = {
                                        actionSheetItem = item
                                        actionSheetInitialTab = 1
                                    },
                                    onRestock = {
                                        actionSheetItem = item
                                        actionSheetInitialTab = 2
                                    },
                                    onReorder = { onReorderItem(item) }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingItem = null
                showAddEditDialog = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 92.dp),
            containerColor = MaterialTheme.colorScheme.primary
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.addItem)
        }
    }

    if (showAddEditDialog) {
        AddEditItemDialog(
            existing = editingItem,
            categories = config.customCategories,
            units = config.customUnits,
            visibility = visibility,
            mode = mode,
            allCategoryEntities = categoryEntities,
            parties = parties,
            onQuickAddCategory = { newCat ->
                appState.addMainCategory(newCat)
                true
            },
            onQuickAddSubCategory = { main, sub -> appState.addSubCategoryByMainName(main, sub) },
            onQuickAddUnit = { newUnit -> appState.addUnit(newUnit) },
            onQuickAddVendor = { name ->
                appState.saveParty(
                    existingId = null,
                    name = name,
                    type = com.soumen.inventorypro.core.model.PartyType.SUPPLIER,
                    phone = "",
                    email = "",
                    address = "",
                    gstNumber = "",
                    creditLimitPaise = 0L
                )
            },
            onDismiss = { showAddEditDialog = false },
            onSave = { name, sku, barcode, category, subCategory, unit, desc, qty, minQty, cost, retail, wholesale, gst, method, trackBatches, trackSerials, isQuickUse, preferredVendorId, reportError ->
                viewModel.saveItem(
                    existing = editingItem,
                    name = name,
                    sku = sku,
                    barcode = barcode,
                    category = category,
                    subCategory = subCategory,
                    baseUnit = unit,
                    description = desc,
                    openingOrCurrentQtyScaled = qty,
                    minQtyScaled = minQty,
                    avgCostPaise = cost,
                    retailPricePaise = retail,
                    wholesalePricePaise = wholesale,
                    gstPercentScaled = gst,
                    costingMethod = method,
                    trackBatches = trackBatches,
                    trackSerials = trackSerials,
                    isQuickUse = isQuickUse,
                    preferredVendorId = preferredVendorId
                ) { ok, msg ->
                    if (ok) {
                        appState.showMessage(msg)
                        showAddEditDialog = false
                    } else {
                        reportError(msg)
                    }
                }
            }
        )
    }

    actionSheetItem?.let { item ->
        val freshItem = state.allItems.firstOrNull { it.id == item.id } ?: item
        ItemActionSheetDialog(
            item = freshItem,
            initialTab = actionSheetInitialTab,
            mode = mode,
            purposes = purposes.map { it.name }.ifEmpty { listOf("Daily Use", "Guest Meal", "Staff Meal", "Wastage") },
            suppliers = parties.map { it.name },
            viewModel = viewModel,
            database = appState.database,
            allItems = state.allItems,
            onEditRequested = {
                actionSheetItem = null
                editingItem = freshItem
                showAddEditDialog = true
            },
            onDismiss = { actionSheetItem = null },
            onMessage = { appState.showMessage(it) }
        )
    }

    deleteTarget?.let { item ->
        ProtectedConfirmDialog(
            title = "Delete Item?",
            message = "Delete \"${item.name}\" from this store? Ledger history remains preserved for auditing.",
            confirmLabel = strings.delete,
            cancelLabel = strings.cancel,
            destructive = true,
            onConfirm = {
                viewModel.deleteItem(item) { msg ->
                    appState.showMessage(msg)
                    deleteTarget = null
                }
            },
            onCancel = { deleteTarget = null }
        )
    }
}

@Composable
private fun InventoryItemCard(
    item: ItemEntity,
    isExpiring: Boolean,
    mode: WorkspaceMode,
    showSku: Boolean,
    showPrice: Boolean,
    showMinStock: Boolean,
    onCardClick: () -> Unit,
    onRecordUse: () -> Unit,
    onRestock: () -> Unit,
    onReorder: () -> Unit
) {
    val strings = LocalAppStrings.current
    val (statusLabel, badgeBg, badgeFg) = when {
        item.cachedQtyScaled <= 0L -> Triple(strings.outOfStock, SemanticDangerContainer, SemanticDanger)
        item.cachedQtyScaled <= item.minQtyScaled -> Triple(strings.lowStock, SemanticWarningContainer, SemanticWarning)
        else -> Triple(strings.inStock, SemanticPositiveContainer, SemanticPositive)
    }

    val progress = if (item.minQtyScaled > 0L) {
        (item.cachedQtyScaled.toFloat() / (item.minQtyScaled.toFloat() * 2f)).coerceIn(0f, 1f)
    } else if (item.cachedQtyScaled > 0L) 1f else 0f

    GlassCard(
        onClick = onCardClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (item.subCategory.isNotBlank()) "${item.category} → ${item.subCategory}" else item.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (showSku && item.sku.isNotBlank()) {
                        Text(
                            text = "• ${item.sku}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isExpiring) {
                        StatusBadge(
                            label = "Expiring",
                            containerColor = SemanticDangerContainer,
                            contentColor = SemanticDanger
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            StatusBadge(label = statusLabel, containerColor = badgeBg, contentColor = badgeFg)
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (showMinStock && item.minQtyScaled > 0L) {
                    Text(
                        text = "Min: ${Precision.formatQtyWithUnit(item.minQtyScaled, item.baseUnit)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (mode == WorkspaceMode.COMMERCIAL && showPrice) {
                    Text(
                        text = "MRP ${item.retailPricePaise.formatRupees()}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Cost ${item.avgCostPaise.formatRupees()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showMinStock && item.minQtyScaled > 0L) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = badgeFg,
                trackColor = badgeBg.copy(alpha = 0.6f)
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TextButton(onClick = onRecordUse, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.RemoveCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.recordUse, maxLines = 1)
            }
            TextButton(onClick = onRestock, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.restock, maxLines = 1)
            }
            TextButton(onClick = onReorder, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.reorder, maxLines = 1)
            }
        }
    }
}
