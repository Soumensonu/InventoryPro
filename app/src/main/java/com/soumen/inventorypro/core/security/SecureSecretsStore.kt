package com.soumen.inventorypro.core.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.soumen.inventorypro.core.ai.GeminiAiService
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore-backed AES-256-GCM encrypted store for user-entered secrets
 * (Gemini API key, Google Cloud OAuth Client ID, Drive access token).
 *
 * Values are never stored in plaintext and never logged.
 */
class SecureSecretsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getGeminiApiKey(): String = getDecrypted(KEY_GEMINI_API_KEY).orEmpty()

    fun setGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) clearGeminiApiKey() else putEncrypted(KEY_GEMINI_API_KEY, trimmed)
    }

    fun clearGeminiApiKey() {
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun hasGeminiApiKey(): Boolean = getGeminiApiKey().isNotBlank()

    fun getGeminiModel(): String =
        GeminiAiService.normalizeModelId(prefs.getString(KEY_GEMINI_MODEL, GeminiAiService.DEFAULT_MODEL))

    fun setGeminiModel(modelId: String) {
        val normalized = GeminiAiService.normalizeModelId(modelId)
        prefs.edit().putString(KEY_GEMINI_MODEL, normalized).apply()
    }

    fun getGoogleOAuthClientId(): String = getDecrypted(KEY_GOOGLE_OAUTH_CLIENT_ID).orEmpty()

    fun setGoogleOAuthClientId(clientId: String) {
        val trimmed = clientId.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_GOOGLE_OAUTH_CLIENT_ID).apply()
        } else {
            putEncrypted(KEY_GOOGLE_OAUTH_CLIENT_ID, trimmed)
        }
    }

    fun getDriveAccessToken(): String = getDecrypted(KEY_DRIVE_ACCESS_TOKEN).orEmpty()

    fun setDriveAccessToken(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) clearDriveAccessToken() else putEncrypted(KEY_DRIVE_ACCESS_TOKEN, trimmed)
    }

    fun clearDriveAccessToken() {
        prefs.edit().remove(KEY_DRIVE_ACCESS_TOKEN).apply()
    }

    fun getOtaRepo(): String =
        prefs.getString(KEY_OTA_REPO, DEFAULT_OTA_REPO).orEmpty().ifBlank { DEFAULT_OTA_REPO }

    fun setOtaRepo(ownerRepo: String) {
        val trimmed = ownerRepo.trim().removePrefix("https://github.com/").trimEnd('/')
        prefs.edit().putString(KEY_OTA_REPO, trimmed.ifBlank { DEFAULT_OTA_REPO }).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun putEncrypted(prefKey: String, plaintext: String) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val encoded = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(cipherBytes, Base64.NO_WRAP)}"
            prefs.edit().putString(prefKey, encoded).apply()
        }.onFailure {
            // Do not fall back to plaintext storage; clear stale entry safely.
            prefs.edit().remove(prefKey).apply()
        }
    }

    private fun getDecrypted(prefKey: String): String? {
        val stored = prefs.getString(prefKey, null) ?: return null
        val parts = stored.split(':', limit = 2)
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "inventory_pro_v2_secure_secrets"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "inventory_pro_v2_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_GEMINI_API_KEY = "enc_gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_selected_model"
        private const val KEY_GOOGLE_OAUTH_CLIENT_ID = "enc_google_oauth_client_id"
        private const val KEY_DRIVE_ACCESS_TOKEN = "enc_drive_access_token"
        private const val KEY_OTA_REPO = "ota_github_repo"

        const val DEFAULT_OTA_REPO = "Soumensonu/InventoryPro"
    }
}
