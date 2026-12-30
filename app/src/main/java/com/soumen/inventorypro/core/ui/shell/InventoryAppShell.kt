package com.soumen.inventorypro.core.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import com.soumen.inventorypro.feature.splash.InventoryProEmblem
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soumen.inventorypro.core.barcode.BarcodeScanDialog
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.localization.AppLanguage
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.localization.stringsFor
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.security.SecureSecretsStore
import com.soumen.inventorypro.core.state.AppRoute
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.GlassBackdrop
import com.soumen.inventorypro.core.ui.components.ProtectedConfirmDialog
import com.soumen.inventorypro.core.ui.components.QuickCalculatorDialog
import com.soumen.inventorypro.core.ui.theme.AppThemeMode
import com.soumen.inventorypro.core.ui.theme.InventoryProTheme
import com.soumen.inventorypro.core.ui.theme.LocalGlassTokens
import com.soumen.inventorypro.feature.ai.AiAssistantScreen
import com.soumen.inventorypro.feature.ai.AiAssistantViewModel
import com.soumen.inventorypro.feature.ai.BillOcrDialog
import com.soumen.inventorypro.feature.ai.GeminiApiKeyDialog
import com.soumen.inventorypro.feature.approvals.ApprovalsScreen
import com.soumen.inventorypro.feature.approvals.ApprovalsViewModel
import com.soumen.inventorypro.feature.audit.AuditScreen
import com.soumen.inventorypro.feature.audit.AuditViewModel
import com.soumen.inventorypro.feature.batches.BatchesScreen
import com.soumen.inventorypro.feature.batches.BatchesViewModel
import com.soumen.inventorypro.feature.dashboard.DashboardScreen
import com.soumen.inventorypro.feature.dashboard.DashboardViewModel
import com.soumen.inventorypro.feature.inventory.InventoryScreen
import com.soumen.inventorypro.feature.inventory.InventoryViewModel
import com.soumen.inventorypro.feature.mr.MaterialRequisitionScreen
import com.soumen.inventorypro.feature.mr.MaterialRequisitionViewModel
import com.soumen.inventorypro.feature.orders.OrdersScreen
import com.soumen.inventorypro.feature.orders.OrdersViewModel
import com.soumen.inventorypro.feature.outbound.OutboundScreen
import com.soumen.inventorypro.feature.outbound.OutboundViewModel
import com.soumen.inventorypro.feature.reports.ReportsScreen
import com.soumen.inventorypro.feature.search.GlobalSearchDialog
import com.soumen.inventorypro.feature.settings.AppSettingsScreen
import com.soumen.inventorypro.feature.settings.BackupRestoreScreen
import com.soumen.inventorypro.feature.settings.CompanyProfileScreen
import com.soumen.inventorypro.feature.settings.LanguageSelectorDialog
import com.soumen.inventorypro.feature.settings.ManageCategoriesScreen
import com.soumen.inventorypro.feature.settings.ManageListScreen
import com.soumen.inventorypro.feature.settings.OtaUpdateScreen
import com.soumen.inventorypro.feature.settings.PartiesScreen
import com.soumen.inventorypro.feature.settings.UsagePurposesScreen
import com.soumen.inventorypro.feature.settings.VendorProfileScreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryAppShell(appState: AppStateViewModel) {
    val config by appState.config.collectAsStateWithLifecycle()
    val stores by appState.stores.collectAsStateWithLifecycle()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val snackbarMessage by appState.snackbarMessage.collectAsStateWithLifecycle()

    val themeMode = AppThemeMode.fromName(config.themeModeName)
    val language = AppLanguage.fromCode(config.languageCode)
    val strings = remember(language) { stringsFor(language) }
    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val context = androidx.compose.ui.platform.LocalContext.current
    val secretsStore = remember(context) { SecureSecretsStore(context) }

    val dashboardVm: DashboardViewModel = viewModel(factory = DashboardViewModel.Factory(appState))
    val inventoryVm: InventoryViewModel = viewModel(factory = InventoryViewModel.Factory(appState))
    val outboundVm: OutboundViewModel = viewModel(factory = OutboundViewModel.Factory(appState))
    val ordersVm: OrdersViewModel = viewModel(factory = OrdersViewModel.Factory(appState))
    val batchesVm: BatchesViewModel = viewModel(factory = BatchesViewModel.Factory(appState))
    val auditVm: AuditViewModel = viewModel(factory = AuditViewModel.Factory(appState))
    val approvalsVm: ApprovalsViewModel = viewModel(factory = ApprovalsViewModel.Factory(appState))
    val mrVm: MaterialRequisitionViewModel = viewModel(factory = MaterialRequisitionViewModel.Factory(appState))
    val aiVm: AiAssistantViewModel = viewModel(factory = AiAssistantViewModel.Factory(appState, secretsStore))
    val aiUiState by aiVm.uiState.collectAsStateWithLifecycle()
    val selectedVendorId by appState.selectedVendorId.collectAsStateWithLifecycle()

    var currentRoute by remember { mutableStateOf(AppRoute.DASHBOARD) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showScannerDialog by remember { mutableStateOf(false) }
    var showBillOcrDialog by remember { mutableStateOf(false) }
    var showAiKeyDialog by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var showCalculator by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var openAddItemSignal by remember { mutableIntStateOf(0) }
    var reorderPrefillItem by remember { mutableStateOf<ItemEntity?>(null) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val isPrimaryTab = currentRoute in listOf(
        AppRoute.DASHBOARD,
        AppRoute.INVENTORY,
        AppRoute.OUTBOUND,
        AppRoute.ORDERS
    )

    // Hierarchical Back Button Prevention:
    // 1. Close open modal/dialog -> 2. Close drawer -> 3. Navigate Home -> 4. Exit confirmation
    BackHandler {
        when {
            showExitConfirm -> showExitConfirm = false
            showGlobalSearch -> showGlobalSearch = false
            showCalculator -> showCalculator = false
            showLanguageDialog -> showLanguageDialog = false
            showScannerDialog -> showScannerDialog = false
            showBillOcrDialog -> showBillOcrDialog = false
            showAiKeyDialog -> showAiKeyDialog = false
            drawerState.isOpen -> scope.launch { drawerState.close() }
            currentRoute == AppRoute.VENDOR_PROFILE -> currentRoute = AppRoute.PARTIES
            currentRoute != AppRoute.DASHBOARD -> currentRoute = AppRoute.DASHBOARD
            else -> showExitConfirm = true
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            appState.clearMessage()
        }
    }

    val routeTitle = when (currentRoute) {
        AppRoute.DASHBOARD -> strings.appName
        AppRoute.INVENTORY -> strings.navStock
        AppRoute.OUTBOUND -> if (activeStore?.mode == WorkspaceMode.COMMERCIAL) strings.navPos else strings.navOutbound
        AppRoute.ORDERS -> strings.navOrders
        AppRoute.MATERIAL_REQUISITIONS -> "Material Requisitions"
        AppRoute.VENDOR_PROFILE -> "Vendor Profile"
        AppRoute.SETTINGS -> strings.drawerSettings
        AppRoute.COMPANY_PROFILE -> strings.drawerCompanyProfile
        AppRoute.MANAGE_CATEGORIES -> strings.drawerCategories
        AppRoute.MANAGE_UNITS -> strings.drawerUnits
        AppRoute.PARTIES -> strings.drawerParties
        AppRoute.USAGE_PURPOSES -> strings.drawerPurposes
        AppRoute.REPORTS -> strings.drawerReports
        AppRoute.BATCHES_EXPIRY -> strings.drawerBatches
        AppRoute.CLOSING_AUDIT -> strings.drawerAudit
        AppRoute.APPROVALS -> strings.pendingApprovals
        AppRoute.AI_ASSISTANT -> strings.drawerAiAssistant
        AppRoute.BACKUP_RESTORE -> strings.drawerBackup
        AppRoute.CHECK_UPDATES -> strings.drawerUpdates
    }

    InventoryProTheme(themeMode = themeMode) {
        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalLayoutDirection provides layoutDirection
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(310.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 28.dp)
                        ) {
                            // Drawer Header with Store Switcher & Dual-Mode Switcher pill
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    InventoryProEmblem(size = 44.dp)
                                    Column {
                                        Text(
                                            text = strings.appName,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (config.companyProfile.name.isNotBlank()) {
                                            Text(
                                                text = config.companyProfile.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Active Store Switcher dropdown
                                var storeMenuOpen by remember { mutableStateOf(false) }
                                Box {
                                    Surface(
                                        onClick = { storeMenuOpen = true },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = strings.activeStore,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = activeStore?.name ?: "Main Store",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Switch store")
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = storeMenuOpen,
                                        onDismissRequest = { storeMenuOpen = false }
                                    ) {
                                        stores.forEach { store ->
                                            DropdownMenuItem(
                                                text = { Text("${store.name} (${store.mode.name})") },
                                                onClick = {
                                                    storeMenuOpen = false
                                                    appState.setActiveStore(store.id)
                                                }
                                            )
                                        }
                                    }
                                }

                                // Clear Dual-Mode Switcher Pill
                                val currentMode = activeStore?.mode ?: WorkspaceMode.COMMERCIAL
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(4.dp)
                                    ) {
                                        ModePillSegment(
                                            label = "Commercial",
                                            selected = currentMode == WorkspaceMode.COMMERCIAL,
                                            onClick = { appState.setActiveStoreMode(WorkspaceMode.COMMERCIAL) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ModePillSegment(
                                            label = "Consumption",
                                            selected = currentMode == WorkspaceMode.CONSUMPTION,
                                            onClick = { appState.setActiveStoreMode(WorkspaceMode.CONSUMPTION) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider()
                            Spacer(Modifier.height(6.dp))

                            DrawerItem("Material Requisitions", Icons.Default.Assignment, currentRoute == AppRoute.MATERIAL_REQUISITIONS) {
                                currentRoute = AppRoute.MATERIAL_REQUISITIONS; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerReports, Icons.Default.Analytics, currentRoute == AppRoute.REPORTS) {
                                currentRoute = AppRoute.REPORTS; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerCompanyProfile, Icons.Default.Business, currentRoute == AppRoute.COMPANY_PROFILE) {
                                currentRoute = AppRoute.COMPANY_PROFILE; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerCategories, Icons.Default.Category, currentRoute == AppRoute.MANAGE_CATEGORIES) {
                                currentRoute = AppRoute.MANAGE_CATEGORIES; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerUnits, Icons.Default.Straighten, currentRoute == AppRoute.MANAGE_UNITS) {
                                currentRoute = AppRoute.MANAGE_UNITS; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerParties, Icons.Default.People, currentRoute == AppRoute.PARTIES || currentRoute == AppRoute.VENDOR_PROFILE) {
                                currentRoute = AppRoute.PARTIES; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerPurposes, Icons.Default.Label, currentRoute == AppRoute.USAGE_PURPOSES) {
                                currentRoute = AppRoute.USAGE_PURPOSES; scope.launch { drawerState.close() }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            DrawerItem(strings.drawerBatches, Icons.Default.EventBusy, currentRoute == AppRoute.BATCHES_EXPIRY) {
                                currentRoute = AppRoute.BATCHES_EXPIRY; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerAudit, Icons.Default.FactCheck, currentRoute == AppRoute.CLOSING_AUDIT) {
                                currentRoute = AppRoute.CLOSING_AUDIT; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.pendingApprovals, Icons.Default.Checklist, currentRoute == AppRoute.APPROVALS) {
                                currentRoute = AppRoute.APPROVALS; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerAiAssistant, Icons.Default.AutoAwesome, currentRoute == AppRoute.AI_ASSISTANT) {
                                currentRoute = AppRoute.AI_ASSISTANT; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerBackup, Icons.Default.Backup, currentRoute == AppRoute.BACKUP_RESTORE) {
                                currentRoute = AppRoute.BACKUP_RESTORE; scope.launch { drawerState.close() }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            // Quick 6-Theme Swatch Row
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                Text(
                                    text = "Theme: ${themeMode.displayName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    AppThemeMode.entries.forEach { mode ->
                                        val swatch = when (mode) {
                                            AppThemeMode.SYSTEM -> MaterialTheme.colorScheme.outline
                                            AppThemeMode.EMERALD_LIGHT -> Color(0xFF0F766E)
                                            AppThemeMode.MIDNIGHT_DARK -> Color(0xFF0F172A)
                                            AppThemeMode.OCEAN_INDIGO -> Color(0xFF3730A3)
                                            AppThemeMode.WARM_TERRACOTTA -> Color(0xFFB45309)
                                            AppThemeMode.SOFT_ROSE -> Color(0xFFBE185D)
                                        }
                                        val selected = themeMode == mode
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clickable { appState.setThemeMode(mode) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = swatch,
                                                border = if (selected) {
                                                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface)
                                                } else {
                                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {}
                                        }
                                    }
                                }
                            }
                            DrawerItem(
                                label = "${strings.drawerLanguage} (${language.nativeName})",
                                icon = Icons.Default.Language,
                                selected = false
                            ) {
                                scope.launch { drawerState.close() }
                                showLanguageDialog = true
                            }
                            DrawerItem(strings.drawerSettings, Icons.Default.Settings, currentRoute == AppRoute.SETTINGS) {
                                currentRoute = AppRoute.SETTINGS; scope.launch { drawerState.close() }
                            }
                            DrawerItem(strings.drawerUpdates, Icons.Default.SystemUpdate, currentRoute == AppRoute.CHECK_UPDATES) {
                                currentRoute = AppRoute.CHECK_UPDATES; scope.launch { drawerState.close() }
                            }
                        }
                    }
                }
            ) {
                GlassBackdrop(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = 84.dp)) },
                        topBar = {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = routeTitle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                navigationIcon = {
                                    if (isPrimaryTab) {
                                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                            Icon(Icons.Default.Menu, contentDescription = "Open menu")
                                        }
                                    } else {
                                        IconButton(onClick = {
                                            currentRoute = if (currentRoute == AppRoute.VENDOR_PROFILE) AppRoute.PARTIES else AppRoute.DASHBOARD
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                        }
                                    }
                                },
                                actions = {
                                    IconButton(onClick = { showGlobalSearch = true }) {
                                        Icon(Icons.Default.Search, contentDescription = "Global Search")
                                    }
                                    IconButton(onClick = { showCalculator = true }) {
                                        Icon(Icons.Default.Calculate, contentDescription = "Quick Calculator")
                                    }
                                    IconButton(onClick = { currentRoute = AppRoute.AI_ASSISTANT }) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = strings.drawerAiAssistant)
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color.Transparent
                                )
                            )
                        },
                        bottomBar = {
                            InventoryBottomBar(
                                currentRoute = currentRoute,
                                isCommercial = (activeStore?.mode ?: WorkspaceMode.COMMERCIAL) == WorkspaceMode.COMMERCIAL,
                                onSelect = { route -> currentRoute = route },
                                onCenterAction = { showScannerDialog = true }
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (currentRoute) {
                                AppRoute.DASHBOARD -> DashboardScreen(
                                    viewModel = dashboardVm,
                                    appState = appState,
                                    onNavigate = { route -> currentRoute = route },
                                    onTriggerQuickStockIn = {
                                        openAddItemSignal++
                                        currentRoute = AppRoute.INVENTORY
                                    },
                                    onOpenBillOcr = { showBillOcrDialog = true }
                                )
                                AppRoute.INVENTORY -> InventoryScreen(
                                    viewModel = inventoryVm,
                                    appState = appState,
                                    openAddDialogSignal = openAddItemSignal,
                                    onReorderItem = { item ->
                                        reorderPrefillItem = item
                                        currentRoute = AppRoute.ORDERS
                                    },
                                    onOpenCategories = { currentRoute = AppRoute.MANAGE_CATEGORIES },
                                    onOpenBillOcr = { showBillOcrDialog = true }
                                )
                                AppRoute.OUTBOUND -> OutboundScreen(
                                    viewModel = outboundVm,
                                    appState = appState
                                )
                                AppRoute.ORDERS -> OrdersScreen(
                                    viewModel = ordersVm,
                                    appState = appState,
                                    prefillReorderItem = reorderPrefillItem,
                                    onPrefillConsumed = { reorderPrefillItem = null },
                                    onOpenBillOcr = { showBillOcrDialog = true }
                                )
                                AppRoute.MATERIAL_REQUISITIONS -> MaterialRequisitionScreen(
                                    appState = appState,
                                    viewModel = mrVm,
                                    onOpenOrders = { currentRoute = AppRoute.ORDERS }
                                )
                                AppRoute.SETTINGS -> AppSettingsScreen(
                                    appState = appState,
                                    onOpenLanguagePicker = { showLanguageDialog = true },
                                    onOpenAiKeyConfig = { showAiKeyDialog = true },
                                    activeAiModel = aiUiState.activeModel
                                )
                                AppRoute.COMPANY_PROFILE -> CompanyProfileScreen(appState = appState)
                                AppRoute.MANAGE_CATEGORIES -> ManageCategoriesScreen(appState = appState)
                                AppRoute.MANAGE_UNITS -> ManageListScreen(
                                    title = "Unit",
                                    items = config.customUnits,
                                    onAdd = appState::addUnit,
                                    onRename = appState::renameUnit,
                                    onDelete = appState::deleteUnit,
                                    onMove = appState::moveUnit
                                )
                                AppRoute.PARTIES -> PartiesScreen(
                                    appState = appState,
                                    onOpenVendor = { id ->
                                        appState.selectVendor(id)
                                        currentRoute = AppRoute.VENDOR_PROFILE
                                    }
                                )
                                AppRoute.VENDOR_PROFILE -> VendorProfileScreen(
                                    appState = appState,
                                    vendorId = selectedVendorId ?: 0L,
                                    onCreateNewPo = { currentRoute = AppRoute.ORDERS }
                                )
                                AppRoute.USAGE_PURPOSES -> UsagePurposesScreen(appState = appState)
                                AppRoute.REPORTS -> ReportsScreen(appState = appState)
                                AppRoute.BATCHES_EXPIRY -> BatchesScreen(
                                    viewModel = batchesVm,
                                    appState = appState
                                )
                                AppRoute.CLOSING_AUDIT -> AuditScreen(
                                    viewModel = auditVm,
                                    appState = appState,
                                    onCreatePoForItem = { item ->
                                        reorderPrefillItem = item
                                        currentRoute = AppRoute.ORDERS
                                    }
                                )
                                AppRoute.APPROVALS -> ApprovalsScreen(
                                    viewModel = approvalsVm,
                                    appState = appState,
                                    mrViewModel = mrVm,
                                    onOpenMrs = { currentRoute = AppRoute.MATERIAL_REQUISITIONS }
                                )
                                AppRoute.AI_ASSISTANT -> AiAssistantScreen(
                                    viewModel = aiVm,
                                    appState = appState,
                                    secretsStore = secretsStore,
                                    onOpenBillOcr = { showBillOcrDialog = true }
                                )
                                AppRoute.BACKUP_RESTORE -> BackupRestoreScreen(
                                    appState = appState,
                                    secretsStore = secretsStore
                                )
                                AppRoute.CHECK_UPDATES -> OtaUpdateScreen(
                                    appState = appState,
                                    secretsStore = secretsStore
                                )
                            }
                        }
                    }
                }
            }

            if (showLanguageDialog) {
                LanguageSelectorDialog(
                    selected = language,
                    onSelect = { lang -> appState.setLanguage(lang) },
                    onDismiss = { showLanguageDialog = false }
                )
            }

            if (showBillOcrDialog) {
                BillOcrDialog(
                    appState = appState,
                    secretsStore = secretsStore,
                    onDismiss = { showBillOcrDialog = false }
                )
            }

            if (showAiKeyDialog) {
                GeminiApiKeyDialog(
                    secretsStore = secretsStore,
                    onDismiss = {
                        aiVm.refreshKeyStatus()
                        showAiKeyDialog = false
                    },
                    onMessage = appState::showMessage
                )
            }

            if (showScannerDialog) {
                BarcodeScanDialog(
                    title = "Scan Barcode / QR",
                    onCodeSubmitted = { rawCode ->
                        val code = rawCode.trim()
                        showScannerDialog = false
                        val storeId = activeStore?.id ?: 1L
                        scope.launch {
                            val directMatch = appState.dao.findItemByCode(storeId, code)
                            val unitMatch = if (directMatch == null) {
                                appState.dao.findUnitConversionByBarcode(code)
                            } else null
                            val resolved = directMatch ?: unitMatch?.let { appState.dao.getItemById(it.itemId) }
                            if (resolved != null) {
                                val unitNote = unitMatch?.let { " (1 ${it.unitName} = ${Precision.formatQtyWithUnit(it.factorToBaseScaled, resolved.baseUnit)})" }.orEmpty()
                                appState.showMessage("Found ${resolved.name}: ${Precision.formatQtyWithUnit(resolved.cachedQtyScaled, resolved.baseUnit)}$unitNote")
                                inventoryVm.setSearchQuery(resolved.name)
                            } else {
                                appState.showMessage("No item matched \"$code\". Filtering inventory...")
                                inventoryVm.setSearchQuery(code)
                            }
                            currentRoute = AppRoute.INVENTORY
                        }
                    },
                    onDismiss = { showScannerDialog = false }
                )
            }

            if (showGlobalSearch) {
                GlobalSearchDialog(
                    appState = appState,
                    onNavigate = { route ->
                        showGlobalSearch = false
                        currentRoute = route
                    },
                    onOpenVendor = { vendorId ->
                        showGlobalSearch = false
                        appState.selectVendor(vendorId)
                        currentRoute = AppRoute.VENDOR_PROFILE
                    },
                    onDismiss = { showGlobalSearch = false }
                )
            }

            if (showCalculator) {
                QuickCalculatorDialog(onDismiss = { showCalculator = false })
            }

            if (showExitConfirm) {
                ProtectedConfirmDialog(
                    title = "Exit Inventory Pro?",
                    message = "All your inventory records, orders, and requisitions are safely saved.",
                    confirmLabel = "Exit",
                    cancelLabel = "Stay",
                    onConfirm = {
                        showExitConfirm = false
                        (context as? android.app.Activity)?.finish()
                    },
                    onCancel = { showExitConfirm = false }
                )
            }
        }
    }
}

