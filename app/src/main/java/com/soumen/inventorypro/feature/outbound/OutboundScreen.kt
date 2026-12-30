package com.soumen.inventorypro.feature.outbound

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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.export.ReportExportEngine
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedConfirmDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticInfo
import com.soumen.inventorypro.core.ui.theme.SemanticInfoContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OutboundScreen(
    viewModel: OutboundViewModel,
    appState: AppStateViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val parties by appState.parties.collectAsStateWithLifecycle()
    val purposes by appState.usagePurposes.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportEngine = remember(context, appState.dao) { ReportExportEngine(context, appState.dao) }
    val mode = activeStore?.mode ?: WorkspaceMode.COMMERCIAL

    var showCartDialog by remember { mutableStateOf(false) }
    var reverseTarget by remember { mutableStateOf<OutboundSummaryRow?>(null) }

    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    Box(modifier = modifier.fillMaxSize()) {
        if (state.transactions.isEmpty()) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.PointOfSale,
                        title = if (mode == WorkspaceMode.COMMERCIAL) "No sales recorded yet" else "No outbound issues yet",
                        subtitle = if (mode == WorkspaceMode.COMMERCIAL) {
                            "Start a POS bill with automatic GST, profit, and batch costing."
                        } else {
                            "Record daily consumption tagged by department or purpose."
                        },
                        actionLabel = strings.newOutbound,
                        onAction = { showCartDialog = true }
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.transactions, key = { it.transaction.id }) { row ->
                    val tx = row.transaction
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
                                        text = tx.refNumber,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (tx.isReversed) {
                                        StatusBadge(
                                            label = strings.reversed,
                                            containerColor = SemanticDangerContainer,
                                            contentColor = SemanticDanger
                                        )
                                    } else {
                                        StatusBadge(
                                            label = tx.paymentMode.name.replace('_', ' '),
                                            containerColor = if (mode == WorkspaceMode.COMMERCIAL) SemanticPositiveContainer else SemanticInfoContainer,
                                            contentColor = if (mode == WorkspaceMode.COMMERCIAL) SemanticPositive else SemanticInfo
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${tx.purposeTag.ifBlank { "General" }} • ${dateFmt.format(Date(tx.timestamp))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${Precision.formatQty(row.totalQtyScaled)} total units (${row.lineCount} item${if (row.lineCount == 1) "" else "s"})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (mode == WorkspaceMode.COMMERCIAL) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = tx.grandTotalPaise.formatRupees(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (tx.taxPaise > 0L) {
                                        Text(
                                            text = "GST ${tx.taxPaise.formatRupees()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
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
                                                exportEngine.exportSingleOutboundReceiptPdf(tx, mode, config.companyProfile)
                                            }
                                        }.onSuccess { file ->
                                            exportEngine.shareFile(file, "application/pdf", strings.pdf)
                                        }.onFailure { err ->
                                            appState.showMessage(err.message ?: "Failed to generate receipt PDF.")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = strings.pdf,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    val summary = buildString {
                                        appendLine("${config.companyProfile.name.ifBlank { "Inventory Pro" }} - ${tx.refNumber}")
                                        appendLine("Date: ${dateFmt.format(Date(tx.timestamp))}")
                                        appendLine("Purpose/Party: ${tx.purposeTag}")
                                        appendLine("Qty: ${Precision.formatQty(row.totalQtyScaled)} (${row.lineCount} items)")
                                        if (mode == WorkspaceMode.COMMERCIAL) {
                                            appendLine("Total: ${tx.grandTotalPaise.formatRupees()}")
                                        }
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(Intent.createChooser(intent, strings.share))
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = strings.share,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!tx.isReversed) {
                                TextButton(onClick = { reverseTarget = row }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = strings.undoReverse,
                                        modifier = Modifier.size(18.dp),
                                        tint = SemanticDanger
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.undoReverse, color = SemanticDanger)
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCartDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 92.dp),
            containerColor = MaterialTheme.colorScheme.primary
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.newOutbound)
        }
    }

    if (showCartDialog) {
        OutboundCartDialog(
            mode = mode,
            items = state.items,
            parties = parties,
            purposes = purposes.map { it.name }.ifEmpty { listOf("Guest Meal", "Staff Meal", "Wastage", "Daily Use") },
            availableUnits = config.customUnits,
            allowNegativeStock = config.fieldVisibility.allowNegativeStock,
            unitConversionsByItem = state.unitConversionsByItem,
            dao = appState.dao,
            hasManagerPin = !activeStore?.managerPinHash.isNullOrBlank(),
            verifyPin = appState::verifyManagerPin,
            onQuickAddPurpose = { name -> appState.addUsagePurpose(name, isWastage = false) },
            onQuickAddParty = { name ->
                appState.saveParty(
                    existingId = null,
                    name = name,
                    type = com.soumen.inventorypro.core.model.PartyType.CUSTOMER,
                    phone = "",
                    email = "",
                    address = "",
                    gstNumber = "",
                    creditLimitPaise = 0L
                )
            },
            onDismiss = { showCartDialog = false },
            onCheckout = { lines, partyId, purpose, paymentMode, isWholesale, discountPaise, note, reportError ->
                viewModel.checkoutCart(
                    mode = mode,
                    lines = lines,
                    partyId = partyId,
                    purposeTag = purpose,
                    paymentMode = paymentMode,
                    isWholesale = isWholesale,
                    discountPaise = discountPaise,
                    note = note
                ) { ok, msg ->
                    if (ok) {
                        appState.showMessage(msg)
                        showCartDialog = false
                    } else reportError(msg)
                }
            }
        )
    }

    reverseTarget?.let { target ->
        ProtectedConfirmDialog(
            title = "Reverse ${target.transaction.refNumber}?",
            message = "This will keep the original ledger entry intact and append compensating REVERSAL entries to restore stock quantities.",
            confirmLabel = strings.undoReverse,
            cancelLabel = strings.cancel,
            destructive = true,
            onConfirm = {
                viewModel.reverseTransaction(target) { msg ->
                    appState.showMessage(msg)
                    reverseTarget = null
                }
            },
            onCancel = { reverseTarget = null }
        )
    }
}
