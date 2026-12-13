package com.mobilerun.portal.config

import java.util.Base64

/**
 * Encrypts and decrypts one value. Implementations may throw on any failure;
 * [SecretCodec] turns failures into "no value" so callers never crash.
 */
internal interface SecretCipher {
    /** Returns (iv, ciphertext). [aad] binds the ciphertext to its preference key. */
    fun encrypt(plain: ByteArray, aad: ByteArray): Pair<ByteArray, ByteArray>

    fun decrypt(iv: ByteArray, cipherText: ByteArray, aad: ByteArray): ByteArray
}

/** Stored text format: "enc:v1:<base64 iv>:<base64 ciphertext>". */
internal object SecretEnvelope {
    const val PREFIX = "enc:v1:"

    fun isEnvelope(stored: String): Boolean = stored.startsWith(PREFIX)

    fun encode(iv: ByteArray, cipherText: ByteArray): String {
        val encoder = Base64.getEncoder()
        return PREFIX + encoder.encodeToString(iv) + ":" + encoder.encodeToString(cipherText)
    }

    /** Returns null when [stored] is not a well-formed envelope. */
    fun decode(stored: String): Pair<ByteArray, ByteArray>? {
        if (!isEnvelope(stored)) return null
        val parts = stored.removePrefix(PREFIX).split(":")
        if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) return null
        return try {
            val decoder = Base64.getDecoder()
            decoder.decode(parts[0]) to decoder.decode(parts[1])
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}

/** What reading a stored secret means and what to write back. */
internal sealed class SecretReadResult {
    /** Nothing stored (or an empty value): nothing to write back. */
    object Absent : SecretReadResult()

    /** Already encrypted and readable. */
    data class Decrypted(val value: String) : SecretReadResult()

    /** Old plaintext value: replace the stored text with [envelope]. */
    data class Migrated(val value: String, val envelope: String) : SecretReadResult()

    /** Old plaintext value, but encryption is unavailable right now: keep it as is. */
    data class PlaintextKept(val value: String) : SecretReadResult()

    /** Stored text cannot be decrypted (key lost, corrupted): drop it and treat as no key. */
    object Unreadable : SecretReadResult()
}

/** Pure logic around [SecretCipher]; no Android types, so JVM tests can fake the cipher. */
internal class SecretCodec(private val cipher: SecretCipher) {

    /** Returns the envelope text, or null if encryption failed. */
    fun seal(key: String, plain: String): String? = try {
        val (iv, cipherText) = cipher.encrypt(plain.toByteArray(Charsets.UTF_8), aad(key))
        SecretEnvelope.encode(iv, cipherText)
    } catch (e: Exception) {
        null
    }

    fun read(key: String, stored: String?): SecretReadResult {
        if (stored.isNullOrEmpty()) return SecretReadResult.Absent
        if (!SecretEnvelope.isEnvelope(stored)) {
            val envelope = seal(key, stored)
                ?: return SecretReadResult.PlaintextKept(stored)
            return SecretReadResult.Migrated(stored, envelope)
        }
        val (iv, cipherText) = SecretEnvelope.decode(stored)
            ?: return SecretReadResult.Unreadable
        return try {
            SecretReadResult.Decrypted(
                String(cipher.decrypt(iv, cipherText, aad(key)), Charsets.UTF_8),
            )
        } catch (e: Exception) {
            SecretReadResult.Unreadable
        }
    }

    private fun aad(key: String): ByteArray = key.toByteArray(Charsets.UTF_8)
}