@Composable
private fun ModePillSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DrawerItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = { Icon(icon, contentDescription = null) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp)
    )
}

@Composable
private fun InventoryBottomBar(
    currentRoute: AppRoute,
    isCommercial: Boolean,
    onSelect: (AppRoute) -> Unit,
    onCenterAction: () -> Unit
) {
    val strings = LocalAppStrings.current
    val tokens = LocalGlassTokens.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .shadow(12.dp, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = tokens.cardElevatedColor,
            border = BorderStroke(1.dp, tokens.borderColor)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(
                    label = strings.navHome,
                    icon = Icons.Default.Home,
                    selected = currentRoute == AppRoute.DASHBOARD,
                    onClick = { onSelect(AppRoute.DASHBOARD) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = strings.navStock,
                    icon = Icons.Default.Inventory2,
                    selected = currentRoute == AppRoute.INVENTORY,
                    onClick = { onSelect(AppRoute.INVENTORY) },
                    modifier = Modifier.weight(1f)
                )
                // Center spacer for elevated AI / Scan FAB
                Spacer(modifier = Modifier.width(64.dp))
                BottomNavItem(
                    label = if (isCommercial) strings.navPos else strings.navOutbound,
                    icon = Icons.Default.PointOfSale,
                    selected = currentRoute == AppRoute.OUTBOUND,
                    onClick = { onSelect(AppRoute.OUTBOUND) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = strings.navOrders,
                    icon = Icons.Default.ShoppingCart,
                    selected = currentRoute == AppRoute.ORDERS,
                    onClick = { onSelect(AppRoute.ORDERS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Center elevated AI / Scan button
        FloatingActionButton(
            onClick = onCenterAction,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-22).dp)
                .size(58.dp)
                .shadow(10.dp, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.QrCodeScanner,
                contentDescription = strings.navAiScan,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
