package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentCategory
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.utils.getDayBoundsMillis
import com.oqba26.monthlypaymentapp.utils.getYesterdayBoundsMillis
import kotlin.math.abs

data class DailyPaymentEntry(
    val paymentId: String,
    val personId: String,
    val personName: String,
    val amount: Double,
    val paymentMethod: PaymentMethod,
    val timestamp: Long,
    val shamsiMonth: Int,
    val shamsiYear: Int,
    val description: String,
    val receiptVerified: Boolean = false,
    val hasReceiptImage: Boolean = false,
    val isNonCommitted: Boolean = false
)

enum class BankProviderStatus {
    IDLE,
    LOADING,
    AVAILABLE,
    NOT_INSTALLED,
    PERMISSION_DENIED,
    ERROR
}

data class DailyBalanceAndReconciliation(
    val todayTotal: Double = 0.0,
    val todayPosTotal: Double = 0.0,
    val todayCardPostBankTotal: Double = 0.0,
    val todayCardOtherTotal: Double = 0.0,
    val todayCashTotal: Double = 0.0,
    val todayCount: Int = 0,
    val todayPayments: List<DailyPaymentEntry> = emptyList(),
    val yesterdayPosTotal: Double = 0.0,
    val yesterdayPosPayments: List<DailyPaymentEntry> = emptyList(),
    val todaySalaryOtherPosTotal: Double = 0.0,
    val todaySalaryOtherCardPostBankTotal: Double = 0.0,
    val yesterdaySalaryOtherPosTotal: Double = 0.0,
    val yesterdaySalaryOtherPosPayments: List<DailyPaymentEntry> = emptyList(),
    val todayMosquePosTotal: Double = 0.0,
    val todayMosqueCardPostBankTotal: Double = 0.0,
    val yesterdayMosquePosTotal: Double = 0.0,
    val yesterdayMosquePosPayments: List<DailyPaymentEntry> = emptyList(),
    val providerStatus: BankProviderStatus = BankProviderStatus.IDLE,
    val providerError: String? = null,
    val lastSyncedAt: Long? = null,
    val todayShaparakTotal: Double = 0.0,
    val todayShaparakItems: List<PayamHesabIncomeRecord> = emptyList(),
    val todayCardToCardBankTotal: Double = 0.0,
    val todayCardToCardBankItems: List<PayamHesabIncomeRecord> = emptyList(),
    val todayAccountDepositTotal: Double = 0.0,
    val todayAccountDepositItems: List<PayamHesabIncomeRecord> = emptyList(),
    val todayPersonalBankIncomeTotal: Double = 0.0,
    val todayPersonalBankIncomeCount: Int = 0
) {
    /** جمع کل کارتخوان دیروز (حقوق متعهد + غیرمتعهد + مسجد روی دستگاه مشترک) */
    val yesterdayCombinedPosTotal: Double
        get() = yesterdayPosTotal + yesterdaySalaryOtherPosTotal + yesterdayMosquePosTotal

    /** جمع کل کارتخوان امروز (حقوق متعهد + غیرمتعهد + مسجد روی دستگاه مشترک) */
    val todayCombinedPosTotal: Double
        get() = todayPosTotal + todaySalaryOtherPosTotal + todayMosquePosTotal

    /** جمع کل کارت‌به‌کارت پست‌بانک امروز (حقوق متعهد + غیرمتعهد + مسجد) */
    val todayCombinedCardPostBankTotal: Double
        get() = todayCardPostBankTotal + todaySalaryOtherCardPostBankTotal + todayMosqueCardPostBankTotal

    /** مثبت یعنی شاپرک بانک بیشتر از کارتخوان دیروز اپ (حقوق متعهد + غیرمتعهد + مسجد) است؛ منفی یعنی کمتر است. */
    val shaparakVsYesterdayPosDiff: Double
        get() = todayShaparakTotal - yesterdayCombinedPosTotal

    val isShaparakBalanced: Boolean
        get() = abs(shaparakVsYesterdayPosDiff) < 0.5

    /** مثبت یعنی کارت‌به‌کارت بانکی بیشتر از ثبت‌شدهٔ کارت‌به‌کارت پست‌بانک در اپ (حقوق متعهد + غیرمتعهد + مسجد) است. */
    val cardToCardBankVsAppDiff: Double
        get() = todayCardToCardBankTotal - todayCombinedCardPostBankTotal

    val isCardToCardBalanced: Boolean
        get() = abs(cardToCardBankVsAppDiff) < 0.5

    /** فقط وقتی مغایرتی بین پیام‌حساب و اپ وجود داشته باشد true است. */
    val hasBankMismatch: Boolean
        get() = providerStatus == BankProviderStatus.AVAILABLE && (!isShaparakBalanced || !isCardToCardBalanced)

    fun manualPosDiff(manualPosTotal: Double?): Double? =
        manualPosTotal?.let { it - todayCombinedPosTotal }
}

