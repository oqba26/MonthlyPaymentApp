package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.utils.YearMonthPeriod
import com.oqba26.monthlypaymentapp.viewmodel.PersonUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptCardMatcherTest {

    @Test
    fun normalizeCardKey_handlesDifferentFormatsAndPersianDigits() {
        assertEquals("603770_0432", ReceiptCardMatcher.normalizeCardKey("603770******0432"))
        assertEquals("603770_0432", ReceiptCardMatcher.normalizeCardKey("6037-70**-****-0432"))
        assertEquals("603770_0432", ReceiptCardMatcher.normalizeCardKey("۶۰۳۷ ۷۰XX XXXX ۰۴۳۲"))
        assertEquals("603770_0432", ReceiptCardMatcher.normalizeCardKey("\u2066603770••••0432\u2069"))
        assertEquals("603770_0432", ReceiptCardMatcher.normalizeCardKey("6037701234560432"))
    }

    @Test
    fun normalizeCardKey_returnsNullForIncompleteOrBlankCard() {
        assertNull(ReceiptCardMatcher.normalizeCardKey(null))
        assertNull(ReceiptCardMatcher.normalizeCardKey(""))
        assertNull(ReceiptCardMatcher.normalizeCardKey("6037****0432"))
        assertNull(ReceiptCardMatcher.normalizeCardKey("603770****32"))
        assertNull(ReceiptCardMatcher.normalizeCardKey("123456"))
    }

    @Test
    fun findMatchingPersonsByCard_enforcesStrictCategoryAndActiveSeparation() {
        val payments = listOf(
            PaymentRecord(id = "p1", personId = "s1", amount = 300_000.0, shamsiYear = 1405, shamsiMonth = 7, timestamp = 1000L, category = "salary", receiptCard = "603770******0432"),
            PaymentRecord(id = "p2", personId = "s1", amount = 300_000.0, shamsiYear = 1405, shamsiMonth = 8, timestamp = 2000L, category = "salary", receiptCard = "6037-70**-****-0432"),
            PaymentRecord(id = "p3", personId = "s2", amount = 300_000.0, shamsiYear = 1405, shamsiMonth = 8, timestamp = 3000L, category = "salary", receiptCard = "۶۰۳۷۷۰******۰۴۳۲"),
            PaymentRecord(id = "p4", personId = "m1", amount = 500_000.0, shamsiYear = 1405, shamsiMonth = 8, timestamp = 4000L, category = "mosque", receiptCard = "603770******0432"),
            PaymentRecord(id = "p5", personId = "archived", amount = 300_000.0, shamsiYear = 1405, shamsiMonth = 8, timestamp = 5000L, category = "salary", receiptCard = "603770******0432"),
        )

        val salaryMatches = ReceiptCardMatcher.findMatchingPersonsByCard(
            maskedCard = "603770******0432",
            payments = payments,
            activePersonIds = setOf("s1", "s2"),
            category = "salary",
        )
        assertEquals(listOf("s1", "s2"), salaryMatches.map { it.personId })
        assertEquals(2, salaryMatches.first().matchCount)

        val mosqueMatches = ReceiptCardMatcher.findMatchingPersonsByCard(
            maskedCard = "603770******0432",
            payments = payments,
            activePersonIds = setOf("m1"),
            category = "mosque",
        )
        assertEquals(listOf("m1"), mosqueMatches.map { it.personId })
    }

    @Test
    fun shouldOpenBulkDialog_respectsMosqueAndUnpaidPeriods() {
        val multiUnpaid = PersonUiModel(
            id = "p1",
            name = "علی",
            hasPaidThisMonth = false,
            displayOrder = 1L,
            createdAt = 1L,
            debtCount = 2,
            monthlyCommitment = 300_000.0,
            currentMonthRemainingAmount = 300_000.0,
            unpaidPeriods = listOf(YearMonthPeriod(1405, 6), YearMonthPeriod(1405, 7)),
        )

        assertFalse(ReceiptCardMatcher.shouldOpenBulkDialog(multiUnpaid, "mosque", 900_000.0, 300_000.0))
        assertTrue(ReceiptCardMatcher.shouldOpenBulkDialog(multiUnpaid, "salary", 900_000.0, 300_000.0))
        assertFalse(ReceiptCardMatcher.shouldOpenBulkDialog(multiUnpaid, "salary", 300_000.0, 300_000.0))

        val singleUnpaid = multiUnpaid.copy(
            debtCount = 0,
            unpaidPeriods = listOf(YearMonthPeriod(1405, 7)),
        )
        assertFalse(ReceiptCardMatcher.shouldOpenBulkDialog(singleUnpaid, "salary", 400_000.0, 300_000.0))
    }
}
