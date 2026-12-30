package com.soumen.inventorypro

import com.soumen.inventorypro.core.database.CategoryEntity
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.MaterialRequisitionEntity
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.model.CategoryTemplates
import com.soumen.inventorypro.core.model.MrStatus
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.PartyType
import com.soumen.inventorypro.core.util.CategoryHierarchyHelper
import com.soumen.inventorypro.core.util.GlobalSearchEngine
import com.soumen.inventorypro.core.util.GlobalSearchHit
import com.soumen.inventorypro.core.util.MrWorkflowHelper
import com.soumen.inventorypro.core.util.OcrReconciliationHelper
import com.soumen.inventorypro.core.util.PoLineReconciliation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpgradeFeaturesTest {

    @Test
    fun categoryTemplatesIncludeAll14IndustriesAndGeneral() {
        assertEquals(14, CategoryTemplates.ALL_TEMPLATES.size)
        assertEquals("General / Uncategorized", CategoryTemplates.GENERAL_MAIN)
        assertTrue(CategoryTemplates.ALL_TEMPLATES.all { it.subCategories.isNotEmpty() })
    }

    @Test
    fun categoryHierarchyFiltersMainAndSubCategories() {
        val cats = listOf(
            CategoryEntity(id = 1L, storeId = 1L, name = "Kitchen & Restaurant", parentId = null, sortOrder = 1),
            CategoryEntity(id = 2L, storeId = 1L, name = "Spices & Masala", parentId = 1L, sortOrder = 0),
            CategoryEntity(id = 3L, storeId = 1L, name = "Dairy & Cheese", parentId = 1L, sortOrder = 1),
            CategoryEntity(id = 4L, storeId = 1L, name = "Hardware & Tools", parentId = null, sortOrder = 2)
        )

        val mains = CategoryHierarchyHelper.mainCategories(cats)
        assertEquals(listOf("Kitchen & Restaurant", "Hardware & Tools"), mains.map { it.name })

        val subs = CategoryHierarchyHelper.subCategoriesForMainName(cats, "Kitchen & Restaurant")
        assertEquals(listOf("Spices & Masala", "Dairy & Cheese"), subs.map { it.name })

        val items = listOf(
            ItemEntity(id = 10L, storeId = 1L, name = "Turmeric Powder", category = "Kitchen & Restaurant", subCategory = "Spices & Masala"),
            ItemEntity(id = 11L, storeId = 1L, name = "Paneer", category = "Kitchen & Restaurant", subCategory = "Dairy & Cheese"),
            ItemEntity(id = 12L, storeId = 1L, name = "Hammer", category = "Hardware & Tools", subCategory = "")
        )

        val mainFiltered = CategoryHierarchyHelper.filterItemsByHierarchy(items, "Kitchen & Restaurant", null)
        assertEquals(2, mainFiltered.size)

        val subFiltered = CategoryHierarchyHelper.filterItemsByHierarchy(items, "Kitchen & Restaurant", "Spices & Masala")
        assertEquals(listOf("Turmeric Powder"), subFiltered.map { it.name })
    }

    @Test
    fun ocrReconciliationCalculatesPendingAndStatusAccurately() {
        // 3 pkt ordered, 2 pkt received now, Keep Pending -> 1 pkt (1000L) pending
        val pendingOne = OcrReconciliationHelper.calculatePendingScaled(
            orderedQtyScaled = 3000L,
            alreadyReceivedScaled = 0L,
            receivingNowScaled = 2000L,
            keepPending = true
        )
        assertEquals(1000L, pendingOne)

        // 5 kg ordered, 0 received now, Keep Pending -> 5 kg (5000L) pending
        val pendingFive = OcrReconciliationHelper.calculatePendingScaled(
            orderedQtyScaled = 5000L,
            alreadyReceivedScaled = 0L,
            receivingNowScaled = 0L,
            keepPending = true
        )
        assertEquals(5000L, pendingFive)

        // Shortfall with Keep Pending -> PARTIAL
        val partialStatus = OcrReconciliationHelper.computeReconciledPoStatus(
            listOf(
                PoLineReconciliation(3000L, 2000L, 1000L, keepPending = true, isExtra = false),
                PoLineReconciliation(5000L, 0L, 5000L, keepPending = true, isExtra = false)
            )
        )
        assertEquals(OrderStatus.PARTIAL, partialStatus)

        // All zero received with Keep Pending -> PENDING
        val pendingStatus = OcrReconciliationHelper.computeReconciledPoStatus(
            listOf(
                PoLineReconciliation(5000L, 0L, 5000L, keepPending = true, isExtra = false)
            )
        )
        assertEquals(OrderStatus.PENDING, pendingStatus)

        // Cancel Remaining clears pending to 0 -> DELIVERED
        val cancelledPending = OcrReconciliationHelper.calculatePendingScaled(
            orderedQtyScaled = 3000L,
            alreadyReceivedScaled = 0L,
            receivingNowScaled = 2000L,
            keepPending = false
        )
        assertEquals(0L, cancelledPending)

        val deliveredStatus = OcrReconciliationHelper.computeReconciledPoStatus(
            listOf(
                PoLineReconciliation(3000L, 2000L, 0L, keepPending = false, isExtra = false),
                PoLineReconciliation(0L, 1000L, 0L, keepPending = false, isExtra = true)
            )
        )
        assertEquals(OrderStatus.DELIVERED, deliveredStatus)
    }

    @Test
    fun mrWorkflowRespectsRequireApprovalToggle() {
        assertEquals(MrStatus.APPROVED, MrWorkflowHelper.statusOnSubmit(requireApproval = false))
        assertEquals(MrStatus.PENDING_APPROVAL, MrWorkflowHelper.statusOnSubmit(requireApproval = true))
    }

    @Test
    fun globalSearchFindsItemsPosMrsOutboundAndVendors() {
        val items = listOf(
            ItemEntity(id = 1L, storeId = 1L, name = "Basmati Rice", category = "Kitchen & Restaurant", subCategory = "Dry Goods & Grains")
        )
        val pos = listOf(
            PurchaseOrderEntity(id = 2L, storeId = 1L, poNumber = "PO-0042", supplierName = "Metro Wholesale")
        )
        val mrs = listOf(
            MaterialRequisitionEntity(id = 3L, storeId = 1L, mrNumber = "MR-0007", department = "Kitchen", requestedBy = "Chef Ravi")
        )
        val outbound = listOf(
            OutboundTransactionEntity(id = 4L, storeId = 1L, refNumber = "OUT-1009", purposeTag = "Kitchen Staff")
        )
        val parties = listOf(
            PartyEntity(id = 5L, name = "Spice Traders", type = PartyType.SUPPLIER, suppliedCategoriesCsv = "Spices & Masala")
        )

        // Sub-category search matches item
        val subHits = GlobalSearchEngine.search("Grains", items, pos, mrs, outbound, parties)
        assertTrue(subHits.any { it is GlobalSearchHit.ItemHit && it.item.name == "Basmati Rice" })

        // Typo fuzzy search ("Basmatti") matches item
        val fuzzyHits = GlobalSearchEngine.search("Basmatti", items, pos, mrs, outbound, parties)
        assertTrue(fuzzyHits.any { it is GlobalSearchHit.ItemHit && it.item.name == "Basmati Rice" })

        // PO search
        val poHits = GlobalSearchEngine.search("PO-0042", items, pos, mrs, outbound, parties)
        assertTrue(poHits.any { it is GlobalSearchHit.PoHit && it.po.poNumber == "PO-0042" })

        // MR search
        val mrHits = GlobalSearchEngine.search("MR-0007", items, pos, mrs, outbound, parties)
        assertTrue(mrHits.any { it is GlobalSearchHit.MrHit && it.mr.mrNumber == "MR-0007" })

        // Outbound search
        val outHits = GlobalSearchEngine.search("OUT-1009", items, pos, mrs, outbound, parties)
        assertTrue(outHits.any { it is GlobalSearchHit.OutboundHit && it.tx.refNumber == "OUT-1009" })

        // Vendor search by supplied category tag
        val vendorHits = GlobalSearchEngine.search("Masala", items, pos, mrs, outbound, parties)
        assertTrue(vendorHits.any { it is GlobalSearchHit.VendorHit && it.party.name == "Spice Traders" })
    }
}
