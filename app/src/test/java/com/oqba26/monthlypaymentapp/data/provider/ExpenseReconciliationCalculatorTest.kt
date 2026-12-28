package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.ExpenseType
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.utils.getDayBoundsMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseReconciliationCalculatorTest {

    @Test
    fun calculatesSharedCardBalanceExcludingCashAndOtherCard() {
        val now = System.currentTimeMillis()
        val (todayStart, _) = getDayBoundsMillis(now)
        val ts = todayStart + 10_000L

        val expenses = listOf(
            ExpenseRecord(
                id = "e1",
                title = "قبض برق مسجد",
                amount = 150_000.0,
                expenseType = ExpenseType.MOSQUE,
                paymentMethod = PaymentMethod.CARD_POSTBANK.code,
                timestamp = ts,
            ),
            ExpenseRecord(
                id = "e2",
                title = "خرید شخصی",
                amount = 50_000.0,
                expenseType = ExpenseType.PERSONAL,
                paymentMethod = PaymentMethod.POS.code,
                timestamp = ts,
            ),
            ExpenseRecord(
                id = "e3",
                title = "نقدی مسجد",
                amount = 80_000.0,
                expenseType = ExpenseType.MOSQUE,
                paymentMethod = PaymentMethod.CASH.code,
                timestamp = ts,
            ),
        )
        val bank = listOf(
            PayamHesabIncomeRecord(
                id = 1L,
                bankName = "پست بانک",
                amountRial = 1_500_000L,
                amountToman = 150_000.0,
                subtype = PayamHesabReader.SUBTYPE_CARD_WITHDRAW,
                timestamp = ts,
                title = "برداشت از کارت",
                rawMessage = "",
            ),
            PayamHesabIncomeRecord(
                id = 2L,
                bankName = "پست بانک",
                amountRial = 500_000L,
                amountToman = 50_000.0,
                subtype = PayamHesabReader.SUBTYPE_POS_PURCHASE,
                timestamp = ts,
                title = "خرید با کارت",
                rawMessage = "",
            ),
        )

        val state = ExpenseReconciliationCalculator.calculate(
            expenses = expenses,
            bankWithdrawals = bank,
            providerStatus = BankProviderStatus.AVAILABLE,
            nowMillis = now,
        )

        assertEquals(230_000.0, state.mosqueTodayTotal, 0.01)
        assertEquals(50_000.0, state.personalTodayTotal, 0.01)
        assertEquals(200_000.0, state.appSharedCardTodayTotal, 0.01)
        assertEquals(200_000.0, state.bankTodayTotal, 0.01)
        assertTrue(state.isBalanced)
        assertFalse(state.hasMismatch)
    }

    @Test
    fun detectsMismatchWhenBankWithdrawalExceedsAppExpenses() {
        val now = System.currentTimeMillis()
        val (todayStart, _) = getDayBoundsMillis(now)
        val ts = todayStart + 20_000L

        val expenses = listOf(
            ExpenseRecord(
                id = "e1",
                title = "خرید مسجد",
                amount = 100_000.0,
                expenseType = ExpenseType.MOSQUE,
                paymentMethod = PaymentMethod.POS.code,
                timestamp = ts,
            ),
        )
        val bank = listOf(
            PayamHesabIncomeRecord(
                id = 1L,
                bankName = "پست بانک",
                amountRial = 1_400_000L,
                amountToman = 140_000.0,
                subtype = PayamHesabReader.SUBTYPE_POS_PURCHASE,
                timestamp = ts,
                title = "خرید با کارت",
                rawMessage = "",
            ),
        )

        val state = ExpenseReconciliationCalculator.calculate(
            expenses = expenses,
            bankWithdrawals = bank,
            providerStatus = BankProviderStatus.AVAILABLE,
            nowMillis = now,
        )

        assertFalse(state.isBalanced)
        assertTrue(state.hasMismatch)
        assertEquals(40_000.0, state.bankVsAppDiff, 0.01)
    }
}
