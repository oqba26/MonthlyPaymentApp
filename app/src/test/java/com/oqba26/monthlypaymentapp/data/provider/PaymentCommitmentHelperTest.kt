package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.utils.YearMonthPeriod
import com.oqba26.monthlypaymentapp.utils.decodeCommitmentHistory
import com.oqba26.monthlypaymentapp.utils.encodeCommitmentHistory
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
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

    @Test
    fun computeUnpaidPeriodsClampsBefore1405AndCarries1405DebtsInto1406() {
        val payments = listOf(
            // Paid 1405/01 through 1405/11 completely at 200k; 1405/12 is partial (100k paid)
            *(1..11).map { m ->
                PaymentRecord(
                    id = "p-1405-$m",
                    personId = "p1",
                    amount = 200_000.0,
                    shamsiYear = 1405,
                    shamsiMonth = m,
                    category = "salary",
                )
            }.toTypedArray(),
            PaymentRecord(
                id = "p-1405-12",
                personId = "p1",
                amount = 100_000.0,
                shamsiYear = 1405,
                shamsiMonth = 12,
                category = "salary",
            ),
        )

        val history = mapOf(
            140501 to 200_000.0,
            140601 to 300_000.0,
        )

        val calc = PaymentCommitmentHelper.computeUnpaidPeriods(
            personId = "p1",
            personStartYear = 1404, // Should be clamped to 1405/01 (no 1404 debt!)
            personStartMonth = 1,
            personMonthlyCommitment = 0.0,
            category = "salary",
            targetYear = 1406,
            targetMonth = 1,
            defaultAmount = 300_000.0,
            commitmentHistory = history,
            allPayments = payments,
        )

        assertEquals(2, calc.debtCount)
        assertEquals(listOf(YearMonthPeriod(1405, 12), YearMonthPeriod(1406, 1)), calc.unpaidPeriods)
        assertEquals(100_000.0, calc.unpaidPeriodRemainingAmounts[140512]!!, 0.01)
        assertEquals(300_000.0, calc.unpaidPeriodRemainingAmounts[140601]!!, 0.01)
        assertEquals(400_000.0, calc.totalDebtAmount, 0.01)
        assertTrue(calc.unpaidMonthsNames[0].contains("اسفند"))
        assertTrue(calc.unpaidMonthsNames[0].contains("۱۴۰۵"))
        assertTrue(calc.unpaidMonthsNames[0].contains("باقیمانده"))
        assertTrue(calc.unpaidMonthsNames[1].contains("فروردین"))
        assertTrue(calc.unpaidMonthsNames[1].contains("۱۴۰۶"))
    }

    @Test
    fun commitmentHistoryRoundTripsAndProtectsPriorMonthsFromRateIncreases() {
        val history = mapOf(
            140501 to 200_000.0,
            140509 to 300_000.0,
        )
        val encoded = encodeCommitmentHistory(history)
        val decoded = decodeCommitmentHistory(encoded)
        assertEquals(history, decoded)

        assertEquals(
            200_000.0,
            PaymentCommitmentHelper.resolveCommitmentForPeriod(1405, 8, 0.0, 300_000.0, decoded),
            0.01
        )
        assertEquals(
            300_000.0,
            PaymentCommitmentHelper.resolveCommitmentForPeriod(1405, 9, 0.0, 300_000.0, decoded),
            0.01
        )
        assertEquals(
            300_000.0,
            PaymentCommitmentHelper.resolveCommitmentForPeriod(1406, 2, 0.0, 300_000.0, decoded),
            0.01
        )
    }

    @Test
    fun allocateBulkPeriodAmountsHandlesCrossYearPeriodsAndMatchesExpectedTotal() {
        val periods = listOf(YearMonthPeriod(1405, 12), YearMonthPeriod(1406, 1))
        val (allocated, expected) = PaymentCommitmentHelper.allocateBulkPeriodAmounts(
            selectedPeriods = periods,
            baseAmountPerMonth = 300_000.0,
            defaultCommitment = 300_000.0,
            periodRemainingAmounts = mapOf(140512 to 100_000.0, 140601 to 300_000.0),
            periodCommitmentAmounts = mapOf(140512 to 200_000.0, 140601 to 300_000.0),
            isDeficitMode = true,
            adjustmentAmount = 50_000.0,
        )
        assertEquals(400_000.0, expected, 0.01)
        assertEquals(100_000.0, allocated[140512]!!, 0.01)
        assertEquals(250_000.0, allocated[140601]!!, 0.01)

        // When user overrides base amount per month, expectedTotal matches the overridden targets
        val (overrideAllocated, overrideExpected) = PaymentCommitmentHelper.allocateBulkPeriodAmounts(
            selectedPeriods = periods,
            baseAmountPerMonth = 250_000.0,
            defaultCommitment = 300_000.0,
            periodRemainingAmounts = mapOf(140512 to 100_000.0, 140601 to 300_000.0),
            isDeficitMode = false,
            adjustmentAmount = 0.0,
        )
        assertEquals(500_000.0, overrideExpected, 0.01)
        assertEquals(250_000.0, overrideAllocated[140512]!!, 0.01)
        assertEquals(250_000.0, overrideAllocated[140601]!!, 0.01)
    }

    @Test
    fun formatNumberAsPersianRoundsDecimalsInsteadOfTruncating() {
        val rounded = formatNumberAsPersian(199999.9)
        assertEquals("۲۰۰٬۰۰۰", rounded)
        val half = formatNumberAsPersian(0.5)
        assertEquals("۱", half)
    }
}
