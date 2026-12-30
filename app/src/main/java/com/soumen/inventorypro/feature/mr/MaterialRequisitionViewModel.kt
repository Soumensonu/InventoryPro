package com.soumen.inventorypro.feature.mr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.MaterialRequisitionEntity
import com.soumen.inventorypro.core.database.MaterialRequisitionItemEntity
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.PurchaseOrderEntity
import com.soumen.inventorypro.core.database.PurchaseOrderItemEntity
import com.soumen.inventorypro.core.model.MrPriority
import com.soumen.inventorypro.core.model.MrStatus
import com.soumen.inventorypro.core.model.OrderStatus
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.util.MrWorkflowHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MrDraftLine(
    val itemId: Long? = null,
    val itemName: String,
    val mainCategory: String = "",
    val subCategory: String = "",
    val unitName: String = "pcs",
    val requestedQtyScaled: Long,
    val preferredVendorId: Long? = null,
    val estimatedUnitCostPaise: Long = 0L
)

@OptIn(ExperimentalCoroutinesApi::class)
class MaterialRequisitionViewModel(
    private val appState: AppStateViewModel,
    private val database: AppDatabase = appState.database,
    private val dao: InventoryDao = appState.dao
) : ViewModel() {

    val mrs: StateFlow<List<MaterialRequisitionEntity>> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) flowOf(emptyList()) else dao.observeMaterialRequisitions(store.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allMrItems: StateFlow<List<MaterialRequisitionItemEntity>> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) flowOf(emptyList()) else dao.observeAllMrItemsForStore(store.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val storeItems: StateFlow<List<ItemEntity>> = appState.activeStore
        .flatMapLatest { store ->
            if (store == null) flowOf(emptyList()) else dao.observeItems(store.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun createMr(
        department: String,
        requestedBy: String,
        neededByDate: Long?,
        priority: MrPriority,
        note: String,
        lines: List<MrDraftLine>,
        saveAsDraft: Boolean = false
    ) {
        val storeId = appState.activeStore.value?.id ?: return
        if (lines.isEmpty()) return
        val requireApproval = appState.config.value.fieldVisibility.requireMrApproval
        val status = if (saveAsDraft) MrStatus.DRAFT else MrWorkflowHelper.statusOnSubmit(requireApproval)

        viewModelScope.launch {
            database.withTransaction {
                val nextNum = dao.getMaterialRequisitionCount(storeId) + 1
                val mrNumber = "MR-${nextNum.toString().padStart(4, '0')}"
                val mrId = dao.insertMaterialRequisition(
                    MaterialRequisitionEntity(
                        storeId = storeId,
                        mrNumber = mrNumber,
                        department = department.trim().ifBlank { "General" },
                        requestedBy = requestedBy.trim().ifBlank { "Staff" },
                        neededByDate = neededByDate,
                        priority = priority,
                        status = status,
                        note = note.trim(),
                        approvedAt = if (status == MrStatus.APPROVED) System.currentTimeMillis() else null
                    )
                )
                dao.insertMrItems(
                    lines.map { line ->
                        MaterialRequisitionItemEntity(
                            mrId = mrId,
                            itemId = line.itemId,
                            itemName = line.itemName.trim(),
                            mainCategory = line.mainCategory.trim(),
                            subCategory = line.subCategory.trim(),
                            unitName = line.unitName.ifBlank { "pcs" },
                            requestedQtyScaled = line.requestedQtyScaled.coerceAtLeast(1L),
                            preferredVendorId = line.preferredVendorId,
                            estimatedUnitCostPaise = line.estimatedUnitCostPaise.coerceAtLeast(0L)
                        )
                    }
                )
                val msg = when (status) {
                    MrStatus.DRAFT -> "Saved draft $mrNumber"
                    MrStatus.PENDING_APPROVAL -> "$mrNumber submitted for manager approval"
                    else -> "$mrNumber approved & ready for PO split"
                }
                appState.showMessage(msg)
            }
        }
    }

    fun submitDraftMr(mr: MaterialRequisitionEntity) {
        val requireApproval = appState.config.value.fieldVisibility.requireMrApproval
        val nextStatus = MrWorkflowHelper.statusOnSubmit(requireApproval)
        viewModelScope.launch {
            dao.updateMaterialRequisition(
                mr.copy(
                    status = nextStatus,
                    approvedAt = if (nextStatus == MrStatus.APPROVED) System.currentTimeMillis() else null
                )
            )
            appState.showMessage(
                if (nextStatus == MrStatus.PENDING_APPROVAL) "${mr.mrNumber} sent to Approvals"
                else "${mr.mrNumber} approved immediately"
            )
        }
    }

    fun approveMr(mr: MaterialRequisitionEntity) {
        viewModelScope.launch {
            dao.updateMaterialRequisition(
                mr.copy(status = MrStatus.APPROVED, approvedAt = System.currentTimeMillis())
            )
            appState.showMessage("Approved ${mr.mrNumber}")
        }
    }

    fun deleteMr(mr: MaterialRequisitionEntity) {
        viewModelScope.launch {
            dao.deleteMaterialRequisition(mr)
            appState.showMessage("Deleted ${mr.mrNumber}")
        }
    }

    /**
     * Groups approved MR lines by preferred vendor (or matching vendor suppliedCategoriesCsv)
     * and generates ready-to-share Purchase Orders atomically in a single transaction.
     */
    fun splitAndCreatePosByVendor(
        mr: MaterialRequisitionEntity,
        onCreated: (Int) -> Unit = {}
    ) {
        val storeId = appState.activeStore.value?.id ?: return
        viewModelScope.launch {
            var createdCount = 0
            database.withTransaction {
                val items = dao.getMrItems(mr.id).filter { it.createdPoId == null }
                if (items.isEmpty()) {
                    appState.showMessage("All items in ${mr.mrNumber} already have POs.")
                    return@withTransaction
                }
                val parties = dao.getAllPartiesSnapshot()
                val existingPoCount = dao.getAllPurchaseOrdersForStore(storeId).size

                // Group lines by resolved vendor party (null = unassigned vendor)
                val grouped: Map<PartyEntity?, List<MaterialRequisitionItemEntity>> = items.groupBy { line ->
                    val byId = line.preferredVendorId?.let { vid -> parties.firstOrNull { it.id == vid } }
                    byId ?: findVendorByCategory(parties, line.mainCategory, line.subCategory)
                }

                var poSeq = existingPoCount + 1
                grouped.forEach { (vendor, lines) ->
                    val poNumber = "PO-${poSeq.toString().padStart(4, '0')}"
                    poSeq++
                    val subtotal = lines.sumOf { Precision.lineTotalPaise(it.requestedQtyScaled, it.estimatedUnitCostPaise) }
                    val poId = dao.insertPurchaseOrder(
                        PurchaseOrderEntity(
                            storeId = storeId,
                            poNumber = poNumber,
                            supplierPartyId = vendor?.id,
                            supplierName = vendor?.name ?: "Unassigned Vendor",
                            status = OrderStatus.PENDING,
                            subtotalPaise = subtotal,
                            grandTotalPaise = subtotal,
                            notes = "Generated from ${mr.mrNumber} (${mr.department})"
                        )
                    )
                    dao.insertPurchaseOrderItems(
                        lines.map { l ->
                            PurchaseOrderItemEntity(
                                purchaseOrderId = poId,
                                itemId = l.itemId,
                                itemName = l.itemName,
                                categoryIfNew = l.mainCategory.ifBlank { null },
                                subCategoryIfNew = l.subCategory.ifBlank { null },
                                unitName = l.unitName,
                                orderedQtyScaled = l.requestedQtyScaled,
                                unitCostPaise = l.estimatedUnitCostPaise,
                                lineTotalPaise = Precision.lineTotalPaise(l.requestedQtyScaled, l.estimatedUnitCostPaise)
                            )
                        }
                    )
                    lines.forEach { l -> dao.updateMrItem(l.copy(createdPoId = poId)) }
                    createdCount++
                }
                dao.updateMaterialRequisition(mr.copy(status = MrStatus.ORDERED))
            }
            if (createdCount > 0) {
                appState.showMessage("Created $createdCount vendor PO${if (createdCount == 1) "" else "s"} from ${mr.mrNumber}")
                onCreated(createdCount)
            }
        }
    }

    private fun findVendorByCategory(
        parties: List<PartyEntity>,
        mainCategory: String,
        subCategory: String
    ): PartyEntity? {
        val m = mainCategory.trim().lowercase()
        val s = subCategory.trim().lowercase()
        if (m.isEmpty() && s.isEmpty()) return null
        return parties.firstOrNull { p ->
            val tags = p.suppliedCategoriesCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            (s.isNotEmpty() && tags.any { it == s || s.contains(it) || it.contains(s) }) ||
                (m.isNotEmpty() && tags.any { it == m || m.contains(it) || it.contains(m) })
        }
    }

    class Factory(private val appState: AppStateViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MaterialRequisitionViewModel(appState) as T
    }
}
