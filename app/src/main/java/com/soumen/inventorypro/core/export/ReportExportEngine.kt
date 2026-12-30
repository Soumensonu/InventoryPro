package com.soumen.inventorypro.core.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.preferences.CompanyProfile
import com.soumen.inventorypro.core.preferences.PdfColumnSettings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportType(val title: String, val subtitle: String, val fileSlug: String) {
    INVENTORY_VALUATION(
        "Inventory Stock & Valuation",
        "Current quantities, average cost, and total valuation",
        "inventory_valuation"
    ),
    ORDERS_SUPPLIERS(
        "Orders & Supplier Report",
        "Purchase order status, totals, and supplier breakdown",
        "orders_suppliers"
    ),
    OUTBOUND_RECEIPTS(
        "Outbound / Sales / Consumption",
        "All outbound transactions with tax and COGS summary",
        "outbound_transactions"
    ),
    TAX_GST(
        "Tax & GST Breakdown",
        "5%, 12%, 18%, and 28% GST slab report",
        "gst_tax_report"
    ),
    USAGE_PURPOSE(
        "Usage & Purpose Performance",
        "Grouped by Guest Meal, Staff Meal, Wastage, Sales, etc.",
        "usage_purpose_report"
    ),
    AUDIT_VARIANCE(
        "Closing Audit Variance",
        "All stock audit adjustment entries and variance values",
        "audit_variance_report"
    ),
    MASTER_SUMMARY(
        "Master Summary Report",
        "Complete executive snapshot of stock, orders, sales, and usage",
        "master_summary"
    )
}

data class ReportPreviewData(
    val type: ReportType,
    val summaryPairs: List<Pair<String, String>>,
    val columns: List<String>,
    val rows: List<List<String>>
)

