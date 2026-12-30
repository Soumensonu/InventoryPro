package com.soumen.inventorypro.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.soumen.inventorypro.core.model.CostingMethod
import com.soumen.inventorypro.core.model.WorkspaceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        StoreEntity::class,
        ItemEntity::class,
        UnitConversionEntity::class,
        ItemBatchEntity::class,
        ItemSerialEntity::class,
        BomComponentEntity::class,
        PartyEntity::class,
        UsagePurposeEntity::class,
        StockLedgerEntity::class,
        PurchaseOrderEntity::class,
        PurchaseOrderItemEntity::class,
        OutboundTransactionEntity::class,
        OutboundLineItemEntity::class,
        StockApprovalEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun inventoryDao(): InventoryDao

    suspend fun ensureSeeded() {
        seedMutex.withLock {
            withTransaction {
                val dao = inventoryDao()
                if (dao.getStoreCount() == 0) {
                    val mainStoreId = dao.insertStore(
                        StoreEntity(
                            name = DEFAULT_STORE_NAME,
                            location = "",
                            managerName = "",
                            mode = WorkspaceMode.COMMERCIAL,
                            defaultCostingMethod = CostingMethod.WEIGHTED_AVG,
                            managerPinHash = null
                        )
                    )
                    dao.insertUsagePurposes(defaultUsagePurposes(mainStoreId))
                }
            }
        }
    }

    companion object {
        const val DATABASE_NAME: String = "inventory_pro_v2.db"
        const val DEFAULT_STORE_NAME: String = "Main Store"

        @Volatile
        private var instance: AppDatabase? = null

        private val seedMutex = Mutex()
        private val seedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { db ->
                    instance = db
                }
            }
        }

        private fun buildDatabase(appContext: Context): AppDatabase {
            return Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        seedScope.launch {
                            instance?.ensureSeeded()
                        }
                    }

                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        seedScope.launch {
                            instance?.ensureSeeded()
                        }
                    }
                })
                .build()
        }

        /**
         * Closes and clears the singleton database instance so the underlying SQLite file
         * can be safely backed up or replaced during Drive restore.
         */
        fun closeInstance() {
            synchronized(this) {
                instance?.let { db ->
                    if (db.isOpen) {
                        db.close()
                    }
                }
                instance = null
            }
        }

        internal fun defaultUsagePurposes(storeId: Long): List<UsagePurposeEntity> = listOf(
            UsagePurposeEntity(storeId = storeId, name = "Guest Meal", isWastage = false),
            UsagePurposeEntity(storeId = storeId, name = "Staff Meal", isWastage = false),
            UsagePurposeEntity(storeId = storeId, name = "Wastage", isWastage = true),
            UsagePurposeEntity(storeId = storeId, name = "Daily Use", isWastage = false)
        )
    }
}
