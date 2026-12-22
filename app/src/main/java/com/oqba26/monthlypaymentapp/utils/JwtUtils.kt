package com.oqba26.monthlypaymentapp.utils

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream

/**
 * ابزار سبک و بدون وابستگی به API اندروید برای خواندن تاریخ انقضای توکن JWT (PocketBase).
 */
object JwtUtils {
    private val json = Json { ignoreUnknownKeys = true }

    /** پیش‌فرض: تمدید وقتی کمتر از ۵ روز از عمر توکن ۷روزه باقی مانده باشد (تقریباً هر ۴۸ ساعت). */
    const val DEFAULT_REFRESH_WINDOW_MILLIS = 5L * 24 * 60 * 60 * 1000L

    fun extractExpirationMillis(token: String?): Long? {
        if (token.isNullOrBlank()) return null
        val parts = token.split('.')
        if (parts.size != 3) return null
        val payloadBytes = decodeBase64Url(parts[1]) ?: return null
        return try {
            val payloadJson = json.parseToJsonElement(payloadBytes.decodeToString()).jsonObject
            val expSeconds = payloadJson["exp"]?.jsonPrimitive?.longOrNull ?: return null
            expSeconds * 1000L
        } catch (_: Exception) {
            null
        }
    }

    fun shouldRefreshToken(
        token: String?,
        nowMillis: Long = System.currentTimeMillis(),
        minRemainingMillis: Long = DEFAULT_REFRESH_WINDOW_MILLIS,
    ): Boolean {
        val expMillis = extractExpirationMillis(token) ?: return true
        return (expMillis - nowMillis) <= minRemainingMillis
    }

    internal fun decodeBase64Url(input: String): ByteArray? {
        if (input.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream((input.length * 3) / 4 + 1)
        var buffer = 0
        var bitsCollected = 0
        for (ch in input) {
            if (ch == '=') break
            val value = when (ch) {
                in 'A'..'Z' -> ch.code - 'A'.code
                in 'a'..'z' -> ch.code - 'a'.code + 26
                in '0'..'9' -> ch.code - '0'.code + 52
                '-', '+' -> 62
                '_', '/' -> 63
                else -> return null
            }
            buffer = (buffer shl 6) or value
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.write((buffer shr bitsCollected) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
