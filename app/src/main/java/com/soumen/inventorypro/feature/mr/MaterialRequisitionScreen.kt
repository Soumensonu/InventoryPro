package com.soumen.inventorypro.feature.mr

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.MaterialRequisitionEntity
import com.soumen.inventorypro.core.model.CategoryTemplates
import com.soumen.inventorypro.core.model.MrPriority
import com.soumen.inventorypro.core.model.MrStatus
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticInfo
import com.soumen.inventorypro.core.ui.theme.SemanticInfoContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import com.soumen.inventorypro.core.util.CategoryHierarchyHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaterialRequisitionScreen(
    appState: AppStateViewModel,
    viewModel: MaterialRequisitionViewModel,
    onOpenOrders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mrs by viewModel.mrs.collectAsStateWithLifecycle()
    val allMrItems by viewModel.allMrItems.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val requireApproval = config.fieldVisibility.requireMrApproval

    var statusFilter by remember { mutableStateOf<MrStatus?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    val filtered = remember(mrs, statusFilter) {
        if (statusFilter == null) mrs else mrs.filter { it.status == statusFilter }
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
                            Text("Material Requisitions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                if (requireApproval) "Approval ON: Submitted MRs go to Approvals"
                                else "Approval OFF: Submitted MRs auto-approve for PO split",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (requireApproval) SemanticWarning else SemanticPositive
                            )
                        }
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.testTag("create_mr_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New MR")
                        }
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All (${mrs.size})") }
                    )
                }
                items(MrStatus.entries) { st ->
                    val count = mrs.count { it.status == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text("${st.name.replace('_', ' ')} ($count)") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Assignment,
                    title = "No Material Requisitions",
                    subtitle = "Create a department requisition and split approved items into vendor POs in one tap.",
                    actionLabel = "Create First MR",
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            items(filtered, key = { it.id }) { mr ->
                val mrLines = remember(allMrItems, mr.id) { allMrItems.filter { it.mrId == mr.id } }
                GlassCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${mr.mrNumber} • ${mr.department}", fontWeight = FontWeight.Bold)
                                Text(
                                    "By ${mr.requestedBy} • ${dateFmt.format(Date(mr.createdAt))} • ${mr.priority.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(
                                label = mr.status.name.replace('_', ' '),
                                containerColor = when (mr.status) {
                                    MrStatus.APPROVED, MrStatus.COMPLETED -> SemanticPositiveContainer
                                    MrStatus.PENDING_APPROVAL, MrStatus.PARTIAL -> SemanticWarningContainer
                                    MrStatus.ORDERED -> SemanticInfoContainer
                                    MrStatus.DRAFT -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = when (mr.status) {
                                    MrStatus.APPROVED, MrStatus.COMPLETED -> SemanticPositive
                                    MrStatus.PENDING_APPROVAL, MrStatus.PARTIAL -> SemanticWarning
                                    MrStatus.ORDERED -> SemanticInfo
                                    MrStatus.DRAFT -> MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }

                        if (mr.note.isNotBlank()) {
                            Text(mr.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        mrLines.forEach { line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${line.itemName}" +
                                        if (line.subCategory.isNotBlank()) " (${line.subCategory})" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = Precision.formatQtyWithUnit(line.requestedQtyScaled, line.unitName),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (mr.status == MrStatus.DRAFT) {
                                Button(onClick = { viewModel.submitDraftMr(mr) }) {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Submit")
                                }
                            }
                            if (mr.status == MrStatus.PENDING_APPROVAL) {
                                OutlinedButton(onClick = { viewModel.approveMr(mr) }) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Approve")
                                }
                            }
                            if (mr.status == MrStatus.APPROVED) {
                                Button(
                                    onClick = {
                                        viewModel.splitAndCreatePosByVendor(mr) {
                                            onOpenOrders()
                                        }
                                    },
                                    modifier = Modifier.testTag("split_mr_to_po_button")
                                ) {
                                    Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Split & Create PO by Vendor")
                                }
                            }
                            IconButton(onClick = { viewModel.deleteMr(mr) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete MR", tint = SemanticDanger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateMrDialog(
            appState = appState,
            viewModel = viewModel,
            onDismiss = { showCreateDialog = false }
        )
    }
}

@Composable
private fun CreateMrDialog(
    appState: AppStateViewModel,
    viewModel: MaterialRequisitionViewModel,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val allCategories by appState.categories.collectAsStateWithLifecycle()
    val parties by appState.parties.collectAsStateWithLifecycle()
    val purposes by appState.usagePurposes.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val storeItems by viewModel.storeItems.collectAsStateWithLifecycle()

    val mainCats = remember(allCategories) {
        CategoryHierarchyHelper.mainCategories(allCategories).map { it.name }.ifEmpty { listOf(CategoryTemplates.GENERAL_MAIN) }
    }
    var department by remember { mutableStateOf(purposes.firstOrNull()?.name ?: "Kitchen") }
    var requestedBy by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(MrPriority.NORMAL) }
    var note by remember { mutableStateOf("") }

    var lineItemName by remember { mutableStateOf("") }
    var lineMainCat by remember { mutableStateOf(mainCats.firstOrNull() ?: CategoryTemplates.GENERAL_MAIN) }
    val subCatOptions = remember(allCategories, lineMainCat) {
        CategoryHierarchyHelper.subCategoriesForMainName(allCategories, lineMainCat).map { it.name }
    }
    var lineSubCat by remember { mutableStateOf("") }
    var lineUnit by remember { mutableStateOf(config.customUnits.firstOrNull() ?: "pcs") }
    var lineQty by remember { mutableStateOf("") }
    var lineVendorName by remember { mutableStateOf("Auto by Category") }

    val draftLines = remember { mutableStateListOf<MrDraftLine>() }

    var showAddDeptDialog by remember { mutableStateOf(false) }
    var showAddMainCatDialog by remember { mutableStateOf(false) }
    var showAddSubCatDialog by remember { mutableStateOf(false) }
    var showAddUnitDialog by remember { mutableStateOf(false) }

    val deptOptions = remember(purposes) {
        (purposes.map { it.name } + listOf("Kitchen", "Store", "Housekeeping", "Maintenance")).distinct()
    }
    val vendorOptions = remember(parties) { listOf("Auto by Category") + parties.map { it.name } }

    ProtectedModalDialog(
        title = "New Material Requisition",
        subtitle = if (config.fieldVisibility.requireMrApproval) "Will go to Approvals" else "Auto-approves on submit",
        onDismiss = onDismiss,
        maxHeight = 680.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.createMr(department, requestedBy, null, priority, note, draftLines.toList(), saveAsDraft = true)
                        onDismiss()
                    },
                    enabled = draftLines.isNotEmpty()
                ) { Text("Save Draft") }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = {
                        viewModel.createMr(department, requestedBy, null, priority, note, draftLines.toList(), saveAsDraft = false)
                        onDismiss()
                    },
                    enabled = draftLines.isNotEmpty()
                ) { Text("Submit MR") }
            }
        }
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                AppDropdownField(
                    label = "Department / Purpose",
                    selectedText = department,
                    options = deptOptions,
                    onOptionSelected = { department = it },
                    addActionLabel = "+ Add New Department",
                    onAddNew = { showAddDeptDialog = true }
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = requestedBy,
                        onValueChange = { requestedBy = it },
                        label = { Text("Requested By") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        modifier = Modifier.weight(1f)
                    )
                    AppDropdownField(
                        label = "Priority",
                        selectedText = priority.name,
                        options = MrPriority.entries.map { it.name },
                        onOptionSelected = { priority = MrPriority.valueOf(it) },
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Spacer(Modifier.height(4.dp))
                Text("Add Item Line", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            item {
                OutlinedTextField(
                    value = lineItemName,
                    onValueChange = { name ->
                        lineItemName = name
                        storeItems.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.let { match ->
                            lineMainCat = match.category
                            lineSubCat = match.subCategory
                            lineUnit = match.baseUnit
                        }
                    },
                    label = { Text("Item Name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppDropdownField(
                        label = "Main Category",
                        selectedText = lineMainCat,
                        options = mainCats,
                        onOptionSelected = {
                            lineMainCat = it
                            lineSubCat = ""
                        },
                        addActionLabel = "+ Add Main Category",
                        onAddNew = { showAddMainCatDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                    AppDropdownField(
                        label = "Sub-Category",
                        selectedText = lineSubCat.ifBlank { "Optional" },
                        options = subCatOptions,
                        onOptionSelected = { lineSubCat = it },
                        addActionLabel = "+ Add Sub-Category",
                        onAddNew = { showAddSubCatDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = lineQty,
                        onValueChange = { lineQty = it },
                        label = { Text("Qty *") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    AppDropdownField(
                        label = "Unit",
                        selectedText = lineUnit,
                        options = config.customUnits,
                        onOptionSelected = { lineUnit = it },
                        addActionLabel = "+ Add New Unit",
                        onAddNew = { showAddUnitDialog = true },
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }
            item {
                AppDropdownField(
                    label = "Preferred Vendor",
                    selectedText = lineVendorName,
                    options = vendorOptions,
                    onOptionSelected = { lineVendorName = it }
                )
            }
            item {
                OutlinedButton(
                    onClick = {
                        val q = Precision.parseQtyToScaled(lineQty) ?: 0L
                        if (lineItemName.isBlank() || q <= 0L) {
                            appState.showMessage("Enter item name and valid quantity.")
                            return@OutlinedButton
                        }
                        val matchedItem = storeItems.firstOrNull { it.name.equals(lineItemName.trim(), ignoreCase = true) }
                        val vendorId = parties.firstOrNull { it.name == lineVendorName }?.id ?: matchedItem?.preferredVendorId
                        draftLines.add(
                            MrDraftLine(
                                itemId = matchedItem?.id,
                                itemName = lineItemName.trim(),
                                mainCategory = lineMainCat,
                                subCategory = lineSubCat,
                                unitName = lineUnit,
                                requestedQtyScaled = q,
                                preferredVendorId = vendorId,
                                estimatedUnitCostPaise = matchedItem?.avgCostPaise ?: 0L
                            )
                        )
                        lineItemName = ""
                        lineQty = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Line to MR")
                }
            }
            items(draftLines.indices.toList()) { idx ->
                val l = draftLines[idx]
                GlassCard(contentPadding = PaddingValues(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(l.itemName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${Precision.formatQtyWithUnit(l.requestedQtyScaled, l.unitName)} • ${l.mainCategory}" +
                                    if (l.subCategory.isNotBlank()) " → ${l.subCategory}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { draftLines.removeAt(idx) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove line", tint = SemanticDanger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDeptDialog) {
        ProtectedInlineAddDialog(
            title = "Add Department",
            label = "Department / Purpose Name",
            onSave = { name ->
                appState.addUsagePurpose(name, isWastage = false)
                department = name
            },
            onDismiss = { showAddDeptDialog = false }
        )
    }
    if (showAddMainCatDialog) {
        ProtectedInlineAddDialog(
            title = "Add Main Category",
            label = "Category Name",
            onSave = { name ->
                appState.addMainCategory(name) { created -> lineMainCat = created }
                lineMainCat = name
                lineSubCat = ""
            },
            onDismiss = { showAddMainCatDialog = false }
        )
    }
    if (showAddSubCatDialog) {
        ProtectedInlineAddDialog(
            title = "Add Sub-Category",
            label = "Sub-Category under $lineMainCat",
            onSave = { name ->
                appState.addSubCategoryByMainName(lineMainCat, name) { created -> lineSubCat = created }
                lineSubCat = name
            },
            onDismiss = { showAddSubCatDialog = false }
        )
    }
    if (showAddUnitDialog) {
        ProtectedInlineAddDialog(
            title = "Add Unit",
            label = "Unit Name (e.g. tray, pkt)",
            onSave = { name ->
                appState.addUnit(name)
                lineUnit = name
            },
            onDismiss = { showAddUnitDialog = false }
        )
    }
}