class ReportExportEngine(
    private val context: Context,
    private val dao: InventoryDao
) {
    private val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val stampFmt = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())

    private fun exportDir(): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun buildPreview(
        storeId: Long,
        mode: WorkspaceMode,
        type: ReportType,
        pdfColumns: PdfColumnSettings
    ): ReportPreviewData {
        val pdfReq = buildPdfRequest(storeId, mode, type, CompanyProfile(), pdfColumns)
        val firstTable = pdfReq.sections.firstOrNull { it.columns.isNotEmpty() }
        val allSummary = pdfReq.sections.flatMap { it.summaryPairs }
        return ReportPreviewData(
            type = type,
            summaryPairs = allSummary,
            columns = firstTable?.columns?.map { it.title }.orEmpty(),
            rows = firstTable?.rows.orEmpty()
        )
    }

    suspend fun exportPdf(
        storeId: Long,
        mode: WorkspaceMode,
        type: ReportType,
        company: CompanyProfile,
        pdfColumns: PdfColumnSettings
    ): File {
        val req = buildPdfRequest(storeId, mode, type, company, pdfColumns)
        val file = File(exportDir(), "${type.fileSlug}_${stampFmt.format(Date())}.pdf")
        return PdfReportWriter.writeToFile(file, req)
    }

    suspend fun exportXlsx(
        storeId: Long,
        mode: WorkspaceMode,
        type: ReportType,
        pdfColumns: PdfColumnSettings
    ): File {
        val sheets = buildXlsxSheets(storeId, mode, type, pdfColumns)
        val file = File(exportDir(), "${type.fileSlug}_${stampFmt.format(Date())}.xlsx")
        return XlsxWriter.writeToFile(file, sheets)
    }

    suspend fun exportSinglePurchaseOrderPdf(
        po: PurchaseOrderEntity,
        company: CompanyProfile
    ): File {
        val items = dao.getPurchaseOrderItems(po.id)
        val rows = items.mapIndexed { idx, item ->
            listOf(
                "${idx + 1}",
                item.itemName,
                Precision.formatQtyWithUnit(item.orderedQtyScaled, item.unitName),
                item.unitCostPaise.formatRupees(),
                Precision.formatPercent(item.gstPercentScaled),
                item.lineTotalPaise.formatRupees()
            )
        }
        val req = PdfReportRequest(
            title = "Purchase Order ${po.poNumber}",
            subtitle = "Date: ${dateFmt.format(Date(po.orderDate))}  •  Status: ${po.status.name}",
            company = company,
            sections = listOf(
                PdfReportSection(
                    summaryPairs = listOf(
                        "Supplier" to po.supplierName.ifBlank { "Unspecified" },
                        "Invoice #" to po.invoiceNumber.ifBlank { "Pending" },
                        "Grand Total" to po.grandTotalPaise.formatRupees()
                    ),
                    columns = listOf(
                        PdfTableColumn("#", 0.5f),
                        PdfTableColumn("Item", 2.5f),
                        PdfTableColumn("Qty", 1.1f, alignRight = true),
                        PdfTableColumn("Unit Cost", 1.2f, alignRight = true),
                        PdfTableColumn("GST", 0.8f, alignRight = true),
                        PdfTableColumn("Total", 1.3f, alignRight = true)
                    ),
                    rows = rows
                )
            )
        )
        val file = File(exportDir(), "${po.poNumber}_${stampFmt.format(Date())}.pdf")
        return PdfReportWriter.writeToFile(file, req)
    }

    suspend fun exportSingleOutboundReceiptPdf(
        tx: OutboundTransactionEntity,
        mode: WorkspaceMode,
        company: CompanyProfile
    ): File {
        val lines = dao.getOutboundLineItems(tx.id)
        val columns = if (mode == WorkspaceMode.COMMERCIAL) {
            listOf(
                PdfTableColumn("#", 0.5f),
                PdfTableColumn("Item", 2.5f),
                PdfTableColumn("Qty", 1.1f, alignRight = true),
                PdfTableColumn("Rate", 1.1f, alignRight = true),
                PdfTableColumn("GST", 0.8f, alignRight = true),
                PdfTableColumn("Amount", 1.3f, alignRight = true)
            )
        } else {
            listOf(
                PdfTableColumn("#", 0.5f),
                PdfTableColumn("Item", 3.5f),
                PdfTableColumn("Qty Issued", 1.5f, alignRight = true),
                PdfTableColumn("Unit", 1.0f)
            )
        }
        val rows = lines.mapIndexed { idx, line ->
            if (mode == WorkspaceMode.COMMERCIAL) {
                listOf(
                    "${idx + 1}",
                    line.itemName,
                    Precision.formatQtyWithUnit(line.qtyScaled, line.unitName),
                    line.unitPricePaise.formatRupees(),
                    Precision.formatPercent(line.gstPercentScaled),
                    line.lineTotalPaise.formatRupees()
                )
            } else {
                listOf(
                    "${idx + 1}",
                    line.itemName,
                    Precision.formatQty(line.qtyScaled),
                    line.unitName
                )
            }
        }
        val summary = if (mode == WorkspaceMode.COMMERCIAL) {
            listOf(
                "Party" to tx.purposeTag.ifBlank { "Walk-in" },
                "Payment" to tx.paymentMode.name.replace('_', ' '),
                "Subtotal" to tx.subtotalPaise.formatRupees(),
                "Discount" to tx.discountPaise.formatRupees(),
                "GST" to tx.taxPaise.formatRupees(),
                "Grand Total" to tx.grandTotalPaise.formatRupees()
            )
        } else {
            listOf(
                "Purpose" to tx.purposeTag.ifBlank { "Daily Use" },
                "Date" to dateFmt.format(Date(tx.timestamp)),
                "Lines" to "${lines.size}"
            )
        }
        val req = PdfReportRequest(
            title = if (mode == WorkspaceMode.COMMERCIAL) "Tax Invoice ${tx.refNumber}" else "Issue Slip ${tx.refNumber}",
            subtitle = "Date: ${dateFmt.format(Date(tx.timestamp))}${if (tx.isReversed) "  •  REVERSED" else ""}",
            company = company,
            sections = listOf(
                PdfReportSection(summaryPairs = summary, columns = columns, rows = rows)
            )
        )
        val file = File(exportDir(), "${tx.refNumber}_${stampFmt.format(Date())}.pdf")
        return PdfReportWriter.writeToFile(file, req)
    }

    fun shareFile(file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private suspend fun buildPdfRequest(
        storeId: Long,
        mode: WorkspaceMode,
        type: ReportType,
        company: CompanyProfile,
        pdfCols: PdfColumnSettings
    ): PdfReportRequest {
        val sections = when (type) {
            ReportType.INVENTORY_VALUATION -> listOf(buildInventorySection(storeId, mode, pdfCols))
            ReportType.ORDERS_SUPPLIERS -> listOf(buildOrdersSection(storeId))
            ReportType.OUTBOUND_RECEIPTS -> listOf(buildOutboundSection(storeId, mode))
            ReportType.TAX_GST -> listOf(buildGstSection(storeId))
            ReportType.USAGE_PURPOSE -> listOf(buildUsagePurposeSection(storeId))
            ReportType.AUDIT_VARIANCE -> listOf(buildAuditVarianceSection(storeId))
            ReportType.MASTER_SUMMARY -> buildList {
                add(buildInventorySection(storeId, mode, pdfCols))
                add(buildOrdersSection(storeId))
                add(buildOutboundSection(storeId, mode))
                if (mode == WorkspaceMode.COMMERCIAL) add(buildGstSection(storeId))
                add(buildUsagePurposeSection(storeId))
                add(buildAuditVarianceSection(storeId))
            }
        }
        return PdfReportRequest(
            title = type.title,
            subtitle = type.subtitle,
            company = company,
            sections = sections
        )
    }

    private suspend fun buildInventorySection(
        storeId: Long,
        mode: WorkspaceMode,
        pdfCols: PdfColumnSettings
    ): PdfReportSection {
        val items = dao.getAllItemsForStore(storeId)
        val totalValuation = items.sumOf {
            Precision.lineTotalPaise(it.cachedQtyScaled.coerceAtLeast(0L), it.avgCostPaise.coerceAtLeast(0L))
        }
        val lowCount = items.count { it.cachedQtyScaled <= it.minQtyScaled }

        val columns = buildList {
            add(PdfTableColumn("Item", 2.2f))
            if (pdfCols.showSku) add(PdfTableColumn("SKU", 1.1f))
            if (pdfCols.showQty) add(PdfTableColumn("Qty", 0.9f, alignRight = true))
            if (pdfCols.showUnit) add(PdfTableColumn("Unit", 0.6f))
            if (pdfCols.showCost) add(PdfTableColumn("Avg Cost", 1.0f, alignRight = true))
            if (pdfCols.showPrice && mode == WorkspaceMode.COMMERCIAL) add(PdfTableColumn("MRP", 1.0f, alignRight = true))
            if (pdfCols.showTax && mode == WorkspaceMode.COMMERCIAL) add(PdfTableColumn("GST", 0.7f, alignRight = true))
            if (pdfCols.showTotal) add(PdfTableColumn("Value", 1.1f, alignRight = true))
        }
        val rows = items.map { item ->
            val valuation = Precision.lineTotalPaise(item.cachedQtyScaled.coerceAtLeast(0L), item.avgCostPaise.coerceAtLeast(0L))
            buildList {
                add(item.name)
                if (pdfCols.showSku) add(item.sku.ifBlank { "-" })
                if (pdfCols.showQty) add(Precision.formatQty(item.cachedQtyScaled))
                if (pdfCols.showUnit) add(item.baseUnit)
                if (pdfCols.showCost) add(item.avgCostPaise.formatRupees())
                if (pdfCols.showPrice && mode == WorkspaceMode.COMMERCIAL) add(item.retailPricePaise.formatRupees())
                if (pdfCols.showTax && mode == WorkspaceMode.COMMERCIAL) add(Precision.formatPercent(item.gstPercentScaled))
                if (pdfCols.showTotal) add(valuation.formatRupees())
            }
        }
        return PdfReportSection(
            heading = "Inventory Valuation",
            summaryPairs = listOf(
                "Total SKUs" to "${items.size}",
                "Low Stock" to "$lowCount",
                "Stock Value" to totalValuation.formatRupees()
            ),
            columns = columns,
            rows = rows
        )
    }

    private suspend fun buildOrdersSection(storeId: Long): PdfReportSection {
        val orders = dao.getAllPurchaseOrdersForStore(storeId)
        val totalValue = orders.sumOf { it.grandTotalPaise }
        return PdfReportSection(
            heading = "Orders & Suppliers",
            summaryPairs = listOf(
                "Total POs" to "${orders.size}",
                "Pending" to "${orders.count { it.status.name == "PENDING" || it.status.name == "PARTIAL" }}",
                "PO Value" to totalValue.formatRupees()
            ),
            columns = listOf(
                PdfTableColumn("PO #", 1.0f),
                PdfTableColumn("Supplier", 1.8f),
                PdfTableColumn("Date", 1.1f),
                PdfTableColumn("Status", 1.0f),
                PdfTableColumn("Total", 1.2f, alignRight = true)
            ),
            rows = orders.map { po ->
                listOf(
                    po.poNumber,
                    po.supplierName.ifBlank { "-" },
                    dateFmt.format(Date(po.orderDate)),
                    po.status.name,
                    po.grandTotalPaise.formatRupees()
                )
            }
        )
    }

    private suspend fun buildOutboundSection(storeId: Long, mode: WorkspaceMode): PdfReportSection {
        val txs = dao.getAllOutboundTransactionsForStore(storeId)
        val active = txs.filterNot { it.isReversed }
        val totalSales = active.sumOf { it.grandTotalPaise }
        val totalCost = active.sumOf { it.totalCostPaise }

        val columns = if (mode == WorkspaceMode.COMMERCIAL) {
            listOf(
                PdfTableColumn("Ref #", 1.0f),
                PdfTableColumn("Party", 1.6f),
                PdfTableColumn("Mode", 1.0f),
                PdfTableColumn("GST", 0.9f, alignRight = true),
                PdfTableColumn("Total", 1.1f, alignRight = true),
                PdfTableColumn("Status", 0.9f)
            )
        } else {
            listOf(
                PdfTableColumn("Ref #", 1.1f),
                PdfTableColumn("Purpose", 2.2f),
                PdfTableColumn("Date", 1.2f),
                PdfTableColumn("Status", 1.0f)
            )
        }
        val rows = txs.map { tx ->
            if (mode == WorkspaceMode.COMMERCIAL) {
                listOf(
                    tx.refNumber,
                    tx.purposeTag.ifBlank { "Walk-in" },
                    tx.paymentMode.name.replace('_', ' '),
                    tx.taxPaise.formatRupees(),
                    tx.grandTotalPaise.formatRupees(),
                    if (tx.isReversed) "REVERSED" else "OK"
                )
            } else {
                listOf(
                    tx.refNumber,
                    tx.purposeTag.ifBlank { "Daily Use" },
                    dateFmt.format(Date(tx.timestamp)),
                    if (tx.isReversed) "REVERSED" else "OK"
                )
            }
        }
        val summary = if (mode == WorkspaceMode.COMMERCIAL) {
            listOf(
                "Transactions" to "${active.size}",
                "Sales Total" to totalSales.formatRupees(),
                "Est. Profit" to (totalSales - totalCost).formatRupees()
            )
        } else {
            listOf(
                "Total Issues" to "${active.size}",
                "Reversed" to "${txs.count { it.isReversed }}"
            )
        }
        return PdfReportSection(
            heading = if (mode == WorkspaceMode.COMMERCIAL) "Sales / Outbound Summary" else "Internal Issue Summary",
            summaryPairs = summary,
            columns = columns,
            rows = rows
        )
    }

    private suspend fun buildGstSection(storeId: Long): PdfReportSection {
        val txs = dao.getAllOutboundTransactionsForStore(storeId).filterNot { it.isReversed }.map { it.id }.toSet()
        val lines = dao.getAllOutboundLineItemsForStore(storeId).filter { it.transactionId in txs }
        val slabs = listOf(0L, 500L, 1200L, 1800L, 2800L)
        val rows = slabs.map { slab ->
            val matched = lines.filter { it.gstPercentScaled == slab }
            val taxable = matched.sumOf { it.lineSubtotalPaise }
            val tax = matched.sumOf { it.lineTaxPaise }
            listOf(
                Precision.formatPercent(slab),
                "${matched.size}",
                taxable.formatRupees(),
                tax.formatRupees(),
                (taxable + tax).formatRupees()
            )
        }
        val totalTax = lines.sumOf { it.lineTaxPaise }
        return PdfReportSection(
            heading = "GST Slab Breakdown",
            summaryPairs = listOf(
                "Taxable Sales" to lines.sumOf { it.lineSubtotalPaise }.formatRupees(),
                "Total GST" to totalTax.formatRupees(),
                "Line Items" to "${lines.size}"
            ),
            columns = listOf(
                PdfTableColumn("GST Slab", 1.0f),
                PdfTableColumn("Lines", 0.8f, alignRight = true),
                PdfTableColumn("Taxable", 1.3f, alignRight = true),
                PdfTableColumn("GST Amt", 1.2f, alignRight = true),
                PdfTableColumn("Gross", 1.3f, alignRight = true)
            ),
            rows = rows
        )
    }

    private suspend fun buildUsagePurposeSection(storeId: Long): PdfReportSection {
        val ledger = dao.getAllLedgerForStore(storeId).filter {
            it.type in listOf(
                LedgerType.SALE_OUT,
                LedgerType.CONSUMPTION_OUT,
                LedgerType.WASTAGE_OUT,
                LedgerType.PRODUCTION_CONSUME
            )
        }
        val grouped = ledger.groupBy { it.purposeOrParty.ifBlank { it.type.name.replace('_', ' ') } }
        val rows = grouped.entries.sortedByDescending { e -> e.value.sumOf { it.creditQtyScaled } }.map { (label, list) ->
            val qty = list.sumOf { it.creditQtyScaled }
            val cost = list.sumOf { Precision.lineTotalPaise(it.creditQtyScaled, it.unitCostPaise) }
            listOf(label, "${list.size}", Precision.formatQty(qty), cost.formatRupees())
        }
        return PdfReportSection(
            heading = "Usage & Purpose Performance",
            summaryPairs = listOf(
                "Categories" to "${grouped.size}",
                "Movements" to "${ledger.size}",
                "Total Cost" to ledger.sumOf { Precision.lineTotalPaise(it.creditQtyScaled, it.unitCostPaise) }.formatRupees()
            ),
            columns = listOf(
                PdfTableColumn("Purpose / Party", 2.2f),
                PdfTableColumn("Entries", 0.9f, alignRight = true),
                PdfTableColumn("Total Qty", 1.1f, alignRight = true),
                PdfTableColumn("Cost Value", 1.3f, alignRight = true)
            ),
            rows = rows
        )
    }

    private suspend fun buildAuditVarianceSection(storeId: Long): PdfReportSection {
        val items = dao.getAllItemsForStore(storeId).associateBy { it.id }
        val ledger = dao.getAllLedgerForStore(storeId).filter { it.type == LedgerType.AUDIT_ADJUSTMENT }
        val rows = ledger.map { entry ->
            val item = items[entry.itemId]
            val delta = entry.debitQtyScaled - entry.creditQtyScaled
            val valuePaise = Precision.lineTotalPaise(delta, entry.unitCostPaise)
            listOf(
                dateFmt.format(Date(entry.timestamp)),
                item?.name ?: "Item #${entry.itemId}",
                (if (delta >= 0L) "+" else "") + Precision.formatQty(delta),
                valuePaise.formatRupees(),
                entry.note.ifBlank { "-" }
            )
        }
        return PdfReportSection(
            heading = "Closing Audit Variances",
            summaryPairs = listOf(
                "Adjustments" to "${ledger.size}",
                "Net Qty" to Precision.formatQty(ledger.sumOf { it.debitQtyScaled - it.creditQtyScaled })
            ),
            columns = listOf(
                PdfTableColumn("Date", 1.0f),
                PdfTableColumn("Item", 1.8f),
                PdfTableColumn("Delta", 0.9f, alignRight = true),
                PdfTableColumn("Value", 1.1f, alignRight = true),
                PdfTableColumn("Note", 1.4f)
            ),
            rows = rows
        )
    }

    private suspend fun buildXlsxSheets(
        storeId: Long,
        mode: WorkspaceMode,
        type: ReportType,
        pdfCols: PdfColumnSettings
    ): List<XlsxSheet> {
        val pdfReq = buildPdfRequest(storeId, mode, type, CompanyProfile(), pdfCols)
        return pdfReq.sections.filter { it.columns.isNotEmpty() }.mapIndexed { idx, section ->
            XlsxSheet(
                name = section.heading ?: "${type.fileSlug}_${idx + 1}",
                headers = section.columns.map { it.title },
                rows = section.rows.map { row ->
                    row.mapIndexed { colIdx, raw ->
                        val isNumeric = section.columns.getOrNull(colIdx)?.alignRight == true
                        val parsed = if (isNumeric) {
                            raw.replace("₹", "").replace(",", "").replace("+", "").trim().toDoubleOrNull()
                        } else null
                        if (parsed != null) XlsxCell.Number(parsed) else XlsxCell.Text(raw)
                    }
                }
            )
        }
    }
}
