package com.soumen.inventorypro.feature.batches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedConfirmDialog
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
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
fun BatchesScreen(
    viewModel: BatchesViewModel,
    appState: AppStateViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    var adjustTarget by remember { mutableStateOf<BatchRow?>(null) }
    var wastageTarget by remember { mutableStateOf<BatchRow?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(BatchFilter.entries, key = { it.name }) { filter ->
                FilterChip(
                    selected = state.selectedFilter == filter,
                    onClick = { viewModel.selectFilter(filter) },
                    label = { Text(filter.label) }
                )
            }
        }

        if (state.rows.isEmpty()) {
            LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.fillMaxSize()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.EventBusy,
                        title = "No batches in this filter",
                        subtitle = "Enable batch tracking on items or add batch codes/expiry dates during Stock In."
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.rows, key = { it.batch.id }) { row ->
                    val batch = row.batch
                    val unit = row.item?.baseUnit ?: "pcs"
                    val now = System.currentTimeMillis()
                    val (expLabel, expBg, expFg) = when {
                        batch.expiryDate == null -> Triple("No Expiry", SemanticInfoContainer, SemanticInfo)
                        batch.expiryDate < now -> Triple("Expired", SemanticDangerContainer, SemanticDanger)
                        batch.expiryDate <= now + 7L * 24L * 60L * 60L * 1000L -> Triple("≤ 7d Expiry", SemanticDangerContainer, SemanticDanger)
                        batch.expiryDate <= now + 30L * 24L * 60L * 60L * 1000L -> Triple("≤ 30d Expiry", SemanticWarningContainer, SemanticWarning)
                        else -> Triple(dateFmt.format(Date(batch.expiryDate)), SemanticPositiveContainer, SemanticPositive)
                    }

                    GlassCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    row.item?.name ?: "Item #${batch.itemId}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Batch: ${batch.batchCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(expLabel, expBg, expFg)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Remaining: ${Precision.formatQtyWithUnit(batch.remainingQtyScaled, unit)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Cost: ${batch.unitCostPaise.formatRupees()}/$unit • Bought ${dateFmt.format(Date(batch.purchaseDate))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(
                                label = row.item?.costingMethod?.name ?: "FIFO",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (batch.remainingQtyScaled > 0L) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { adjustTarget = row }) {
                                    Icon(Icons.Default.Edit, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Adjust")
                                }
                                TextButton(onClick = { wastageTarget = row }) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = SemanticDanger)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Wastage", color = SemanticDanger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    adjustTarget?.let { target ->
        var qtyText by remember(target.batch.id) { mutableStateOf(Precision.formatQty(target.batch.remainingQtyScaled)) }
        var note by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        ProtectedModalDialog(
            title = "Adjust Batch ${target.batch.batchCode}",
            subtitle = target.item?.name ?: "",
            onDismiss = { adjustTarget = null },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { adjustTarget = null }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val parsed = Precision.parseQtyToScaled(qtyText)
                        if (parsed == null || parsed < 0L) {
                            error = "Enter a valid non-negative decimal quantity."
                        } else {
                            viewModel.adjustBatchQty(target, parsed, note) { ok, msg ->
                                if (ok) {
                                    appState.showMessage(msg)
                                    adjustTarget = null
                                } else error = msg
                            }
                        }
                    }) { Text("Save") }
                }
            }
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it; error = null },
                    label = { Text("New Remaining Qty (${target.item?.baseUnit ?: "pcs"})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reason / Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    wastageTarget?.let { target ->
        val unit = target.item?.baseUnit ?: "pcs"
        ProtectedConfirmDialog(
            title = "Mark Batch as Wastage?",
            message = "Deduct ${Precision.formatQtyWithUnit(target.batch.remainingQtyScaled, unit)} from batch ${target.batch.batchCode} as WASTAGE_OUT?",
            confirmLabel = "Mark Wastage",
            destructive = true,
            onConfirm = {
                viewModel.markWastageExpired(target, "Marked expired/wastage") { msg ->
                    appState.showMessage(msg)
                    wastageTarget = null
                }
            },
            onCancel = { wastageTarget = null }
        )
    }
}
