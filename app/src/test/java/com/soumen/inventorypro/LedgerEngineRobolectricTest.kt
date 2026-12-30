package com.soumen.inventorypro

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.OutboundTransactionEntity
import com.soumen.inventorypro.core.database.StockInRequest
import com.soumen.inventorypro.core.database.StockOutRequest
import com.soumen.inventorypro.core.database.StoreEntity
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.LedgerType
import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.WorkspaceMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LedgerEngineRobolectricTest {

    private lateinit var db: AppDatabase
    private lateinit var engine: LedgerEngine

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        engine = LedgerEngine(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `ensureSeeded inserts default Main Store and usage purposes idempotently`() = runTest {
        db.ensureSeeded()
        db.ensureSeeded()

        val stores = db.inventoryDao().observeStores().first()
        assertEquals(1, stores.size)
        assertEquals("Main Store", stores.first().name)
        assertEquals(WorkspaceMode.COMMERCIAL, stores.first().mode)

        val purposes = db.inventoryDao().observeUsagePurposes(stores.first().id).first()
        assertEquals(4, purposes.size)
        assertTrue(purposes.any { it.name == "Wastage" && it.isWastage })
    }

    @Test
    fun `recordStockIn, FEFO stockOut, and compensating reversal maintain exact ledger invariants`() = runTest {
        val dao = db.inventoryDao()
        val storeId = dao.insertStore(
            StoreEntity(name = "Main Store", mode = WorkspaceMode.COMMERCIAL)
        )
        val itemId = dao.insertItem(
            ItemEntity(
                storeId = storeId,
                name = "Basmati Rice",
                baseUnit = "kg",
                costingMethod = CostingMethod.FEFO,
                trackBatches = true
            )
        )

        // Batch A expires later, bought first @ ₹80/kg (2.000 kg)
        engine.recordStockIn(
            StockInRequest(
                storeId = storeId,
                itemId = itemId,
                qtyScaled = 2_000L,
                unitCostPaise = 8_000L,
                batchCode = "B-LATER",
                purchaseDate = 100L,
                expiryDate = 9_000L,
                referenceId = "PO-1"
            )
        )
        // Batch B expires sooner, bought second @ ₹100/kg (3.000 kg)
        engine.recordStockIn(
            StockInRequest(
                storeId = storeId,
                itemId = itemId,
                qtyScaled = 3_000L,
                unitCostPaise = 10_000L,
                batchCode = "B-SOON",
                purchaseDate = 200L,
                expiryDate = 5_000L,
                referenceId = "PO-2"
            )
        )

        val afterIn = dao.getItemById(itemId)!!
        assertEquals(5_000L, afterIn.cachedQtyScaled)
        // Weighted avg = (2*80 + 3*100)/5 = 460/5 = ₹92.00 (9200L)
        assertEquals(9_200L, afterIn.avgCostPaise)

        val ref = "INV-1001"
        dao.insertOutboundTransaction(
            OutboundTransactionEntity(
                storeId = storeId,
                refNumber = ref,
                paymentMode = PaymentMode.CASH,
                grandTotalPaise = 50_000L
            )
        )

        // FEFO deducts 3.000 kg from B-SOON (@ ₹100) + 0.500 kg from B-LATER (@ ₹80) = ₹340.00 COGS
        val out = engine.recordStockOut(
            StockOutRequest(
                storeId = storeId,
                itemId = itemId,
                qtyScaled = 3_500L,
                ledgerType = LedgerType.SALE_OUT,
                unitPricePaise = 14_000L,
                referenceId = ref
            )
        )
        assertEquals(34_000L, out.totalCostPaise)
        assertEquals(1_500L, out.remainingQtyScaled)
        assertEquals(2, out.allocations.size)

        // Reverse transaction: ledger rows remain immutable, compensating REVERSAL rows appended
        val reversal = engine.reverseTransactionByReference(ref, reason = "Customer cancelled")
        assertEquals(2, reversal.reversedEntryCount)
        assertTrue(reversal.outboundTransactionMarkedReversed)

        val afterRev = dao.getItemById(itemId)!!
        assertEquals(5_000L, afterRev.cachedQtyScaled)
        assertTrue(dao.getOutboundByRefNumber(ref)!!.isReversed)
        assertEquals(6, dao.observeLedgerForItem(itemId).first().size)
    }
}
