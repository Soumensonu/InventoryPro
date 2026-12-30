package com.soumen.inventorypro.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.export.ReportExportEngine
import com.soumen.inventorypro.core.export.ReportPreviewData
import com.soumen.inventorypro.core.export.ReportType
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReportsScreen(
    appState: AppStateViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val exportEngine = remember(context, appState.dao) {
        ReportExportEngine(context, appState.dao)
    }
    var previewData by remember { mutableStateOf<ReportPreviewData?>(null) }
    var busyReport by remember { mutableStateOf<ReportType?>(null) }

    val mode = activeStore?.mode ?: WorkspaceMode.COMMERCIAL
    val storeId = activeStore?.id ?: 1L

    val availableReports = remember(mode) {
        listOf(
            ReportType.INVENTORY_VALUATION to Icons.Default.Inventory2,
            ReportType.ORDERS_SUPPLIERS to Icons.Default.ShoppingCart,
            ReportType.OUTBOUND_RECEIPTS to Icons.Default.PointOfSale,
            ReportType.TAX_GST to Icons.Default.ReceiptLong,
            ReportType.USAGE_PURPOSE to Icons.Default.Analytics,
            ReportType.AUDIT_VARIANCE to Icons.Default.FactCheck,
            ReportType.MASTER_SUMMARY to Icons.Default.Summarize
        ).filter { (type, _) ->
            !(mode == WorkspaceMode.CONSUMPTION && type == ReportType.TAX_GST)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(availableReports, key = { it.first.name }) { (type, icon) ->
            ReportCard(
                type = type,
                icon = icon,
                isBusy = busyReport == type,
                onPreview = {
                    scope.launch {
                        busyReport = type
                        runCatching {
                            withContext(Dispatchers.IO) {
                                exportEngine.buildPreview(storeId, mode, type, config.pdfColumns)
                            }
                        }.onSuccess { previewData = it }
                            .onFailure { appState.showMessage(it.message ?: "Preview failed") }
                        busyReport = null
                    }
                },
                onExportPdf = {
                    scope.launch {
                        busyReport = type
                        runCatching {
                            withContext(Dispatchers.IO) {
                                exportEngine.exportPdf(storeId, mode, type, config.companyProfile, config.pdfColumns)
                            }
                        }.onSuccess { file ->
                            exportEngine.shareFile(file, "application/pdf", "Share ${type.title} PDF")
                        }.onFailure { appState.showMessage(it.message ?: "PDF export failed") }
                        busyReport = null
                    }
                },
                onExportXlsx = {
                    scope.launch {
                        busyReport = type
                        runCatching {
                            withContext(Dispatchers.IO) {
                                exportEngine.exportXlsx(storeId, mode, type, config.pdfColumns)
                            }
                        }.onSuccess { file ->
                            exportEngine.shareFile(
                                file,
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "Share ${type.title} Excel"
                            )
                        }.onFailure { appState.showMessage(it.message ?: "XLSX export failed") }
                        busyReport = null
                    }
                }
            )
        }
    }

    previewData?.let { preview ->
        ProtectedModalDialog(
            title = preview.type.title,
            subtitle = "${preview.rows.size} row(s)",
            onDismiss = { previewData = null },
            maxHeight = 720.dp,
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { previewData = null }) { Text("Close") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val t = preview.type
                        previewData = null
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    exportEngine.exportPdf(storeId, mode, t, config.companyProfile, config.pdfColumns)
                                }
                            }.onSuccess { file ->
                                exportEngine.shareFile(file, "application/pdf", "Share ${t.title} PDF")
                            }
                        }
                    }) { Text("Export PDF") }
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (preview.summaryPairs.isNotEmpty()) {
                    preview.summaryPairs.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (k, v) ->
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                        Text(v, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                if (preview.rows.isEmpty()) {
                    Text("No records available for this report yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    // Header strip
                    Row(modifier = Modifier.fillMaxWidth()) {
                        preview.columns.forEach { col ->
                            Text(
                                text = col,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    HorizontalDivider()
                    preview.rows.take(40).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            row.forEach { cell ->
                                Text(
                                    text = cell,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    if (preview.rows.size > 40) {
                        Text(
                            "Showing first 40 of ${preview.rows.size} rows. Export PDF/XLSX for the full report.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportCard(
    type: ReportType,
    icon: ImageVector,
    isBusy: Boolean,
    onPreview: () -> Unit,
    onExportPdf: () -> Unit,
    onExportXlsx: () -> Unit
) {
    GlassCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = type.title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(type.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(type.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPreview,
                enabled = !isBusy,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Preview", maxLines = 1)
            }
            Button(
                onClick = onExportPdf,
                enabled = !isBusy,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("PDF", maxLines = 1)
            }
            if (type != ReportType.MASTER_SUMMARY) {
                OutlinedButton(
                    onClick = onExportXlsx,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("XLSX", maxLines = 1)
                }
            }
        }
    }
}
