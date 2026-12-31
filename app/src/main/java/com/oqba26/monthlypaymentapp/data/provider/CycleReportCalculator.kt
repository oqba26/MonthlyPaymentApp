package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentCategory
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.getCollectionCycleForTimestamp
import com.oqba26.monthlypaymentapp.utils.getCurrentCollectionCycle
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.normalizeEpochMillis
import com.oqba26.monthlypaymentapp.viewmodel.CycleFinancialReport
import com.oqba26.monthlypaymentapp.viewmodel.CyclePaymentDetail
import com.oqba26.monthlypaymentapp.viewmodel.CyclePersonGroup

object CycleReportCalculator {

    fun buildCycleReports(
        categoryPayments: List<PaymentRecord>,
        personsMap: Map<String, Person>,
        category: String,
        referenceMillis: Long = System.currentTimeMillis(),
        cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap(),
    ): List<CycleFinancialReport> {
        val effectiveOverrides = if (category == "mosque") emptyMap() else cycleOverrides
        val currentCycle = getCurrentCollectionCycle(referenceMillis, effectiveOverrides)

        return categoryPayments
            .asSequence()
            .mapNotNull { payment ->
                val rawTime = if ((payment.createdAt ?: 0L) > 0L) payment.createdAt!! else payment.timestamp
                val millis = normalizeEpochMillis(rawTime)
                val cycleKey = getCollectionCycleForTimestamp(millis, effectiveOverrides) ?: return@mapNotNull null
                Triple(cycleKey, millis, payment)
            }
            .groupBy { (cycleKey, _, _) -> cycleKey }
            .entries
            .sortedByDescending { it.key }
            .map { (cycleKey, items) ->
                val sortedItems = items.sortedByDescending { it.second }
                var posTotal = 0.0
                var cardPostBankTotal = 0.0
                var cardOtherTotal = 0.0
                var cashTotal = 0.0
                var committedTotal = 0.0
                var nonCommittedTotal = 0.0

                val details = sortedItems.map { (_, millis, payment) ->
                    val method = PaymentMethod.fromCode(payment.paymentMethod)
                    when (method) {
                        PaymentMethod.POS -> posTotal += payment.amount
                        PaymentMethod.CARD_POSTBANK -> cardPostBankTotal += payment.amount
                        PaymentMethod.CARD_OTHER -> cardOtherTotal += payment.amount
                        PaymentMethod.CASH -> cashTotal += payment.amount
                    }
                    val isNonCommitted = payment.category == PaymentCategory.SALARY_OTHER
                    if (isNonCommitted) nonCommittedTotal += payment.amount else committedTotal += payment.amount
                    val person = personsMap[payment.personId]
                    val personName = if (person == null) {
                        "نامشخص"
                    } else {
                        PaymentCategory.formatPersonDisplayName(person)
                    }
                    CyclePaymentDetail(
                        paymentId = payment.id,
                        personId = payment.personId,
                        personName = personName,
                        amount = payment.amount,
                        targetMonthName = getPersianMonthName(payment.shamsiMonth),
                        targetYear = payment.shamsiYear,
                        targetMonth = payment.shamsiMonth,
                        paymentMethod = method,
                        timestampMillis = millis,
                        isNonCommitted = isNonCommitted
                    )
                }

                val personGroups = details
                    .groupBy { it.personId.ifBlank { it.personName } }
                    .entries
                    .map { (groupKey, personPayments) ->
                        val sortedPersonPayments = personPayments.sortedWith(
                            compareByDescending<CyclePaymentDetail> { it.timestampMillis }
                                .thenByDescending { it.targetYear }
                                .thenByDescending { it.targetMonth }
                        )
                        CyclePersonGroup(
                            personId = groupKey,
                            personName = sortedPersonPayments.first().personName,
                            totalAmount = sortedPersonPayments.sumOf { it.amount },
                            latestTimestampMillis = sortedPersonPayments.maxOf { it.timestampMillis },
                            payments = sortedPersonPayments,
                            isNonCommitted = sortedPersonPayments.all { it.isNonCommitted }
                        )
                    }
                    .sortedByDescending { it.latestTimestampMillis }

                CycleFinancialReport(
                    startYear = cycleKey.startYear,
                    startMonth = cycleKey.startMonth,
                    title = cycleKey.formatTitle(effectiveOverrides),
                    isCurrentCycle = (cycleKey == currentCycle),
                    totalAmount = sortedItems.sumOf { it.third.amount },
                    paymentCount = sortedItems.size,
                    posTotal = posTotal,
                    cardPostBankTotal = cardPostBankTotal,
                    cardOtherTotal = cardOtherTotal,
                    cashTotal = cashTotal,
                    details = details,
                    personGroups = personGroups,
                    committedTotal = committedTotal,
                    nonCommittedTotal = nonCommittedTotal
                )
            }
    }
}
