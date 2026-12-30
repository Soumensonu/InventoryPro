package com.soumen.inventorypro.feature.approvals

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.model.ApprovalStatus
import com.soumen.inventorypro.core.model.MrStatus
import com.soumen.inventorypro.core.model.Precision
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
import com.soumen.inventorypro.feature.inventory.ManagerPinVerifyDialog
import com.soumen.inventorypro.feature.mr.MaterialRequisitionViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ApprovalsScreen(
    viewModel: ApprovalsViewModel,
    appState: AppStateViewModel,
    mrViewModel: MaterialRequisitionViewModel? = null,
    onOpenMrs: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val mrs = mrViewModel?.mrs?.collectAsStateWithLifecycle()?.value.orEmpty()
    val allMrItems = mrViewModel?.allMrItems?.collectAsStateWithLifecycle()?.value.orEmpty()
    val pendingMrs = remember(mrs) { mrs.filter { it.status == MrStatus.PENDING_APPROVAL } }
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    var pendingPinAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    if (approvals.isEmpty() && pendingMrs.isEmpty()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
            modifier = modifier.fillMaxSize()
        ) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Checklist,
                    title = "No approval requests",
                    subtitle = "Pending Material Requisitions and staff stock adjustments sent for review appear here.",
                    secondaryActions = if (mrViewModel != null) {
                        listOf("Open Requisitions" to onOpenMrs)
                    } else emptyList()
                )
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (pendingMrs.isNotEmpty() && mrViewModel != null) {
                item(key = "header_mrs") {
                    SectionHeader(
                        title = "Material Requisitions (${pendingMrs.size})",
                        actionLabel = "View All",
                        onAction = onOpenMrs
                    )
                }
                items(pendingMrs, key = { "mr_${it.id}" }) { mr ->
                    val lineCount = allMrItems.count { it.mrId == mr.id }
                    GlassCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Assignment,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${mr.mrNumber} • ${mr.department}",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Text(
                                    text = "${mr.requestedBy} • $lineCount item(s) • ${dateFmt.format(Date(mr.createdAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (mr.note.isNotBlank()) {
                                    Text(
                                        text = mr.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusBadge(mr.priority.name, SemanticWarningContainer, SemanticWarning)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(onClick = {
                                val run = { mrViewModel.deleteMr(mr) }
                                if (!activeStore?.managerPinHash.isNullOrBlank()) {
                                    pendingPinAction = run
                                } else run()
                            }) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = SemanticDanger)
                                Spacer(Modifier.width(4.dp))
                                Text("Reject", color = SemanticDanger)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = {
                                val run = { mrViewModel.approveMr(mr) }
                                if (!activeStore?.managerPinHash.isNullOrBlank()) {
                                    pendingPinAction = run
                                } else run()
                            }) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Approve MR")
                            }
                        }
                    }
                }
            }

            if (approvals.isNotEmpty()) {
                if (pendingMrs.isNotEmpty()) {
                    item(key = "header_stock_approvals") {
                        SectionHeader(title = "Stock Adjustments (${approvals.size})")
                    }
                }
                items(approvals, key = { it.id }) { req ->
                    val (bg, fg) = when (req.status) {
                        ApprovalStatus.PENDING -> SemanticWarningContainer to SemanticWarning
                        ApprovalStatus.APPROVED -> SemanticPositiveContainer to SemanticPositive
                        ApprovalStatus.REJECTED -> SemanticDangerContainer to SemanticDanger
                    }
                    GlassCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.itemName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${req.requestedBy} • ${dateFmt.format(Date(req.createdAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(req.status.name, bg, fg)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Delta: ${if (req.deltaQtyScaled > 0L) "+" else ""}${Precision.formatQty(req.deltaQtyScaled)} • ${req.reason}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (req.deltaQtyScaled >= 0L) SemanticPositive else SemanticDanger
                        )
                        if (req.comment.isNotBlank()) {
                            Text(
                                req.comment,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (req.status == ApprovalStatus.PENDING) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(onClick = {
                                    val run = { viewModel.reject(req) { appState.showMessage(it) } }
                                    if (!activeStore?.managerPinHash.isNullOrBlank()) {
                                        pendingPinAction = run
                                    } else run()
                                }) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = SemanticDanger)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reject", color = SemanticDanger)
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(onClick = {
                                    val run = { viewModel.approve(req) { appState.showMessage(it) } }
                                    if (!activeStore?.managerPinHash.isNullOrBlank()) {
                                        pendingPinAction = run
                                    } else run()
                                }) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Approve")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPinAction?.let { action ->
        ManagerPinVerifyDialog(
            title = "Manager PIN Required",
            reason = "Authorize this approval decision.",
            verifyPin = appState::verifyManagerPin,
            onVerified = {
                pendingPinAction = null
                action()
            },
            onDismiss = { pendingPinAction = null }
        )
    }
}
