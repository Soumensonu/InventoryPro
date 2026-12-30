package com.soumen.inventorypro.feature.outbound

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.UnitConversionEntity
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.util.FuzzySearch
import com.soumen.inventorypro.feature.inventory.ManagerPinVerifyDialog
import com.soumen.inventorypro.feature.inventory.SerialManagerDialog

@Composable
fun OutboundCartDialog(
    mode: WorkspaceMode,
    items: List<ItemEntity>,
    parties: List<PartyEntity>,
    purposes: List<String>,
    availableUnits: List<String>,
    allowNegativeStock: Boolean,
    unitConversionsByItem: Map<Long, List<UnitConversionEntity>> = emptyMap(),
    dao: InventoryDao? = null,
    hasManagerPin: Boolean = false,
    verifyPin: (String) -> Boolean = { false },
    onQuickAddPurpose: (String) -> Unit = {},
    onQuickAddParty: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onCheckout: (
        lines: List<CartLineDraft>,
        partyId: Long?,
        purposeTag: String,
        paymentMode: PaymentMode,
        isWholesale: Boolean,
        discountPaise: Long,
        note: String,
        reportError: (String) -> Unit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var search by remember { mutableStateOf("") }
    val cartLines = remember { mutableStateListOf<CartLineDraft>() }

    var isWholesale by remember { mutableStateOf(false) }
    var selectedPartyId by remember { mutableStateOf<Long?>(null) }
    var selectedPurpose by remember { mutableStateOf(purposes.firstOrNull() ?: "Daily Use") }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var discountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var serialPickerLineIndex by remember { mutableStateOf<Int?>(null) }
    var showCreditPinGate by remember { mutableStateOf(false) }
    var showAddPurposeDialog by remember { mutableStateOf(false) }
    var showAddPartyDialog by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    val matchingItems = remember(search, items) {
        items.filter { FuzzySearch.matches(search, it.name, it.sku, it.barcode, it.category) }.take(8)
    }

    val selectedParty = parties.firstOrNull { it.id == selectedPartyId }
    val subtotalPaise = cartLines.sumOf { Precision.lineTotalPaise(it.qtyScaled, it.unitPricePaise) }
    val taxPaise = cartLines.sumOf { line ->
        Precision.taxAmountPaise(Precision.lineTotalPaise(line.qtyScaled, line.unitPricePaise), line.gstPercentScaled)
    }
    val discountPaise = (Precision.parseRupeesToPaise(discountText) ?: 0L).coerceIn(0L, subtotalPaise)
    val grandTotalPaise = (subtotalPaise - discountPaise + taxPaise).coerceAtLeast(0L)
    val estCostPaise = cartLines.sumOf { Precision.lineTotalPaise(it.baseQtyScaled, it.item.avgCostPaise) }
    val estProfitPaise = grandTotalPaise - taxPaise - estCostPaise
    val creditLimitExceeded = mode == WorkspaceMode.COMMERCIAL &&
        selectedParty != null &&
        selectedParty.creditLimitPaise > 0L &&
        paymentMode == PaymentMode.CREDIT_UDHARI &&
        (selectedParty.currentBalancePaise + grandTotalPaise > selectedParty.creditLimitPaise)

    fun submitCommercialCheckout() {
        onCheckout(
            cartLines.toList(),
            selectedPartyId,
            selectedPurpose,
            paymentMode,
            isWholesale,
            discountPaise,
            note
        ) { msg -> errorMsg = msg }
    }

    ProtectedModalDialog(
        title = if (mode == WorkspaceMode.COMMERCIAL) "POS / Outbound Cart" else "Record Outbound Usage",
        subtitle = "${cartLines.size} line(s) in cart",
        onDismiss = onDismiss,
        maxHeight = 760.dp,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode == WorkspaceMode.COMMERCIAL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Total ${grandTotalPaise.formatRupees()}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Est. Profit: ${estProfitPaise.formatRupees()} • GST: ${taxPaise.formatRupees()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (estProfitPaise >= 0L) SemanticPositive else SemanticDanger
                            )
                        }
                        Button(onClick = {
                            if (creditLimitExceeded && hasManagerPin) {
                                showCreditPinGate = true
                            } else {
                                submitCommercialCheckout()
                            }
                        }) {
                            Text(strings.confirm)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Purpose: $selectedPurpose",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(onClick = {
                            onCheckout(
                                cartLines.toList(),
                                null,
                                selectedPurpose,
                                PaymentMode.INTERNAL_ISSUE,
                                false,
                                0L,
                                note
                            ) { msg -> errorMsg = msg }
                        }) {
                            Text(strings.confirm)
                        }
                    }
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
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (mode == WorkspaceMode.COMMERCIAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Wholesale Pricing", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = isWholesale,
                        onCheckedChange = { checked ->
                            isWholesale = checked
                            for (i in cartLines.indices) {
                                val line = cartLines[i]
                                val newPrice = if (checked && line.item.wholesalePricePaise > 0L) {
                                    line.item.wholesalePricePaise
                                } else line.item.retailPricePaise
                                cartLines[i] = line.copy(unitPricePaise = newPrice)
                            }
                        }
                    )
                }

                if (parties.isNotEmpty()) {
                    val partyOptions = listOf("Walk-in Customer") + parties.map { it.name }
                    val selectedLabel = selectedParty?.name ?: "Walk-in Customer"
                    AppDropdownField(
                        label = "Customer / Party",
                        selectedText = selectedLabel,
                        options = partyOptions,
                        onOptionSelected = { picked ->
                            selectedPartyId = parties.firstOrNull { it.name == picked }?.id
                        },
                        addActionLabel = "+ Add Customer",
                        onAddNew = { showAddPartyDialog = true }
                    )
                    if (selectedParty != null && selectedParty.creditLimitPaise > 0L) {
                        val projected = selectedParty.currentBalancePaise + if (paymentMode == PaymentMode.CREDIT_UDHARI) grandTotalPaise else 0L
                        val ratio = (projected.toFloat() / selectedParty.creditLimitPaise.toFloat()).coerceIn(0f, 1f)
                        val exceeded = projected > selectedParty.creditLimitPaise
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Credit Limit Usage", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "${projected.formatRupees()} / ${selectedParty.creditLimitPaise.formatRupees()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (exceeded) SemanticDanger else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                    color = if (exceeded) SemanticDanger else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            } else {
                AppDropdownField(
                    label = "Purpose / Department",
                    selectedText = selectedPurpose,
                    options = (purposes + selectedPurpose).distinct(),
                    onOptionSelected = { selectedPurpose = it },
                    addActionLabel = "+ Add Department",
                    onAddNew = { showAddPurposeDialog = true }
                )
            }

            // Item search + quick add
            OutlinedTextField(
                value = search,
                onValueChange = { search = it; errorMsg = null },
                label = { Text("Search & add items") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matchingItems, key = { it.id }) { item ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            errorMsg = null
                            val existingIdx = cartLines.indexOfFirst { it.item.id == item.id }
                            if (existingIdx >= 0) {
                                val current = cartLines[existingIdx]
                                val nextQty = current.qtyScaled + Precision.QTY_SCALE
                                val nextBaseQty = Precision.convertToBaseQtyScaled(nextQty, current.factorToBaseScaled)
                                if (!allowNegativeStock && nextBaseQty > item.cachedQtyScaled) {
                                    errorMsg = "Only ${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)} available for ${item.name}."
                                } else {
                                    cartLines[existingIdx] = current.copy(qtyScaled = nextQty)
                                }
                            } else {
                                if (!allowNegativeStock && item.cachedQtyScaled <= 0L) {
                                    errorMsg = "${item.name} is out of stock."
                                } else {
                                    val price = if (isWholesale && item.wholesalePricePaise > 0L) {
                                        item.wholesalePricePaise
                                    } else item.retailPricePaise
                                    cartLines.add(
                                        CartLineDraft(
                                            item = item,
                                            qtyScaled = minOf(Precision.QTY_SCALE, item.cachedQtyScaled.coerceAtLeast(Precision.QTY_SCALE)),
                                            unitName = item.baseUnit,
                                            unitPricePaise = price,
                                            gstPercentScaled = item.gstPercentScaled
                                        )
                                    )
                                }
                            }
                        },
                        label = {
                            Text("${item.name} (${Precision.formatQtyWithUnit(item.cachedQtyScaled, item.baseUnit)})")
                        },
                        leadingIcon = {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            if (cartLines.isNotEmpty()) {
                HorizontalDivider()
                cartLines.forEachIndexed { idx, line ->
                    var qtyInput by remember(line.item.id, line.qtyScaled) {
                        mutableStateOf(Precision.formatQty(line.qtyScaled))
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.item.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Avail: ${Precision.formatQtyWithUnit(line.item.cachedQtyScaled, line.item.baseUnit)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { cartLines.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = SemanticDanger)
                                }
                            }
                            val itemConversions = unitConversionsByItem[line.item.id].orEmpty()
                            val unitOptions = (listOf(line.item.baseUnit) + itemConversions.map { it.unitName } + availableUnits).distinct()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = qtyInput,
                                    onValueChange = { raw ->
                                        qtyInput = raw
                                        val parsed = Precision.parseQtyToScaled(raw)
                                        if (parsed != null && parsed > 0L) {
                                            val candidateBase = Precision.convertToBaseQtyScaled(parsed, line.factorToBaseScaled)
                                            if (!allowNegativeStock && candidateBase > line.item.cachedQtyScaled) {
                                                errorMsg = "Max ${Precision.formatQtyWithUnit(line.item.cachedQtyScaled, line.item.baseUnit)} for ${line.item.name}."
                                            } else {
                                                errorMsg = null
                                                cartLines[idx] = line.copy(qtyScaled = parsed)
                                            }
                                        }
                                    },
                                    label = { Text("Qty") },
                                    placeholder = { Text("0") },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                                    ),
                                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                        onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }
                                    ),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                AppDropdownField(
                                    label = "Unit",
                                    selectedText = line.unitName,
                                    options = unitOptions,
                                    onOptionSelected = { u ->
                                        val conv = itemConversions.firstOrNull { it.unitName.equals(u, ignoreCase = true) }
                                        val newFactor = if (u.equals(line.item.baseUnit, ignoreCase = true)) {
                                            Precision.QTY_SCALE
                                        } else {
                                            conv?.factorToBaseScaled ?: Precision.QTY_SCALE
                                        }
                                        val candidateBase = Precision.convertToBaseQtyScaled(line.qtyScaled, newFactor)
                                        if (!allowNegativeStock && candidateBase > line.item.cachedQtyScaled) {
                                            errorMsg = "${Precision.formatQtyWithUnit(candidateBase, line.item.baseUnit)} exceeds available stock for ${line.item.name}."
                                        } else {
                                            errorMsg = null
                                        }
                                        cartLines[idx] = line.copy(unitName = u, factorToBaseScaled = newFactor)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (line.factorToBaseScaled != Precision.QTY_SCALE) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "= ${Precision.formatQtyWithUnit(line.baseQtyScaled, line.item.baseUnit)} base stock deducted (1 ${line.unitName} = ${Precision.formatQtyWithUnit(line.factorToBaseScaled, line.item.baseUnit)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (line.item.trackSerials && dao != null) {
                                Spacer(Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { serialPickerLineIndex = idx },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (line.specificSerialIds.isEmpty()) {
                                            "Pick Serial / IMEI Numbers"
                                        } else {
                                            "Selected Serials: ${line.specificSerialIds.size}"
                                        }
                                    )
                                }
                            }
                            if (mode == WorkspaceMode.COMMERCIAL) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${line.unitPricePaise.formatRupees()} × ${Precision.formatQty(line.qtyScaled)} = ${
                                        Precision.lineTotalPaise(line.qtyScaled, line.unitPricePaise).formatRupees()
                                    }  (GST ${Precision.formatPercent(line.gstPercentScaled)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (mode == WorkspaceMode.COMMERCIAL) {
                OutlinedTextField(
                    value = discountText,
                    onValueChange = { discountText = it },
                    label = { Text("Discount (₹)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Payment Mode", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        PaymentMode.CASH to "Cash",
                        PaymentMode.UPI_QR to "UPI / QR",
                        PaymentMode.CREDIT_UDHARI to "Credit / Udhari"
                    ).forEach { (pm, label) ->
                        FilterChip(
                            selected = paymentMode == pm,
                            onClick = { paymentMode = pm },
                            label = { Text(label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    val activeSerialLineIdx = serialPickerLineIndex
    if (activeSerialLineIdx != null && dao != null && activeSerialLineIdx in cartLines.indices) {
        val targetLine = cartLines[activeSerialLineIdx]
        SerialManagerDialog(
            item = targetLine.item,
            dao = dao,
            selectionMode = true,
            onSelectionConfirmed = { pickedSerials ->
                cartLines[activeSerialLineIdx] = targetLine.copy(
                    qtyScaled = pickedSerials.size.toLong() * Precision.QTY_SCALE,
                    unitName = targetLine.item.baseUnit,
                    factorToBaseScaled = Precision.QTY_SCALE,
                    specificSerialIds = pickedSerials.map { it.id }
                )
            },
            onDismiss = { serialPickerLineIndex = null },
            onMessage = { msg -> errorMsg = msg }
        )
    }

    if (showCreditPinGate && selectedParty != null) {
        ManagerPinVerifyDialog(
            title = "Credit Limit Override",
            reason = "${selectedParty.name} will exceed limit (${selectedParty.creditLimitPaise.formatRupees()}). Enter Manager PIN to proceed.",
            verifyPin = verifyPin,
            onVerified = {
                showCreditPinGate = false
                submitCommercialCheckout()
            },
            onDismiss = { showCreditPinGate = false }
        )
    }

    if (showAddPurposeDialog) {
        com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog(
            title = "New Department / Purpose",
            label = "Department or Purpose Name",
            onSave = { name ->
                onQuickAddPurpose(name)
                selectedPurpose = name
            },
            onDismiss = { showAddPurposeDialog = false }
        )
    }

    if (showAddPartyDialog) {
        com.soumen.inventorypro.core.ui.components.ProtectedInlineAddDialog(
            title = "New Customer / Party",
            label = "Customer Name",
            onSave = { name -> onQuickAddParty(name) },
            onDismiss = { showAddPartyDialog = false }
        )
    }
}
