package com.soumen.inventorypro.core.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.InventoryDao
import com.soumen.inventorypro.core.database.LedgerEngine
import com.soumen.inventorypro.core.database.PartyEntity
import com.soumen.inventorypro.core.database.StoreEntity
import com.soumen.inventorypro.core.database.UsagePurposeEntity
import com.soumen.inventorypro.core.localization.AppLanguage
import com.soumen.inventorypro.core.model.PartyType
import com.soumen.inventorypro.core.model.WorkspaceMode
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

    val currentTheme: AppThemeMode
        get() = AppThemeMode.fromName(_config.value.themeModeName)

    val currentLanguage: AppLanguage
        get() = AppLanguage.fromCode(_config.value.languageCode)

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            database.ensureSeeded()
        }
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

    // --- Categories CRUD + Reorder ---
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

    // --- Parties CRUD ---
    fun saveParty(
        existingId: Long?,
        name: String,
        type: PartyType,
        phone: String,
        email: String,
        address: String,
        gstNumber: String,
        creditLimitPaise: Long
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            if (existingId == null) {
                dao.insertParty(
                    PartyEntity(
                        name = trimmed,
                        type = type,
                        phone = phone.trim(),
                        email = email.trim(),
                        address = address.trim(),
                        gstNumber = gstNumber.trim(),
                        creditLimitPaise = creditLimitPaise.coerceAtLeast(0L)
                    )
                )
                showMessage("Party \"$trimmed\" added")
            } else {
                val current = dao.getPartyById(existingId) ?: return@launch
                dao.updateParty(
                    current.copy(
                        name = trimmed,
                        type = type,
                        phone = phone.trim(),
                        email = email.trim(),
                        address = address.trim(),
                        gstNumber = gstNumber.trim(),
                        creditLimitPaise = creditLimitPaise.coerceAtLeast(0L)
                    )
                )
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
