package com.soumen.inventorypro.core.security

import java.security.MessageDigest

/**
 * SHA-256 PIN hashing and constant-time comparison helper for Manager PIN overrides.
 */
object PinHasher {

    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(pin.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank() || pin.isBlank()) return false
        val computed = hashPin(pin).toByteArray(Charsets.UTF_8)
        val expected = storedHash.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(computed, expected)
    }
}
