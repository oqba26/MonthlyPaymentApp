package com.oqba26.monthlypaymentapp.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHashUtilsTest {

    @Test
    fun hashAndVerifyMatchesOriginalSecretAndRejectsWrongSecret() {
        val hash = SecurityHashUtils.hashSecret("MyStr0ng!Key")

        assertTrue(SecurityHashUtils.isHashed(hash))
        assertTrue(SecurityHashUtils.verifySecret("MyStr0ng!Key", hash))
        assertFalse(SecurityHashUtils.verifySecret("MyStr0ng!key", hash))
        assertFalse(SecurityHashUtils.verifySecret("Admin@2026", hash))
        assertFalse(SecurityHashUtils.verifySecret("", hash))
    }

    @Test
    fun hashUsesRandomSaltPerInvocation() {
        val first = SecurityHashUtils.hashSecret("1234")
        val second = SecurityHashUtils.hashSecret("1234")

        assertNotEquals(first, second)
        assertTrue(SecurityHashUtils.verifySecret("1234", first))
        assertTrue(SecurityHashUtils.verifySecret("1234", second))
    }

    @Test
    fun malformedOrPlaintextValuesAreRejected() {
        assertFalse(SecurityHashUtils.isHashed(null))
        assertFalse(SecurityHashUtils.isHashed(""))
        assertFalse(SecurityHashUtils.isHashed("Admin@2026"))
        assertFalse(SecurityHashUtils.isHashed("sha256:bad:hash"))
        assertFalse(SecurityHashUtils.verifySecret("Admin@2026", "Admin@2026"))
        assertFalse(SecurityHashUtils.verifySecret("abc", "sha256:1234:zzzz"))
    }
}
