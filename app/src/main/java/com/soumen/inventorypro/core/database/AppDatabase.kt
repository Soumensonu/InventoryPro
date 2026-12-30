package com.soumen.inventorypro.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.soumen.inventorypro.core.model.CategoryTemplates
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
        CategoryEntity::class,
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
        StockApprovalEntity::class,
        MaterialRequisitionEntity::class,
        MaterialRequisitionItemEntity::class
    ],
    version = 2,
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
                    dao.insertCategory(
                        CategoryEntity(
                            storeId = mainStoreId,
                            name = CategoryTemplates.GENERAL_MAIN,
                            parentId = null,
                            sortOrder = 0,
                            iconName = "category"
                        )
                    )
                } else {
                    // Ensure every store has at least General / Uncategorized if categories table is empty
                    val stores = dao.getAllStoresSnapshot()
                    stores.forEach { st ->
                        if (dao.getCategoryCount(st.id) == 0) {
                            dao.insertCategory(
                                CategoryEntity(
                                    storeId = st.id,
                                    name = CategoryTemplates.GENERAL_MAIN,
                                    parentId = null,
                                    sortOrder = 0,
                                    iconName = "category"
                                )
                            )
                        }
                    }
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
                .addMigrations(MIGRATION_1_2)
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
         * Safe non-destructive migration from schema v1 to v2.
         * Preserves all existing stores, items, batches, serials, ledger entries, orders, and parties.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `categories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `storeId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `parentId` INTEGER,
                        `sortOrder` INTEGER NOT NULL,
                        `iconName` TEXT NOT NULL,
                        FOREIGN KEY(`storeId`) REFERENCES `stores`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_storeId` ON `categories` (`storeId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_parentId` ON `categories` (`parentId`)")

                db.execSQL("ALTER TABLE `items` ADD COLUMN `subCategory` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `items` ADD COLUMN `preferredVendorId` INTEGER")

                db.execSQL("ALTER TABLE `parties` ADD COLUMN `contactPerson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `parties` ADD COLUMN `whatsappNumber` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `parties` ADD COLUMN `suppliedCategoriesCsv` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `parties` ADD COLUMN `paymentTerms` TEXT NOT NULL DEFAULT 'Cash'")

                db.execSQL("ALTER TABLE `purchase_order_items` ADD COLUMN `subCategoryIfNew` TEXT")
                db.execSQL("ALTER TABLE `purchase_order_items` ADD COLUMN `isCancelledRemaining` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `purchase_order_items` ADD COLUMN `isExtraItem` INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `material_requisitions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `storeId` INTEGER NOT NULL,
                        `mrNumber` TEXT NOT NULL,
                        `department` TEXT NOT NULL,
                        `requestedBy` TEXT NOT NULL,
                        `neededByDate` INTEGER,
                        `priority` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `approvedAt` INTEGER,
                        FOREIGN KEY(`storeId`) REFERENCES `stores`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_material_requisitions_storeId` ON `material_requisitions` (`storeId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_material_requisitions_status` ON `material_requisitions` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_material_requisitions_mrNumber` ON `material_requisitions` (`mrNumber`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `material_requisition_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `mrId` INTEGER NOT NULL,
                        `itemId` INTEGER,
                        `itemName` TEXT NOT NULL,
                        `mainCategory` TEXT NOT NULL,
                        `subCategory` TEXT NOT NULL,
                        `unitName` TEXT NOT NULL,
                        `requestedQtyScaled` INTEGER NOT NULL,
                        `preferredVendorId` INTEGER,
                        `estimatedUnitCostPaise` INTEGER NOT NULL,
                        `createdPoId` INTEGER,
                        FOREIGN KEY(`mrId`) REFERENCES `material_requisitions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_material_requisition_items_mrId` ON `material_requisition_items` (`mrId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_material_requisition_items_itemId` ON `material_requisition_items` (`itemId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_material_requisition_items_preferredVendorId` ON `material_requisition_items` (`preferredVendorId`)")
            }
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
