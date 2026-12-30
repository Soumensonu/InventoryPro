package com.soumen.inventorypro.feature.inventory

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.barcode.BarcodeLabelEngine
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.ItemSerialEntity
import com.soumen.inventorypro.core.database.UnitConversionEntity
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import kotlinx.coroutines.launch

@Composable
fun UnitConversionsDialog(
    item: ItemEntity,
    dao: InventoryDao,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val conversions by dao.observeUnitConversions(item.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    var unitName by remember { mutableStateOf("") }
    var factorText by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ProtectedModalDialog(
        title = "Unit Conversions: ${item.name}",
        subtitle = "Base unit: ${item.baseUnit}",
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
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
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add Secondary Unit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unitName,
                            onValueChange = { unitName = it },
                            label = { Text("Unit (e.g. Carton)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = factorText,
                            onValueChange = { factorText = it },
                            label = { Text("= Qty ${item.baseUnit}") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Unit Barcode (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val factorScaled = Precision.parseQtyToScaled(factorText)
                            if (unitName.isBlank() || factorScaled == null || factorScaled <= 0L) {
                                errorMsg = "Enter a valid unit name and positive conversion factor."
                                return@Button
                            }
                            errorMsg = null
                            scope.launch {
                                dao.insertUnitConversion(
                                    UnitConversionEntity(
                                        itemId = item.id,
                                        unitName = unitName.trim(),
                                        factorToBaseScaled = factorScaled,
                                        barcode = barcode.trim()
                                    )
                                )
                                onMessage("Added 1 ${unitName.trim()} = ${Precision.formatQtyWithUnit(factorScaled, item.baseUnit)}")
                                unitName = ""
                                factorText = ""
                                barcode = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Save Conversion")
                    }
                }
            }

            if (conversions.isEmpty()) {
                Text(
                    "No extra units yet. Add rules like 1 Carton = 12 ${item.baseUnit}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                conversions.forEach { conv ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    "1 ${conv.unitName} = ${Precision.formatQtyWithUnit(conv.factorToBaseScaled, item.baseUnit)}",
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (conv.barcode.isNotBlank()) {
                                    Text("Barcode: ${conv.barcode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { scope.launch { dao.deleteUnitConversion(conv) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SemanticDanger)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SerialManagerDialog(
    item: ItemEntity,
    dao: InventoryDao,
    selectionMode: Boolean = false,
    onSelectionConfirmed: ((List<ItemSerialEntity>) -> Unit)? = null,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val serials by dao.observeSerialsForItem(item.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var serialInput by remember { mutableStateOf("") }
    var costInput by remember {
        mutableStateOf(if (item.avgCostPaise > 0L) Precision.paiseToBigDecimal(item.avgCostPaise).toPlainString() else "")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val selectedIds = remember { mutableStateListOf<Long>() }

    ProtectedModalDialog(
        title = if (selectionMode) "Pick Serials: ${item.name}" else "Serial / IMEI: ${item.name}",
        subtitle = "${serials.count { !it.isSoldOrIssued }} available • ${serials.count { it.isSoldOrIssued }} issued",
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
                if (selectionMode && onSelectionConfirmed != null) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSelectionConfirmed(serials.filter { it.id in selectedIds })
                            onDismiss()
                        },
                        enabled = selectedIds.isNotEmpty()
                    ) {
                        Text("Use Selected (${selectedIds.size})")
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (!selectionMode) {
                OutlinedTextField(
                    value = serialInput,
                    onValueChange = { serialInput = it; errorMsg = null },
                    label = { Text("Serial / IMEI Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = costInput,
                    onValueChange = { costInput = it },
                    label = { Text("Unit Cost (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val trimmed = serialInput.trim()
                        if (trimmed.isEmpty()) {
                            errorMsg = "Enter a valid serial number."
                            return@Button
                        }
                        scope.launch {
                            runCatching {
                                dao.insertSerial(
                                    ItemSerialEntity(
                                        itemId = item.id,
                                        serialNumber = trimmed,
                                        unitCostPaise = Precision.parseRupeesToPaise(costInput) ?: item.avgCostPaise,
                                        isSoldOrIssued = false
                                    )
                                )
                            }.onSuccess {
                                onMessage("Added serial $trimmed")
                                serialInput = ""
                            }.onFailure {
                                errorMsg = "Serial \"$trimmed\" already exists."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Add Serial Number")
                }
                HorizontalDivider()
            }

            val visible = if (selectionMode) serials.filter { !it.isSoldOrIssued } else serials
            if (visible.isEmpty()) {
                Text("No serial numbers found.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                visible.forEach { s ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = s.id in selectedIds,
                                        onCheckedChange = { checked ->
                                            if (checked) selectedIds.add(s.id) else selectedIds.remove(s.id)
                                        }
                                    )
                                }
                                Column {
                                    Text(s.serialNumber, fontWeight = FontWeight.SemiBold)
                                    Text("Cost: ${s.unitCostPaise.formatRupees()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            StatusBadge(
                                label = if (s.isSoldOrIssued) "Issued" else "Available",
                                containerColor = if (s.isSoldOrIssued) SemanticDangerContainer else SemanticPositiveContainer,
                                contentColor = if (s.isSoldOrIssued) SemanticDanger else SemanticPositive
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BarcodeLabelDialog(
    item: ItemEntity,
    showPriceDefault: Boolean,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val codeText = item.barcode.ifBlank { item.sku.ifBlank { "SKU-${item.id}" } }
    val bars = remember(codeText) { BarcodeLabelEngine.encodeBarcodeBars(codeText) }
    val matrix = remember(codeText) { BarcodeLabelEngine.encodeMatrix(codeText) }
    var includePrice by remember { mutableStateOf(showPriceDefault) }
    var copiesText by remember { mutableStateOf("1") }

    ProtectedModalDialog(
        title = "Label Preview: ${item.name}",
        subtitle = codeText,
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val copies = copiesText.toIntOrNull()?.coerceIn(1, 12) ?: 1
                    runCatching {
                        val file = BarcodeLabelEngine.generateLabelPdf(context, item, includePrice, copies)
                        BarcodeLabelEngine.shareLabelPdf(context, file)
                    }.onSuccess {
                        onMessage("Label PDF ready ($copies copy/copies)")
                    }.onFailure { err ->
                        onMessage(err.message ?: "Failed to create label PDF")
                    }
                }) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Print / Share PDF")
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.name, color = Color.Black, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        buildString {
                            append(codeText)
                            if (includePrice && item.retailPricePaise > 0L) {
                                append("  •  MRP ${item.retailPricePaise.formatRupees()}")
                            }
                        },
                        color = Color.DarkGray,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(modifier = Modifier.weight(1f).height(64.dp)) {
                            val barW = size.width / bars.size.coerceAtLeast(1)
                            bars.forEachIndexed { idx, filled ->
                                if (filled) {
                                    drawRect(
                                        color = Color.Black,
                                        topLeft = Offset(idx * barW, 0f),
                                        size = Size(barW, size.height)
                                    )
                                }
                            }
                        }
                        Canvas(modifier = Modifier.size(64.dp)) {
                            val cell = size.width / matrix.size
                            for (r in matrix.indices) {
                                for (c in matrix[r].indices) {
                                    if (matrix[r][c]) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(c * cell, r * cell),
                                            size = Size(cell, cell)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Include Price on Label")
                Switch(checked = includePrice, onCheckedChange = { includePrice = it })
            }
            OutlinedTextField(
                value = copiesText,
                onValueChange = { copiesText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Label Copies (1–12)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun ManagerPinVerifyDialog(
    title: String = "Manager PIN Required",
    reason: String,
    verifyPin: (String) -> Boolean,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    ProtectedModalDialog(
        title = title,
        subtitle = reason,
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    if (verifyPin(pin)) {
                        onVerified()
                    } else {
                        error = "Incorrect Manager PIN. Try again."
                    }
                }) {
                    Icon(Icons.Default.Lock, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Authorize")
                }
            }
        }
    ) {
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it; error = null },
            label = { Text("Enter Manager PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(20.dp)
        )
    }
}
