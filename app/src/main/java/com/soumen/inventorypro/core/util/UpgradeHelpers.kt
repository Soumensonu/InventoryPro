package com.soumen.inventorypro.core.util

import com.soumen.inventorypro.core.database.CategoryEntity
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.MaterialRequisitionEntity
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.model.MrStatus

/**
 * Pure helper functions for 2-level category hierarchy filtering,
 * MR approval status transitions, OCR/PO shortfall reconciliation math,
 * and cross-entity fuzzy global search.
 */
object CategoryHierarchyHelper {

    fun mainCategories(all: List<CategoryEntity>): List<CategoryEntity> =
        all.filter { it.parentId == null }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))

    fun subCategoriesForParent(all: List<CategoryEntity>, parentId: Long): List<CategoryEntity> =
        all.filter { it.parentId == parentId }.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))

    fun subCategoriesForMainName(all: List<CategoryEntity>, mainName: String): List<CategoryEntity> {
        val parent = all.firstOrNull { it.parentId == null && it.name.equals(mainName.trim(), ignoreCase = true) }
            ?: return emptyList()
        return subCategoriesForParent(all, parent.id)
    }

    fun filterItemsByHierarchy(
        items: List<ItemEntity>,
        mainCategory: String?,
        subCategory: String?
    ): List<ItemEntity> {
        val mainFilter = mainCategory?.trim().orEmpty()
        val subFilter = subCategory?.trim().orEmpty()
        return items.filter { item ->
            val mainOk = mainFilter.isEmpty() || mainFilter.equals("All", ignoreCase = true) ||
                item.category.equals(mainFilter, ignoreCase = true)
            val subOk = subFilter.isEmpty() || subFilter.equals("All", ignoreCase = true) ||
                item.subCategory.equals(subFilter, ignoreCase = true)
            mainOk && subOk
        }
    }
}

object MrWorkflowHelper {

    /**
     * Determines the target status when submitting a Material Requisition.
     * - When [requireApproval] is OFF -> APPROVED (ready to split & send POs immediately).
     * - When [requireApproval] is ON -> PENDING_APPROVAL (shows in Approvals queue).
     */
    fun statusOnSubmit(requireApproval: Boolean): MrStatus =
        if (requireApproval) MrStatus.PENDING_APPROVAL else MrStatus.APPROVED
}

data class PoLineReconciliation(
    val orderedQtyScaled: Long,
    val receivedQtyScaled: Long,
    val pendingQtyScaled: Long,
    val keepPending: Boolean,
    val isExtra: Boolean
)

object OcrReconciliationHelper {

    /**
     * Computes pending backorder quantity in exact scaled Long units.
     * Never negative. Example: ordered 3000L (3 pkt), received 2000L (2 pkt) -> pending 1000L (1 pkt).
     */
    fun calculatePendingScaled(
        orderedQtyScaled: Long,
        alreadyReceivedScaled: Long,
        receivingNowScaled: Long,
        keepPending: Boolean
    ): Long {
        if (!keepPending) return 0L
        val remaining = orderedQtyScaled - alreadyReceivedScaled - receivingNowScaled
        return remaining.coerceAtLeast(0L)
    }

    /**
     * Computes overall PO status after reconciliation of all linked lines.
     */
    fun computeReconciledPoStatus(
        lines: List<PoLineReconciliation>
    ): com.soumen.inventorypro.core.model.OrderStatus {
        val nonExtra = lines.filterNot { it.isExtra }
        if (nonExtra.isEmpty()) return com.soumen.inventorypro.core.model.OrderStatus.DELIVERED
        val hasPending = nonExtra.any { it.keepPending && it.pendingQtyScaled > 0L }
        val anyReceived = nonExtra.any { it.receivedQtyScaled > 0L }
        return when {
            hasPending && anyReceived -> com.soumen.inventorypro.core.model.OrderStatus.PARTIAL
            hasPending && !anyReceived -> com.soumen.inventorypro.core.model.OrderStatus.PENDING
            else -> com.soumen.inventorypro.core.model.OrderStatus.DELIVERED
        }
    }
}

sealed interface GlobalSearchHit {
    val key: String
    val title: String
    val subtitle: String
    val score: Int

