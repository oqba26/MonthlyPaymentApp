package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.ExpenseType
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.utils.getDayBoundsMillis
import kotlin.math.abs

data class ExpenseReconciliationState(
    val mosqueTodayTotal: Double = 0.0,
    val personalTodayTotal: Double = 0.0,
    val appSharedCardTodayTotal: Double = 0.0,
    val appTodayExpenses: List<ExpenseRecord> = emptyList(),
    val appMosqueTodayCount: Int = 0,
    val appPersonalTodayCount: Int = 0,
    val bankTodayTotal: Double = 0.0,
    val bankPosPurchaseTotal: Double = 0.0,
    val bankCardWithdrawTotal: Double = 0.0,
    val bankAccountWithdrawTotal: Double = 0.0,
    val bankWithdrawals: List<PayamHesabIncomeRecord> = emptyList(),
    val providerStatus: BankProviderStatus = BankProviderStatus.IDLE,
    val providerError: String? = null,
    val lastSyncedAt: Long? = null,
) {
    /** مثبت یعنی برداشت ثبت‌شده در بانک بیشتر از خرج‌کردهای ثبت‌شده در اپ است. */
    val bankVsAppDiff: Double
        get() = bankTodayTotal - appSharedCardTodayTotal

    val isBalanced: Boolean
        get() = abs(bankVsAppDiff) < 0.5

    val hasMismatch: Boolean
        get() = providerStatus == BankProviderStatus.AVAILABLE && !isBalanced
}

object ExpenseReconciliationCalculator {

    private fun effectiveTimeMillis(expense: ExpenseRecord): Long {
        val raw = if ((expense.createdAt ?: 0L) > 0L) expense.createdAt!! else expense.timestamp
        return if (raw in 1L..99_999_999_999L) raw * 1000L else raw
    }

    /**
     * خرج‌کردهایی که از کارت/حساب مشترک (پست‌بانک) خارج شده‌اند و در پیام‌حساب منعکس می‌شوند.
     * خرج‌های نقدی یا کارت سایر بانک‌ها وارد مقایسه با پیام‌حساب پست‌بانک نمی‌شوند.
     */
    private fun isSharedCardExpense(expense: ExpenseRecord): Boolean {
        val method = PaymentMethod.fromCode(expense.paymentMethod)
        return method == PaymentMethod.POS || method == PaymentMethod.CARD_POSTBANK
    }

    fun calculate(
        expenses: List<ExpenseRecord>,
        bankWithdrawals: List<PayamHesabIncomeRecord>,
        providerStatus: BankProviderStatus,
        providerError: String? = null,
        lastSyncedAt: Long? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): ExpenseReconciliationState {
        val (todayStart, todayEnd) = getDayBoundsMillis(nowMillis)

        val todayExpenses = expenses
            .filter { effectiveTimeMillis(it) in todayStart until todayEnd }
            .sortedByDescending { effectiveTimeMillis(it) }

        val mosqueToday = todayExpenses.filter { it.expenseType != ExpenseType.PERSONAL }
        val personalToday = todayExpenses.filter { it.expenseType == ExpenseType.PERSONAL }
        val sharedCardExpenses = todayExpenses.filter(::isSharedCardExpense)

        val validBankWithdrawals = bankWithdrawals
            .filter {
                it.timestamp in todayStart until todayEnd &&
                    it.subtype in PayamHesabReader.ALLOWED_EXPENSE_SUBTYPES &&
                    (it.bankName.isBlank() || it.bankName.contains("پست"))
            }
            .sortedByDescending { it.timestamp }

        val posPurchaseTotal = validBankWithdrawals
            .filter { it.subtype == PayamHesabReader.SUBTYPE_POS_PURCHASE }
            .sumOf { it.amountToman }
        val cardWithdrawTotal = validBankWithdrawals
            .filter { it.subtype == PayamHesabReader.SUBTYPE_CARD_WITHDRAW }
            .sumOf { it.amountToman }
        val accountWithdrawTotal = validBankWithdrawals
            .filter { it.subtype == PayamHesabReader.SUBTYPE_ACCOUNT_WITHDRAW }
            .sumOf { it.amountToman }

        return ExpenseReconciliationState(
            mosqueTodayTotal = mosqueToday.sumOf { it.amount },
            personalTodayTotal = personalToday.sumOf { it.amount },
            appSharedCardTodayTotal = sharedCardExpenses.sumOf { it.amount },
            appTodayExpenses = todayExpenses,
            appMosqueTodayCount = mosqueToday.size,
            appPersonalTodayCount = personalToday.size,
            bankTodayTotal = validBankWithdrawals.sumOf { it.amountToman },
            bankPosPurchaseTotal = posPurchaseTotal,
            bankCardWithdrawTotal = cardWithdrawTotal,
            bankAccountWithdrawTotal = accountWithdrawTotal,
            bankWithdrawals = validBankWithdrawals,
            providerStatus = providerStatus,
            providerError = providerError,
            lastSyncedAt = lastSyncedAt,
        )
    }
}
