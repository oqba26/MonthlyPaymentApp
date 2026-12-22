package com.oqba26.monthlypaymentapp.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JwtUtilsTest {

    private fun fakeJwt(payloadJson: String): String {
        val header = encodeBase64Url("""{"alg":"HS256","typ":"JWT"}""".encodeToByteArray())
        val payload = encodeBase64Url(payloadJson.encodeToByteArray())
        return "$header.$payload.sig"
    }

    private fun encodeBase64Url(bytes: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val sb = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

            sb.append(alphabet[b0 ushr 2])
            sb.append(alphabet[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (hasB1) sb.append(alphabet[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            if (hasB2) sb.append(alphabet[b2 and 0x3F])
            i += 3
        }
        return sb.toString()
    }

    @Test
    fun extractExpirationMillisParsesValidJwtWithoutPadding() {
        val expSec = 1_800_000_000L
        val token = fakeJwt("""{"id":"u1","exp":$expSec,"type":"auth"}""")

        assertEquals(expSec * 1000L, JwtUtils.extractExpirationMillis(token))
    }

    @Test
    fun shouldRefreshTokenHandlesFreshNearExpiryAndExpiredTokens() {
        val nowMs = 1_700_000_000_000L
        val sevenDaysMs = 7L * 24 * 60 * 60 * 1000L
        val freshExpSec = (nowMs + sevenDaysMs) / 1000L
        val nearExpSec = (nowMs + 2L * 24 * 60 * 60 * 1000L) / 1000L
        val expiredSec = (nowMs - 60_000L) / 1000L

        assertFalse(JwtUtils.shouldRefreshToken(fakeJwt("""{"exp":$freshExpSec}"""), nowMillis = nowMs))
        assertTrue(JwtUtils.shouldRefreshToken(fakeJwt("""{"exp":$nearExpSec}"""), nowMillis = nowMs))
        assertTrue(JwtUtils.shouldRefreshToken(fakeJwt("""{"exp":$expiredSec}"""), nowMillis = nowMs))
    }

    @Test
    fun malformedTokensReturnNullExpirationAndTriggerRefreshCheck() {
        assertNull(JwtUtils.extractExpirationMillis(null))
        assertNull(JwtUtils.extractExpirationMillis("not-a-jwt"))
        assertNull(JwtUtils.extractExpirationMillis("a.!!!.c"))
        assertTrue(JwtUtils.shouldRefreshToken("not-a-jwt"))
    }
}
