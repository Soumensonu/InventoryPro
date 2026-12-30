package com.soumen.inventorypro.feature.ai

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.withTransaction
import com.soumen.inventorypro.core.ai.BillOcrParser
import com.soumen.inventorypro.core.ai.OcrReviewLine
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.database.PurchaseOrderItemEntity
import com.soumen.inventorypro.core.database.StockInRequest
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.security.SecureSecretsStore
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import com.soumen.inventorypro.core.util.FuzzySearch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AI Invoice / Bill OCR dialog supporting Camera, zero-permission Photo Picker, and PDF page 1.
 * Includes duplicate invoice detection and a full editable import review sheet before atomic Stock In.
 */
@Composable
fun BillOcrDialog(
    appState: AppStateViewModel,
    secretsStore: SecureSecretsStore,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val parser = remember { BillOcrParser() }
    val isoFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    var isExtracting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var supplierName by remember { mutableStateOf("") }
    var invoiceNumber by remember { mutableStateOf("") }
    var invoiceDate by remember { mutableStateOf("") }
    var duplicatePo by remember { mutableStateOf<PurchaseOrderEntity?>(null) }
    var hasExtracted by remember { mutableStateOf(false) }
    var storeItems by remember { mutableStateOf<List<ItemEntity>>(emptyList()) }
    var existingPos by remember { mutableStateOf<List<PurchaseOrderEntity>>(emptyList()) }
    val reviewLines = remember { mutableStateListOf<OcrReviewLine>() }

    fun runExtraction(uri: Uri) {
        val apiKey = secretsStore.getGeminiApiKey()
        if (apiKey.isBlank()) {
            errorMsg = "Add your Gemini API key first in AI Assistant → Key or Settings."
            return
        }
        val storeId = activeStore?.id ?: return
        isExtracting = true
        errorMsg = null
        scope.launch {
            val loadedItems = appState.dao.getAllItemsForStore(storeId)
            val loadedPos = appState.dao.getAllPurchaseOrdersForStore(storeId)
            storeItems = loadedItems
            existingPos = loadedPos

            parser.extractFromUri(context, apiKey, uri)
                .onSuccess { payload ->
                    supplierName = payload.supplierName
                    invoiceNumber = payload.invoiceNumber
                    invoiceDate = payload.invoiceDate
                    duplicatePo = BillOcrParser.findDuplicateInvoice(
                        payload.invoiceNumber,
                        payload.supplierName,
                        loadedPos
                    )
                    reviewLines.clear()
                    payload.items.forEach { raw ->
                        val matched = loadedItems.firstOrNull {
                            it.name.equals(raw.name.trim(), ignoreCase = true)
                        } ?: loadedItems
                            .filter { FuzzySearch.matches(raw.name, it.name, it.sku, it.barcode, it.category) }
                            .minByOrNull { FuzzySearch.score(raw.name, it.name, it.sku, it.barcode, it.category) }

                        reviewLines.add(
                            OcrReviewLine(
                                id = UUID.randomUUID().toString(),
                                rawName = raw.name,
                                matchedItemId = matched?.id,
                                categoryIfNew = config.customCategories.firstOrNull() ?: "General",
                                qtyText = raw.qty.ifBlank { "1" },
                                unit = raw.unit.ifBlank { matched?.baseUnit ?: "pcs" },
                                unitCostText = raw.unitPrice.ifBlank { "0" },
                                batchCode = raw.batchCode,
                                expiryDateText = raw.expiryDate
                            )
                        )
                    }
                    hasExtracted = true
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "OCR extraction failed."
                }
            isExtracting = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { runExtraction(it) } }

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { runExtraction(it) } }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    val out = File(context.cacheDir, "ocr_capture_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(out).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                    }
                    out
                }
                runExtraction(Uri.fromFile(file))
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) cameraPreviewLauncher.launch(null)
        else errorMsg = "Camera permission denied. Use Gallery or PDF instead."
    }

    ProtectedModalDialog(
        title = if (hasExtracted) "Review OCR Import" else "AI Invoice / Bill OCR",
        subtitle = if (hasExtracted) "${reviewLines.count { it.include }} item(s) selected" else "Pick photo, camera, or PDF page",
        onDismiss = onDismiss,
        maxHeight = 760.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                if (hasExtracted && reviewLines.any { it.include }) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val store = activeStore ?: return@Button
                            scope.launch {
                                runCatching {
                                    appState.database.withTransaction {
                                        val included = reviewLines.filter { it.include && it.rawName.isNotBlank() }
                                        require(included.isNotEmpty()) { "Select at least one line item." }
                                        val poNo = "OCR-${System.currentTimeMillis() % 1_000_000L}"
                                        var grandTotal = 0L
                                        val poItems = mutableListOf<PurchaseOrderItemEntity>()

                                        for (line in included) {
                                            val qtyScaled = Precision.parseQtyToScaled(line.qtyText) ?: Precision.QTY_SCALE
                                            val costPaise = Precision.parseRupeesToPaise(line.unitCostText) ?: 0L
                                            val itemId = line.matchedItemId ?: run {
                                                appState.addCategory(line.categoryIfNew)
                                                appState.dao.insertItem(
                                                    ItemEntity(
                                                        storeId = store.id,
                                                        name = line.rawName.trim(),
                                                        category = line.categoryIfNew.ifBlank { "General" },
                                                        baseUnit = line.unit.ifBlank { "pcs" },
                                                        avgCostPaise = costPaise
                                                    )
                                                )
                                            }
                                            val expMs = runCatching { isoFmt.parse(line.expiryDateText.trim())?.time }.getOrNull()
                                            appState.ledgerEngine.recordStockIn(
                                                StockInRequest(
                                                    storeId = store.id,
                                                    itemId = itemId,
                                                    qtyScaled = qtyScaled,
                                                    unitCostPaise = costPaise,
                                                    ledgerType = LedgerType.PURCHASE_IN,
                                                    referenceId = invoiceNumber.ifBlank { poNo },
                                                    purposeOrParty = supplierName.ifBlank { "OCR Import" },
                                                    note = "Imported via AI Bill OCR",
                                                    batchCode = line.batchCode.ifBlank { null },
                                                    expiryDate = expMs,
                                                    createdBy = "Bill OCR"
                                                )
                                            )
                                            val lineTotal = Precision.lineTotalPaise(qtyScaled, costPaise)
                                            grandTotal += lineTotal
                                            poItems.add(
                                                PurchaseOrderItemEntity(
                                                    purchaseOrderId = 0L,
                                                    itemId = itemId,
                                                    itemName = line.rawName.trim(),
                                                    categoryIfNew = if (line.matchedItemId == null) line.categoryIfNew else null,
                                                    unitName = line.unit,
                                                    orderedQtyScaled = qtyScaled,
                                                    receivedQtyScaled = qtyScaled,
                                                    unitCostPaise = costPaise,
                                                    lineTotalPaise = lineTotal,
                                                    batchCode = line.batchCode.ifBlank { null },
                                                    expiryDate = expMs
                                                )
                                            )
                                        }
                                        val poId = appState.dao.insertPurchaseOrder(
                                            PurchaseOrderEntity(
                                                storeId = store.id,
                                                poNumber = poNo,
                                                supplierName = supplierName.trim(),
                                                invoiceNumber = invoiceNumber.trim(),
                                                status = OrderStatus.DELIVERED,
                                                subtotalPaise = grandTotal,
                                                grandTotalPaise = grandTotal,
                                                notes = "Imported via AI Bill OCR",
                                                receivedDate = System.currentTimeMillis()
                                            )
                                        )
                                        appState.dao.insertPurchaseOrderItems(poItems.map { it.copy(purchaseOrderId = poId) })
                                        "Imported ${included.size} item(s) from ${invoiceNumber.ifBlank { poNo }}"
                                    }
                                }.onSuccess { msg ->
                                    appState.showMessage(msg)
                                    onDismiss()
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Failed to import OCR bill."
                                }
                            }
                        }
                    ) {
                        Text("Confirm & Stock In")
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!hasExtracted) {
                Text(
                    "Scan a supplier bill photo or PDF page to automatically extract supplier, invoice number, batch codes, expiry dates, decimal quantities, and prices.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) cameraPreviewLauncher.launch(null)
                            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Camera")
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gallery")
                    }
                }
                OutlinedButton(
                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick PDF Invoice")
                }
            }

            if (isExtracting) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Extracting bill lines with Gemini Vision…")
                }
            }

            errorMsg?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            if (hasExtracted) {
                duplicatePo?.let { dup ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SemanticWarningContainer
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = SemanticWarning)
                            Text(
                                text = "Duplicate invoice warning: \"${dup.invoiceNumber}\" from ${dup.supplierName.ifBlank { "this supplier" }} already exists (${dup.poNumber}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = SemanticWarning,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = supplierName,
                    onValueChange = {
                        supplierName = it
                        duplicatePo = BillOcrParser.findDuplicateInvoice(invoiceNumber, it, existingPos)
                    },
                    label = { Text("Supplier Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = invoiceNumber,
                        onValueChange = {
                            invoiceNumber = it
                            duplicatePo = BillOcrParser.findDuplicateInvoice(it, supplierName, existingPos)
                        },
                        label = { Text("Invoice #") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = invoiceDate,
                        onValueChange = { invoiceDate = it },
                        label = { Text("Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                reviewLines.forEachIndexed { idx, line ->
                    val isNew = line.matchedItemId == null
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = line.include,
                                        onCheckedChange = { checked -> reviewLines[idx] = line.copy(include = checked) }
                                    )
                                    Text(line.rawName, fontWeight = FontWeight.SemiBold)
                                }
                                StatusBadge(
                                    label = if (isNew) "[NEW]" else "Matched",
                                    containerColor = if (isNew) SemanticWarningContainer else SemanticPositiveContainer,
                                    contentColor = if (isNew) SemanticWarning else SemanticPositive
                                )
                            }

                            val itemChoices = listOf("[NEW] Create Item") + storeItems.map { it.name }
                            val selectedItemLabel = line.matchedItemId?.let { id ->
                                storeItems.firstOrNull { it.id == id }?.name
                            } ?: "[NEW] Create Item"

                            AppDropdownField(
                                label = "Map to Item",
                                selectedText = selectedItemLabel,
                                options = itemChoices,
                                onOptionSelected = { picked ->
                                    val found = storeItems.firstOrNull { it.name == picked }
                                    reviewLines[idx] = line.copy(matchedItemId = found?.id)
                                }
                            )
                            if (isNew) {
                                AppDropdownField(
                                    label = "Category (for new item)",
                                    selectedText = line.categoryIfNew,
                                    options = config.customCategories.ifEmpty { listOf("General") },
                                    onOptionSelected = { cat -> reviewLines[idx] = line.copy(categoryIfNew = cat) }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = line.qtyText,
                                    onValueChange = { reviewLines[idx] = line.copy(qtyText = it) },
                                    label = { Text("Qty (${line.unit})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = line.unitCostText,
                                    onValueChange = { reviewLines[idx] = line.copy(unitCostText = it) },
                                    label = { Text("Unit Cost (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = line.batchCode,
                                    onValueChange = { reviewLines[idx] = line.copy(batchCode = it) },
                                    label = { Text("Batch") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = line.expiryDateText,
                                    onValueChange = { reviewLines[idx] = line.copy(expiryDateText = it) },
                                    label = { Text("Expiry (YYYY-MM-DD)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
