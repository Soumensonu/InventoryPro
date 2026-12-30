package com.soumen.inventorypro.core.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CompanyProfile(
    val name: String = "",
    val tagline: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstNumber: String = ""
)

@Serializable
data class FieldVisibilitySettings(
    val showSku: Boolean = true,
    val showPrice: Boolean = true,
    val showDesc: Boolean = true,
    val showMinStock: Boolean = true,
    val showPriceInOrderShare: Boolean = true,
    val allowNegativeStock: Boolean = false,
    val requireApprovalForAudit: Boolean = false,
    val requireMrApproval: Boolean = false
)

@Serializable
data class PdfColumnSettings(
    val showSku: Boolean = true,
    val showQty: Boolean = true,
    val showUnit: Boolean = true,
    val showCost: Boolean = false,
    val showPrice: Boolean = true,
    val showTax: Boolean = true,
    val showTotal: Boolean = true
)

@Serializable
data class AppConfigState(
    val themeModeName: String = "SYSTEM",
    val languageCode: String = "en",
    val activeStoreId: Long = 1L,
    val companyProfile: CompanyProfile = CompanyProfile(),
    val customCategories: List<String> = AppPreferences.DEFAULT_CATEGORIES,
    val customUnits: List<String> = AppPreferences.DEFAULT_UNITS,
    val fieldVisibility: FieldVisibilitySettings = FieldVisibilitySettings(),
    val pdfColumns: PdfColumnSettings = PdfColumnSettings(),
    val hasCompletedOnboarding: Boolean = false
)

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): AppConfigState {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return AppConfigState()
        return runCatching {
            json.decodeFromString<AppConfigState>(raw)
        }.getOrDefault(AppConfigState())
    }

    fun save(state: AppConfigState) {
        val encoded = runCatching { json.encodeToString(state) }.getOrNull() ?: return
        prefs.edit().putString(KEY_CONFIG, encoded).apply()
    }

    companion object {
        private const val PREFS_NAME = "inventory_pro_v2_prefs"
        private const val KEY_CONFIG = "app_config_json"

        val DEFAULT_CATEGORIES = listOf(
            "General",
            "Groceries",
            "Dairy",
            "Beverages",
            "Spices",
            "Packaging",
            "Cleaning",
            "Electronics"
        )

        val DEFAULT_UNITS = listOf(
            "pcs",
            "kg",
            "g",
            "L",
            "ml",
            "box",
            "pack",
            "carton",
            "dozen"
        )
    }
}
