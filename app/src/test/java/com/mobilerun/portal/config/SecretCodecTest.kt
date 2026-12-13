package com.mobilerun.portal.config

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretCodecTest {

    private val cipher = FakeSecretCipher()
    private val codec = SecretCodec(cipher)

    @Test
    fun envelope_encodeThenDecode_returnsSameBytes() {
        // given
        val iv = byteArrayOf(1, 2, 3)
        val cipherText = byteArrayOf(9, 8, 7, 6)

        // when
        val encoded = SecretEnvelope.encode(iv, cipherText)
        val decoded = SecretEnvelope.decode(encoded)

        // then
        assertTrue(encoded.startsWith("enc:v1:"))
        assertArrayEquals(iv, decoded!!.first)
        assertArrayEquals(cipherText, decoded.second)
    }

    @Test
    fun envelope_decodeMalformed_returnsNull() {
        // given
        val malformed = listOf("enc:v1:", "enc:v1:AQID", "enc:v1::AQID", "enc:v1:@@:AQID", "enc:v1:a:b:c")

        // when
        val results = malformed.map { SecretEnvelope.decode(it) }

        // then
        results.forEach { assertNull(it) }
    }

    @Test
    fun envelope_plainToken_isNotEnvelope() {
        // given
        val plain = "codi-connection-key"

        // when
        val isEnvelope = SecretEnvelope.isEnvelope(plain)

        // then
        assertFalse(isEnvelope)
        assertNull(SecretEnvelope.decode(plain))
    }

    @Test
    fun read_nothingStored_isAbsent() {
        // given
        val stored: String? = null

        // when
        val result = codec.read("k", stored)

        // then
        assertEquals(SecretReadResult.Absent, result)
        assertEquals(SecretReadResult.Absent, codec.read("k", ""))
    }

    @Test
    fun read_sealedValue_decryptsToOriginal() {
        // given
        val envelope = codec.seal("k", "secret-1")!!

        // when
        val result = codec.read("k", envelope)

        // then
        assertNotEquals("secret-1", envelope)
        assertEquals(SecretReadResult.Decrypted("secret-1"), result)
    }

    @Test
    fun read_plaintext_migratesToEnvelope() {
        // given
        val stored = "old-plain-key"

        // when
        val result = codec.read("k", stored)

        // then
        result as SecretReadResult.Migrated
        assertEquals("old-plain-key", result.value)
        assertEquals(SecretReadResult.Decrypted("old-plain-key"), codec.read("k", result.envelope))
    }

    @Test
    fun read_plaintextWhileKeystoreDown_keepsPlaintext() {
        // given
        cipher.failEncrypt = true

        // when
        val result = codec.read("k", "old-plain-key")

        // then
        assertEquals(SecretReadResult.PlaintextKept("old-plain-key"), result)
        assertNull(codec.seal("k", "x"))
    }

    @Test
    fun read_envelopeWithLostKey_isUnreadable() {
        // given
        val envelope = codec.seal("k", "secret-1")!!
        cipher.failDecrypt = true

        // when
        val result = codec.read("k", envelope)

        // then
        assertEquals(SecretReadResult.Unreadable, result)
    }

    @Test
    fun read_corruptEnvelope_isUnreadable() {
        // given
        val corrupt = "enc:v1:not-base64!:also-bad"

        // when
        val result = codec.read("k", corrupt)

        // then
        assertEquals(SecretReadResult.Unreadable, result)
    }
}
