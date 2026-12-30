package com.soumen.inventorypro.feature.ai

import android.Manifest
import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.soumen.inventorypro.core.util.FuzzySearch
import com.soumen.inventorypro.core.util.OcrReconciliationHelper
import com.soumen.inventorypro.core.util.PoLineReconciliation
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ReconciledOcrLine(
    val review: OcrReviewLine,
    val linkedPoItem: PurchaseOrderItemEntity? = null,
    val orderedQtyScaled: Long = 0L,
    val alreadyReceivedScaled: Long = 0L,
    val keepPending: Boolean = true,
    val isExtra: Boolean = false
)

/**
 * AI Invoice / Bill OCR dialog supporting Camera, zero-permission Photo Picker, and PDF page 1.
 * Includes duplicate invoice detection, optional PO linking with 3-column reconciliation
 * (Ordered / Received / Pending), Keep Pending vs Cancel Remaining per shortfall, Extra badge,
 * and one-tap WhatsApp follow-up reminder for pending items.
 */
@Composable
fun BillOcrDialog(
    appState: AppStateViewModel,
    secretsStore: SecureSecretsStore,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val parties by appState.parties.collectAsStateWithLifecycle()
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
    var linkedPo by remember { mutableStateOf<PurchaseOrderEntity?>(null) }
    var showAddCategoryForIndex by remember { mutableStateOf<Int?>(null) }
    val rawExtractedLines = remember { mutableStateListOf<OcrReviewLine>() }
    val lines = remember { mutableStateListOf<ReconciledOcrLine>() }

    suspend fun applyPoLink(po: PurchaseOrderEntity?) {
        linkedPo = po
        if (po == null) {
            lines.clear()
            rawExtractedLines.forEach { lines.add(ReconciledOcrLine(review = it)) }
            return
        }
        val poItems = appState.dao.getPurchaseOrderItems(po.id)
        val usedScanned = mutableSetOf<String>()
        val reconciled = mutableListOf<ReconciledOcrLine>()

        poItems.forEach { poItem ->
            val matchedScan = rawExtractedLines.firstOrNull { scan ->
                scan.id !in usedScanned && (
                    (poItem.itemId != null && scan.matchedItemId == poItem.itemId) ||
                        FuzzySearch.matches(poItem.itemName, scan.rawName)
                    )
            }
            if (matchedScan != null) {
                usedScanned.add(matchedScan.id)
                reconciled.add(
                    ReconciledOcrLine(
                        review = matchedScan.copy(
                            matchedItemId = poItem.itemId ?: matchedScan.matchedItemId,
                            unit = poItem.unitName
                        ),
                        linkedPoItem = poItem,
                        orderedQtyScaled = poItem.orderedQtyScaled,
                        alreadyReceivedScaled = poItem.receivedQtyScaled,
                        keepPending = true,
                        isExtra = false
                    )
                )
            } else {
                // Ordered item missing completely from this supplier bill
                reconciled.add(
                    ReconciledOcrLine(
                        review = OcrReviewLine(
                            id = UUID.randomUUID().toString(),
                            rawName = poItem.itemName,
                            matchedItemId = poItem.itemId,
                            categoryIfNew = poItem.categoryIfNew ?: "General",
                            qtyText = "",
                            unit = poItem.unitName,
                            unitCostText = if (poItem.unitCostPaise > 0L) Precision.paiseToBigDecimal(poItem.unitCostPaise).toPlainString() else "",
                            batchCode = poItem.batchCode.orEmpty(),
                            expiryDateText = "",
                            include = true
                        ),
                        linkedPoItem = poItem,
                        orderedQtyScaled = poItem.orderedQtyScaled,
                        alreadyReceivedScaled = poItem.receivedQtyScaled,
                        keepPending = true,
                        isExtra = false
                    )
                )
            }
        }

        // Remaining un-ordered items from the scanned bill are flagged as Extra
        rawExtractedLines.filter { it.id !in usedScanned }.forEach { extraScan ->
            reconciled.add(
                ReconciledOcrLine(
                    review = extraScan,
                    linkedPoItem = null,
                    orderedQtyScaled = 0L,
                    alreadyReceivedScaled = 0L,
                    keepPending = false,
                    isExtra = true
                )
            )
        }
        lines.clear()
        lines.addAll(reconciled)
    }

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

            val selectedModel = secretsStore.getGeminiModel()
            parser.extractFromUri(context, apiKey, uri, model = selectedModel)
                .onSuccess { payload ->
                    supplierName = payload.supplierName
                    invoiceNumber = payload.invoiceNumber
                    invoiceDate = payload.invoiceDate
                    duplicatePo = BillOcrParser.findDuplicateInvoice(
                        payload.invoiceNumber,
                        payload.supplierName,
                        loadedPos
                    )
                    rawExtractedLines.clear()
                    payload.items.forEach { raw ->
                        val matched = loadedItems.firstOrNull {
                            it.name.equals(raw.name.trim(), ignoreCase = true)
                        } ?: loadedItems
                            .filter { FuzzySearch.matches(raw.name, it.name, it.sku, it.barcode, it.category, it.subCategory) }
                            .minByOrNull { FuzzySearch.score(raw.name, it.name, it.sku, it.barcode, it.category) }

                        rawExtractedLines.add(
                            OcrReviewLine(
                                id = UUID.randomUUID().toString(),
                                rawName = raw.name,
                                matchedItemId = matched?.id,
                                categoryIfNew = config.customCategories.firstOrNull() ?: "General",
                                qtyText = raw.qty,
                                unit = raw.unit.ifBlank { matched?.baseUnit ?: "pcs" },
                                unitCostText = raw.unitPrice,
                                batchCode = raw.batchCode,
                                expiryDateText = raw.expiryDate
                            )
                        )
                    }

                    // Auto-suggest pending/partial PO matching supplier name
                    val suggestedPo = loadedPos.firstOrNull { po ->
                        (po.status == OrderStatus.PENDING || po.status == OrderStatus.PARTIAL) &&
                            payload.supplierName.isNotBlank() &&
                            (po.supplierName.contains(payload.supplierName, ignoreCase = true) ||
                                payload.supplierName.contains(po.supplierName, ignoreCase = true))
                    }
                    applyPoLink(suggestedPo)
                    hasExtracted = true
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "OCR extraction failed."
                }
            isExtracting = false
        }
    }

    val pendingPos = remember(existingPos) {
        existingPos.filter { it.status == OrderStatus.PENDING || it.status == OrderStatus.PARTIAL }
    }

    val pendingItemsForFollowUp = remember(lines.toList()) {
        lines.mapNotNull { row ->
            if (row.linkedPoItem == null || !row.keepPending) return@mapNotNull null
            val recNow = Precision.parseQtyToScaled(row.review.qtyText) ?: 0L
            val pending = OcrReconciliationHelper.calculatePendingScaled(
                orderedQtyScaled = row.orderedQtyScaled,
                alreadyReceivedScaled = row.alreadyReceivedScaled,
                receivingNowScaled = recNow,
                keepPending = row.keepPending
            )
            if (pending > 0L) Triple(row.review.rawName, pending, row.review.unit) else null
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
        title = if (hasExtracted) "Reconcile & Import Bill" else "AI Invoice / Bill OCR",
        subtitle = if (hasExtracted) {
            linkedPo?.let { "Linked to ${it.poNumber}" } ?: "${lines.count { it.review.include }} item(s) selected"
        } else "Pick photo, camera, or PDF page",
        onDismiss = onDismiss,
        maxHeight = 790.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                if (hasExtracted && lines.any { it.review.include || it.linkedPoItem != null }) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val store = activeStore ?: return@Button
                            scope.launch {
                                runCatching {
                                    appState.database.withTransaction {
                                        val activeTargetPo = linkedPo
                                        val reconciliationRows = mutableListOf<PoLineReconciliation>()
                                        var importedCount = 0

                                        if (activeTargetPo != null) {
                                            for (row in lines) {
                                                val recNow = if (row.review.include) {
                                                    (Precision.parseQtyToScaled(row.review.qtyText) ?: 0L).coerceAtLeast(0L)
                                                } else 0L
                                                val costPaise = Precision.parseRupeesToPaise(row.review.unitCostText) ?: 0L
                                                val expMs = runCatching { isoFmt.parse(row.review.expiryDateText.trim())?.time }.getOrNull()

                                                if (recNow > 0L) {
                                                    val itemId = row.review.matchedItemId ?: run {
                                                        appState.addCategory(row.review.categoryIfNew)
                                                        appState.dao.insertItem(
                                                            ItemEntity(
                                                                storeId = store.id,
                                                                name = row.review.rawName.trim(),
                                                                category = row.review.categoryIfNew.ifBlank { "General" },
                                                                baseUnit = row.review.unit.ifBlank { "pcs" },
                                                                avgCostPaise = costPaise
                                                            )
                                                        )
                                                    }
                                                    appState.ledgerEngine.recordStockIn(
                                                        StockInRequest(
                                                            storeId = store.id,
                                                            itemId = itemId,
                                                            qtyScaled = recNow,
                                                            unitCostPaise = costPaise,
                                                            ledgerType = LedgerType.PURCHASE_IN,
                                                            referenceId = invoiceNumber.ifBlank { activeTargetPo.poNumber },
                                                            purposeOrParty = supplierName.ifBlank { activeTargetPo.supplierName },
                                                            note = if (row.isExtra) "Extra item via Bill OCR" else "OCR reconciled vs ${activeTargetPo.poNumber}",
                                                            batchCode = row.review.batchCode.ifBlank { null },
                                                            expiryDate = expMs,
                                                            createdBy = "Bill OCR"
                                                        )
                                                    )
                                                    importedCount++

                                                    if (row.linkedPoItem != null) {
                                                        val newReceived = row.alreadyReceivedScaled + recNow
                                                        val pending = OcrReconciliationHelper.calculatePendingScaled(
                                                            row.orderedQtyScaled, row.alreadyReceivedScaled, recNow, row.keepPending
                                                        )
                                                        appState.dao.updatePurchaseOrderItem(
                                                            row.linkedPoItem.copy(
                                                                itemId = itemId,
                                                                receivedQtyScaled = newReceived,
                                                                isCancelledRemaining = !row.keepPending && pending == 0L && newReceived < row.orderedQtyScaled,
                                                                batchCode = row.review.batchCode.ifBlank { row.linkedPoItem.batchCode },
                                                                expiryDate = expMs ?: row.linkedPoItem.expiryDate
                                                            )
                                                        )
                                                        reconciliationRows.add(
                                                            PoLineReconciliation(
                                                                orderedQtyScaled = row.orderedQtyScaled,
                                                                receivedQtyScaled = newReceived,
                                                                pendingQtyScaled = pending,
                                                                keepPending = row.keepPending,
                                                                isExtra = false
                                                            )
                                                        )
                                                    } else if (row.isExtra) {
                                                        appState.dao.insertPurchaseOrderItem(
                                                            PurchaseOrderItemEntity(
                                                                purchaseOrderId = activeTargetPo.id,
                                                                itemId = itemId,
                                                                itemName = row.review.rawName.trim(),
                                                                categoryIfNew = if (row.review.matchedItemId == null) row.review.categoryIfNew else null,
                                                                unitName = row.review.unit,
                                                                orderedQtyScaled = 0L,
                                                                receivedQtyScaled = recNow,
                                                                unitCostPaise = costPaise,
                                                                lineTotalPaise = Precision.lineTotalPaise(recNow, costPaise),
                                                                isExtraItem = true,
                                                                batchCode = row.review.batchCode.ifBlank { null },
                                                                expiryDate = expMs
                                                            )
                                                        )
                                                    }
                                                } else if (row.linkedPoItem != null) {
                                                    val pending = OcrReconciliationHelper.calculatePendingScaled(
                                                        row.orderedQtyScaled, row.alreadyReceivedScaled, 0L, row.keepPending
                                                    )
                                                    if (!row.keepPending) {
                                                        appState.dao.updatePurchaseOrderItem(
                                                            row.linkedPoItem.copy(isCancelledRemaining = true)
                                                        )
                                                    }
                                                    reconciliationRows.add(
                                                        PoLineReconciliation(
                                                            orderedQtyScaled = row.orderedQtyScaled,
                                                            receivedQtyScaled = row.alreadyReceivedScaled,
                                                            pendingQtyScaled = pending,
                                                            keepPending = row.keepPending,
                                                            isExtra = false
                                                        )
                                                    )
                                                }
                                            }
                                            val newStatus = OcrReconciliationHelper.computeReconciledPoStatus(reconciliationRows)
                                            appState.dao.updatePurchaseOrder(
                                                activeTargetPo.copy(
                                                    status = newStatus,
                                                    invoiceNumber = invoiceNumber.trim().ifBlank { activeTargetPo.invoiceNumber },
                                                    receivedDate = System.currentTimeMillis()
                                                )
                                            )
                                            "Reconciled ${activeTargetPo.poNumber} → ${newStatus.name} ($importedCount item(s) stocked in)"
                                        } else {
                                            val included = lines.filter { it.review.include && it.review.rawName.isNotBlank() }
                                            require(included.isNotEmpty()) { "Select at least one line item." }
                                            val poNo = "OCR-${System.currentTimeMillis() % 1_000_000L}"
                                            var grandTotal = 0L
                                            val poItems = mutableListOf<PurchaseOrderItemEntity>()

                                            for (row in included) {
                                                val line = row.review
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
                        Text(if (linkedPo != null) "Confirm & Reconcile" else "Confirm & Stock In")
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
                    "Scan a supplier bill photo or PDF page to extract items, match them against an open Purchase Order, reconcile short deliveries, and auto-stock in.",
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
                    Surface(shape = RoundedCornerShape(12.dp), color = SemanticWarningContainer) {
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

                // Link to open PO selector
                if (pendingPos.isNotEmpty()) {
                    val poLabels = listOf("None (Standalone Bill Import)") + pendingPos.map {
                        "${it.poNumber} • ${it.supplierName.ifBlank { "Supplier" }} (${it.status.name})"
                    }
                    val selectedPoLabel = linkedPo?.let { po ->
                        "${po.poNumber} • ${po.supplierName.ifBlank { "Supplier" }} (${po.status.name})"
                    } ?: "None (Standalone Bill Import)"

                    AppDropdownField(
                        label = "Link to Pending PO (Reconcile)",
                        selectedText = selectedPoLabel,
                        options = poLabels,
                        onOptionSelected = { picked ->
                            val found = pendingPos.firstOrNull { picked.startsWith(it.poNumber) }
                            scope.launch { applyPoLink(found) }
                        }
                    )
                }

                OutlinedTextField(
                    value = supplierName,
                    onValueChange = {
                        supplierName = it
                        duplicatePo = BillOcrParser.findDuplicateInvoice(invoiceNumber, it, existingPos)
                    },
                    label = { Text("Supplier Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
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
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = invoiceDate,
                        onValueChange = { invoiceDate = it },
                        label = { Text("Date") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        modifier = Modifier.weight(1f)
                    )
                }

                // One-tap WhatsApp follow-up reminder for pending shortfalls
                if (linkedPo != null && pendingItemsForFollowUp.isNotEmpty()) {
                    val targetPhone = parties.firstOrNull {
                        it.id == linkedPo?.supplierPartyId ||
                            it.name.equals(supplierName.trim(), ignoreCase = true)
                    }?.let { it.whatsappNumber.ifBlank { it.phone } }.orEmpty()

                    OutlinedButton(
                        onClick = {
                            val msg = buildString {
                                appendLine("Hello ${supplierName.ifBlank { "Supplier" }},")
                                appendLine("Regarding ${linkedPo?.poNumber} (Invoice: ${invoiceNumber.ifBlank { "Pending" }}), the following items are still pending delivery:")
                                pendingItemsForFollowUp.forEach { (name, qty, unit) ->
                                    appendLine("• $name — Pending: ${Precision.formatQtyWithUnit(qty, unit)}")
                                }
                                append("Please confirm expected dispatch. Thank you!")
                            }
                            val encoded = URLEncoder.encode(msg, "UTF-8")
                            val digits = targetPhone.filter { it.isDigit() }
                            val uri = if (digits.isNotBlank()) {
                                Uri.parse("https://wa.me/$digits?text=$encoded")
                            } else {
                                Uri.parse("https://wa.me/?text=$encoded")
                            }
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }.onFailure {
                                appState.showMessage("Could not open WhatsApp.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp), tint = SemanticPositive)
                        Spacer(Modifier.width(6.dp))
                        Text("WhatsApp Follow-Up (${pendingItemsForFollowUp.size} pending)", color = SemanticPositive)
                    }
                }

                lines.forEachIndexed { idx, row ->
                    val line = row.review
                    val isNew = line.matchedItemId == null
                    val recNow = Precision.parseQtyToScaled(line.qtyText) ?: 0L
                    val pendingScaled = if (row.linkedPoItem != null) {
                        OcrReconciliationHelper.calculatePendingScaled(
                            row.orderedQtyScaled, row.alreadyReceivedScaled, recNow, row.keepPending
                        )
                    } else 0L
                    val hasShortfall = row.linkedPoItem != null &&
                        (row.orderedQtyScaled - row.alreadyReceivedScaled - recNow) > 0L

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
                                        onCheckedChange = { checked ->
                                            lines[idx] = row.copy(review = line.copy(include = checked))
                                        }
                                    )
                                    Text(line.rawName, fontWeight = FontWeight.SemiBold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (row.isExtra) {
                                        StatusBadge("EXTRA", SemanticInfoContainer, SemanticInfo)
                                    }
                                    StatusBadge(
                                        label = if (isNew) "NEW" else "Matched",
                                        containerColor = if (isNew) SemanticWarningContainer else SemanticPositiveContainer,
                                        contentColor = if (isNew) SemanticWarning else SemanticPositive
                                    )
                                }
                            }

                            // 3-Column Ordered / Received-Billed / Pending grid when linked to PO
                            if (row.linkedPoItem != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Ordered", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            Precision.formatQtyWithUnit(row.orderedQtyScaled, line.unit),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    OutlinedTextField(
                                        value = line.qtyText,
                                        onValueChange = { lines[idx] = row.copy(review = line.copy(qtyText = it)) },
                                        label = { Text("Rec'd") },
                                        placeholder = { Text("0") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                        singleLine = true,
                                        modifier = Modifier.weight(1.2f)
                                    )
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        Text("Pending", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            Precision.formatQtyWithUnit(pendingScaled, line.unit),
                                            fontWeight = FontWeight.Bold,
                                            color = if (pendingScaled > 0L) SemanticDanger else SemanticPositive
                                        )
                                    }
                                }

                                if (hasShortfall) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = row.keepPending,
                                            onClick = { lines[idx] = row.copy(keepPending = true) },
                                            label = { Text("Keep Pending") }
                                        )
                                        FilterChip(
                                            selected = !row.keepPending,
                                            onClick = { lines[idx] = row.copy(keepPending = false) },
                                            label = { Text("Cancel Remaining") }
                                        )
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = line.qtyText,
                                        onValueChange = { lines[idx] = row.copy(review = line.copy(qtyText = it)) },
                                        label = { Text("Qty (${line.unit})") },
                                        placeholder = { Text("0") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = line.unitCostText,
                                        onValueChange = { lines[idx] = row.copy(review = line.copy(unitCostText = it)) },
                                        label = { Text("Unit Cost (₹)") },
                                        placeholder = { Text("0") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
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
                                    lines[idx] = row.copy(review = line.copy(matchedItemId = found?.id))
                                }
                            )
                            if (isNew) {
                                AppDropdownField(
                                    label = "Category (for new item)",
                                    selectedText = line.categoryIfNew,
                                    options = config.customCategories.ifEmpty { listOf("General") },
                                    onOptionSelected = { cat -> lines[idx] = row.copy(review = line.copy(categoryIfNew = cat)) },
                                    addActionLabel = "+ Add Category",
                                    onAddNew = { showAddCategoryForIndex = idx }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (row.linkedPoItem != null) {
                                    OutlinedTextField(
                                        value = line.unitCostText,
                                        onValueChange = { lines[idx] = row.copy(review = line.copy(unitCostText = it)) },
                                        label = { Text("Unit Cost (₹)") },
                                        placeholder = { Text("0") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = line.batchCode,
                                    onValueChange = { lines[idx] = row.copy(review = line.copy(batchCode = it)) },
                                    label = { Text("Batch") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = line.expiryDateText,
                                    onValueChange = { lines[idx] = row.copy(review = line.copy(expiryDateText = it)) },
                                    label = { Text("Expiry (YYYY-MM-DD)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    showAddCategoryForIndex?.let { idx ->
        ProtectedInlineAddDialog(
            title = "New Category",
            label = "Category Name",
            onSave = { name ->
                appState.addMainCategory(name)
                if (idx in lines.indices) {
                    val row = lines[idx]
                    lines[idx] = row.copy(review = row.review.copy(categoryIfNew = name))
                }
            },
            onDismiss = { showAddCategoryForIndex = null }
        )
    }
}
