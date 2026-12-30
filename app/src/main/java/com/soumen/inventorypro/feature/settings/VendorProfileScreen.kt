package com.soumen.inventorypro.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.database.PurchaseOrderItemEntity
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.SectionHeader
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VendorLastPrice(
    val itemName: String,
    val unitName: String,
    val latestPricePaise: Long,
    val previousPricePaise: Long?,
    val latestDate: Long
) {
    val isPriceHike: Boolean
        get() = previousPricePaise != null && latestPricePaise > previousPricePaise
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VendorProfileScreen(
    appState: AppStateViewModel,
    vendorId: Long,
    onCreateNewPo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val parties by appState.parties.collectAsStateWithLifecycle()
    val vendor: PartyEntity? = remember(parties, vendorId) { parties.firstOrNull { it.id == vendorId } }
    val storeId = activeStore?.id ?: 0L

    var orders by remember { mutableStateOf<List<PurchaseOrderEntity>>(emptyList()) }
    var lastPrices by remember { mutableStateOf<List<VendorLastPrice>>(emptyList()) }
    var pendingDeliveryCount by remember { mutableStateOf(0) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    LaunchedEffect(vendor, storeId) {
        if (vendor == null || storeId <= 0L) return@LaunchedEffect
        val vendorOrders = appState.dao.getPurchaseOrdersForVendor(storeId, vendor.id, vendor.name)
        orders = vendorOrders
        pendingDeliveryCount = vendorOrders.count { it.status == OrderStatus.PENDING || it.status == OrderStatus.PARTIAL }

        val orderDates = vendorOrders.associate { it.id to it.orderDate }
        val orderIds = vendorOrders.map { it.id }.toSet()
        val allItems: List<PurchaseOrderItemEntity> = appState.dao.getAllPurchaseOrderItemsForStore(storeId)
            .filter { it.purchaseOrderId in orderIds && it.unitCostPaise > 0L }

        val byItem = allItems.groupBy { it.itemName.trim().lowercase() }
        lastPrices = byItem.values.mapNotNull { list ->
            val sorted = list.sortedByDescending { orderDates[it.purchaseOrderId] ?: 0L }
            val latest = sorted.firstOrNull() ?: return@mapNotNull null
            val previous = sorted.getOrNull(1)
            VendorLastPrice(
                itemName = latest.itemName,
                unitName = latest.unitName,
                latestPricePaise = latest.unitCostPaise,
                previousPricePaise = previous?.unitCostPaise,
                latestDate = orderDates[latest.purchaseOrderId] ?: 0L
            )
        }.sortedByDescending { it.latestDate }
    }

    if (vendor == null) {
        Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                icon = Icons.Default.ReceiptLong,
                title = "Vendor not found",
                subtitle = "Select a vendor from the Parties list."
            )
        }
        return
    }

    val categoryTags = remember(vendor.suppliedCategoriesCsv) {
        vendor.suppliedCategoriesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(vendor.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            if (vendor.contactPerson.isNotBlank()) {
                                Text("Contact: ${vendor.contactPerson}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        StatusBadge(
                            label = vendor.type.name,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    if (vendor.phone.isNotBlank()) Text("Phone: ${vendor.phone}", style = MaterialTheme.typography.bodySmall)
                    if (vendor.whatsappNumber.isNotBlank() && vendor.whatsappNumber != vendor.phone) {
                        Text("WhatsApp: ${vendor.whatsappNumber}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (vendor.email.isNotBlank()) Text("Email: ${vendor.email}", style = MaterialTheme.typography.bodySmall)
                    if (vendor.address.isNotBlank()) Text("Address: ${vendor.address}", style = MaterialTheme.typography.bodySmall)
                    if (vendor.gstNumber.isNotBlank()) Text("GST: ${vendor.gstNumber}", style = MaterialTheme.typography.bodySmall)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge(
                            label = "Terms: ${vendor.paymentTerms}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        StatusBadge(
                            label = "$pendingDeliveryCount Pending Deliver${if (pendingDeliveryCount == 1) "y" else "ies"}",
                            containerColor = if (pendingDeliveryCount > 0) SemanticWarningContainer else SemanticPositiveContainer,
                            contentColor = if (pendingDeliveryCount > 0) SemanticWarning else SemanticPositive
                        )
                    }

                    Text(
                        "Balance: ${vendor.currentBalancePaise.formatRupees()}" +
                            if (vendor.creditLimitPaise > 0L) "  •  Credit Limit: ${vendor.creditLimitPaise.formatRupees()}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (categoryTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categoryTags.forEach { tag ->
                                StatusBadge(
                                    label = tag,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val dial = vendor.phone.filter { it.isDigit() || it == '+' }
                                if (dial.isNotBlank()) {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dial")))
                                } else {
                                    appState.showMessage("No phone number saved.")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Call")
                        }
                        OutlinedButton(
                            onClick = {
                                val wa = (vendor.whatsappNumber.ifBlank { vendor.phone }).filter { it.isDigit() }
                                if (wa.isNotBlank()) {
                                    val msg = Uri.encode("Hello ${vendor.name}, reaching out from ${activeStore?.name ?: "Inventory Pro"}.")
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$wa?text=$msg")))
                                } else {
                                    appState.showMessage("No WhatsApp number saved.")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp")
                        }
                        Button(
                            onClick = onCreateNewPo,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New PO")
                        }
                    }
                }
            }
        }

        item { SectionHeader(title = "Last Purchase Price per Item") }
        if (lastPrices.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        "No purchase history yet for this vendor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(lastPrices, key = { it.itemName }) { lp ->
                GlassCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lp.itemName, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Last bought ${dateFmt.format(Date(lp.latestDate))} • per ${lp.unitName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(lp.latestPricePaise.formatRupees(), fontWeight = FontWeight.Bold)
                            if (lp.isPriceHike && lp.previousPricePaise != null) {
                                StatusBadge(
                                    label = "↑ from ${lp.previousPricePaise.formatRupees()}",
                                    containerColor = SemanticDangerContainer,
                                    contentColor = SemanticDanger,
                                    icon = Icons.Default.TrendingUp
                                )
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader(title = "Purchase History (${orders.size})") }
        if (orders.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        "Orders placed with ${vendor.name} will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(orders, key = { it.id }) { po ->
                GlassCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(po.poNumber, fontWeight = FontWeight.Bold)
                            Text(
                                "${dateFmt.format(Date(po.orderDate))}" +
                                    if (po.invoiceNumber.isNotBlank()) " • Inv: ${po.invoiceNumber}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            StatusBadge(
                                label = po.status.name,
                                containerColor = when (po.status) {
                                    OrderStatus.DELIVERED -> SemanticPositiveContainer
                                    OrderStatus.PARTIAL -> SemanticWarningContainer
                                    OrderStatus.CANCELLED -> SemanticDangerContainer
                                    OrderStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = when (po.status) {
                                    OrderStatus.DELIVERED -> SemanticPositive
                                    OrderStatus.PARTIAL -> SemanticWarning
                                    OrderStatus.CANCELLED -> SemanticDanger
                                    OrderStatus.PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                            Text(
                                po.grandTotalPaise.formatRupees(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
