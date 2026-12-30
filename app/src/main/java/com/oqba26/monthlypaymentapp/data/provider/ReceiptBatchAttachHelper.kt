package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.ui.components.ReceiptScanUiState
import com.oqba26.monthlypaymentapp.ui.components.ReceiptValidationSummary
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.getDayBoundsMillis
import kotlin.math.abs

object ReceiptBatchAttachHelper {
    private const val AMOUNT_EPSILON = 0.5
    private const val SAME_BATCH_WINDOW_MS = 5 * 60 * 1000L
    private const val MAX_SUBSET_CANDIDATES = 12

    fun findUnverifiedPosPayments(
        payments: List<PaymentRecord>,
        personId: String,
        category: String,
    ): List<PaymentRecord> {
        return payments
            .filter { p ->
                p.personId == personId &&
                    p.category == category &&
                    PaymentMethod.fromCode(p.paymentMethod) == PaymentMethod.POS &&
                    !p.receiptVerified
            }
            .sortedWith(
                compareByDescending<PaymentRecord> {
                    DailyReconciliationCalculator.effectivePaymentTimeMillis(it)
                }
                    .thenByDescending { it.shamsiYear }
                    .thenByDescending { it.shamsiMonth }
            )
    }

    /**
     * سعی می‌کند بهترین ترکیب دقیق از پرداخت‌های بدون رسیدِ کارتخوان را پیدا کند که جمع‌شان
     * دقیقاً برابر مبلغ رسید باشد:
     * ۱. یک پرداخت تکی جدیدترین با مبلغ برابر
     * ۲. گروهی از پرداخت‌های ثبت‌شده در یک لحظه/روز واحد (مثل ثبت دو ماه آبان+آذر همزمان)
     * ۳. هر زیرمجموعه‌ای از جدیدترین پرداخت‌ها (تا سقف ۱۲ مورد) با جمع دقیقاً برابر
     */
    fun findSuggestedSelection(
        candidates: List<PaymentRecord>,
        receiptAmountToman: Double?,
    ): Set<String> {
        if (candidates.isEmpty() || receiptAmountToman == null || receiptAmountToman <= 0.0) {
            return emptySet()
        }

        val sortedByTime = candidates.sortedByDescending {
            DailyReconciliationCalculator.effectivePaymentTimeMillis(it)
        }

        // ۱. تطابق دقیق تک‌پرداخت (جدیدترین)
        sortedByTime.firstOrNull { abs(it.amount - receiptAmountToman) <= AMOUNT_EPSILON }
            ?.let { return setOf(it.id) }

        // ۲. گروه پرداخت‌های یک نوبت ثبت (اختلاف زمانی کمتر از ۵ دقیقه)
        val clusters = mutableListOf<MutableList<PaymentRecord>>()
        for (payment in sortedByTime) {
            val t = DailyReconciliationCalculator.effectivePaymentTimeMillis(payment)
            val matchingCluster = clusters.firstOrNull { cluster ->
                val refTime = DailyReconciliationCalculator.effectivePaymentTimeMillis(cluster.first())
                abs(refTime - t) <= SAME_BATCH_WINDOW_MS
            }
            if (matchingCluster != null) {
                matchingCluster.add(payment)
            } else {
                clusters.add(mutableListOf(payment))
            }
        }
        clusters.firstOrNull { cluster ->
            cluster.size > 1 && abs(cluster.sumOf { it.amount } - receiptAmountToman) <= AMOUNT_EPSILON
        }?.let { cluster ->
            return cluster.map { it.id }.toSet()
        }

        // ۳. گروه پرداخت‌های یک روز واحد
        val byDay = sortedByTime.groupBy { p ->
            getDayBoundsMillis(DailyReconciliationCalculator.effectivePaymentTimeMillis(p)).first
        }
        byDay.values.firstOrNull { dayList ->
            dayList.size > 1 && abs(dayList.sumOf { it.amount } - receiptAmountToman) <= AMOUNT_EPSILON
        }?.let { dayList ->
            return dayList.map { it.id }.toSet()
        }

        // ۴. جستجوی زیرمجموعه دقیق در بین جدیدترین موارد
        val limited = sortedByTime.take(MAX_SUBSET_CANDIDATES)
        findExactSubsetIds(limited, receiptAmountToman)?.let { return it }

        return emptySet()
    }

