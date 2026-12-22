package com.oqba26.monthlypaymentapp.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class PocketBaseClientFilterTest {

    @Test
    fun escapeFilterValueEscapesQuotesAndBackslashes() {
        assertEquals("abc-123", PocketBaseClient.escapeFilterValue("abc-123"))
        assertEquals("a\\' OR \\'1\\'=\\'1", PocketBaseClient.escapeFilterValue("a' OR '1'='1"))
        assertEquals("path\\\\to\\\\id\\'", PocketBaseClient.escapeFilterValue("path\\to\\id'"))
    }
}
