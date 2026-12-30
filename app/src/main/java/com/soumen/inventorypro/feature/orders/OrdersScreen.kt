package com.soumen.inventorypro.feature.orders

import android.content.Intent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.export.ReportExportEngine
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticInfo
import com.soumen.inventorypro.core.ui.theme.SemanticInfoContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OrdersScreen(
    viewModel: OrdersViewModel,
    appState: AppStateViewModel,
    prefillReorderItem: ItemEntity? = null,
    onPrefillConsumed: () -> Unit = {},
    onOpenBillOcr: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val parties by appState.parties.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportEngine = remember(context, appState.dao) { ReportExportEngine(context, appState.dao) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateEditDialog by remember { mutableStateOf(false) }
    var editingPo by remember { mutableStateOf<PoWithItems?>(null) }
    var confirmPo by remember { mutableStateOf<PoWithItems?>(null) }
    var initialPrefillItem by remember { mutableStateOf<ItemEntity?>(null) }

    LaunchedEffect(prefillReorderItem) {
        if (prefillReorderItem != null) {
            editingPo = null
            initialPrefillItem = prefillReorderItem
            showCreateEditDialog = true
            onPrefillConsumed()
        }
    }

    val list = if (selectedTab == 0) state.pendingOrders else state.historyOrders
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("${strings.pendingDelivery} (${state.pendingOrders.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${strings.orderHistory} (${state.historyOrders.size})") }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(onClick = onOpenBillOcr) {
                    Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Bill OCR")
                }
            }

            if (list.isEmpty()) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.ShoppingCart,
                            title = if (selectedTab == 0) "No pending orders" else "No completed orders yet",
                            subtitle = if (selectedTab == 0) {
                                "Create a purchase order with smart low-stock suggestions or scan a supplier bill."
                            } else {
                                "Confirmed deliveries appear here for easy reference."
                            },
                            actionLabel = if (selectedTab == 0) strings.newOrder else null,
                            onAction = if (selectedTab == 0) {
                                {
                                    editingPo = null
                                    initialPrefillItem = null
                                    showCreateEditDialog = true
                                }
                            } else null,
                            secondaryActions = if (selectedTab == 0) listOf("Scan Bill OCR" to onOpenBillOcr) else emptyList()
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(list, key = { it.order.id }) { poWithItems ->
                        val po = poWithItems.order
                        val previewLine = poWithItems.items.joinToString(", ") {
                            "${it.itemName} (${Precision.formatQtyWithUnit(it.orderedQtyScaled, it.unitName)})"
                        }
                        val (badgeBg, badgeFg) = when (po.status) {
                            OrderStatus.PENDING -> SemanticWarningContainer to SemanticWarning
                            OrderStatus.PARTIAL -> SemanticInfoContainer to SemanticInfo
                            OrderStatus.DELIVERED -> SemanticPositiveContainer to SemanticPositive
                            OrderStatus.CANCELLED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        GlassCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = po.poNumber,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        StatusBadge(label = po.status.name, containerColor = badgeBg, contentColor = badgeFg)
                                    }
                                    if (po.supplierName.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        StatusBadge(
                                            label = po.supplierName,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "${dateFmt.format(Date(po.orderDate))} • ${poWithItems.items.size} item(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (previewLine.isNotBlank()) {
                                        Text(
                                            text = previewLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (po.grandTotalPaise > 0L) {
                                    Text(
                                        text = po.grandTotalPaise.formatRupees(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            runCatching {
                                                withContext(Dispatchers.IO) {
                                                    exportEngine.exportSinglePurchaseOrderPdf(po, config.companyProfile)
                                                }
                                            }.onSuccess { file ->
                                                exportEngine.shareFile(file, "application/pdf", strings.pdf)
                                            }.onFailure { err ->
                                                appState.showMessage(err.message ?: "Failed to generate PO PDF.")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = strings.pdf, tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = {
                                        val includePrice = config.fieldVisibility.showPriceInOrderShare
                                        val shareText = buildString {
                                            appendLine("Purchase Order: ${po.poNumber}")
                                            if (config.companyProfile.name.isNotBlank()) appendLine("From: ${config.companyProfile.name}")
                                            if (po.supplierName.isNotBlank()) appendLine("Supplier: ${po.supplierName}")
                                            appendLine("Date: ${dateFmt.format(Date(po.orderDate))}")
                                            appendLine("")
                                            poWithItems.items.forEachIndexed { idx, item ->
                                                val line = "${idx + 1}. ${item.itemName} - ${Precision.formatQtyWithUnit(item.orderedQtyScaled, item.unitName)}"
                                                if (includePrice && item.unitCostPaise > 0L) {
                                                    appendLine("$line @ ${item.unitCostPaise.formatRupees()}")
                                                } else {
                                                    appendLine(line)
                                                }
                                            }
                                            if (includePrice && po.grandTotalPaise > 0L) {
                                                appendLine("")
                                                appendLine("Total: ${po.grandTotalPaise.formatRupees()}")
                                            }
                                        }
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(intent, strings.share))
                                    }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = strings.share, tint = MaterialTheme.colorScheme.primary)
                                }
                                if (po.status == OrderStatus.PENDING || po.status == OrderStatus.PARTIAL) {
                                    TextButton(onClick = {
                                        editingPo = poWithItems
                                        initialPrefillItem = null
                                        showCreateEditDialog = true
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.edit)
                                    }
                                    Button(
                                        onClick = { confirmPo = poWithItems },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.confirmDelivery)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingPo = null
                initialPrefillItem = null
                showCreateEditDialog = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 92.dp),
            containerColor = MaterialTheme.colorScheme.primary
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.newOrder)
        }
    }

    if (showCreateEditDialog) {
        val categoryEntities by appState.categories.collectAsStateWithLifecycle()
        PlaceEditOrderDialog(
            editingPo = editingPo,
            prefillItem = initialPrefillItem,
            storeItems = state.storeItems,
            lowStockSuggestions = state.lowStockSuggestions,
            parties = parties,
            categories = config.customCategories,
            units = config.customUnits,
            allCategoryEntities = categoryEntities,
            onQuickAddMainCategory = { name -> appState.addMainCategory(name) },
            onQuickAddSubCategory = { main, sub -> appState.addSubCategoryByMainName(main, sub) },
            onQuickAddUnit = { name -> appState.addUnit(name) },
            onDismiss = { showCreateEditDialog = false },
            onSave = { supplierName, supplierPartyId, invoiceNo, notes, lines, reportError ->
                viewModel.saveOrder(
                    editingPoId = editingPo?.order?.id,
                    supplierName = supplierName,
                    supplierPartyId = supplierPartyId,
                    invoiceNumber = invoiceNo,
                    notes = notes,
                    lines = lines
                ) { ok, msg ->
                    if (ok) {
                        appState.showMessage(msg)
                        showCreateEditDialog = false
                    } else reportError(msg)
                }
            }
        )
    }

    confirmPo?.let { target ->
        ConfirmDeliveryDialog(
            poWithItems = target,
            categories = config.customCategories,
            onQuickAddCategory = { newCat -> appState.addCategory(newCat) },
            onDismiss = { confirmPo = null },
            onConfirm = { deliveryLines, invoiceNo, reportError ->
                viewModel.confirmDelivery(
                    po = target.order,
                    lines = deliveryLines,
                    invoiceNumber = invoiceNo
                ) { ok, msg ->
                    if (ok) {
                        appState.showMessage(msg)
                        confirmPo = null
                    } else reportError(msg)
                }
            }
        )
    }
}
