package com.soumen.inventorypro.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.BuildConfig
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.feature.splash.InventoryProEmblem
import com.soumen.inventorypro.core.localization.AppLanguage
import com.soumen.inventorypro.core.localization.LocalAppStrings
import com.soumen.inventorypro.core.localization.onboardingStringsFor
import com.soumen.inventorypro.core.model.CategoryTemplates
import com.soumen.inventorypro.core.model.PartyType
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedConfirmDialog
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.SectionHeader
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.AppThemeMode
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer

@Composable
fun AppSettingsScreen(
    appState: AppStateViewModel,
    onOpenLanguagePicker: () -> Unit,
    onOpenAiKeyConfig: () -> Unit = {},
    activeAiModel: String = "",
    modifier: Modifier = Modifier
) {
    val config by appState.config.collectAsStateWithLifecycle()
    val currentTheme = AppThemeMode.fromName(config.themeModeName)
    val currentLanguage = AppLanguage.fromCode(config.languageCode)
    val vis = config.fieldVisibility
    val pdf = config.pdfColumns
    val strings = LocalAppStrings.current

    var showNewStoreDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 5-Theme Picker
        item {
            GlassCard {
                SectionHeader(title = "Appearance Theme")
                Spacer(Modifier.height(10.dp))
                AppThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { appState.setThemeMode(mode) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(mode.displayName, style = MaterialTheme.typography.bodyLarge)
                        RadioButton(
                            selected = currentTheme == mode,
                            onClick = { appState.setThemeMode(mode) }
                        )
                    }
                }
            }
        }

        // Language Picker
        item {
            GlassCard(onClick = onOpenLanguagePicker) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(strings.drawerLanguage, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${currentLanguage.nativeName} (${currentLanguage.englishName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text("Change", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Add Store
        item {
            GlassCard(onClick = { showNewStoreDialog = true }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Store, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Create New Store / Warehouse", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Switch between stores from the side drawer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Default.Add, contentDescription = null)
                }
            }
        }

        // AI Configuration (Gemini API key stored in Android Keystore)
        item {
            GlassCard(onClick = onOpenAiKeyConfig) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AI Configuration (Gemini)", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (activeAiModel.isNotBlank()) {
                                "Model: $activeAiModel • Manage encrypted key & model"
                            } else {
                                "Add, test, or clear your encrypted API key & model"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("Configure", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Field Visibility Toggles
        item {
            GlassCard {
                SectionHeader(title = "Field Visibility & Behavior")
                Spacer(Modifier.height(6.dp))
                SettingSwitch("Show SKU & Barcode", vis.showSku) { checked ->
                    appState.updateFieldVisibility { it.copy(showSku = checked) }
                }
                SettingSwitch("Show Selling Price", vis.showPrice) { checked ->
                    appState.updateFieldVisibility { it.copy(showPrice = checked) }
                }
                SettingSwitch("Show Description", vis.showDesc) { checked ->
                    appState.updateFieldVisibility { it.copy(showDesc = checked) }
                }
                SettingSwitch("Show Min Stock Level", vis.showMinStock) { checked ->
                    appState.updateFieldVisibility { it.copy(showMinStock = checked) }
                }
                SettingSwitch("Include Price in Order Share", vis.showPriceInOrderShare) { checked ->
                    appState.updateFieldVisibility { it.copy(showPriceInOrderShare = checked) }
                }
                SettingSwitch("Allow Negative Stock", vis.allowNegativeStock) { checked ->
                    appState.updateFieldVisibility { it.copy(allowNegativeStock = checked) }
                }
                SettingSwitch("Require Approval for Closing Audit", vis.requireApprovalForAudit) { checked ->
                    appState.updateFieldVisibility { it.copy(requireApprovalForAudit = checked) }
                }
                SettingSwitch("Require MR Approval", vis.requireMrApproval) { checked ->
                    appState.updateFieldVisibility { it.copy(requireMrApproval = checked) }
                }
            }
        }

        // Manager PIN configuration
        item {
            val activeStore by appState.activeStore.collectAsStateWithLifecycle()
            var showPinDialog by remember { mutableStateOf(false) }
            val hasPin = !activeStore?.managerPinHash.isNullOrBlank()
            GlassCard(onClick = { showPinDialog = true }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Manager PIN Override", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (hasPin) "Active (SHA-256 hashed) • Protects credit limit & audit" else "Not set • Tap to configure PIN",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(if (hasPin) "Change" else "Set", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
            if (showPinDialog) {
                var newPin by remember { mutableStateOf("") }
                ProtectedModalDialog(
                    title = "Manager PIN",
                    subtitle = activeStore?.name ?: "Main Store",
                    onDismiss = { showPinDialog = false },
                    footer = {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (hasPin) {
                                TextButton(onClick = {
                                    appState.clearManagerPin()
                                    showPinDialog = false
                                }) {
                                    Text("Remove PIN", color = SemanticDanger)
                                }
                            }
                            TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = {
                                if (newPin.trim().length >= 4) {
                                    appState.setManagerPin(newPin.trim())
                                    showPinDialog = false
                                }
                            }) { Text("Save") }
                        }
                    }
                ) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { ch -> ch.isDigit() }.take(8) },
                        label = { Text("New PIN (4–8 digits)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(20.dp)
                    )
                }
            }
        }

        // PDF Column Toggles
        item {
            GlassCard {
                SectionHeader(title = "PDF Export Columns")
                Spacer(Modifier.height(6.dp))
                SettingSwitch("SKU Column", pdf.showSku) { checked ->
                    appState.updatePdfColumns { it.copy(showSku = checked) }
                }
                SettingSwitch("Quantity Column", pdf.showQty) { checked ->
                    appState.updatePdfColumns { it.copy(showQty = checked) }
                }
                SettingSwitch("Unit Column", pdf.showUnit) { checked ->
                    appState.updatePdfColumns { it.copy(showUnit = checked) }
                }
                SettingSwitch("Cost Column", pdf.showCost) { checked ->
                    appState.updatePdfColumns { it.copy(showCost = checked) }
                }
                SettingSwitch("Price Column", pdf.showPrice) { checked ->
                    appState.updatePdfColumns { it.copy(showPrice = checked) }
                }
                SettingSwitch("GST / Tax Column", pdf.showTax) { checked ->
                    appState.updatePdfColumns { it.copy(showTax = checked) }
                }
                SettingSwitch("Total Column", pdf.showTotal) { checked ->
                    appState.updatePdfColumns { it.copy(showTotal = checked) }
                }
            }
        }

        // Feature Guide / App Tour replay
        item {
            val tourStrings = remember(currentLanguage) { onboardingStringsFor(currentLanguage) }
            GlassCard(onClick = { appState.openOnboardingTour() }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoStories,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tourStrings.featureGuideTitle, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = tourStrings.featureGuideSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Open",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // About Section
        item {
            GlassCard {
                SectionHeader(title = "About")
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InventoryProEmblem(size = 52.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Inventory Pro",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Smart multi-store stock, billing & ledger management.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showNewStoreDialog) {
        val focusManager = LocalFocusManager.current
        var name by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf(WorkspaceMode.COMMERCIAL) }
        var selectedTemplateTitle by remember { mutableStateOf("None (Start Empty)") }
        val templateOptions = remember { listOf("None (Start Empty)") + CategoryTemplates.ALL_TEMPLATES.map { it.title } }
        ProtectedModalDialog(
            title = "New Store",
            onDismiss = { showNewStoreDialog = false },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showNewStoreDialog = false }) { Text(strings.cancel) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        if (name.isNotBlank()) {
                            val tplId = CategoryTemplates.ALL_TEMPLATES.firstOrNull { it.title == selectedTemplateTitle }?.id
                            appState.createStoreWithTemplate(name, location, mode, tplId)
                            showNewStoreDialog = false
                        }
                    }) { Text(strings.save) }
                }
            }
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Store Name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth()
                )
                AppDropdownField(
                    label = "Industry Category Pack",
                    selectedText = selectedTemplateTitle,
                    options = templateOptions,
                    onOptionSelected = { selectedTemplateTitle = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == WorkspaceMode.COMMERCIAL,
                        onClick = { mode = WorkspaceMode.COMMERCIAL },
                        label = { Text("Commercial") }
                    )
                    FilterChip(
                        selected = mode == WorkspaceMode.CONSUMPTION,
                        onClick = { mode = WorkspaceMode.CONSUMPTION },
                        label = { Text("Consumption") }
                    )
                }
            }
        }
    }
}

