package com.soumen.inventorypro.core.backup

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM/Android password-based AES-256-GCM encryption for local & cloud JSON backups.
 * Uses PBKDF2WithHmacSHA256 (120,000 iterations), random 16-byte salt, random 12-byte IV,
 * and 128-bit GCM authentication tag.
 */
object BackupCrypto {
    private const val PREFIX = "INVPRO_ENC_V1:"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun isEncrypted(payload: String): Boolean = payload.trimStart().startsWith(PREFIX)

    fun encrypt(plaintext: String, password: String): String {
        require(password.isNotEmpty()) { "Password cannot be empty." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val enc = Base64.getEncoder()
        return "$PREFIX${enc.encodeToString(salt)}:${enc.encodeToString(iv)}:${enc.encodeToString(ciphertext)}"
    }

    fun decrypt(envelope: String, password: String): String {
        val trimmed = envelope.trim()
        require(trimmed.startsWith(PREFIX)) { "File is not an encrypted Inventory Pro backup." }
        require(password.isNotEmpty()) { "Password is required to decrypt this backup." }
        val parts = trimmed.removePrefix(PREFIX).split(':')
        require(parts.size == 3) { "Corrupted encrypted backup format." }

        val dec = Base64.getDecoder()
        val salt = dec.decode(parts[0])
        val iv = dec.decode(parts[1])
        val ciphertext = dec.decode(parts[2])
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }
}