    private fun findExactSubsetIds(
        items: List<PaymentRecord>,
        target: Double,
    ): Set<String>? {
        val chosen = mutableListOf<String>()

        fun dfs(index: Int, currentSum: Double): Boolean {
            if (chosen.isNotEmpty() && abs(currentSum - target) <= AMOUNT_EPSILON) {
                return true
            }
            if (index >= items.size || currentSum - target > AMOUNT_EPSILON) {
                return false
            }
            val item = items[index]
            if (item.amount > 0.0) {
                chosen.add(item.id)
                if (dfs(index + 1, currentSum + item.amount)) return true
                chosen.removeAt(chosen.lastIndex)
            }
            return dfs(index + 1, currentSum)
        }

        return if (dfs(0, 0.0)) chosen.toSet() else null
    }

    fun evaluateBatchReceiptValidation(
        scanState: ReceiptScanUiState,
        selectedPayments: List<PaymentRecord>,
        allPaymentsForDuplicateCheck: List<PaymentRecord> = emptyList(),
    ): ReceiptValidationSummary {
        val resp = scanState.response ?: return ReceiptValidationSummary(
            blockingErrors = emptyList(),
            warnings = if (scanState.scanError != null) listOf(scanState.scanError) else emptyList(),
            isVerifiedMatch = false,
        )
        val receipt = resp.receipt ?: return ReceiptValidationSummary(
            blockingErrors = emptyList(),
            warnings = resp.warnings,
            isVerifiedMatch = false,
        )

        val selectedIds = selectedPayments.map { it.id }.toSet()
        val selectedTotal = selectedPayments.sumOf { it.amount }
        val blocking = mutableListOf<String>()
        val warns = resp.warnings.toMutableList()

        if (receipt.isSuccessful == false) {
            blocking.add("تراکنش ناموفق بوده است؛ ثبت این رسید مجاز نیست.")
        }

        val rrn = receipt.rrn?.takeIf { it.isNotBlank() && receipt.rrnValid }
        val hasExternalServerDuplicate = resp.duplicateRecords.any { rec ->
            val recId = rec.id
            recId == null || recId !in selectedIds
        }
        val hasExternalLocalDuplicate = rrn != null && allPaymentsForDuplicateCheck.any { p ->
            p.receiptRrn == rrn && p.id !in selectedIds
        }
        val isUnknownDuplicate = resp.isDuplicate && resp.duplicateRecords.isEmpty() && !hasExternalLocalDuplicate

        if (hasExternalServerDuplicate || hasExternalLocalDuplicate || isUnknownDuplicate) {
            blocking.add("این شماره مرجع قبلاً برای پرداخت دیگری ثبت شده است (جلوگیری از ثبت تکراری).")
        } else if (resp.isDuplicate) {
            // همه موارد تکراری فقط متعلق به همین پرداخت‌های انتخاب‌شده هستند
            warns.removeAll { it.contains("تکراری") }
        }

        val receiptToman = receipt.amountToman
        if (receiptToman != null && selectedPayments.isNotEmpty() && abs(receiptToman.toDouble() - selectedTotal) > AMOUNT_EPSILON) {
            blocking.add(
                "مبلغ رسید (${formatNumberAsPersian(receiptToman.toDouble())} تومان) با جمع پرداخت‌های انتخابی (${formatNumberAsPersian(selectedTotal)} تومان) برابر نیست."
            )
        }

        val isVerified = blocking.isEmpty() &&
            selectedPayments.isNotEmpty() &&
            receipt.isSuccessful == true &&
            receiptToman != null &&
            abs(receiptToman.toDouble() - selectedTotal) <= AMOUNT_EPSILON

        return ReceiptValidationSummary(
            blockingErrors = blocking,
            warnings = warns.distinct(),
            isVerifiedMatch = isVerified,
        )
    }
}
