package com.soumen.inventorypro.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.preferences.FieldVisibilitySettings
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AddEditItemDialog(
    existing: ItemEntity?,
    categories: List<String>,
    units: List<String>,
    visibility: FieldVisibilitySettings,
    mode: WorkspaceMode,
    allCategoryEntities: List<com.soumen.inventorypro.core.database.CategoryEntity> = emptyList(),
    parties: List<com.soumen.inventorypro.core.database.PartyEntity> = emptyList(),
    onQuickAddCategory: (String) -> Boolean,
    onQuickAddSubCategory: (String, String) -> Unit = { _, _ -> },
    onQuickAddUnit: (String) -> Boolean,
    onQuickAddVendor: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        sku: String,
        barcode: String,
        category: String,
        subCategory: String,
        unit: String,
        desc: String,
        openingQtyScaled: Long,
        minQtyScaled: Long,
        avgCostPaise: Long,
        retailPricePaise: Long,
        wholesalePricePaise: Long,
        gstPercentScaled: Long,
        costingMethod: CostingMethod,
        trackBatches: Boolean,
        trackSerials: Boolean,
        isQuickUse: Boolean,
        preferredVendorId: Long?,
        reportError: (String) -> Unit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    val mainCatNames = remember(allCategoryEntities, categories) {
        val fromDb = com.soumen.inventorypro.core.util.CategoryHierarchyHelper.mainCategories(allCategoryEntities).map { it.name }
        (fromDb + categories + com.soumen.inventorypro.core.model.CategoryTemplates.GENERAL_MAIN)
            .filter { it.isNotBlank() }.distinct()
    }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var barcode by remember { mutableStateOf(existing?.barcode ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: mainCatNames.firstOrNull() ?: "General") }
    var subCategory by remember { mutableStateOf(existing?.subCategory ?: "") }
    var unit by remember { mutableStateOf(existing?.baseUnit ?: units.firstOrNull() ?: "pcs") }
    var preferredVendorId by remember { mutableStateOf(existing?.preferredVendorId) }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var qtyText by remember { mutableStateOf(if (existing == null || existing.cachedQtyScaled == 0L) "" else Precision.formatQty(existing.cachedQtyScaled)) }
    var minQtyText by remember { mutableStateOf(if (existing == null || existing.minQtyScaled == 0L) "" else Precision.formatQty(existing.minQtyScaled)) }
    var costText by remember { mutableStateOf(if ((existing?.avgCostPaise ?: 0L) == 0L) "" else Precision.paiseToBigDecimal(existing!!.avgCostPaise).toPlainString()) }
    var retailText by remember { mutableStateOf(if ((existing?.retailPricePaise ?: 0L) == 0L) "" else Precision.paiseToBigDecimal(existing!!.retailPricePaise).toPlainString()) }
    var wholesaleText by remember { mutableStateOf(if ((existing?.wholesalePricePaise ?: 0L) == 0L) "" else Precision.paiseToBigDecimal(existing!!.wholesalePricePaise).toPlainString()) }
    var gstText by remember { mutableStateOf(if ((existing?.gstPercentScaled ?: 0L) == 0L) "" else Precision.percentScaledToDouble(existing!!.gstPercentScaled).toString()) }
    var costingMethod by remember { mutableStateOf(existing?.costingMethod ?: CostingMethod.WEIGHTED_AVG) }
    var trackBatches by remember { mutableStateOf(existing?.trackBatches ?: false) }
    var trackSerials by remember { mutableStateOf(existing?.trackSerials ?: false) }
    var isQuickUse by remember { mutableStateOf(existing?.isQuickUse ?: false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showNewCatDialog by remember { mutableStateOf(false) }
    var showNewSubCatDialog by remember { mutableStateOf(false) }
    var showNewUnitDialog by remember { mutableStateOf(false) }
    var showNewVendorDialog by remember { mutableStateOf(false) }

    val availableCats = (mainCatNames + category).filter { it.isNotBlank() }.distinct()
    val availableSubs = remember(allCategoryEntities, category, subCategory) {
        val subs = com.soumen.inventorypro.core.util.CategoryHierarchyHelper
            .subCategoriesForMainName(allCategoryEntities, category).map { it.name }
        (subs + subCategory).filter { it.isNotBlank() }.distinct()
    }
    val availableUnits = (units + unit).filter { it.isNotBlank() }.distinct()
    val vendorNames = listOf("None") + parties.map { it.name }
    val selectedVendorLabel = preferredVendorId?.let { id -> parties.firstOrNull { it.id == id }?.name } ?: "None"

    ProtectedModalDialog(
        title = if (existing == null) strings.addItem else strings.editItem,
        subtitle = if (existing == null) "Zero rounding-error decimal stock" else "ID #${existing.id}",
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val qtyScaled = if (existing == null) {
                        Precision.parseQtyToScaled(qtyText) ?: 0L
                    } else existing.cachedQtyScaled
                    val minScaled = Precision.parseQtyToScaled(minQtyText) ?: 0L
                    val costPaise = Precision.parseRupeesToPaise(costText) ?: 0L
                    val retailPaise = Precision.parseRupeesToPaise(retailText) ?: 0L
                    val wholesalePaise = Precision.parseRupeesToPaise(wholesaleText) ?: 0L
                    val gstScaled = gstText.toDoubleOrNull()?.let { Precision.doubleToPercentScaled(it) } ?: 0L

                    onSave(
                        name, sku, barcode, category, subCategory, unit, desc,
                        qtyScaled, minScaled, costPaise, retailPaise, wholesalePaise, gstScaled,
                        costingMethod, trackBatches, trackSerials, isQuickUse, preferredVendorId
                    ) { msg -> errorMsg = msg }
                }) {
                    Text(strings.save)
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("Item Name *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                modifier = Modifier.fillMaxWidth()
            )

            AppDropdownField(
                label = "Main Category",
                selectedText = category,
                options = availableCats,
                onOptionSelected = {
                    if (it != category) subCategory = ""
                    category = it
                },
                addActionLabel = "+ Add Main Category",
                onAddNew = { showNewCatDialog = true }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                AppDropdownField(
                    label = "Sub-Category",
                    selectedText = subCategory.ifBlank { "None" },
                    options = listOf("None") + availableSubs,
                    onOptionSelected = { subCategory = if (it == "None") "" else it },
                    addActionLabel = "+ Add Sub-Category",
                    onAddNew = { showNewSubCatDialog = true },
                    modifier = Modifier.weight(1f)
                )
                AppDropdownField(
                    label = "Unit",
                    selectedText = unit,
                    options = availableUnits,
                    onOptionSelected = { unit = it },
                    addActionLabel = "+ Add Unit",
                    onAddNew = { showNewUnitDialog = true },
                    modifier = Modifier.weight(1f)
                )
            }

            AppDropdownField(
                label = "Preferred Vendor (optional)",
                selectedText = selectedVendorLabel,
                options = vendorNames,
                onOptionSelected = { picked ->
                    preferredVendorId = parties.firstOrNull { it.name == picked }?.id
                },
                addActionLabel = "+ Add Vendor",
                onAddNew = { showNewVendorDialog = true }
            )

            if (visibility.showSku) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (existing == null) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Opening Qty") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (visibility.showMinStock) {
                    OutlinedTextField(
                        value = minQtyText,
                        onValueChange = { minQtyText = it },
                        label = { Text("Min Stock") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = costText,
                onValueChange = { costText = it },
                label = { Text("Unit Cost (₹)") },
                placeholder = { Text("0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (visibility.showPrice && mode == WorkspaceMode.COMMERCIAL) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = retailText,
                        onValueChange = { retailText = it },
                        label = { Text("Retail MRP (₹)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wholesaleText,
                        onValueChange = { wholesaleText = it },
                        label = { Text("Wholesale (₹)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = gstText,
                    onValueChange = { gstText = it },
                    label = { Text("GST %") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (visibility.showDesc) {
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AppDropdownField(
                label = "Costing Method",
                selectedText = costingMethod.name,
                options = CostingMethod.entries.map { it.name },
                onOptionSelected = { costingMethod = CostingMethod.valueOf(it) }
            )

            ToggleRow("Pin to Quick Use", isQuickUse) { isQuickUse = it }
            ToggleRow("Track Batches & Expiry", trackBatches) { trackBatches = it }
            ToggleRow("Track Serial Numbers", trackSerials) { trackSerials = it }
        }
    }

    if (showNewCatDialog) {
        com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog(
            title = "New Main Category",
            label = "Category Name",
            onSave = { newCat ->
                onQuickAddCategory(newCat)
                category = newCat.trim()
                subCategory = ""
            },
            onDismiss = { showNewCatDialog = false }
        )
    }

    if (showNewSubCatDialog) {
        com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog(
            title = "New Sub-Category",
            label = "Sub-Category under $category",
            onSave = { newSub ->
                onQuickAddSubCategory(category, newSub.trim())
                subCategory = newSub.trim()
            },
            onDismiss = { showNewSubCatDialog = false }
        )
    }

    if (showNewUnitDialog) {
        com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog(
            title = "New Unit",
            label = "Unit (e.g., tray, bundle)",
            onSave = { newUnit ->
                onQuickAddUnit(newUnit)
                unit = newUnit.trim()
            },
            onDismiss = { showNewUnitDialog = false }
        )
    }

    if (showNewVendorDialog) {
        com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog(
            title = "New Vendor",
            label = "Vendor Name",
            onSave = { vName -> onQuickAddVendor(vName.trim()) },
            onDismiss = { showNewVendorDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemActionSheetDialog(
    item: ItemEntity,
    initialTab: Int,
    mode: WorkspaceMode,
    purposes: List<String>,
    suppliers: List<String>,
    viewModel: InventoryViewModel,
    database: com.soumen.inventorypro.core.database.AppDatabase,
    allItems: List<ItemEntity>,
    onEditRequested: () -> Unit,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val details by viewModel.activeItemDetails.collectAsStateWithLifecycle()
    val ledger by viewModel.activeItemLedger.collectAsStateWithLifecycle()
    var showUnitsDialog by remember { mutableStateOf(false) }
    var showSerialsDialog by remember { mutableStateOf(false) }
    var showBomDialog by remember { mutableStateOf(false) }
    var showLabelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        viewModel.loadItemHistory(item.id)
    }

    // Tab 2: Record Usage state
    var useQtyText by remember { mutableStateOf("1") }
    var usePurpose by remember { mutableStateOf(purposes.first()) }
    var useNote by remember { mutableStateOf("") }
    var useError by remember { mutableStateOf<String?>(null) }

    // Tab 3: Record Purchase state
    var buyQtyText by remember { mutableStateOf("1") }
    var buyCostText by remember {
        mutableStateOf(
            if (item.avgCostPaise > 0L) Precision.paiseToBigDecimal(item.avgCostPaise).toPlainString() else ""
        )
    }
    var buySupplier by remember { mutableStateOf("") }
    var buyBatchCode by remember { mutableStateOf("") }
    var buyExpiryMillis by remember { mutableStateOf<Long?>(null) }
    var buyNote by remember { mutableStateOf("") }
    var buyError by remember { mutableStateOf<String?>(null) }
    var showExpiryPicker by remember { mutableStateOf(false) }

    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    ProtectedModalDialog(
        title = item.name,
        subtitle = "Stock: ${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)} • ${item.category}",
        onDismiss = onDismiss,
        headerAction = {
            IconButton(onClick = onEditRequested) {
                Icon(Icons.Default.Edit, contentDescription = strings.editItem)
            }
        }
    ) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(strings.tabDetails) })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(strings.tabRecordUsage) })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(strings.tabRecordPurchase) })
        }

        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    DetailRow("Available Stock", Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit))
                    DetailRow("Minimum Stock", Precision.formatQtyWithUnit(item.minQtyScaled, item.baseUnit))
                    DetailRow("Average Cost", item.avgCostPaise.formatRupees())
                    if (mode == WorkspaceMode.COMMERCIAL) {
                        DetailRow("Retail Price", item.retailPricePaise.formatRupees())
                        DetailRow("Wholesale Price", item.wholesalePricePaise.formatRupees())
                        DetailRow("GST Rate", Precision.formatPercent(item.gstPercentScaled))
                    }
                    DetailRow("Costing Method", item.costingMethod.name)
                    if (item.sku.isNotBlank()) DetailRow("SKU", item.sku)
                    if (item.barcode.isNotBlank()) DetailRow("Barcode", item.barcode)
                    if (item.description.isNotBlank()) DetailRow("Description", item.description)

                    HorizontalDivider()
                    Text("Pro Item Tools", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showUnitsDialog = true }, modifier = Modifier.weight(1f)) {
                            Text("Units", maxLines = 1)
                        }
                        OutlinedButton(onClick = { showSerialsDialog = true }, modifier = Modifier.weight(1f)) {
                            Text("Serials", maxLines = 1)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showBomDialog = true }, modifier = Modifier.weight(1f)) {
                            Text("BOM / Build", maxLines = 1)
                        }
                        OutlinedButton(onClick = { showLabelDialog = true }, modifier = Modifier.weight(1f)) {
                            Text("QR Label", maxLines = 1)
                        }
                    }

                    HorizontalDivider()
                    Text("Movement Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    DetailRow(
                        "Last Purchase",
                        details.lastPurchase?.let {
                            "+${Precision.formatQtyWithUnit(it.debitQtyScaled, item.baseUnit)} on ${dateFmt.format(Date(it.timestamp))}"
                        } ?: "None yet"
                    )
                    DetailRow(
                        "Last Usage",
                        details.lastUsage?.let {
                            "-${Precision.formatQtyWithUnit(it.creditQtyScaled, item.baseUnit)} on ${dateFmt.format(Date(it.timestamp))}"
                        } ?: "None yet"
                    )

                    if (ledger.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Recent Ledger Entries", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        ledger.take(8).forEach { entry ->
                            val isIn = entry.debitQtyScaled > 0L
                            val q = if (isIn) entry.debitQtyScaled else entry.creditQtyScaled
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${entry.type.name.replace('_', ' ')} (${dateFmt.format(Date(entry.timestamp))})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "${if (isIn) "+" else "-"}${Precision.formatQtyWithUnit(q, item.baseUnit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isIn) SemanticPositive else SemanticDanger
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (useError != null) {
                        Text(useError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = useQtyText,
                        onValueChange = { useQtyText = it; useError = null },
                        label = { Text("Quantity (${item.baseUnit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    AppDropdownField(
                        label = "Purpose / Department",
                        selectedText = usePurpose,
                        options = purposes,
                        onOptionSelected = { usePurpose = it }
                    )
                    OutlinedTextField(
                        value = useNote,
                        onValueChange = { useNote = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val qtyScaled = Precision.parseQtyToScaled(useQtyText)
                            if (qtyScaled == null || qtyScaled <= 0L) {
                                useError = "Enter a valid positive quantity."
                            } else {
                                viewModel.recordUsage(item, qtyScaled, usePurpose, useNote) { ok, msg ->
                                    if (ok) {
                                        onMessage(msg)
                                        onDismiss()
                                    } else useError = msg
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Confirm Usage Deduction")
                    }
                }

                2 -> {
                    if (buyError != null) {
                        Text(buyError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = buyQtyText,
                        onValueChange = { buyQtyText = it; buyError = null },
                        label = { Text("Quantity (${item.baseUnit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = buyCostText,
                        onValueChange = { buyCostText = it; buyError = null },
                        label = { Text("Unit Cost (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (suppliers.isNotEmpty()) {
                        AppDropdownField(
                            label = "Supplier (optional)",
                            selectedText = buySupplier.ifBlank { "Select supplier" },
                            options = suppliers,
                            onOptionSelected = { buySupplier = it }
                        )
                    } else {
                        OutlinedTextField(
                            value = buySupplier,
                            onValueChange = { buySupplier = it },
                            label = { Text("Supplier (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = buyBatchCode,
                        onValueChange = { buyBatchCode = it },
                        label = { Text("Batch Code (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { showExpiryPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            buyExpiryMillis?.let { "Expiry: ${dateFmt.format(Date(it))}" } ?: "Set Expiry Date (optional)"
                        )
                    }
                    OutlinedTextField(
                        value = buyNote,
                        onValueChange = { buyNote = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val qtyScaled = Precision.parseQtyToScaled(buyQtyText)
                            val costPaise = Precision.parseRupeesToPaise(buyCostText) ?: 0L
                            if (qtyScaled == null || qtyScaled <= 0L) {
                                buyError = "Enter a valid positive quantity."
                            } else {
                                viewModel.recordPurchase(
                                    item = item,
                                    qtyScaled = qtyScaled,
                                    unitCostPaise = costPaise,
                                    supplier = buySupplier,
                                    batchCode = buyBatchCode,
                                    expiryDate = buyExpiryMillis,
                                    note = buyNote
                                ) { ok, msg ->
                                    if (ok) {
                                        onMessage(msg)
                                        onDismiss()
                                    } else buyError = msg
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Confirm Purchase Stock-In")
                    }
                }
            }
        }
    }

    if (showExpiryPicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = buyExpiryMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showExpiryPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    buyExpiryMillis = datePickerState.selectedDateMillis
                    showExpiryPicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showExpiryPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showUnitsDialog) {
        UnitConversionsDialog(
            item = item,
            dao = database.inventoryDao(),
            onDismiss = { showUnitsDialog = false },
            onMessage = onMessage
        )
    }
    if (showSerialsDialog) {
        SerialManagerDialog(
            item = item,
            dao = database.inventoryDao(),
            onDismiss = { showSerialsDialog = false },
            onMessage = onMessage
        )
    }
    if (showBomDialog) {
        com.soumen.inventorypro.feature.bom.BomBuilderDialog(
            parentItem = item,
            allItems = allItems,
            database = database,
            onDismiss = { showBomDialog = false },
            onMessage = onMessage
        )
    }
    if (showLabelDialog) {
        BarcodeLabelDialog(
            item = item,
            showPriceDefault = mode == WorkspaceMode.COMMERCIAL,
            onDismiss = { showLabelDialog = false },
            onMessage = onMessage
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InlineAddDialog(
    title: String,
    label: String,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var value by remember { mutableStateOf("") }
    ProtectedModalDialog(
        title = title,
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { if (value.isNotBlank()) onAdd(value) }) { Text("Add") }
            }
        }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        )
    }
}