object DailyReconciliationCalculator {

    fun effectivePaymentTimeMillis(payment: PaymentRecord): Long {
        val raw = if ((payment.createdAt ?: 0L) > 0L) payment.createdAt!! else payment.timestamp
        return if (raw in 1L..99_999_999_999L) raw * 1000L else raw
    }

    fun calculate(
        persons: List<Person>,
        payments: List<PaymentRecord>,
        bankIncomes: List<PayamHesabIncomeRecord>,
        providerStatus: BankProviderStatus,
        providerError: String? = null,
        lastSyncedAt: Long? = null,
        nowMillis: Long = System.currentTimeMillis(),
        todayPersonalBankIncomeTotal: Double = 0.0,
        todayPersonalBankIncomeCount: Int = 0
    ): DailyBalanceAndReconciliation {
        val (todayStart, todayEnd) = getDayBoundsMillis(nowMillis)
        val (yesterdayStart, yesterdayEnd) = getYesterdayBoundsMillis(nowMillis)
        val personNames = persons.associateBy({ it.id }, { PaymentCategory.formatPersonDisplayName(it) })

        // لیست‌های اصلی تراز روزانه شامل حقوق متعهد و غیرمتعهد است
        val committedSalaryPayments = payments.filter { it.category == PaymentCategory.SALARY }
        val nonCommittedSalaryPayments = payments.filter { it.category == PaymentCategory.SALARY_OTHER }
        val allSalaryPayments = payments.filter { PaymentCategory.isSalaryFamily(it.category) }
        // مبالغ کارتخوان و کارت پست‌بانک مسجد برای تراز دستگاه مشترک محاسبه می‌شوند
        val mosquePayments = payments.filter { it.category == PaymentCategory.MOSQUE }

        val todayPayments = allSalaryPayments
            .mapNotNull { p ->
                val time = effectivePaymentTimeMillis(p)
                if (time in todayStart until todayEnd) p to time else null
            }
            .sortedByDescending { it.second }
            .map { (p, time) ->
                DailyPaymentEntry(
                    paymentId = p.id,
                    personId = p.personId,
                    personName = personNames[p.personId] ?: "نامشخص",
                    amount = p.amount,
                    paymentMethod = PaymentMethod.fromCode(p.paymentMethod),
                    timestamp = time,
                    shamsiMonth = p.shamsiMonth,
                    shamsiYear = p.shamsiYear,
                    description = p.description.orEmpty(),
                    receiptVerified = p.receiptVerified,
                    hasReceiptImage = !p.receiptImage.isNullOrBlank() || !p.localReceiptImagePath.isNullOrBlank(),
                    isNonCommitted = p.category == PaymentCategory.SALARY_OTHER
                )
            }

        val yesterdayPosPayments = committedSalaryPayments
            .mapNotNull { p ->
                val time = effectivePaymentTimeMillis(p)
                if (time in yesterdayStart until yesterdayEnd &&
                    PaymentMethod.fromCode(p.paymentMethod) == PaymentMethod.POS
                ) {
                    p to time
                } else {
                    null
                }
            }
            .sortedByDescending { it.second }
            .map { (p, time) ->
                DailyPaymentEntry(
                    paymentId = p.id,
                    personId = p.personId,
                    personName = personNames[p.personId] ?: "نامشخص",
                    amount = p.amount,
                    paymentMethod = PaymentMethod.POS,
                    timestamp = time,
                    shamsiMonth = p.shamsiMonth,
                    shamsiYear = p.shamsiYear,
                    description = p.description.orEmpty()
                )
            }

        val yesterdaySalaryOtherPosPayments = nonCommittedSalaryPayments
            .mapNotNull { p ->
                val time = effectivePaymentTimeMillis(p)
                if (time in yesterdayStart until yesterdayEnd &&
                    PaymentMethod.fromCode(p.paymentMethod) == PaymentMethod.POS
                ) {
                    p to time
                } else {
                    null
                }
            }
            .sortedByDescending { it.second }
            .map { (p, time) ->
                DailyPaymentEntry(
                    paymentId = p.id,
                    personId = p.personId,
                    personName = personNames[p.personId] ?: "نامشخص",
                    amount = p.amount,
                    paymentMethod = PaymentMethod.POS,
                    timestamp = time,
                    shamsiMonth = p.shamsiMonth,
                    shamsiYear = p.shamsiYear,
                    description = p.description.orEmpty(),
                    isNonCommitted = true
                )
            }

        val todayMosqueEntries = mosquePayments
            .mapNotNull { p ->
                val time = effectivePaymentTimeMillis(p)
                if (time in todayStart until todayEnd) p to time else null
            }
        val todayMosquePosTotal = todayMosqueEntries
            .filter { (p, _) -> PaymentMethod.fromCode(p.paymentMethod) == PaymentMethod.POS }
            .sumOf { (p, _) -> p.amount }
        val todayMosqueCardPostBankTotal = todayMosqueEntries
            .filter { (p, _) -> PaymentMethod.fromCode(p.paymentMethod) == PaymentMethod.CARD_POSTBANK }
            .sumOf { (p, _) -> p.amount }

        val yesterdayMosquePosPayments = mosquePayments
            .mapNotNull { p ->
                val time = effectivePaymentTimeMillis(p)
                if (time in yesterdayStart until yesterdayEnd &&
                    PaymentMethod.fromCode(p.paymentMethod) == PaymentMethod.POS
                ) {
                    p to time
                } else {
                    null
                }
            }
            .sortedByDescending { it.second }
            .map { (p, time) ->
                DailyPaymentEntry(
                    paymentId = p.id,
                    personId = p.personId,
                    personName = personNames[p.personId] ?: "نامشخص",
                    amount = p.amount,
                    paymentMethod = PaymentMethod.POS,
                    timestamp = time,
                    shamsiMonth = p.shamsiMonth,
                    shamsiYear = p.shamsiYear,
                    description = p.description.orEmpty()
                )
            }
        val yesterdayMosquePosTotal = yesterdayMosquePosPayments.sumOf { it.amount }

        val todayPosTotal = todayPayments.filter { !it.isNonCommitted && it.paymentMethod == PaymentMethod.POS }.sumOf { it.amount }
        val todaySalaryOtherPosTotal = todayPayments.filter { it.isNonCommitted && it.paymentMethod == PaymentMethod.POS }.sumOf { it.amount }
        val todayCardPostBankTotal = todayPayments.filter { !it.isNonCommitted && it.paymentMethod == PaymentMethod.CARD_POSTBANK }.sumOf { it.amount }
        val todaySalaryOtherCardPostBankTotal = todayPayments.filter { it.isNonCommitted && it.paymentMethod == PaymentMethod.CARD_POSTBANK }.sumOf { it.amount }
        val todayCardOtherTotal = todayPayments.filter { it.paymentMethod == PaymentMethod.CARD_OTHER }.sumOf { it.amount }
        val todayCashTotal = todayPayments.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.amount }
        val todayTotal = todayPayments.sumOf { it.amount }
        val yesterdayPosTotal = yesterdayPosPayments.sumOf { it.amount }
        val yesterdaySalaryOtherPosTotal = yesterdaySalaryOtherPosPayments.sumOf { it.amount }

