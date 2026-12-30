package com.soumen.inventorypro.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.StockLedgerEntity
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppRoute
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.SectionHeader
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticInfo
import com.soumen.inventorypro.core.ui.theme.SemanticInfoContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    appState: AppStateViewModel,
    onNavigate: (AppRoute) -> Unit,
    onTriggerQuickStockIn: () -> Unit,
    onOpenBillOcr: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val purposes by appState.usagePurposes.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val mode = activeStore?.mode ?: WorkspaceMode.COMMERCIAL

    var quickUseTarget by remember { mutableStateOf<ItemEntity?>(null) }
    var showAllActivity by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Mode indicator header strip
        item {
            GlassCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.storeName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (mode == WorkspaceMode.COMMERCIAL) strings.modeCommercial else strings.modeConsumption,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        label = "${state.totalItems} SKUs",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        icon = Icons.Default.Inventory2
                    )
                }
            }
        }

        // Action Required Card (both modes)
        item {
            GlassCard {
                SectionHeader(title = strings.actionRequired)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AlertTile(
                        label = if (mode == WorkspaceMode.CONSUMPTION) "Restock" else strings.lowStock,
                        count = state.lowStockCount,
                        icon = Icons.Default.WarningAmber,
                        bg = SemanticWarningContainer,
                        fg = SemanticWarning,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppRoute.INVENTORY) }
                    )
                    AlertTile(
                        label = strings.expiringSoon,
                        count = state.expiringCount,
                        icon = Icons.Default.EventBusy,
                        bg = SemanticDangerContainer,
                        fg = SemanticDanger,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppRoute.BATCHES_EXPIRY) }
                    )
                    AlertTile(
                        label = strings.pendingApprovals,
                        count = state.pendingApprovalsCount,
                        icon = Icons.Default.Checklist,
                        bg = SemanticInfoContainer,
                        fg = SemanticInfo,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppRoute.APPROVALS) }
                    )
                }
            }
        }

        if (mode == WorkspaceMode.COMMERCIAL) {
            // Valuation & Today's Outbound/Sales summary
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassCard(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.stockValuation,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = state.stockValuationPaise.formatRupees(showDecimalsWhenZero = false),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${state.totalItems} active items",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassCard(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.todaysSales,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = state.todaysSalesPaise.formatRupees(showDecimalsWhenZero = false),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = SemanticPositive
                        )
                        Text(
                            text = "Profit: ${state.todaysProfitPaise.formatRupees(showDecimalsWhenZero = false)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Quick Create Grid
            item {
                GlassCard {
                    SectionHeader(title = strings.quickCreate)
                    Spacer(Modifier.height(12.dp))
                    val actions = listOf(
                        Triple(strings.stockIn, Icons.Default.AddBox) { onTriggerQuickStockIn() },
                        Triple(strings.navOutbound, Icons.Default.PointOfSale) { onNavigate(AppRoute.OUTBOUND) },
                        Triple(strings.billOcr, Icons.Default.DocumentScanner) { onOpenBillOcr() },
                        Triple("Requisitions", Icons.Default.Checklist) { onNavigate(AppRoute.MATERIAL_REQUISITIONS) },
                        Triple(strings.aiCommand, Icons.Default.AutoAwesome) { onNavigate(AppRoute.AI_ASSISTANT) },
                        Triple(strings.navOrders, Icons.Default.ShoppingCart) { onNavigate(AppRoute.ORDERS) }
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        actions.chunked(3).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row.forEach { (label, icon, onClick) ->
                                    QuickActionButton(
                                        label = label,
                                        icon = icon,
                                        onClick = onClick,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6-Month Trend Card
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(title = strings.sixMonthTrend, modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    SixMonthTrendChart(
                        points = state.monthlyTrend,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        LegendDot(color = MaterialTheme.colorScheme.primary, label = "Inbound")
                        Spacer(Modifier.width(18.dp))
                        LegendDot(color = MaterialTheme.colorScheme.tertiary, label = "Outbound")
                    }
                }
            }
        } else {
            // CONSUMPTION MODE: Clean, zero selling price/profit/credit clutter!
            item {
                GlassCard {
                    SectionHeader(
                        title = strings.quickUse,
                        actionLabel = strings.navStock,
                        onAction = { onNavigate(AppRoute.INVENTORY) }
                    )
                    Spacer(Modifier.height(10.dp))
                    if (state.quickUseItems.isEmpty()) {
                        Text(
                            text = "Pin frequently used items in Inventory to log daily consumption with one tap.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.quickUseItems, key = { it.id }) { item ->
                                FilterChip(
                                    selected = false,
                                    onClick = { quickUseTarget = item },
                                    label = {
                                        Text(
                                            "${item.name} (${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)})",
                                            maxLines = 1
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Inventory2,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Today's Usage grouped by purpose tag
            item {
                GlassCard {
                    SectionHeader(title = strings.todaysUsage)
                    Spacer(Modifier.height(10.dp))
                    if (state.todaysUsageByPurpose.isEmpty()) {
                        Text(
                            text = "No internal usage recorded today yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.todaysUsageByPurpose.forEachIndexed { idx, summary ->
                            if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(summary.purpose, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${summary.entryCount} entries",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    Precision.formatQty(summary.totalQtyScaled) + " units",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Weekly Restock / Shopping List shortcut
            item {
                GlassCard(onClick = { onNavigate(AppRoute.ORDERS) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingCart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.weeklyRestock,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (state.lowStockCount > 0) {
                                    "${state.lowStockCount} item(s) below minimum stock"
                                } else {
                                    "All essentials are adequately stocked"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open orders"
                        )
                    }
                }
            }

            item {
                GlassCard(onClick = { onNavigate(AppRoute.MATERIAL_REQUISITIONS) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Material Requisitions (MR)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Request items by department & split into vendor POs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open requisitions"
                        )
                    }
                }
            }
        }

        // Today's Activity / Outbound preview
        item {
            SectionHeader(
                title = strings.todaysActivity,
                actionLabel = if (state.todaysLedger.isNotEmpty()) strings.seeAll else null,
                onAction = { showAllActivity = true }
            )
        }

        if (state.todaysLedger.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "No movements today",
                    subtitle = "Stock-ins, sales, and department consumption entries will appear here.",
                    actionLabel = strings.stockIn,
                    onAction = onTriggerQuickStockIn,
                    secondaryActions = listOf(
                        "New Requisition" to { onNavigate(AppRoute.MATERIAL_REQUISITIONS) },
                        "Scan Bill OCR" to onOpenBillOcr
                    )
                )
            }
        } else {
            items(state.todaysLedger.take(5), key = { it.id }) { entry ->
                ActivityRowCard(
                    entry = entry,
                    itemName = state.itemNamesById[entry.itemId] ?: "Item #${entry.itemId}",
                    unit = state.itemUnitsById[entry.itemId] ?: "",
                    showMonetary = mode == WorkspaceMode.COMMERCIAL
                )
            }
        }
    }

    // One-tap Quick Use dialog
    quickUseTarget?.let { item ->
        val purposeNames = purposes.map { it.name }.ifEmpty { listOf("Daily Use", "Guest Meal", "Staff Meal", "Wastage") }
        QuickUseDialog(
            item = item,
            purposes = purposeNames,
            onDismiss = { quickUseTarget = null },
            onConfirm = { qtyScaled, purpose, note ->
                viewModel.recordQuickConsumption(item, qtyScaled, purpose, note) { ok, msg ->
                    appState.showMessage(msg)
                    if (ok) quickUseTarget = null
                }
            }
        )
    }

    // See All Activity Dialog
    if (showAllActivity) {
        ProtectedModalDialog(
            title = strings.todaysActivity,
            subtitle = "${state.todaysLedger.size} ledger entries today",
            onDismiss = { showAllActivity = false },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showAllActivity = false }) { Text(strings.close) }
                }
            }
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.todaysLedger, key = { it.id }) { entry ->
                    ActivityRowCard(
                        entry = entry,
                        itemName = state.itemNamesById[entry.itemId] ?: "Item #${entry.itemId}",
                        unit = state.itemUnitsById[entry.itemId] ?: "",
                        showMonetary = mode == WorkspaceMode.COMMERCIAL
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertTile(
    label: String,
    count: Int,
    icon: ImageVector,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bg.copy(alpha = 0.85f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SixMonthTrendChart(
    points: List<MonthlyTrendPoint>,
    modifier: Modifier = Modifier
) {
    val inboundColor = MaterialTheme.colorScheme.primary
    val outboundColor = MaterialTheme.colorScheme.tertiary
    val axisColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val maxVal = points.maxOfOrNull { maxOf(it.inboundPaise, it.outboundPaise) }?.coerceAtLeast(1L) ?: 1L
            val groupCount = points.size.coerceAtLeast(1)
            val groupWidth = size.width / groupCount
            val barWidth = (groupWidth * 0.28f).coerceAtLeast(6f)
            val chartBottom = size.height - 6f

            drawLine(
                color = axisColor,
                start = Offset(0f, chartBottom),
                end = Offset(size.width, chartBottom),
                strokeWidth = 2f
            )

            points.forEachIndexed { idx, point ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val inHeight = (point.inboundPaise.toFloat() / maxVal.toFloat()) * (chartBottom - 10f)
                val outHeight = (point.outboundPaise.toFloat() / maxVal.toFloat()) * (chartBottom - 10f)

                drawRoundRect(
                    color = inboundColor,
                    topLeft = Offset(centerX - barWidth - 3f, chartBottom - inHeight.coerceAtLeast(4f)),
                    size = Size(barWidth, inHeight.coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = outboundColor,
                    topLeft = Offset(centerX + 3f, chartBottom - outHeight.coerceAtLeast(4f)),
                    size = Size(barWidth, outHeight.coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { point ->
                Text(
                    text = point.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ActivityRowCard(
    entry: StockLedgerEntity,
    itemName: String,
    unit: String,
    showMonetary: Boolean
) {
    val isInbound = entry.debitQtyScaled > 0L
    val qtyScaled = if (isInbound) entry.debitQtyScaled else entry.creditQtyScaled
    val amountPaise = if (entry.unitPricePaise > 0L) {
        Precision.lineTotalPaise(qtyScaled, entry.unitPricePaise)
    } else {
        Precision.lineTotalPaise(qtyScaled, entry.unitCostPaise)
    }
    val timeStr = remember(entry.timestamp) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(entry.timestamp))
    }

    GlassCard(contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(itemName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${entry.type.name.replace('_', ' ')}${if (entry.purposeOrParty.isNotBlank()) " • ${entry.purposeOrParty}" else ""} • $timeStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${if (isInbound) "+" else "-"}${Precision.formatQtyWithUnit(qtyScaled, unit)}",
                    fontWeight = FontWeight.Bold,
                    color = if (entry.type == LedgerType.REVERSAL) SemanticWarning else if (isInbound) SemanticPositive else SemanticDanger
                )
                if (showMonetary && amountPaise > 0L) {
                    Text(
                        text = amountPaise.formatRupees(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickUseDialog(
    item: ItemEntity,
    purposes: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (qtyScaled: Long, purpose: String, note: String) -> Unit
) {
    var qtyText by remember { mutableStateOf("1") }
    var selectedPurpose by remember { mutableStateOf(purposes.first()) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    ProtectedModalDialog(
        title = "Quick Use: ${item.name}",
        subtitle = "Available: ${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)}",
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val qtyScaled = Precision.parseQtyToScaled(qtyText)
                    if (qtyScaled == null || qtyScaled <= 0L) {
                        error = "Enter a valid positive decimal quantity."
                    } else {
                        onConfirm(qtyScaled, selectedPurpose, note)
                    }
                }) {
                    Text("Record Usage")
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = qtyText,
                onValueChange = { qtyText = it; error = null },
                label = { Text("Quantity (${item.baseUnit})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            AppDropdownField(
                label = "Purpose / Department",
                selectedText = selectedPurpose,
                options = purposes,
                onOptionSelected = { selectedPurpose = it }
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}
