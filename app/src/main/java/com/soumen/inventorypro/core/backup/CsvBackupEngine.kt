package com.soumen.inventorypro.core.backup

import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.StockInRequest
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.Precision

data class CsvImportSummary(
    val insertedCount: Int,
    val updatedCount: Int,
    val addedCategories: List<String>,
    val addedUnits: List<String>
)

/**
 * Bulk CSV export/import for inventory items.
 * Matches existing rows by ID, SKU, or Name (case-insensitive) and auto-registers missing categories/units.
 */
object CsvBackupEngine {

    private const val HEADER = "id,name,sku,barcode,category,baseUnit,qty,minQty,avgCost,retailPrice,wholesalePrice,gstPercent,description"

    suspend fun exportItemsCsv(dao: InventoryDao, storeId: Long): String {
        val items = dao.getAllItemsForStore(storeId)
        return buildString {
            appendLine(HEADER)
            items.forEach { item ->
                appendLine(
                    listOf(
                        item.id.toString(),
                        escapeCsv(item.name),
                        escapeCsv(item.sku),
                        escapeCsv(item.barcode),
                        escapeCsv(item.category),
                        escapeCsv(item.baseUnit),
                        Precision.formatQty(item.cachedQtyScaled),
                        Precision.formatQty(item.minQtyScaled),
                        Precision.paiseToBigDecimal(item.avgCostPaise).toPlainString(),
                        Precision.paiseToBigDecimal(item.retailPricePaise).toPlainString(),
                        Precision.paiseToBigDecimal(item.wholesalePricePaise).toPlainString(),
                        Precision.paiseToBigDecimal(item.gstPercentScaled).toPlainString(),
                        escapeCsv(item.description)
                    ).joinToString(",")
                )
            }
        }
    }

    suspend fun importItemsCsv(
        database: AppDatabase,
        storeId: Long,
        csvText: String,
        existingCategories: List<String>,
        existingUnits: List<String>,
        onNewCategory: (String) -> Unit,
        onNewUnit: (String) -> Unit
    ): CsvImportSummary = database.withTransaction {
        val dao = database.inventoryDao()
        val ledger = LedgerEngine(database, dao)
        val lines = csvText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size <= 1) return@withTransaction CsvImportSummary(0, 0, emptyList(), emptyList())

        val headerCols = parseCsvLine(lines.first()).map { it.trim().lowercase() }
        fun col(row: List<String>, name: String, fallbackIdx: Int): String {
            val idx = headerCols.indexOf(name.lowercase()).takeIf { it >= 0 } ?: fallbackIdx
            return row.getOrNull(idx)?.trim().orEmpty()
        }

        val currentItems = dao.getAllItemsForStore(storeId).toMutableList()
        val addedCats = mutableListOf<String>()
        val addedUnits = mutableListOf<String>()
        var inserted = 0
        var updated = 0

        for (rawLine in lines.drop(1)) {
            val row = parseCsvLine(rawLine)
            val name = col(row, "name", 1)
            if (name.isEmpty()) continue

            val id = col(row, "id", 0).toLongOrNull()
            val sku = col(row, "sku", 2)
            val barcode = col(row, "barcode", 3)
            val category = col(row, "category", 4).ifBlank { "General" }
            val unit = col(row, "baseUnit", 5).ifBlank { "pcs" }
            val qtyScaled = Precision.parseQtyToScaled(col(row, "qty", 6)) ?: 0L
            val minQtyScaled = Precision.parseQtyToScaled(col(row, "minQty", 7)) ?: 0L
            val avgCostPaise = Precision.parseRupeesToPaise(col(row, "avgCost", 8)) ?: 0L
            val retailPaise = Precision.parseRupeesToPaise(col(row, "retailPrice", 9)) ?: 0L
            val wholesalePaise = Precision.parseRupeesToPaise(col(row, "wholesalePrice", 10)) ?: 0L
            val gstScaled = Precision.parseRupeesToPaise(col(row, "gstPercent", 11)) ?: 0L
            val desc = col(row, "description", 12)

            if (existingCategories.none { it.equals(category, true) } && addedCats.none { it.equals(category, true) }) {
                addedCats.add(category)
                onNewCategory(category)
            }
            if (existingUnits.none { it.equals(unit, true) } && addedUnits.none { it.equals(unit, true) }) {
                addedUnits.add(unit)
                onNewUnit(unit)
            }

            val existing = currentItems.firstOrNull { id != null && id > 0L && it.id == id }
                ?: currentItems.firstOrNull { sku.isNotBlank() && it.sku.equals(sku, true) }
                ?: currentItems.firstOrNull { it.name.equals(name, true) }

            if (existing != null) {
                dao.updateItem(
                    existing.copy(
                        name = name,
                        sku = sku.ifBlank { existing.sku },
                        barcode = barcode.ifBlank { existing.barcode },
                        category = category,
                        baseUnit = unit,
                        minQtyScaled = minQtyScaled,
                        avgCostPaise = if (avgCostPaise > 0L) avgCostPaise else existing.avgCostPaise,
                        retailPricePaise = if (retailPaise > 0L) retailPaise else existing.retailPricePaise,
                        wholesalePricePaise = if (wholesalePaise > 0L) wholesalePaise else existing.wholesalePricePaise,
                        gstPercentScaled = gstScaled,
                        description = desc.ifBlank { existing.description }
                    )
                )
                updated++
            } else {
                val newId = dao.insertItem(
                    ItemEntity(
                        storeId = storeId,
                        name = name,
                        sku = sku,
                        barcode = barcode,
                        category = category,
                        baseUnit = unit,
                        description = desc,
                        cachedQtyScaled = 0L,
                        minQtyScaled = minQtyScaled,
                        avgCostPaise = avgCostPaise,
                        retailPricePaise = retailPaise,
                        wholesalePricePaise = wholesalePaise,
                        gstPercentScaled = gstScaled
                    )
                )
                if (qtyScaled > 0L) {
                    ledger.recordStockIn(
                        StockInRequest(
                            storeId = storeId,
                            itemId = newId,
                            qtyScaled = qtyScaled,
                            unitCostPaise = avgCostPaise,
                            ledgerType = LedgerType.OPENING_STOCK,
                            referenceId = "CSV-IMP",
                            purposeOrParty = "CSV Import",
                            createdBy = "CSV"
                        )
                    )
                }
                inserted++
            }
        }
        CsvImportSummary(inserted, updated, addedCats, addedUnits)
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else value
    }

    fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }
}
