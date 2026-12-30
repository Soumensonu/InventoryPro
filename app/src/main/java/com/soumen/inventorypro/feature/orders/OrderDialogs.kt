package com.soumen.inventorypro.feature.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.soumen.inventorypro.core.database.CategoryEntity
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.CategoryTemplates
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticInfo
import com.soumen.inventorypro.core.ui.theme.SemanticInfoContainer
import com.soumen.inventorypro.core.util.CategoryHierarchyHelper
import com.soumen.inventorypro.core.util.FuzzySearch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlaceEditOrderDialog(
    editingPo: PoWithItems?,
    prefillItem: ItemEntity?,
    storeItems: List<ItemEntity>,
    lowStockSuggestions: List<ItemEntity>,
    parties: List<PartyEntity>,
    categories: List<String>,
    units: List<String>,
    allCategoryEntities: List<CategoryEntity> = emptyList(),
    onQuickAddMainCategory: (String) -> Unit = {},
    onQuickAddSubCategory: (String, String) -> Unit = { _, _ -> },
    onQuickAddUnit: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        supplierName: String,
        supplierPartyId: Long?,
        invoiceNumber: String,
        notes: String,
        lines: List<PoLineDraft>,
        reportError: (String) -> Unit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val focusManager = LocalFocusManager.current

    var supplierName by remember { mutableStateOf(editingPo?.order?.supplierName ?: "") }
    var supplierPartyId by remember { mutableStateOf(editingPo?.order?.supplierPartyId) }
    var invoiceNo by remember { mutableStateOf(editingPo?.order?.invoiceNumber ?: "") }
    var notes by remember { mutableStateOf(editingPo?.order?.notes ?: "") }
    var search by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val lines = remember {
        mutableStateListOf<PoLineDraft>().apply {
            if (editingPo != null) {
                editingPo.items.forEach {
                    add(
                        PoLineDraft(
                            existingItemId = it.itemId,
                            itemName = it.itemName,
                            categoryIfNew = it.categoryIfNew,
                            subCategoryIfNew = it.subCategoryIfNew,
                            unitName = it.unitName,
                            qtyScaled = it.orderedQtyScaled,
                            unitCostPaise = it.unitCostPaise,
                            gstPercentScaled = it.gstPercentScaled
                        )
                    )
                }
            } else if (prefillItem != null) {
                val suggested = (prefillItem.minQtyScaled - prefillItem.cachedQtyScaled).coerceAtLeast(Precision.QTY_SCALE)
                add(
                    PoLineDraft(
                        existingItemId = prefillItem.id,
                        itemName = prefillItem.name,
                        categoryIfNew = null,
                        unitName = prefillItem.baseUnit,
                        qtyScaled = suggested,
                        unitCostPaise = prefillItem.avgCostPaise,
                        gstPercentScaled = prefillItem.gstPercentScaled
                    )
                )
            }
        }
    }

    val mainCatNames = remember(allCategoryEntities, categories) {
        val fromDb = CategoryHierarchyHelper.mainCategories(allCategoryEntities).map { it.name }
        (fromDb + categories + CategoryTemplates.GENERAL_MAIN).filter { it.isNotBlank() }.distinct()
    }

    var inlineNewName by remember { mutableStateOf<String?>(null) }
    var inlineMainCat by remember { mutableStateOf(mainCatNames.firstOrNull() ?: CategoryTemplates.GENERAL_MAIN) }
    var inlineSubCat by remember { mutableStateOf("") }
    var inlineUnit by remember { mutableStateOf(units.firstOrNull() ?: "pcs") }
    var inlineQtyText by remember { mutableStateOf("") }
    var inlineSaveImmediately by remember { mutableStateOf(true) }

    var showAddMainCatDialog by remember { mutableStateOf(false) }
    var showAddSubCatDialog by remember { mutableStateOf(false) }
    var showAddUnitDialog by remember { mutableStateOf(false) }

    val inlineSubOptions = remember(allCategoryEntities, inlineMainCat, inlineSubCat) {
        val subs = CategoryHierarchyHelper.subCategoriesForMainName(allCategoryEntities, inlineMainCat).map { it.name }
        (subs + inlineSubCat).filter { it.isNotBlank() }.distinct()
    }
    val unitOptions = remember(units, inlineUnit) {
        (units + inlineUnit).filter { it.isNotBlank() }.distinct()
    }

    val matchingItems = remember(search, storeItems) {
        storeItems.filter { FuzzySearch.matches(search, it.name, it.sku, it.barcode, it.category, it.subCategory) }.take(8)
    }
    val hasExactSearchMatch = remember(search, storeItems) {
        val trimmed = search.trim()
        trimmed.isNotEmpty() && storeItems.any { it.name.equals(trimmed, ignoreCase = true) }
    }

    val matchingSuppliers = remember(supplierName, parties) {
        if (supplierName.isBlank()) parties.take(4)
        else parties.filter { it.name.contains(supplierName, ignoreCase = true) }.take(4)
    }

    ProtectedModalDialog(
        title = if (editingPo == null) strings.newOrder else "Edit ${editingPo.order.poNumber}",
        subtitle = "${lines.size} item(s)",
        onDismiss = onDismiss,
        maxHeight = 780.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    onSave(supplierName, supplierPartyId, invoiceNo, notes, lines.toList()) { msg ->
                        errorMsg = msg
                    }
                }) {
                    Text(strings.save)
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = supplierName,
                onValueChange = { supplierName = it; supplierPartyId = null },
                label = { Text("Supplier Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                modifier = Modifier.fillMaxWidth()
            )

            if (matchingSuppliers.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matchingSuppliers, key = { it.id }) { party ->
                        FilterChip(
                            selected = supplierPartyId == party.id,
                            onClick = {
                                supplierName = party.name
                                supplierPartyId = party.id
                            },
                            label = { Text(party.name) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = invoiceNo,
                onValueChange = { invoiceNo = it },
                label = { Text("Invoice # (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                modifier = Modifier.fillMaxWidth()
            )

            if (lowStockSuggestions.isNotEmpty()) {
                Text("Low Stock Suggestions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lowStockSuggestions, key = { "sug_${it.id}" }) { item ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (lines.none { it.existingItemId == item.id }) {
                                    val needed = (item.minQtyScaled * 2 - item.cachedQtyScaled).coerceAtLeast(Precision.QTY_SCALE)
                                    lines.add(
                                        PoLineDraft(
                                            existingItemId = item.id,
                                            itemName = item.name,
                                            categoryIfNew = null,
                                            unitName = item.baseUnit,
                                            qtyScaled = needed,
                                            unitCostPaise = item.avgCostPaise,
                                            gstPercentScaled = item.gstPercentScaled
                                        )
                                    )
                                }
                            },
                            label = { Text("+ ${item.name}") }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search existing or type new item") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                modifier = Modifier.fillMaxWidth()
            )

            // Seamless inline [NEW] item flow right below the search bar
            if (search.trim().isNotEmpty() && !hasExactSearchMatch) {
                Surface(
                    onClick = {
                        inlineNewName = search.trim()
                        inlineQtyText = ""
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = SemanticInfoContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = SemanticInfo, modifier = Modifier.size(18.dp))
                        Text(
                            text = "+ Add \"${search.trim()}\" to Order & Inventory",
                            color = SemanticInfo,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge("NEW", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            if (inlineNewName != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Add \"${inlineNewName}\"", fontWeight = FontWeight.Bold)
                                StatusBadge("NEW", SemanticInfoContainer, SemanticInfo)
                            }
                            TextButton(onClick = { inlineNewName = null }) { Text("Cancel") }
                        }
                        AppDropdownField(
                            label = "Main Category",
                            selectedText = inlineMainCat,
                            options = mainCatNames,
                            onOptionSelected = { inlineMainCat = it; inlineSubCat = "" },
                            addActionLabel = "+ Add Main Category",
                            onAddNew = { showAddMainCatDialog = true }
                        )
                        AppDropdownField(
                            label = "Sub-Category (optional)",
                            selectedText = inlineSubCat.ifBlank { "None" },
                            options = listOf("None") + inlineSubOptions,
                            onOptionSelected = { inlineSubCat = if (it == "None") "" else it },
                            addActionLabel = "+ Add Sub-Category",
                            onAddNew = { showAddSubCatDialog = true }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppDropdownField(
                                label = "Unit",
                                selectedText = inlineUnit,
                                options = unitOptions,
                                onOptionSelected = { inlineUnit = it },
                                addActionLabel = "+ Add Unit",
                                onAddNew = { showAddUnitDialog = true },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = inlineQtyText,
                                onValueChange = { inlineQtyText = it },
                                label = { Text("Qty") },
                                placeholder = { Text("0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Also save to Inventory list immediately", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = inlineSaveImmediately, onCheckedChange = { inlineSaveImmediately = it })
                        }
                        Button(
                            onClick = {
                                val qty = Precision.parseQtyToScaled(inlineQtyText)
                                if (qty == null || qty <= 0L) {
                                    errorMsg = "Enter a valid quantity for \"${inlineNewName}\"."
                                } else {
                                    errorMsg = null
                                    lines.add(
                                        PoLineDraft(
                                            existingItemId = null,
                                            itemName = inlineNewName!!.trim(),
                                            categoryIfNew = inlineMainCat,
                                            subCategoryIfNew = inlineSubCat.ifBlank { null },
                                            unitName = inlineUnit,
                                            qtyScaled = qty,
                                            unitCostPaise = 0L,
                                            saveNewToInventoryImmediately = inlineSaveImmediately
                                        )
                                    )
                                    inlineNewName = null
                                    search = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add to Order")
                        }
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matchingItems, key = { "pick_${it.id}" }) { item ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            if (lines.none { it.existingItemId == item.id }) {
                                lines.add(
                                    PoLineDraft(
                                        existingItemId = item.id,
                                        itemName = item.name,
                                        categoryIfNew = null,
                                        unitName = item.baseUnit,
                                        qtyScaled = Precision.QTY_SCALE,
                                        unitCostPaise = item.avgCostPaise,
                                        gstPercentScaled = item.gstPercentScaled
                                    )
                                )
                            }
                        },
                        label = { Text(item.name) },
                        leadingIcon = { Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            if (lines.isNotEmpty()) {
                HorizontalDivider()
                lines.forEachIndexed { idx, line ->
                    var qtyText by remember(line.itemName, line.qtyScaled) {
                        mutableStateOf(if (line.qtyScaled > 0L) Precision.formatQty(line.qtyScaled) else "")
                    }
                    var costText by remember(line.itemName, line.unitCostPaise) {
                        mutableStateOf(
                            if (line.unitCostPaise > 0L) Precision.paiseToBigDecimal(line.unitCostPaise).toPlainString() else ""
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(line.itemName, fontWeight = FontWeight.SemiBold)
                                    if (line.existingItemId == null) {
                                        StatusBadge("NEW", SemanticInfoContainer, SemanticInfo)
                                    }
                                }
                                IconButton(onClick = { lines.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = SemanticDanger)
                                }
                            }
                            if (line.existingItemId == null) {
                                val catText = listOfNotNull(line.categoryIfNew, line.subCategoryIfNew?.takeIf { it.isNotBlank() }).joinToString(" → ")
                                Text(
                                    text = buildString {
                                        if (catText.isNotBlank()) append("$catText • ")
                                        append(if (line.saveNewToInventoryImmediately) "Will save to Inventory" else "Order-only until delivery")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = qtyText,
                                    onValueChange = { raw ->
                                        qtyText = raw
                                        Precision.parseQtyToScaled(raw)?.let { q ->
                                            if (q > 0L) lines[idx] = line.copy(qtyScaled = q)
                                        }
                                    },
                                    label = { Text("Qty (${line.unitName})") },
                                    placeholder = { Text("0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = costText,
                                    onValueChange = { raw ->
                                        costText = raw
                                        val c = Precision.parseRupeesToPaise(raw) ?: 0L
                                        lines[idx] = line.copy(unitCostPaise = c)
                                    },
                                    label = { Text("Est. Cost (₹)") },
                                    placeholder = { Text("0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showAddMainCatDialog) {
        ProtectedInlineAddDialog(
            title = "New Main Category",
            label = "Main Category Name",
            onSave = { name ->
                onQuickAddMainCategory(name)
                inlineMainCat = name
                inlineSubCat = ""
            },
            onDismiss = { showAddMainCatDialog = false }
        )
    }

    if (showAddSubCatDialog) {
        ProtectedInlineAddDialog(
            title = "New Sub-Category",
            label = "Sub-Category under $inlineMainCat",
            onSave = { name ->
                onQuickAddSubCategory(inlineMainCat, name)
                inlineSubCat = name
            },
            onDismiss = { showAddSubCatDialog = false }
        )
    }

    if (showAddUnitDialog) {
        ProtectedInlineAddDialog(
            title = "New Unit",
            label = "Unit (e.g. pkt, tray, jar)",
            onSave = { name ->
                onQuickAddUnit(name)
                inlineUnit = name
            },
            onDismiss = { showAddUnitDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmDeliveryDialog(
    poWithItems: PoWithItems,
    categories: List<String>,
    onQuickAddCategory: (String) -> Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<PoDeliveryLineDraft>, invoiceNumber: String, reportError: (String) -> Unit) -> Unit
) {
    val strings = LocalAppStrings.current
    val focusManager = LocalFocusManager.current
    var invoiceNo by remember { mutableStateOf(poWithItems.order.invoiceNumber) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var expiryPickerIndex by remember { mutableStateOf<Int?>(null) }
    var newCategoryIndex by remember { mutableStateOf<Int?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    val drafts = remember {
        mutableStateListOf<PoDeliveryLineDraft>().apply {
            poWithItems.items.forEach { poItem ->
                val remaining = (poItem.orderedQtyScaled - poItem.receivedQtyScaled).coerceAtLeast(0L)
                add(
                    PoDeliveryLineDraft(
                        poItem = poItem,
                        receivedQtyScaled = if (remaining > 0L) remaining else poItem.orderedQtyScaled,
                        unitCostPaise = poItem.unitCostPaise,
                        categoryForNew = poItem.categoryIfNew ?: categories.firstOrNull() ?: "General",
                        batchCode = poItem.batchCode ?: "",
                        expiryDate = poItem.expiryDate
                    )
                )
            }
        }
    }

    ProtectedModalDialog(
        title = "Confirm ${poWithItems.order.poNumber}",
        subtitle = "Adjust quantities for short deliveries",
        onDismiss = onDismiss,
        maxHeight = 760.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    onConfirm(drafts.toList(), invoiceNo) { msg -> errorMsg = msg }
                }) {
                    Text("Receive Stock")
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = invoiceNo,
                onValueChange = { invoiceNo = it },
                label = { Text("Supplier Invoice #") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                modifier = Modifier.fillMaxWidth()
            )

            drafts.forEachIndexed { idx, draft ->
                var qtyText by remember(draft.poItem.id) {
                    mutableStateOf(if (draft.receivedQtyScaled > 0L) Precision.formatQty(draft.receivedQtyScaled) else "")
                }
                var costText by remember(draft.poItem.id) {
                    mutableStateOf(
                        if (draft.unitCostPaise > 0L) Precision.paiseToBigDecimal(draft.unitCostPaise).toPlainString() else ""
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(draft.poItem.itemName, fontWeight = FontWeight.Bold)
                            if (draft.poItem.itemId == null) {
                                StatusBadge("NEW ITEM", SemanticInfoContainer, SemanticInfo)
                            }
                        }
                        Text(
                            "Ordered: ${Precision.formatQtyWithUnit(draft.poItem.orderedQtyScaled, draft.poItem.unitName)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (draft.poItem.itemId == null) {
                            AppDropdownField(
                                label = "Category for new item",
                                selectedText = draft.categoryForNew,
                                options = (categories + draft.categoryForNew).distinct(),
                                onOptionSelected = { cat -> drafts[idx] = draft.copy(categoryForNew = cat) },
                                addActionLabel = "+ Add Category",
                                onAddNew = { newCategoryIndex = idx }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = qtyText,
                                onValueChange = { raw ->
                                    qtyText = raw
                                    val q = Precision.parseQtyToScaled(raw) ?: 0L
                                    drafts[idx] = draft.copy(receivedQtyScaled = q.coerceAtLeast(0L))
                                },
                                label = { Text("Received Qty") },
                                placeholder = { Text("0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = costText,
                                onValueChange = { raw ->
                                    costText = raw
                                    drafts[idx] = draft.copy(unitCostPaise = Precision.parseRupeesToPaise(raw) ?: 0L)
                                },
                                label = { Text("Unit Cost (₹)") },
                                placeholder = { Text("0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.batchCode,
                                onValueChange = { code -> drafts[idx] = draft.copy(batchCode = code) },
                                label = { Text("Batch Code") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { expiryPickerIndex = idx },
                                modifier = Modifier.weight(1f).align(Alignment.CenterVertically)
                            ) {
                                Text(
                                    draft.expiryDate?.let { dateFmt.format(Date(it)) } ?: "Expiry Date",
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    expiryPickerIndex?.let { idx ->
        val state = rememberDatePickerState(initialSelectedDateMillis = drafts[idx].expiryDate ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { expiryPickerIndex = null },
            confirmButton = {
                TextButton(onClick = {
                    drafts[idx] = drafts[idx].copy(expiryDate = state.selectedDateMillis)
                    expiryPickerIndex = null
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { expiryPickerIndex = null }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    newCategoryIndex?.let { idx ->
        ProtectedInlineAddDialog(
            title = "New Category",
            label = "Category Name",
            onSave = { name ->
                onQuickAddCategory(name)
                drafts[idx] = drafts[idx].copy(categoryForNew = name)
            },
            onDismiss = { newCategoryIndex = null }
        )
    }
}
