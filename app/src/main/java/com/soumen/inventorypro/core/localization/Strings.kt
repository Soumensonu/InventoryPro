package com.soumen.inventorypro.core.localization

import androidx.compose.runtime.staticCompositionLocalOf

data class AppStrings(
    val appName: String = "Inventory Pro",
    // Bottom Navigation
    val navHome: String = "Home",
    val navStock: String = "Stock",
    val navAiScan: String = "AI / Scan",
    val navOutbound: String = "Outbound",
    val navPos: String = "POS",
    val navOrders: String = "Orders",
    // Dual Workspace Modes
    val modeCommercial: String = "Commercial / Sales",
    val modeConsumption: String = "Store / Consumption",
    val activeStore: String = "Active Store",
    // Drawer Items
    val drawerReports: String = "Reports",
    val drawerCompanyProfile: String = "Company Profile",
    val drawerCategories: String = "Manage Categories",
    val drawerUnits: String = "Manage Units",
    val drawerParties: String = "Suppliers / Parties",
    val drawerPurposes: String = "Usage Purposes / Departments",
    val drawerBatches: String = "Batches & Expiry",
    val drawerAudit: String = "Closing Stock Audit",
    val drawerAiAssistant: String = "AI Assistant",
    val drawerBackup: String = "Backup & Restore",
    val drawerLanguage: String = "Language",
    val drawerSettings: String = "App Settings",
    val drawerUpdates: String = "Check for Updates",
    // Dashboard
    val actionRequired: String = "Action Required",
    val lowStock: String = "Low Stock",
    val expiringSoon: String = "Expiring Soon",
    val pendingApprovals: String = "Pending Approvals",
    val quickCreate: String = "Quick Create",
    val quickUse: String = "Quick Use",
    val stockIn: String = "Stock In",
    val billOcr: String = "Bill OCR",
    val scanBarcode: String = "Scan Barcode",
    val aiCommand: String = "AI Command",
    val transfer: String = "Transfer",
    val stockValuation: String = "Stock Valuation",
    val todaysSales: String = "Today's Outbound",
    val todaysUsage: String = "Today's Usage",
    val sixMonthTrend: String = "6-Month Trend",
    val weeklyRestock: String = "Weekly Restock / Shopping List",
    val todaysActivity: String = "Today's Activity",
    val seeAll: String = "See all",
    // Inventory
    val searchItems: String = "Search name, SKU, barcode...",
    val filterAll: String = "All",
    val inStock: String = "In Stock",
    val outOfStock: String = "Out of Stock",
    val addItem: String = "Add Item",
    val editItem: String = "Edit Item",
    val recordUse: String = "Record Use",
    val restock: String = "Restock",
    val reorder: String = "Reorder",
    val tabDetails: String = "Details",
    val tabRecordUsage: String = "Record Usage",
    val tabRecordPurchase: String = "Record Purchase",
    // Outbound & Orders
    val newOutbound: String = "New Outbound",
    val undoReverse: String = "Reverse",
    val reversed: String = "Reversed",
    val pendingDelivery: String = "Pending Delivery",
    val orderHistory: String = "Order History",
    val newOrder: String = "New Order",
    val confirmDelivery: String = "Confirm",
    // Common Actions
    val save: String = "Save",
    val cancel: String = "Cancel",
    val close: String = "Close",
    val delete: String = "Delete",
    val edit: String = "Edit",
    val confirm: String = "Confirm",
    val share: String = "Share",
    val pdf: String = "PDF",
    val comingSoon: String = "Coming in a future update"
)

val LocalAppStrings = staticCompositionLocalOf { AppStrings() }

val EnglishStrings = AppStrings()

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.BENGALI -> BengaliStrings
    AppLanguage.HINDI -> HindiStrings
    AppLanguage.MALAYALAM -> MalayalamStrings
    AppLanguage.TAMIL -> TamilStrings
    AppLanguage.TELUGU -> TeluguStrings
    AppLanguage.KANNADA -> KannadaStrings
    AppLanguage.MARATHI -> MarathiStrings
    AppLanguage.GUJARATI -> GujaratiStrings
    AppLanguage.PUNJABI -> PunjabiStrings
    AppLanguage.ODIA -> OdiaStrings
    AppLanguage.ASSAMESE -> AssameseStrings
    AppLanguage.URDU -> UrduStrings
}
