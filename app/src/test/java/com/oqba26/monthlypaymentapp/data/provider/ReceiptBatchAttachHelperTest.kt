package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.DuplicateReceiptRecord
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.ReceiptData
import com.oqba26.monthlypaymentapp.data.model.ReceiptOcrResponse
import com.oqba26.monthlypaymentapp.ui.components.ReceiptScanUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptBatchAttachHelperTest {

    private fun payment(
        id: String,
        personId: String = "p1",
        category: String = "salary",
        amount: Double = 300_000.0,
        year: Int = 1405,
        month: Int = 9,
        method: String = PaymentMethod.POS.code,
        createdAt: Long = 1_798_648_980_000L,
        verified: Boolean = false,
        rrn: String? = null,
        image: String? = null,
    ) = PaymentRecord(
        id = id,
        personId = personId,
        amount = amount,
        shamsiYear = year,
        shamsiMonth = month,
        timestamp = createdAt,
        createdAt = createdAt,
        paymentMethod = method,
        receiptVerified = verified,
        receiptRrn = rrn,
        receiptImage = image,
        category = category,
    )

    @Test
    fun findUnverifiedPosPayments_filtersAndSortsCorrectly() {
        val list = listOf(
            payment(id = "old_unverified", month = 8, createdAt = 1_000_000L),
            payment(id = "new_unverified_with_img", month = 9, createdAt = 2_000_000L, image = "a.jpg"),
            payment(id = "verified", month = 9, createdAt = 3_000_000L, verified = true),
            payment(id = "card", month = 9, createdAt = 3_000_000L, method = PaymentMethod.CARD_POSTBANK.code),
            payment(id = "other_person", personId = "p2", month = 9, createdAt = 3_000_000L),
            payment(id = "mosque", category = "mosque", month = 9, createdAt = 3_000_000L),
        )
        val result = ReceiptBatchAttachHelper.findUnverifiedPosPayments(list, "p1", "salary")
        assertEquals(listOf("new_unverified_with_img", "old_unverified"), result.map { it.id })
    }

    @Test
    fun findSuggestedSelection_prefersExactSingleLatestMatch() {
        val list = listOf(
            payment(id = "aban", month = 8, amount = 300_000.0, createdAt = 1_798_648_980_000L),
            payment(id = "azar", month = 9, amount = 300_000.0, createdAt = 1_798_648_982_000L),
        )
        val suggested = ReceiptBatchAttachHelper.findSuggestedSelection(list, 300_000.0)
        assertEquals(setOf("azar"), suggested)
    }

    @Test
    fun findSuggestedSelection_matchesSameBatchPair() {
        val list = listOf(
            payment(id = "aban", month = 8, amount = 300_000.0, createdAt = 1_798_648_980_000L),
            payment(id = "azar", month = 9, amount = 300_000.0, createdAt = 1_798_648_982_000L),
            payment(id = "mehr", month = 7, amount = 300_000.0, createdAt = 1_795_000_000_000L),
        )
        val suggested = ReceiptBatchAttachHelper.findSuggestedSelection(list, 600_000.0)
        assertEquals(setOf("aban", "azar"), suggested)
    }

    @Test
    fun findSuggestedSelection_matchesSubsetAcrossDays() {
        val list = listOf(
            payment(id = "p1", month = 9, amount = 200_000.0, createdAt = 1_798_600_000_000L),
            payment(id = "p2", month = 8, amount = 300_000.0, createdAt = 1_798_400_000_000L),
            payment(id = "p3", month = 7, amount = 500_000.0, createdAt = 1_798_100_000_000L),
        )
        val suggested = ReceiptBatchAttachHelper.findSuggestedSelection(list, 700_000.0)
        assertEquals(setOf("p1", "p3"), suggested)
    }

    @Test
    fun findSuggestedSelection_returnsEmptyWhenNoExactMatch() {
        val list = listOf(
            payment(id = "aban", month = 8, amount = 300_000.0),
            payment(id = "azar", month = 9, amount = 300_000.0),
        )
        val suggested = ReceiptBatchAttachHelper.findSuggestedSelection(list, 450_000.0)
        assertTrue(suggested.isEmpty())
    }

    @Test
    fun evaluateBatchReceiptValidation_verifiesMatchingMultiMonthTotal() {
        val aban = payment(id = "aban", month = 8, amount = 300_000.0)
        val azar = payment(id = "azar", month = 9, amount = 300_000.0)
        val scan = ReceiptScanUiState(
            localImagePath = "/tmp/r.jpg",
            response = ReceiptOcrResponse(
                ok = true,
                receipt = ReceiptData(
                    isSuccessful = true,
                    amountRial = 6_000_000L,
                    amountToman = 600_000L,
                    rrn = "123456789012",
                    rrnValid = true,
                ),
            ),
        )
        val summary = ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(scan, listOf(aban, azar))
        assertFalse(summary.hasBlockingError)
        assertTrue(summary.isVerifiedMatch)
    }

    @Test
    fun evaluateBatchReceiptValidation_blocksAmountMismatch() {
        val azar = payment(id = "azar", month = 9, amount = 300_000.0)
        val scan = ReceiptScanUiState(
            localImagePath = "/tmp/r.jpg",
            response = ReceiptOcrResponse(
                ok = true,
                receipt = ReceiptData(
                    isSuccessful = true,
                    amountRial = 6_000_000L,
                    amountToman = 600_000L,
                    rrn = "123456789012",
                    rrnValid = true,
                ),
            ),
        )
        val summary = ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(scan, listOf(azar))
        assertTrue(summary.hasBlockingError)
        assertFalse(summary.isVerifiedMatch)
    }

    @Test
    fun evaluateBatchReceiptValidation_allowsDuplicateInsideSelectedAndBlocksExternal() {
        val aban = payment(id = "aban", month = 8, amount = 300_000.0, rrn = "123456789012")
        val azar = payment(id = "azar", month = 9, amount = 300_000.0)
        val other = payment(id = "other", personId = "p2", month = 9, amount = 600_000.0, rrn = "123456789012")
        val scan = ReceiptScanUiState(
            localImagePath = "/tmp/r.jpg",
            response = ReceiptOcrResponse(
                ok = true,
                isDuplicate = true,
                duplicateRecords = listOf(DuplicateReceiptRecord(id = "aban")),
                receipt = ReceiptData(
                    isSuccessful = true,
                    amountRial = 6_000_000L,
                    amountToman = 600_000L,
                    rrn = "123456789012",
                    rrnValid = true,
                ),
            ),
        )

        val selfSummary = ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(
            scanState = scan,
            selectedPayments = listOf(aban, azar),
            allPaymentsForDuplicateCheck = listOf(aban, azar),
        )
        assertFalse(selfSummary.hasBlockingError)
        assertTrue(selfSummary.isVerifiedMatch)

        val externalSummary = ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(
            scanState = scan,
            selectedPayments = listOf(aban, azar),
            allPaymentsForDuplicateCheck = listOf(aban, azar, other),
        )
        assertTrue(externalSummary.hasBlockingError)
        assertFalse(externalSummary.isVerifiedMatch)
    }

    @Test
    fun evaluateBatchReceiptValidation_blocksFailedTransactionAndUnknownDuplicate() {
        val azar = payment(id = "azar", month = 9, amount = 300_000.0)
        val failedScan = ReceiptScanUiState(
            localImagePath = "/tmp/r.jpg",
            response = ReceiptOcrResponse(
                ok = true,
                receipt = ReceiptData(isSuccessful = false, amountToman = 300_000L),
            ),
        )
        assertTrue(
            ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(failedScan, listOf(azar)).hasBlockingError
        )

        val unknownDupScan = ReceiptScanUiState(
            localImagePath = "/tmp/r.jpg",
            response = ReceiptOcrResponse(
                ok = true,
                isDuplicate = true,
                duplicateRecords = emptyList(),
                receipt = ReceiptData(
                    isSuccessful = true,
                    amountToman = 300_000L,
                    rrn = "999888777666",
                    rrnValid = true,
                ),
            ),
        )
        assertTrue(
            ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(unknownDupScan, listOf(azar)).hasBlockingError
        )
    }

    @Test
    fun evaluateBatchReceiptValidation_allowsOfflineImageWithoutBlocking() {
        val azar = payment(id = "azar", month = 9, amount = 300_000.0)
        val offlineScan = ReceiptScanUiState(
            localImagePath = "/tmp/r.jpg",
            response = null,
            scanError = "آفلاین",
        )
        val summary = ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(offlineScan, listOf(azar))
        assertFalse(summary.hasBlockingError)
        assertFalse(summary.isVerifiedMatch)
        assertEquals(listOf("آفلاین"), summary.warnings)
    }
}
