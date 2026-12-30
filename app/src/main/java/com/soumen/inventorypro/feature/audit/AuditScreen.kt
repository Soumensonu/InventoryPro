package com.soumen.inventorypro.feature.audit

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import com.soumen.inventorypro.feature.inventory.ManagerPinVerifyDialog

@Composable
fun AuditScreen(
    viewModel: AuditViewModel,
    appState: AppStateViewModel,
    onCreatePoForItem: (ItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    val countDrafts = remember { mutableStateMapOf<Long, String>() }
    val noteDrafts = remember { mutableStateMapOf<Long, String>() }
    var showPinGate by remember { mutableStateOf(false) }

    val sendForApproval = config.fieldVisibility.requireApprovalForAudit

    fun executeApply() {
        val entries = state.items.mapNotNull { item ->
            val raw = countDrafts[item.id] ?: return@mapNotNull null
            val parsed = Precision.parseQtyToScaled(raw) ?: return@mapNotNull null
            AuditDraftEntry(
                itemId = item.id,
                physicalQtyScaled = parsed.coerceAtLeast(0L),
                note = noteDrafts[item.id].orEmpty()
            )
        }
        viewModel.applyAuditAdjustments(entries, sendForApproval = sendForApproval) { ok, msg ->
            appState.showMessage(msg)
            if (ok) {
                countDrafts.clear()
                noteDrafts.clear()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Closing Audit") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Weekly Restock (${state.lowStockItems.size})") }
                )
            }

            if (selectedTab == 0) {
                if (state.items.isEmpty()) {
                    LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.FactCheck,
                                title = "No items to audit",
                                subtitle = "Add inventory items first to perform a closing physical stock count."
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.items, key = { it.id }) { item ->
                            val raw = countDrafts[item.id] ?: Precision.formatQty(item.cachedQtyScaled)
                            val parsed = Precision.parseQtyToScaled(raw) ?: item.cachedQtyScaled
                            val variance = Precision.varianceScaled(parsed, item.cachedQtyScaled)
                            val (vBg, vFg) = when {
                                variance == 0L -> SemanticPositiveContainer to SemanticPositive
                                variance > 0L -> SemanticWarningContainer to SemanticWarning
                                else -> SemanticDangerContainer to SemanticDanger
                            }
                            GlassCard(contentPadding = PaddingValues(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            "System: ${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(
                                        label = (if (variance > 0L) "+" else "") + Precision.formatQtyWithUnit(variance, item.baseUnit),
                                        containerColor = vBg,
                                        contentColor = vFg
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = raw,
                                        onValueChange = { countDrafts[item.id] = it },
                                        label = { Text("Physical Count") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = noteDrafts[item.id] ?: "",
                                        onValueChange = { noteDrafts[item.id] = it },
                                        label = { Text("Note") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Weekly Restock / Shopping List tab
                if (state.lowStockItems.isEmpty()) {
                    LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.ShoppingCart,
                                title = "All stock levels healthy",
                                subtitle = "No items are currently at or below their minimum stock threshold."
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            OutlinedButton(
                                onClick = {
                                    val includePrice = config.fieldVisibility.showPriceInOrderShare
                                    val text = buildString {
                                        appendLine("Weekly Restock List - ${activeStore?.name ?: "Main Store"}")
                                        appendLine("")
                                        state.lowStockItems.forEachIndexed { idx, item ->
                                            val suggested = (item.minQtyScaled * 2 - item.cachedQtyScaled).coerceAtLeast(Precision.QTY_SCALE)
                                            val line = "${idx + 1}. ${item.name} — Need ${Precision.formatQtyWithUnit(suggested, item.baseUnit)} (Now: ${Precision.formatQty(item.cachedQtyScaled)})"
                                            if (includePrice && item.avgCostPaise > 0L) {
                                                appendLine("$line @ ${item.avgCostPaise.formatRupees()}")
                                            } else {
                                                appendLine(line)
                                            }
                                        }
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Restock List"))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Restock List")
                            }
                        }

                        items(state.lowStockItems, key = { "restock_${it.id}" }) { item ->
                            val suggested = (item.minQtyScaled * 2 - item.cachedQtyScaled).coerceAtLeast(Precision.QTY_SCALE)
                            GlassCard(contentPadding = PaddingValues(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Now: ${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)} • Min: ${Precision.formatQtyWithUnit(item.minQtyScaled, item.baseUnit)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SemanticDanger
                                        )
                                        Text(
                                            "Suggested Order: ${Precision.formatQtyWithUnit(suggested, item.baseUnit)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Button(onClick = { onCreatePoForItem(item) }) {
                                        Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Create PO")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == 0 && state.items.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 84.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sendForApproval) "Routes to Staff Approvals" else "Posts AUDIT_ADJUSTMENT",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Button(onClick = {
                        val hasPin = !activeStore?.managerPinHash.isNullOrBlank()
                        if (!sendForApproval && hasPin) {
                            showPinGate = true
                        } else {
                            executeApply()
                        }
                    }) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (sendForApproval) "Submit for Approval" else "Apply Audit")
                    }
                }
            }
        }
    }

    if (showPinGate) {
        ManagerPinVerifyDialog(
            title = "Manager PIN for Audit",
            reason = "Confirm PIN to directly post closing audit adjustments.",
            verifyPin = appState::verifyManagerPin,
            onVerified = {
                showPinGate = false
                executeApply()
            },
            onDismiss = { showPinGate = false }
        )
    }
}
