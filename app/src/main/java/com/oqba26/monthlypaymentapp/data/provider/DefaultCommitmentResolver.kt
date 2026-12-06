package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import kotlin.math.roundToLong

object DefaultCommitmentResolver {

    fun resolve(
        serverSettingValue: String?,
        persons: List<Person>,
        payments: List<PaymentRecord>,
    ): Double? {
        val explicit = parsePositiveAmount(serverSettingValue)
        if (explicit != null) return explicit
        return inferFromServerPayments(persons, payments)
    }

    fun parsePositiveAmount(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val normalized = PaymentCommitmentHelper.normalizeDigits(raw.trim()).replace("٬", "").replace(",", "")
        val parsed = normalized.toDoubleOrNull() ?: return null
        return parsed.takeIf { it > 0.0 }
    }

    fun inferFromServerPayments(
        persons: List<Person>,
        payments: List<PaymentRecord>,
    ): Double? {
        val personsById = persons.associateBy { it.id }
        val eligibleSalaryPayments = payments.filter { payment ->
            payment.category == "salary" &&
                payment.amount > 0.0 &&
                payment.shamsiYear > 0 &&
                payment.shamsiMonth in 1..12 &&
                (personsById[payment.personId]?.monthlyCommitment ?: 0.0) <= 0.0
        }
        if (eligibleSalaryPayments.isEmpty()) return null

        val latestPeriodKey = eligibleSalaryPayments.maxOf { it.shamsiYear * 100 + it.shamsiMonth }
        val latestMonthPayments = eligibleSalaryPayments.filter {
            (it.shamsiYear * 100 + it.shamsiMonth) == latestPeriodKey
        }

        val candidates = latestMonthPayments.mapNotNull { payment ->
            val baseAmount = extractBaseCommitment(payment).roundToLong()
            if (baseAmount > 0L) {
                val time = DailyReconciliationCalculator.effectivePaymentTimeMillis(payment)
                baseAmount to time
            } else {
                null
            }
        }
        if (candidates.isEmpty()) return null

        val bestGroup = candidates
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })
            .maxWithOrNull(
                compareBy<Map.Entry<Long, List<Long>>> { it.value.size }
                    .thenBy { it.value.maxOrNull() ?: 0L }
            )

        return bestGroup?.key?.toDouble()
    }

    internal fun extractBaseCommitment(payment: PaymentRecord): Double {
        val surplus = PaymentCommitmentHelper.extractSurplusAmount(payment.description)
        if (surplus != null) {
            val base = payment.amount - surplus
            if (base > 0.0) return base
        }
        val deficit = PaymentCommitmentHelper.extractDeficitAmount(payment.description)
        if (deficit != null) {
            return payment.amount + deficit
        }
        return payment.amount
    }
}
