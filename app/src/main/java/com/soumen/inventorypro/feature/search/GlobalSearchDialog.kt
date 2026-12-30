package com.soumen.inventorypro.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.MaterialRequisitionEntity
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.state.AppRoute
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.util.GlobalSearchEngine
import com.soumen.inventorypro.core.util.GlobalSearchHit

/**
 * Global Fuzzy Search modal spanning Items (name, SKU, barcode, main/sub-category),
 * Purchase Orders, Material Requisitions, Outbound transactions, and Vendors/Parties.
 */
@Composable
fun GlobalSearchDialog(
    appState: AppStateViewModel,
    onNavigate: (AppRoute) -> Unit,
    onOpenVendor: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val parties by appState.parties.collectAsStateWithLifecycle()
    val storeId = activeStore?.id ?: 0L

    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf(emptyList<com.soumen.inventorypro.core.database.ItemEntity>()) }
    var pos by remember { mutableStateOf(emptyList<PurchaseOrderEntity>()) }
    var mrs by remember { mutableStateOf(emptyList<MaterialRequisitionEntity>()) }
    var outbound by remember { mutableStateOf(emptyList<OutboundTransactionEntity>()) }

    LaunchedEffect(storeId) {
        if (storeId > 0L) {
            items = appState.dao.getAllItemsForStore(storeId)
            pos = appState.dao.getAllPurchaseOrdersForStore(storeId)
            mrs = appState.dao.getAllMaterialRequisitionsForStore(storeId)
            outbound = appState.dao.getAllOutboundTransactionsForStore(storeId)
        }
    }

    val hits = remember(query, items, pos, mrs, outbound, parties) {
        GlobalSearchEngine.search(query, items, pos, mrs, outbound, parties)
    }

    ProtectedModalDialog(
        title = "Global Search",
        subtitle = "Items • POs • MRs • Outbound • Vendors",
        onDismiss = onDismiss,
        maxHeight = 640.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search name, SKU, PO-..., MR-..., vendor…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("global_search_input")
            )

            if (query.isBlank()) {
                Text(
                    text = "Type a keyword (supports typos via Levenshtein fuzzy search).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                )
            } else if (hits.isEmpty()) {
                Text(
                    text = "No matching records found for \"$query\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    items(hits, key = { it.key }) { hit ->
                        val (icon, badgeLabel) = when (hit) {
                            is GlobalSearchHit.ItemHit -> Icons.Default.Inventory2 to "Item"
                            is GlobalSearchHit.PoHit -> Icons.Default.ReceiptLong to "PO"
                            is GlobalSearchHit.MrHit -> Icons.Default.Assignment to "MR"
                            is GlobalSearchHit.OutboundHit -> Icons.Default.ShoppingCart to "Outbound"
                            is GlobalSearchHit.VendorHit -> Icons.Default.People to "Vendor"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (hit) {
                                        is GlobalSearchHit.ItemHit -> onNavigate(AppRoute.INVENTORY)
                                        is GlobalSearchHit.PoHit -> onNavigate(AppRoute.ORDERS)
                                        is GlobalSearchHit.MrHit -> onNavigate(AppRoute.MATERIAL_REQUISITIONS)
                                        is GlobalSearchHit.OutboundHit -> onNavigate(AppRoute.OUTBOUND)
                                        is GlobalSearchHit.VendorHit -> onOpenVendor(hit.party.id)
                                    }
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(hit.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusBadge(
                                    label = badgeLabel,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                }
            }
        }
    }
}
