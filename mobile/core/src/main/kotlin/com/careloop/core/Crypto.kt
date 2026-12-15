package com.careloop.core

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM. Output is base64url(iv + ciphertext + tag), which the web page opens with WebCrypto. */
object Crypto {
    private val enc = Base64.getUrlEncoder().withoutPadding()
    private val dec = Base64.getUrlDecoder()
    private val random = SecureRandom()

    fun newKey(): String = enc.encodeToString(ByteArray(32).also(random::nextBytes))

    fun seal(plain: String, key: String): String {
        val iv = ByteArray(12).also(random::nextBytes)
        return enc.encodeToString(iv + cipher(Cipher.ENCRYPT_MODE, key, iv).doFinal(plain.toByteArray()))
    }

    fun open(sealed: String, key: String): String {
        val raw = dec.decode(sealed)
        return String(cipher(Cipher.DECRYPT_MODE, key, raw.copyOf(12)).doFinal(raw, 12, raw.size - 12))
    }

    private fun cipher(mode: Int, key: String, iv: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(dec.decode(key), "AES"), GCMParameterSpec(128, iv))
    }
}