@Composable
fun CompanyProfileScreen(
    appState: AppStateViewModel,
    modifier: Modifier = Modifier
) {
    val config by appState.config.collectAsStateWithLifecycle()
    val profile = config.companyProfile
    var name by remember(profile) { mutableStateOf(profile.name) }
    var tagline by remember(profile) { mutableStateOf(profile.tagline) }
    var phone by remember(profile) { mutableStateOf(profile.phone) }
    var email by remember(profile) { mutableStateOf(profile.email) }
    var address by remember(profile) { mutableStateOf(profile.address) }
    var gstNumber by remember(profile) { mutableStateOf(profile.gstNumber) }
    val strings = LocalAppStrings.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Company / Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gstNumber, onValueChange = { gstNumber = it }, label = { Text("GST Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            appState.updateCompanyProfile(
                                profile.copy(
                                    name = name.trim(),
                                    tagline = tagline.trim(),
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    address = address.trim(),
                                    gstNumber = gstNumber.trim()
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.save)
                    }
                }
            }
        }
    }
}

@Composable
fun ManageListScreen(
    title: String,
    items: List<String>,
    onAdd: (String) -> Boolean,
    onRename: (oldName: String, newName: String) -> Boolean,
    onDelete: (String) -> Unit,
    onMove: (index: Int, delta: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var newEntry by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newEntry,
                        onValueChange = { newEntry = it },
                        label = { Text("Add $title") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (onAdd(newEntry)) newEntry = ""
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Add")
                    }
                }
            }
        }

        itemsIndexed(items, key = { _, name -> name }) { index, name ->
            GlassCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onMove(index, -1) }, enabled = index > 0) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(onClick = { onMove(index, 1) }, enabled = index < items.lastIndex) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                    }
                    IconButton(onClick = { renameTarget = name }) {
                        Icon(Icons.Default.Edit, contentDescription = "Rename")
                    }
                    IconButton(onClick = { deleteTarget = name }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SemanticDanger)
                    }
                }
            }
        }
    }

    renameTarget?.let { oldName ->
        var updated by remember { mutableStateOf(oldName) }
        ProtectedModalDialog(
            title = "Rename \"$oldName\"",
            onDismiss = { renameTarget = null },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        if (onRename(oldName, updated)) renameTarget = null
                    }) { Text("Save") }
                }
            }
        ) {
            OutlinedTextField(
                value = updated,
                onValueChange = { updated = it },
                label = { Text("New Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
    }

    deleteTarget?.let { name ->
        ProtectedConfirmDialog(
            title = "Delete \"$name\"?",
            message = "Existing items keep their saved label, but \"$name\" will be removed from dropdown lists.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                onDelete(name)
                deleteTarget = null
            },
            onCancel = { deleteTarget = null }
        )
    }
}

@Composable
fun PartiesScreen(
    appState: AppStateViewModel,
    onOpenVendor: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val parties by appState.parties.collectAsStateWithLifecycle()
    val mainCats by appState.mainCategories.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PartyEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<PartyEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedButton(
                onClick = {
                    editing = null
                    showDialog = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Supplier / Customer")
            }
        }

        if (parties.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.People,
                    title = "No parties added yet",
                    subtitle = "Track suppliers, customers, GST numbers, supplied categories, payment terms, and credit limits.",
                    actionLabel = "Add First Vendor",
                    onAction = {
                        editing = null
                        showDialog = true
                    }
                )
            }
        } else {
            items(parties, key = { it.id }) { party ->
                GlassCard(
                    contentPadding = PaddingValues(14.dp),
                    onClick = { onOpenVendor(party.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(party.name, fontWeight = FontWeight.Bold)
                                StatusBadge(
                                    label = party.type.name,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (party.contactPerson.isNotBlank() || party.phone.isNotBlank()) {
                                Text(
                                    listOf(party.contactPerson, party.phone).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (party.suppliedCategoriesCsv.isNotBlank()) {
                                Text(
                                    "Supplies: ${party.suppliedCategoriesCsv}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                "Terms: ${party.paymentTerms}" +
                                    if (party.creditLimitPaise > 0L) " • Credit: ${party.currentBalancePaise.formatRupees()} / ${party.creditLimitPaise.formatRupees()}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(onClick = {
                                editing = party
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = { deleteTarget = party }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SemanticDanger)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        val focusManager = LocalFocusManager.current
        var name by remember { mutableStateOf(editing?.name ?: "") }
        var contactPerson by remember { mutableStateOf(editing?.contactPerson ?: "") }
        var type by remember { mutableStateOf(editing?.type ?: PartyType.BOTH) }
        var phone by remember { mutableStateOf(editing?.phone ?: "") }
        var whatsapp by remember { mutableStateOf(editing?.whatsappNumber ?: "") }
        var email by remember { mutableStateOf(editing?.email ?: "") }
        var address by remember { mutableStateOf(editing?.address ?: "") }
        var gst by remember { mutableStateOf(editing?.gstNumber ?: "") }
        var suppliedCats by remember { mutableStateOf(editing?.suppliedCategoriesCsv ?: "") }
        var paymentTerms by remember { mutableStateOf(editing?.paymentTerms ?: "Cash") }
        var creditLimit by remember {
            mutableStateOf(
                if ((editing?.creditLimitPaise ?: 0L) == 0L) ""
                else Precision.paiseToBigDecimal(editing!!.creditLimitPaise).toPlainString()
            )
        }
        val nextAction = KeyboardOptions(imeAction = ImeAction.Next)
        val moveNext = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) })

        ProtectedModalDialog(
            title = if (editing == null) "Add Vendor / Party" else "Edit Vendor / Party",
            onDismiss = { showDialog = false },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showDialog = false }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        if (name.isNotBlank()) {
                            appState.saveParty(
                                existingId = editing?.id,
                                name = name,
                                type = type,
                                phone = phone,
                                email = email,
                                address = address,
                                gstNumber = gst,
                                creditLimitPaise = Precision.parseRupeesToPaise(creditLimit) ?: 0L,
                                contactPerson = contactPerson,
                                whatsappNumber = whatsapp,
                                suppliedCategoriesCsv = suppliedCats,
                                paymentTerms = paymentTerms
                            )
                            showDialog = false
                        }
                    }) { Text("Save") }
                }
            }
        ) {
            LazyColumn(
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true, keyboardOptions = nextAction, keyboardActions = moveNext, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = contactPerson, onValueChange = { contactPerson = it }, label = { Text("Contact Person") }, singleLine = true, keyboardOptions = nextAction, keyboardActions = moveNext, modifier = Modifier.fillMaxWidth()) }
                item {
                    AppDropdownField(
                        label = "Party Type",
                        selectedText = type.name,
                        options = PartyType.entries.map { it.name },
                        onOptionSelected = { type = PartyType.valueOf(it) }
                    )
                }
                item {
                    AppDropdownField(
                        label = "Payment Terms",
                        selectedText = paymentTerms,
                        options = listOf("Cash", "7d", "15d", "30d"),
                        onOptionSelected = { paymentTerms = it }
                    )
                }
                item { OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next), keyboardActions = moveNext, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next), keyboardActions = moveNext, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next), keyboardActions = moveNext, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, maxLines = 2, keyboardOptions = nextAction, keyboardActions = moveNext, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = gst, onValueChange = { gst = it }, label = { Text("GST Number") }, singleLine = true, keyboardOptions = nextAction, keyboardActions = moveNext, modifier = Modifier.fillMaxWidth()) }
                item {
                    OutlinedTextField(
                        value = suppliedCats,
                        onValueChange = { suppliedCats = it },
                        label = { Text("Supplied Categories (comma-separated)") },
                        placeholder = { Text(mainCats.take(3).joinToString(", ") { it.name }.ifBlank { "e.g. Dairy, Spices" }) },
                        singleLine = true,
                        keyboardOptions = nextAction,
                        keyboardActions = moveNext,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = creditLimit,
                        onValueChange = { creditLimit = it },
                        label = { Text("Credit Limit (₹)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    deleteTarget?.let { p ->
        ProtectedConfirmDialog(
            title = "Delete \"${p.name}\"?",
            message = "This party will be permanently removed.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                appState.deleteParty(p)
                deleteTarget = null
            },
            onCancel = { deleteTarget = null }
        )
    }
}

@Composable
fun UsagePurposesScreen(
    appState: AppStateViewModel,
    modifier: Modifier = Modifier
) {
    val purposes by appState.usagePurposes.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var isWastage by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("New Purpose / Department") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SettingSwitch("Mark as Wastage / Loss", isWastage) { isWastage = it }
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                appState.addUsagePurpose(name, isWastage)
                                name = ""
                                isWastage = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add Purpose Tag")
                    }
                }
            }
        }

        items(purposes, key = { it.id }) { p ->
            GlassCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold)
                        if (p.isWastage) {
                            StatusBadge("Wastage", SemanticDangerContainer, SemanticDanger)
                        }
                    }
                    IconButton(onClick = { appState.deleteUsagePurpose(p) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SemanticDanger)
                    }
                }
            }
        }
    }
}

@Composable
fun LanguageSelectorDialog(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    ProtectedModalDialog(
        title = strings.drawerLanguage,
        subtitle = "English + 12 regional languages",
        onDismiss = onDismiss,
        maxHeight = 620.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(strings.close) }
            }
        }
    ) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            items(AppLanguage.entries, key = { it.code }) { lang ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelect(lang)
                            onDismiss()
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(lang.nativeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                        Text(
                            buildString {
                                append(lang.englishName)
                                if (lang.isRtl) append(" • RTL")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (lang == selected) {
                        Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            }
        }
    }
}

@Composable
fun PlaceholderFeatureScreen(
    icon: ImageVector,
    title: String,
    description: String,
    targetGroup: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(18.dp).size(36.dp)
                    )
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusBadge(
                    label = targetGroup,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
