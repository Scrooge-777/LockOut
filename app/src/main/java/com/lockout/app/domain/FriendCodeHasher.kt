package com.lockout.app.domain

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Stores only a salted SHA-256 hash of the optional Friend Code (A9).
 * Plaintext code is shown once on creation and never persisted.
 */
object FriendCodeHasher {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generateCode(): String {
        val rng = SecureRandom()
        val raw = buildString(8) {
            repeat(8) { append(ALPHABET[rng.nextInt(ALPHABET.length)]) }
        }
        return "${raw.substring(0, 4)}-${raw.substring(4, 8)}"
    }

    fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.toHex()
    }

    fun hash(code: String, saltHex: String): String {
        val normalized = normalize(code)
        val md = MessageDigest.getInstance("SHA-256")
        md.update(saltHex.hexToBytes())
        md.update(normalized.toByteArray(Charsets.UTF_8))
        return md.digest().toHex()
    }

    fun verify(inputCode: String, saltHex: String, expectedHashHex: String): Boolean {
        if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val actual = hash(inputCode, saltHex).hexToBytes()
        val expected = runCatching { expectedHashHex.hexToBytes() }.getOrNull() ?: return false
        return MessageDigest.isEqual(actual, expected)
    }

    private fun normalize(code: String): String =
        code.uppercase().replace("-", "").replace(" ", "").trim()

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray {
        val clean = trim()
        require(clean.length % 2 == 0) { "Invalid hex" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
