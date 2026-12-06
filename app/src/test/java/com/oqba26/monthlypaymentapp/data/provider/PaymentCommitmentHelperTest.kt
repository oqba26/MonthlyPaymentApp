package com.oqba26.monthlypaymentapp.data.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentCommitmentHelperTest {

    @Test
    fun buildDescriptionWithAdjustmentHandlesSurplusAndDeficitAndSwitchesCleanly() {
        val surplusDesc = PaymentCommitmentHelper.buildDescriptionWithAdjustment(
            baseDescription = "پرداخت ماه جاری",
            amount = 400_000.0,
            commitmentAmount = 300_000.0,
        )
        assertTrue(surplusDesc.contains("مازاد بر تعهد"))
        assertFalse(surplusDesc.contains("کسری از تعهد"))

        val deficitDesc = PaymentCommitmentHelper.buildDescriptionWithAdjustment(
            baseDescription = surplusDesc,
            amount = 200_000.0,
            commitmentAmount = 300_000.0,
        )
        assertTrue(deficitDesc.contains("کسری از تعهد"))
        assertFalse(deficitDesc.contains("مازاد بر تعهد"))
        assertEquals(1, Regex("کسری از تعهد").findAll(deficitDesc).count())

        val exactDesc = PaymentCommitmentHelper.buildDescriptionWithAdjustment(
            baseDescription = deficitDesc,
            amount = 300_000.0,
            commitmentAmount = 300_000.0,
        )
        assertEquals("پرداخت ماه جاری", exactDesc)
    }

    @Test
    fun allocateBulkPaymentAmountsDistributesDeficitFromOldestToNewest() {
        val allocated = PaymentCommitmentHelper.allocateBulkPaymentAmounts(
            selectedMonths = listOf(7, 8, 9),
            baseAmountPerMonth = 300_000.0,
            defaultCommitment = 300_000.0,
            monthRemainingAmounts = emptyMap(),
            isDeficitMode = true,
            adjustmentAmount = 100_000.0,
        )

        assertEquals(300_000.0, allocated[7]!!, 0.01)
        assertEquals(300_000.0, allocated[8]!!, 0.01)
        assertEquals(200_000.0, allocated[9]!!, 0.01)
    }

    @Test
    fun allocateBulkPaymentAmountsUsesPerMonthRemainingForPartialMonths() {
        val allocated = PaymentCommitmentHelper.allocateBulkPaymentAmounts(
            selectedMonths = listOf(8, 9),
            baseAmountPerMonth = 300_000.0,
            defaultCommitment = 300_000.0,
            monthRemainingAmounts = mapOf(8 to 100_000.0, 9 to 300_000.0),
            isDeficitMode = true,
            adjustmentAmount = 150_000.0,
        )

        assertEquals(100_000.0, allocated[8]!!, 0.01)
        assertEquals(150_000.0, allocated[9]!!, 0.01)
    }

    @Test
    fun allocateBulkPaymentAmountsAppliesSurplusToNewestMonth() {
        val allocated = PaymentCommitmentHelper.allocateBulkPaymentAmounts(
            selectedMonths = listOf(8, 9),
            baseAmountPerMonth = 300_000.0,
            defaultCommitment = 300_000.0,
            monthRemainingAmounts = mapOf(8 to 100_000.0, 9 to 300_000.0),
            isDeficitMode = false,
            adjustmentAmount = 50_000.0,
        )

        assertEquals(100_000.0, allocated[8]!!, 0.01)
        assertEquals(350_000.0, allocated[9]!!, 0.01)
    }

    @Test
    fun calculateMonthRemainingAndSettledWorkForPartialAndFullPayments() {
        assertEquals(100_000.0, PaymentCommitmentHelper.calculateMonthRemaining(300_000.0, 200_000.0), 0.01)
        assertFalse(PaymentCommitmentHelper.isMonthSettled(300_000.0, 200_000.0, hasAnyPayment = true))
        assertEquals(0.0, PaymentCommitmentHelper.calculateMonthRemaining(300_000.0, 300_000.0), 0.01)
        assertTrue(PaymentCommitmentHelper.isMonthSettled(300_000.0, 300_000.0, hasAnyPayment = true))
    }
}