        val validTodayBankIncomes = bankIncomes.filter {
            it.timestamp in todayStart until todayEnd && it.subtype in PayamHesabReader.ALLOWED_SUBTYPES
        }

        val todayShaparakItems = validTodayBankIncomes.filter { it.subtype == PayamHesabReader.SUBTYPE_SHAPARAK }
        val todayCardToCardItems = validTodayBankIncomes.filter { it.subtype == PayamHesabReader.SUBTYPE_CARD_TO_CARD }
        val todayAccountDepositItems = validTodayBankIncomes.filter { it.subtype == PayamHesabReader.SUBTYPE_ACCOUNT_DEPOSIT }

        return DailyBalanceAndReconciliation(
            todayTotal = todayTotal,
            todayPosTotal = todayPosTotal,
            todayCardPostBankTotal = todayCardPostBankTotal,
            todayCardOtherTotal = todayCardOtherTotal,
            todayCashTotal = todayCashTotal,
            todayCount = todayPayments.size,
            todayPayments = todayPayments,
            yesterdayPosTotal = yesterdayPosTotal,
            yesterdayPosPayments = yesterdayPosPayments,
            todaySalaryOtherPosTotal = todaySalaryOtherPosTotal,
            todaySalaryOtherCardPostBankTotal = todaySalaryOtherCardPostBankTotal,
            yesterdaySalaryOtherPosTotal = yesterdaySalaryOtherPosTotal,
            yesterdaySalaryOtherPosPayments = yesterdaySalaryOtherPosPayments,
            todayMosquePosTotal = todayMosquePosTotal,
            todayMosqueCardPostBankTotal = todayMosqueCardPostBankTotal,
            yesterdayMosquePosTotal = yesterdayMosquePosTotal,
            yesterdayMosquePosPayments = yesterdayMosquePosPayments,
            providerStatus = providerStatus,
            providerError = providerError,
            lastSyncedAt = lastSyncedAt,
            todayShaparakTotal = todayShaparakItems.sumOf { it.amountToman },
            todayShaparakItems = todayShaparakItems,
            todayCardToCardBankTotal = todayCardToCardItems.sumOf { it.amountToman },
            todayCardToCardBankItems = todayCardToCardItems,
            todayAccountDepositTotal = todayAccountDepositItems.sumOf { it.amountToman },
            todayAccountDepositItems = todayAccountDepositItems,
            todayPersonalBankIncomeTotal = todayPersonalBankIncomeTotal,
            todayPersonalBankIncomeCount = todayPersonalBankIncomeCount
        )
    }
}
