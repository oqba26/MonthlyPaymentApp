package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.utils.OFFICIAL_START_MONTH
import com.oqba26.monthlypaymentapp.utils.OFFICIAL_START_YEAR
import com.oqba26.monthlypaymentapp.utils.YearMonthPeriod
import com.oqba26.monthlypaymentapp.utils.enumerateYearMonthPeriods
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import kotlin.math.abs

data class UnpaidPeriodsCalculation(
    val debtCount: Int = 0,
    val totalDebtAmount: Double = 0.0,
    val unpaidPeriods: List<YearMonthPeriod> = emptyList(),
    val unpaidMonthsNames: List<String> = emptyList(),
    val unpaidMonths: List<Int> = emptyList(),
    val unpaidPeriodRemainingAmounts: Map<Int, Double> = emptyMap(),
    val unpaidPeriodCommitmentAmounts: Map<Int, Double> = emptyMap(),
    val unpaidMonthRemainingAmounts: Map<Int, Double> = emptyMap(),
)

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

    fun resolveCommitmentForPeriod(
        year: Int,
        month: Int,
        personMonthlyCommitment: Double,
        defaultAmount: Double,
        commitmentHistory: Map<Int, Double> = emptyMap(),
    ): Double {
        if (personMonthlyCommitment > 0.0) return personMonthlyCommitment
        if (commitmentHistory.isEmpty()) return defaultAmount

        val targetKey = year * 100 + month
        val validEntries = commitmentHistory.entries
            .filter { it.key > 0 && it.value > 0.0 }
            .sortedBy { it.key }
        if (validEntries.isEmpty()) return defaultAmount

        val effective = validEntries.lastOrNull { it.key <= targetKey } ?: validEntries.first()
        return effective.value
    }

    /**
     * محاسبه بدهی‌های معوقه از تاریخ شروع تعهد شخص (حداقل فروردین ۱۴۰۵) تا ماه هدف،
     * شامل گذر از مرز سال‌ها بدون از بین رفتن بدهی سال‌های قبل.
     */
    fun computeUnpaidPeriods(
        personId: String,
        personStartYear: Int,
        personStartMonth: Int,
        personMonthlyCommitment: Double,
        category: String,
        targetYear: Int,
        targetMonth: Int,
        defaultAmount: Double,
        commitmentHistory: Map<Int, Double>,
        allPayments: List<PaymentRecord>,
        officialStartYear: Int = OFFICIAL_START_YEAR,
        officialStartMonth: Int = OFFICIAL_START_MONTH,
    ): UnpaidPeriodsCalculation {
        val officialStart = YearMonthPeriod(officialStartYear, officialStartMonth)
        val personStart = YearMonthPeriod(personStartYear, personStartMonth.coerceIn(1, 12))
        val effectiveStart = maxOf(personStart, officialStart)

        val periods = enumerateYearMonthPeriods(
            fromYear = effectiveStart.year,
            fromMonth = effectiveStart.month,
            toYear = targetYear,
            toMonth = targetMonth,
        )
        if (periods.isEmpty()) return UnpaidPeriodsCalculation()

        val paidByPeriod = allPayments
            .asSequence()
            .filter { it.personId == personId && it.category == category }
            .groupBy { it.shamsiYear * 100 + it.shamsiMonth }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        data class Entry(
            val period: YearMonthPeriod,
            val remaining: Double,
            val commitment: Double,
            val isPartial: Boolean,
        )

        val unpaidEntries = periods.mapNotNull { period ->
            val key = period.periodKey
            val paid = paidByPeriod[key] ?: 0.0
            val commitment = resolveCommitmentForPeriod(
                year = period.year,
                month = period.month,
                personMonthlyCommitment = personMonthlyCommitment,
                defaultAmount = defaultAmount,
                commitmentHistory = commitmentHistory,
            )
            if (commitment > 0.0) {
                val remaining = calculateMonthRemaining(commitment, paid)
                if (remaining > 0.0) {
                    Entry(period = period, remaining = remaining, commitment = commitment, isPartial = paid > 0.0)
                } else {
                    null
                }
            } else if (paid <= 0.0) {
                Entry(period = period, remaining = 0.0, commitment = 0.0, isPartial = false)
            } else {
                null
            }
        }

        if (unpaidEntries.isEmpty()) return UnpaidPeriodsCalculation()

        val hasMultipleYears = unpaidEntries.map { it.period.year }.distinct().size > 1
        val names = unpaidEntries.map { entry ->
            val baseLabel = entry.period.formatLabel(includeYear = hasMultipleYears || entry.period.year != targetYear)
            if (entry.isPartial) "$baseLabel (باقیمانده)" else baseLabel
        }

        val periodRemaining = unpaidEntries.associate { it.period.periodKey to it.remaining }
        val periodCommitments = unpaidEntries.associate { it.period.periodKey to it.commitment }

        return UnpaidPeriodsCalculation(
            debtCount = unpaidEntries.size,
            totalDebtAmount = unpaidEntries.sumOf { it.remaining },
            unpaidPeriods = unpaidEntries.map { it.period },
            unpaidMonthsNames = names,
            unpaidMonths = unpaidEntries.map { it.period.month },
            unpaidPeriodRemainingAmounts = periodRemaining,
            unpaidPeriodCommitmentAmounts = periodCommitments,
            unpaidMonthRemainingAmounts = unpaidEntries.associate { it.period.month to it.remaining },
        )
    }

    /**
     * توزیع مبلغ پرداخت دسته‌جمعی روی دوره‌های انتخاب‌شده (`YearMonthPeriod`):
     * - اگر مبلغ پایه هر ماه با مبلغ تعهد پیش‌فرض دیالوگ یکی باشد، از باقیمانده واقعی هر ماه استفاده می‌شود.
     * - در حالت مازاد، مبلغ مازاد کل به جدیدترین دوره اضافه می‌شود.
     * - در حالت کسری، مبلغ کل از قدیمی‌ترین دوره به جدیدترین دوره پر می‌شود.
     */
    fun allocateBulkPeriodAmounts(
        selectedPeriods: List<YearMonthPeriod>,
        baseAmountPerMonth: Double,
        defaultCommitment: Double,
        periodRemainingAmounts: Map<Int, Double>,
        periodCommitmentAmounts: Map<Int, Double> = emptyMap(),
        isDeficitMode: Boolean,
        adjustmentAmount: Double,
    ): Pair<Map<Int, Double>, Double> {
        val sortedPeriods = selectedPeriods.distinct().sorted()
        if (sortedPeriods.isEmpty() || baseAmountPerMonth <= 0.0) return emptyMap<Int, Double>() to 0.0

        val usePerPeriodRemaining = defaultCommitment > 0.0 &&
            abs(baseAmountPerMonth - defaultCommitment) < EPSILON

        val targets = sortedPeriods.associate { period ->
            val key = period.periodKey
            val target = when {
                usePerPeriodRemaining && periodRemainingAmounts.containsKey(key) ->
                    periodRemainingAmounts[key]!!.coerceAtLeast(0.0)
                usePerPeriodRemaining && periodCommitmentAmounts.containsKey(key) ->
                    periodCommitmentAmounts[key]!!.coerceAtLeast(0.0)
                else -> baseAmountPerMonth
            }
            key to target
        }

        val expectedTotal = targets.values.sum()

        if (!isDeficitMode) {
            val result = linkedMapOf<Int, Double>()
            val lastKey = sortedPeriods.last().periodKey
            for (period in sortedPeriods) {
                val key = period.periodKey
                val baseTarget = targets[key] ?: 0.0
                val amount = if (key == lastKey && adjustmentAmount > 0.0) {
                    baseTarget + adjustmentAmount
                } else {
                    baseTarget
                }
                if (amount > EPSILON) {
                    result[key] = amount
                }
            }
            return result to expectedTotal
        }

        val totalToDistribute = (expectedTotal - adjustmentAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0)
        var remainingPool = totalToDistribute
        val result = linkedMapOf<Int, Double>()
        for (period in sortedPeriods) {
            if (remainingPool <= EPSILON) break
            val key = period.periodKey
            val target = targets[key] ?: 0.0
            if (target <= EPSILON) continue
            val allocated = minOf(target, remainingPool)
            if (allocated > EPSILON) {
                result[key] = allocated
                remainingPool -= allocated
            }
        }
        return result to expectedTotal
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
