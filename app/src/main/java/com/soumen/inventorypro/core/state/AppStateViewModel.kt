package com.soumen.inventorypro.core.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.CategoryEntity
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.StoreEntity
import com.soumen.inventorypro.core.database.UsagePurposeEntity
import com.soumen.inventorypro.core.localization.AppLanguage
import com.soumen.inventorypro.core.model.CategoryTemplates
import com.soumen.inventorypro.core.model.PartyType
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.util.CategoryHierarchyHelper
import com.soumen.inventorypro.core.preferences.AppConfigState
import com.soumen.inventorypro.core.preferences.AppPreferences
import com.soumen.inventorypro.core.preferences.CompanyProfile
import com.soumen.inventorypro.core.preferences.FieldVisibilitySettings
import com.soumen.inventorypro.core.preferences.PdfColumnSettings
import com.soumen.inventorypro.core.ui.theme.AppThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AppStateViewModel(
    val database: AppDatabase,
    val dao: InventoryDao,
    val ledgerEngine: LedgerEngine,
    private val preferences: AppPreferences
) : ViewModel() {

    private val _config = MutableStateFlow(preferences.load())
    val config: StateFlow<AppConfigState> = _config.asStateFlow()

    val stores: StateFlow<List<StoreEntity>> = dao.observeStores()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeStore: StateFlow<StoreEntity?> = combine(stores, _config) { list, cfg ->
        list.firstOrNull { it.id == cfg.activeStoreId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val parties: StateFlow<List<PartyEntity>> = dao.observeParties()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val usagePurposes: StateFlow<List<UsagePurposeEntity>> = activeStore
        .flatMapLatest { store ->
            if (store == null) flowOf(emptyList()) else dao.observeUsagePurposes(store.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = activeStore
        .flatMapLatest { store ->
            if (store == null) flowOf(emptyList()) else dao.observeCategoriesForStore(store.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mainCategories: StateFlow<List<CategoryEntity>> = combine(categories, activeStore) { list, _ ->
        CategoryHierarchyHelper.mainCategories(list)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedVendorId = MutableStateFlow<Long?>(null)
    val selectedVendorId: StateFlow<Long?> = _selectedVendorId.asStateFlow()

    fun selectVendor(vendorId: Long?) {
        _selectedVendorId.value = vendorId
    }

    val currentTheme: AppThemeMode
        get() = AppThemeMode.fromName(_config.value.themeModeName)

    val currentLanguage: AppLanguage
        get() = AppLanguage.fromCode(_config.value.languageCode)

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isAppReady = MutableStateFlow(false)
    val isAppReady: StateFlow<Boolean> = _isAppReady.asStateFlow()

    private val _splashFinished = MutableStateFlow(false)
    val splashFinished: StateFlow<Boolean> = _splashFinished.asStateFlow()

    private val _showOnboardingTour = MutableStateFlow(false)
    val showOnboardingTour: StateFlow<Boolean> = _showOnboardingTour.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                database.ensureSeeded()
            } finally {
                _isAppReady.value = true
            }
        }
    }

    fun markSplashFinished() {
        _splashFinished.value = true
    }

    fun openOnboardingTour() {
        _showOnboardingTour.value = true
    }

    fun completeOnboarding() {
        if (!_config.value.hasCompletedOnboarding) {
            updateConfig { it.copy(hasCompletedOnboarding = true) }
        }
        _showOnboardingTour.value = false
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }

    private fun updateConfig(transform: (AppConfigState) -> AppConfigState) {
        val updated = transform(_config.value)
        _config.value = updated
        preferences.save(updated)
    }

    fun setThemeMode(mode: AppThemeMode) {
        updateConfig { it.copy(themeModeName = mode.name) }
    }

    fun setLanguage(language: AppLanguage) {
        updateConfig { it.copy(languageCode = language.code) }
    }

    fun setActiveStore(storeId: Long) {
        updateConfig { it.copy(activeStoreId = storeId) }
    }

    fun setActiveStoreMode(mode: WorkspaceMode) {
        val store = activeStore.value ?: return
        if (store.mode == mode) return
        viewModelScope.launch {
            dao.updateStore(store.copy(mode = mode))
            showMessage(
                if (mode == WorkspaceMode.COMMERCIAL) "Switched to Commercial / Sales mode"
                else "Switched to Store / Consumption mode"
            )
        }
    }

    fun setManagerPin(pin: String) {
        val store = activeStore.value ?: return
        val hash = com.soumen.inventorypro.core.security.PinHasher.hashPin(pin)
        viewModelScope.launch {
            dao.updateStorePinHash(store.id, hash)
            showMessage("Manager PIN updated for ${store.name}")
        }
    }

    fun clearManagerPin() {
        val store = activeStore.value ?: return
        viewModelScope.launch {
            dao.updateStorePinHash(store.id, null)
            showMessage("Manager PIN removed for ${store.name}")
        }
    }

    fun verifyManagerPin(pin: String): Boolean {
        val storedHash = activeStore.value?.managerPinHash
        return com.soumen.inventorypro.core.security.PinHasher.verifyPin(pin, storedHash)
    }

    fun createStore(name: String, location: String, mode: WorkspaceMode) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val newId = dao.insertStore(
                StoreEntity(name = trimmed, location = location.trim(), mode = mode)
            )
            dao.insertUsagePurposes(AppDatabase.defaultUsagePurposes(newId))
            dao.insertCategory(
                CategoryEntity(
                    storeId = newId,
                    name = CategoryTemplates.GENERAL_MAIN,
                    parentId = null,
                    sortOrder = 0,
                    iconName = "category"
                )
            )
            setActiveStore(newId)
            showMessage("Store \"$trimmed\" created")
        }
    }

    fun createStoreWithTemplate(name: String, location: String, mode: WorkspaceMode, templateId: String?) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val newId = dao.insertStore(
                StoreEntity(name = trimmed, location = location.trim(), mode = mode)
            )
            dao.insertUsagePurposes(AppDatabase.defaultUsagePurposes(newId))
            dao.insertCategory(
                CategoryEntity(
                    storeId = newId,
                    name = CategoryTemplates.GENERAL_MAIN,
                    parentId = null,
                    sortOrder = 0,
                    iconName = "category"
                )
            )
            if (!templateId.isNullOrBlank()) {
                applyIndustryTemplateInternal(newId, templateId, showToast = false)
            }
            setActiveStore(newId)
            showMessage("Store \"$trimmed\" created")
        }
    }

    fun updateCompanyProfile(profile: CompanyProfile) {
        updateConfig { it.copy(companyProfile = profile) }
        showMessage("Company profile saved")
    }

    fun updateFieldVisibility(transform: (FieldVisibilitySettings) -> FieldVisibilitySettings) {
        updateConfig { it.copy(fieldVisibility = transform(it.fieldVisibility)) }
    }

    fun updatePdfColumns(transform: (PdfColumnSettings) -> PdfColumnSettings) {
        updateConfig { it.copy(pdfColumns = transform(it.pdfColumns)) }
    }

    // --- 2-Level Categories CRUD + Reorder + 14 Industry Templates ---
    fun addMainCategory(name: String, iconName: String = "category", onCreated: ((String) -> Unit)? = null) {
        val storeId = activeStore.value?.id ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val existing = CategoryHierarchyHelper.mainCategories(dao.getCategoriesForStore(storeId))
            if (existing.any { it.name.equals(trimmed, ignoreCase = true) }) {
                onCreated?.invoke(existing.first { it.name.equals(trimmed, ignoreCase = true) }.name)
                return@launch
            }
            dao.insertCategory(
                CategoryEntity(
                    storeId = storeId,
                    name = trimmed,
                    parentId = null,
                    sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                    iconName = iconName
                )
            )
            addCategory(trimmed)
            onCreated?.invoke(trimmed)
            showMessage("Added category \"$trimmed\"")
        }
    }

    fun addSubCategoryByMainName(mainName: String, subName: String, onCreated: ((String) -> Unit)? = null) {
        val storeId = activeStore.value?.id ?: return
        val trimmedMain = mainName.trim().ifBlank { CategoryTemplates.GENERAL_MAIN }
        val trimmedSub = subName.trim()
        if (trimmedSub.isEmpty()) return
        viewModelScope.launch {
            val all = dao.getCategoriesForStore(storeId)
            var parent = all.firstOrNull { it.parentId == null && it.name.equals(trimmedMain, ignoreCase = true) }
            if (parent == null) {
                val mainId = dao.insertCategory(
                    CategoryEntity(
                        storeId = storeId,
                        name = trimmedMain,
                        parentId = null,
                        sortOrder = (CategoryHierarchyHelper.mainCategories(all).maxOfOrNull { it.sortOrder } ?: -1) + 1,
                        iconName = "category"
                    )
                )
                parent = CategoryEntity(id = mainId, storeId = storeId, name = trimmedMain)
            }
            val siblings = CategoryHierarchyHelper.subCategoriesForParent(all, parent.id)
            if (siblings.any { it.name.equals(trimmedSub, ignoreCase = true) }) {
                onCreated?.invoke(siblings.first { it.name.equals(trimmedSub, ignoreCase = true) }.name)
                return@launch
            }
            dao.insertCategory(
                CategoryEntity(
                    storeId = storeId,
                    name = trimmedSub,
                    parentId = parent.id,
                    sortOrder = (siblings.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                    iconName = parent.iconName
                )
            )
            onCreated?.invoke(trimmedSub)
            showMessage("Added sub-category \"$trimmedSub\"")
        }
    }

    fun addSubCategory(parentId: Long, subName: String) {
        val storeId = activeStore.value?.id ?: return
        val trimmed = subName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val all = dao.getCategoriesForStore(storeId)
            val siblings = CategoryHierarchyHelper.subCategoriesForParent(all, parentId)
            if (siblings.any { it.name.equals(trimmed, ignoreCase = true) }) {
                showMessage("Sub-category \"$trimmed\" already exists")
                return@launch
            }
            dao.insertCategory(
                CategoryEntity(
                    storeId = storeId,
                    name = trimmed,
                    parentId = parentId,
                    sortOrder = (siblings.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                    iconName = "subdirectory_arrow_right"
                )
            )
            showMessage("Added sub-category \"$trimmed\"")
        }
    }

    fun renameCategoryEntity(category: CategoryEntity, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed == category.name) return
        viewModelScope.launch {
            dao.updateCategory(category.copy(name = trimmed))
            if (category.parentId == null) {
                dao.renameItemMainCategory(category.storeId, category.name, trimmed)
                renameCategory(category.name, trimmed)
            } else {
                dao.renameItemSubCategory(category.storeId, category.name, trimmed)
            }
            showMessage("Renamed to \"$trimmed\"")
        }
    }

    fun deleteCategoryEntity(category: CategoryEntity) {
        viewModelScope.launch {
            if (category.parentId == null) {
                dao.deleteSubCategories(category.id)
                deleteCategory(category.name)
            }
            dao.deleteCategory(category)
            showMessage("Deleted \"${category.name}\"")
        }
    }

    fun moveCategoryEntity(category: CategoryEntity, delta: Int) {
        val storeId = category.storeId
        viewModelScope.launch {
            val all = dao.getCategoriesForStore(storeId)
            val siblings = if (category.parentId == null) {
                CategoryHierarchyHelper.mainCategories(all)
            } else {
                CategoryHierarchyHelper.subCategoriesForParent(all, category.parentId)
            }.toMutableList()
            val index = siblings.indexOfFirst { it.id == category.id }
            val target = index + delta
            if (index !in siblings.indices || target !in siblings.indices) return@launch
            val moved = siblings.removeAt(index)
            siblings.add(target, moved)
            siblings.forEachIndexed { idx, cat ->
                if (cat.sortOrder != idx) dao.updateCategory(cat.copy(sortOrder = idx))
            }
        }
    }

    fun applyIndustryTemplate(templateId: String) {
        val storeId = activeStore.value?.id ?: return
        viewModelScope.launch {
            applyIndustryTemplateInternal(storeId, templateId, showToast = true)
        }
    }

    private suspend fun applyIndustryTemplateInternal(storeId: Long, templateId: String, showToast: Boolean) {
        val template = CategoryTemplates.findById(templateId) ?: return
        val existingAll = dao.getCategoriesForStore(storeId)
        val existingMains = CategoryHierarchyHelper.mainCategories(existingAll)

        // Ensure General / Uncategorized exists
        if (existingMains.none { it.name.equals(CategoryTemplates.GENERAL_MAIN, ignoreCase = true) }) {
            dao.insertCategory(
                CategoryEntity(
                    storeId = storeId,
                    name = CategoryTemplates.GENERAL_MAIN,
                    parentId = null,
                    sortOrder = 0,
                    iconName = "category"
                )
            )
        }

        val currentMain = existingMains.firstOrNull { it.name.equals(template.title, ignoreCase = true) }
        val mainId = currentMain?.id ?: dao.insertCategory(
            CategoryEntity(
                storeId = storeId,
                name = template.title,
                parentId = null,
                sortOrder = (existingMains.maxOfOrNull { it.sortOrder } ?: 0) + 1,
                iconName = template.iconName
            )
        )
        addCategory(template.title)

        val existingSubs = CategoryHierarchyHelper.subCategoriesForParent(existingAll, mainId)
        var nextOrder = (existingSubs.maxOfOrNull { it.sortOrder } ?: -1) + 1
        var addedCount = 0
        template.subCategories.forEach { sub ->
            if (existingSubs.none { it.name.equals(sub, ignoreCase = true) }) {
                dao.insertCategory(
                    CategoryEntity(
                        storeId = storeId,
                        name = sub,
                        parentId = mainId,
                        sortOrder = nextOrder++,
                        iconName = template.iconName
                    )
                )
                addedCount++
            }
        }
        if (showToast) {
            showMessage("Loaded \"${template.title}\" ($addedCount sub-categories added)")
        }
    }

    fun addCategory(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val existing = _config.value.customCategories
        if (existing.any { it.equals(trimmed, ignoreCase = true) }) return false
        updateConfig { it.copy(customCategories = existing + trimmed) }
        return true
    }

    fun renameCategory(oldName: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val existing = _config.value.customCategories
        if (existing.any { it.equals(trimmed, ignoreCase = true) && !it.equals(oldName, ignoreCase = true) }) {
            return false
        }
        updateConfig { cfg ->
            cfg.copy(customCategories = cfg.customCategories.map { if (it == oldName) trimmed else it })
        }
        return true
    }

    fun deleteCategory(name: String) {
        updateConfig { cfg ->
            cfg.copy(customCategories = cfg.customCategories.filterNot { it == name })
        }
    }

    fun moveCategory(index: Int, delta: Int) {
        val list = _config.value.customCategories.toMutableList()
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return
        val item = list.removeAt(index)
        list.add(target, item)
        updateConfig { it.copy(customCategories = list) }
    }

    // --- Units CRUD + Reorder ---
    fun addUnit(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val existing = _config.value.customUnits
        if (existing.any { it.equals(trimmed, ignoreCase = true) }) return false
        updateConfig { it.copy(customUnits = existing + trimmed) }
        return true
    }

    fun renameUnit(oldName: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val existing = _config.value.customUnits
        if (existing.any { it.equals(trimmed, ignoreCase = true) && !it.equals(oldName, ignoreCase = true) }) {
            return false
        }
        updateConfig { cfg ->
            cfg.copy(customUnits = cfg.customUnits.map { if (it == oldName) trimmed else it })
        }
        return true
    }

    fun deleteUnit(name: String) {
        updateConfig { cfg ->
            cfg.copy(customUnits = cfg.customUnits.filterNot { it == name })
        }
    }

    fun moveUnit(index: Int, delta: Int) {
        val list = _config.value.customUnits.toMutableList()
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return
        val item = list.removeAt(index)
        list.add(target, item)
        updateConfig { it.copy(customUnits = list) }
    }

    // --- Parties CRUD (Full Vendor Profile) ---
    fun saveParty(
        existingId: Long?,
        name: String,
        type: PartyType,
        phone: String,
        email: String,
        address: String,
        gstNumber: String,
        creditLimitPaise: Long,
        contactPerson: String = "",
        whatsappNumber: String = "",
        suppliedCategoriesCsv: String = "",
        paymentTerms: String = "Cash",
        onSaved: ((PartyEntity) -> Unit)? = null
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            if (existingId == null) {
                val entity = PartyEntity(
                    name = trimmed,
                    type = type,
                    contactPerson = contactPerson.trim(),
                    phone = phone.trim(),
                    whatsappNumber = whatsappNumber.trim().ifBlank { phone.trim() },
                    email = email.trim(),
                    address = address.trim(),
                    gstNumber = gstNumber.trim(),
                    suppliedCategoriesCsv = suppliedCategoriesCsv.trim(),
                    paymentTerms = paymentTerms.ifBlank { "Cash" },
                    creditLimitPaise = creditLimitPaise.coerceAtLeast(0L)
                )
                val newId = dao.insertParty(entity)
                onSaved?.invoke(entity.copy(id = newId))
                showMessage("Party \"$trimmed\" added")
            } else {
                val current = dao.getPartyById(existingId) ?: return@launch
                val updated = current.copy(
                    name = trimmed,
                    type = type,
                    contactPerson = contactPerson.trim(),
                    phone = phone.trim(),
                    whatsappNumber = whatsappNumber.trim().ifBlank { phone.trim() },
                    email = email.trim(),
                    address = address.trim(),
                    gstNumber = gstNumber.trim(),
                    suppliedCategoriesCsv = suppliedCategoriesCsv.trim(),
                    paymentTerms = paymentTerms.ifBlank { "Cash" },
                    creditLimitPaise = creditLimitPaise.coerceAtLeast(0L)
                )
                dao.updateParty(updated)
                onSaved?.invoke(updated)
                showMessage("Party \"$trimmed\" updated")
            }
        }
    }

    fun deleteParty(party: PartyEntity) {
        viewModelScope.launch {
            dao.deleteParty(party)
            showMessage("Deleted \"${party.name}\"")
        }
    }

    // --- Usage Purposes CRUD ---
    fun addUsagePurpose(name: String, isWastage: Boolean) {
        val storeId = activeStore.value?.id ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            dao.insertUsagePurpose(
                UsagePurposeEntity(storeId = storeId, name = trimmed, isWastage = isWastage)
            )
            showMessage("Added \"$trimmed\"")
        }
    }

    fun deleteUsagePurpose(purpose: UsagePurposeEntity) {
        viewModelScope.launch {
            dao.deleteUsagePurpose(purpose)
            showMessage("Removed \"${purpose.name}\"")
        }
    }

    class Factory(
        private val database: AppDatabase,
        private val preferences: AppPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppStateViewModel(
                database = database,
                dao = database.inventoryDao(),
                ledgerEngine = LedgerEngine(database),
                preferences = preferences
            ) as T
        }
    }
}
