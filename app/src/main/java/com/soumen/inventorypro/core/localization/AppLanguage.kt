package com.soumen.inventorypro.core.localization

import kotlinx.serialization.Serializable

@Serializable
enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val isRtl: Boolean = false
) {
    ENGLISH("en", "English", "English", false),
    BENGALI("bn", "বাংলা", "Bengali", false),
    HINDI("hi", "हिन्दी", "Hindi", false),
    MALAYALAM("ml", "മലയാളം", "Malayalam", false),
    TAMIL("ta", "தமிழ்", "Tamil", false),
    TELUGU("te", "తెలుగు", "Telugu", false),
    KANNADA("kn", "ಕನ್ನಡ", "Kannada", false),
    MARATHI("mr", "मराठी", "Marathi", false),
    GUJARATI("gu", "ગુજરાતી", "Gujarati", false),
    PUNJABI("pa", "ਪੰਜਾਬੀ", "Punjabi", false),
    ODIA("or", "ଓଡ଼ିଆ", "Odia", false),
    ASSAMESE("as", "অসমীয়া", "Assamese", false),
    URDU("ur", "اردو", "Urdu", true);

    companion object {
        fun fromCode(code: String): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}
