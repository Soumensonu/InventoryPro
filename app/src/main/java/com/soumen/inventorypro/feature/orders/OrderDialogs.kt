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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticInfo
import com.soumen.inventorypro.core.ui.theme.SemanticInfoContainer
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

    var tempNewName by remember { mutableStateOf("") }
    var tempNewUnit by remember { mutableStateOf(units.firstOrNull() ?: "pcs") }
    var tempNewCategory by remember { mutableStateOf(categories.firstOrNull() ?: "General") }

    val matchingItems = remember(search, storeItems) {
        storeItems.filter { FuzzySearch.matches(search, it.name, it.sku, it.barcode, it.category) }.take(8)
    }

    val matchingSuppliers = remember(supplierName, parties) {
        if (supplierName.isBlank()) parties.take(4)
        else parties.filter { it.name.contains(supplierName, ignoreCase = true) }.take(4)
    }

    ProtectedModalDialog(
        title = if (editingPo == null) strings.newOrder else "Edit ${editingPo.order.poNumber}",
        subtitle = "${lines.size} item(s)",
        onDismiss = onDismiss,
        maxHeight = 760.dp,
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
                label = { Text("Search existing items") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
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

            // Quick add temporary [NEW] item
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add temporary [NEW] item", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = tempNewName,
                        onValueChange = { tempNewName = it },
                        label = { Text("New Item Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppDropdownField(
                            label = "Category",
                            selectedText = tempNewCategory,
                            options = categories,
                            onOptionSelected = { tempNewCategory = it },
                            modifier = Modifier.weight(1f)
                        )
                        AppDropdownField(
                            label = "Unit",
                            selectedText = tempNewUnit,
                            options = units,
                            onOptionSelected = { tempNewUnit = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (tempNewName.isNotBlank()) {
                                lines.add(
                                    PoLineDraft(
                                        existingItemId = null,
                                        itemName = tempNewName.trim(),
                                        categoryIfNew = tempNewCategory,
                                        unitName = tempNewUnit,
                                        qtyScaled = Precision.QTY_SCALE,
                                        unitCostPaise = 0L
                                    )
                                )
                                tempNewName = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add [NEW] Item")
                    }
                }
            }

            if (lines.isNotEmpty()) {
                HorizontalDivider()
                lines.forEachIndexed { idx, line ->
                    var qtyText by remember(line.itemName, line.qtyScaled) {
                        mutableStateOf(Precision.formatQty(line.qtyScaled))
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
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                modifier = Modifier.fillMaxWidth()
            )
        }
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
                modifier = Modifier.fillMaxWidth()
            )

            drafts.forEachIndexed { idx, draft ->
                var qtyText by remember(draft.poItem.id) {
                    mutableStateOf(Precision.formatQty(draft.receivedQtyScaled))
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
                                trailingAction = {
                                    IconButton(onClick = { newCategoryIndex = idx }) {
                                        Icon(Icons.Default.Add, contentDescription = "Add category")
                                    }
                                }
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
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
        var newCatText by remember { mutableStateOf("") }
        ProtectedModalDialog(
            title = "New Category",
            onDismiss = { newCategoryIndex = null },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { newCategoryIndex = null }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        if (newCatText.isNotBlank()) {
                            onQuickAddCategory(newCatText.trim())
                            drafts[idx] = drafts[idx].copy(categoryForNew = newCatText.trim())
                        }
                        newCategoryIndex = null
                    }) { Text("Add") }
                }
            }
        ) {
            OutlinedTextField(
                value = newCatText,
                onValueChange = { newCatText = it },
                label = { Text("Category Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
    }
}