    data class ItemHit(val item: ItemEntity, override val score: Int) : GlobalSearchHit {
        override val key: String = "item_${item.id}"
        override val title: String = item.name
        override val subtitle: String = buildString {
            append(item.category)
            if (item.subCategory.isNotBlank()) append(" → ${item.subCategory}")
            if (item.sku.isNotBlank()) append(" • SKU: ${item.sku}")
        }
    }

    data class PoHit(val po: PurchaseOrderEntity, override val score: Int) : GlobalSearchHit {
        override val key: String = "po_${po.id}"
        override val title: String = "${po.poNumber} • ${po.supplierName.ifBlank { "Supplier" }}"
        override val subtitle: String = buildString {
            append(po.status.name)
            if (po.invoiceNumber.isNotBlank()) append(" • Inv: ${po.invoiceNumber}")
        }
    }

    data class MrHit(val mr: MaterialRequisitionEntity, override val score: Int) : GlobalSearchHit {
        override val key: String = "mr_${mr.id}"
        override val title: String = "${mr.mrNumber} • ${mr.department.ifBlank { "General" }}"
        override val subtitle: String = "${mr.status.name} • ${mr.requestedBy.ifBlank { "Staff" }}"
    }

    data class OutboundHit(val tx: OutboundTransactionEntity, override val score: Int) : GlobalSearchHit {
        override val key: String = "out_${tx.id}"
        override val title: String = "${tx.refNumber} • ${tx.purposeTag.ifBlank { tx.paymentMode.name }}"
        override val subtitle: String = tx.note.ifBlank { "Outbound transaction" }
    }

    data class VendorHit(val party: PartyEntity, override val score: Int) : GlobalSearchHit {
        override val key: String = "party_${party.id}"
        override val title: String = party.name
        override val subtitle: String = buildString {
            append(party.type.name)
            if (party.phone.isNotBlank()) append(" • ${party.phone}")
            if (party.suppliedCategoriesCsv.isNotBlank()) append(" • ${party.suppliedCategoriesCsv}")
        }
    }
}

object GlobalSearchEngine {

    fun search(
        query: String,
        items: List<ItemEntity>,
        pos: List<PurchaseOrderEntity>,
        mrs: List<MaterialRequisitionEntity>,
        outbound: List<OutboundTransactionEntity>,
        parties: List<PartyEntity>
    ): List<GlobalSearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        val hits = mutableListOf<GlobalSearchHit>()

        items.forEach { item ->
            if (FuzzySearch.matches(q, item.name, item.sku, item.barcode, item.category, item.subCategory)) {
                val score = FuzzySearch.score(q, item.name, item.sku, item.barcode, "${item.category} ${item.subCategory}")
                hits.add(GlobalSearchHit.ItemHit(item, score))
            }
        }
        pos.forEach { po ->
            if (FuzzySearch.matches(q, po.poNumber, po.supplierName, po.invoiceNumber, po.status.name, po.notes)) {
                hits.add(GlobalSearchHit.PoHit(po, FuzzySearch.score(q, po.poNumber, po.invoiceNumber, po.supplierName, po.status.name)))
            }
        }
        mrs.forEach { mr ->
            if (FuzzySearch.matches(q, mr.mrNumber, mr.department, mr.requestedBy, mr.status.name, mr.note)) {
                hits.add(GlobalSearchHit.MrHit(mr, FuzzySearch.score(q, mr.mrNumber, mr.department, mr.requestedBy, mr.status.name)))
            }
        }
        outbound.forEach { tx ->
            if (FuzzySearch.matches(q, tx.refNumber, tx.purposeTag, tx.paymentMode.name, tx.note)) {
                hits.add(GlobalSearchHit.OutboundHit(tx, FuzzySearch.score(q, tx.refNumber, tx.purposeTag, tx.paymentMode.name, tx.note)))
            }
        }
        parties.forEach { p ->
            if (FuzzySearch.matches(q, p.name, p.contactPerson, p.phone, p.whatsappNumber, p.gstNumber, p.suppliedCategoriesCsv)) {
                hits.add(GlobalSearchHit.VendorHit(p, FuzzySearch.score(q, p.name, p.phone, p.gstNumber, p.suppliedCategoriesCsv)))
            }
        }

        return hits.sortedBy { it.score }
    }
}
