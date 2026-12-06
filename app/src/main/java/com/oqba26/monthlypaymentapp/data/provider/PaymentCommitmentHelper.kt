package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import kotlin.math.abs

object PaymentCommitmentHelper {

    private const val EPSILON = 0.5

    private val SURPLUS_TAG_REGEX =
        Regex("(?:\\s*[|\\-]\\s*)?[0-9\u0660-\u0669\u06F0-\u06F9٬,]+\\s*تومان مازاد بر تعهد")
    private val DEFICIT_TAG_REGEX =
        Regex("(?:\\s*[|\\-]\\s*)?[0-9\u0660-\u0669\u06F0-\u06F9٬,]+\\s*تومان کسری از تعهد")

    private val SURPLUS_AMOUNT_REGEX =
        Regex("([0-9\u0660-\u0669\u06F0-\u06F9٬,]+)\\s*تومان مازاد بر تعهد")
    private val DEFICIT_AMOUNT_REGEX =
        Regex("([0-9\u0660-\u0669\u06F0-\u06F9٬,]+)\\s*تومان کسری از تعهد")

    fun buildDescriptionWithAdjustment(
        baseDescription: String,
        amount: Double,
        commitmentAmount: Double,
    ): String {
        val cleaned = baseDescription
            .replace(SURPLUS_TAG_REGEX, "")
            .replace(DEFICIT_TAG_REGEX, "")
            .trim()

        if (commitmentAmount <= 0.0 || amount <= 0.0) {
            return cleaned
        }

        return when {
            amount > commitmentAmount + EPSILON -> {
                val surplus = amount - commitmentAmount
                val tag = "${formatNumberAsPersian(surplus)} تومان مازاد بر تعهد"
                if (cleaned.isBlank()) tag else "$cleaned - $tag"
            }
            amount + EPSILON < commitmentAmount -> {
                val deficit = commitmentAmount - amount
                val tag = "${formatNumberAsPersian(deficit)} تومان کسری از تعهد"
                if (cleaned.isBlank()) tag else "$cleaned - $tag"
            }
            else -> cleaned
        }
    }

    fun extractSurplusAmount(description: String?): Double? =
        extractTaggedAmount(description, SURPLUS_AMOUNT_REGEX)

    fun extractDeficitAmount(description: String?): Double? =
        extractTaggedAmount(description, DEFICIT_AMOUNT_REGEX)

    private fun extractTaggedAmount(description: String?, regex: Regex): Double? {
        if (description.isNullOrBlank()) return null
        val match = regex.find(description) ?: return null
        val digits = normalizeDigits(match.groupValues[1])
            .replace("٬", "")
            .replace(",", "")
        return digits.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    fun calculateMonthRemaining(commitmentAmount: Double, paidAmount: Double): Double {
        if (commitmentAmount <= 0.0) return 0.0
        val remaining = commitmentAmount - paidAmount
        return if (remaining > EPSILON) remaining else 0.0
    }

    fun isMonthSettled(
        commitmentAmount: Double,
        paidAmount: Double,
        hasAnyPayment: Boolean,
    ): Boolean {
        return if (commitmentAmount > 0.0) {
            paidAmount + EPSILON >= commitmentAmount
        } else {
            hasAnyPayment
        }
    }

    /**
     * توزیع مبلغ پرداخت دسته‌جمعی روی ماه‌های انتخاب‌شده:
     * - در حالت مازاد، مبلغ مازاد کل به جدیدترین ماه انتخاب‌شده اضافه می‌شود.
     * - در حالت کسری، مبلغ کل از قدیمی‌ترین ماه به جدیدترین ماه به ترتیب پر می‌شود
     *   تا ماه‌های قدیمی‌تر کامل تسویه شوند و کسری روی جدیدترین ماه(ها) باقی بماند.
     */
    fun allocateBulkPaymentAmounts(
        selectedMonths: List<Int>,
        baseAmountPerMonth: Double,
        defaultCommitment: Double,
        monthRemainingAmounts: Map<Int, Double>,
        isDeficitMode: Boolean,
        adjustmentAmount: Double,
    ): Map<Int, Double> {
        val sortedMonths = selectedMonths.distinct().sorted()
        if (sortedMonths.isEmpty() || baseAmountPerMonth <= 0.0) return emptyMap()

        val usePerMonthRemaining = defaultCommitment > 0.0 &&
            abs(baseAmountPerMonth - defaultCommitment) < EPSILON

        val targets = sortedMonths.associateWith { month ->
            if (usePerMonthRemaining && monthRemainingAmounts.containsKey(month)) {
                monthRemainingAmounts[month]!!.coerceAtLeast(0.0)
            } else {
                baseAmountPerMonth
            }
        }

        if (!isDeficitMode) {
            val result = linkedMapOf<Int, Double>()
            val lastMonth = sortedMonths.last()
            for (month in sortedMonths) {
                val baseTarget = targets[month] ?: 0.0
                val amount = if (month == lastMonth && adjustmentAmount > 0.0) {
                    baseTarget + adjustmentAmount
                } else {
                    baseTarget
                }
                if (amount > EPSILON) {
                    result[month] = amount
                }
            }
            return result
        }

        val totalTarget = targets.values.sum()
        val totalToDistribute = (totalTarget - adjustmentAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0)
        var remainingPool = totalToDistribute
        val result = linkedMapOf<Int, Double>()
        for (month in sortedMonths) {
            if (remainingPool <= EPSILON) break
            val target = targets[month] ?: 0.0
            if (target <= EPSILON) continue
            val allocated = minOf(target, remainingPool)
            if (allocated > EPSILON) {
                result[month] = allocated
                remainingPool -= allocated
            }
        }
        return result
    }

    fun normalizeDigits(input: String): String =
        input.map { ch ->
            when (ch) {
                in '\u0660'..'\u0669' -> (ch.code - '\u0660'.code + '0'.code).toChar()
                in '\u06F0'..'\u06F9' -> (ch.code - '\u06F0'.code + '0'.code).toChar()
                else -> ch
            }
        }.joinToString("")
}
