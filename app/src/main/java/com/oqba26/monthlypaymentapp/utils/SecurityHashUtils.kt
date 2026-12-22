package com.oqba26.monthlypaymentapp.utils

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * ابزار هش‌کردن و بررسی امن رمزها (Master Key و Admin PIN) با نمک تصادفی و مقایسه زمان‌ثابت.
 */
object SecurityHashUtils {
    private const val PREFIX = "sha256:"
    private const val SALT_BYTES = 16
    private val secureRandom = SecureRandom()

    fun isHashed(value: String?): Boolean {
        if (value.isNullOrBlank() || !value.startsWith(PREFIX)) return false
        val parts = value.removePrefix(PREFIX).split(":")
        return parts.size == 2 && parts[0].isNotBlank() && parts[1].length == 64 &&
            parts[0].hexToBytesOrNull() != null && parts[1].hexToBytesOrNull() != null
    }

    fun hashSecret(secret: String): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val saltHex = salt.toHex()
        val digestHex = sha256Bytes(saltHex, secret).toHex()
        return "$PREFIX$saltHex:$digestHex"
    }

    fun verifySecret(input: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank() || !storedHash.startsWith(PREFIX)) return false
        val parts = storedHash.removePrefix(PREFIX).split(":")
        if (parts.size != 2) return false
        val (saltHex, expectedHex) = parts
        if (saltHex.isBlank() || expectedHex.length != 64) return false

        val actualBytes = sha256Bytes(saltHex, input)
        val expectedBytes = expectedHex.hexToBytesOrNull() ?: return false
        return MessageDigest.isEqual(actualBytes, expectedBytes)
    }

    private fun sha256Bytes(saltHex: String, secret: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(saltHex.toByteArray(Charsets.UTF_8))
        digest.update(':'.code.toByte())
        digest.update(secret.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        val out = ByteArray(length / 2)
        for (i in out.indices) {
            val hi = Character.digit(this[i * 2], 16)
            val lo = Character.digit(this[i * 2 + 1], 16)
            if (hi == -1 || lo == -1) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
