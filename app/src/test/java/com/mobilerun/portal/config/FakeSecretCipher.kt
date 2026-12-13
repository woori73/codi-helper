package com.mobilerun.portal.config

/** Reversible stand-in for the keystore cipher in JVM tests. */
internal class FakeSecretCipher : SecretCipher {
    var failEncrypt = false
    var failDecrypt = false

    override fun encrypt(plain: ByteArray, aad: ByteArray): Pair<ByteArray, ByteArray> {
        if (failEncrypt) throw IllegalStateException("keystore unavailable")
        return IV to xor(plain, aad)
    }

    override fun decrypt(iv: ByteArray, cipherText: ByteArray, aad: ByteArray): ByteArray {
        if (failDecrypt || !iv.contentEquals(IV)) throw IllegalStateException("key lost")
        return xor(cipherText, aad)
    }

    private fun xor(data: ByteArray, aad: ByteArray): ByteArray =
        ByteArray(data.size) { i -> (data[i].toInt() xor aad[i % aad.size].toInt() xor 0x5A).toByte() }

    companion object {
        val IV = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
    }
}
