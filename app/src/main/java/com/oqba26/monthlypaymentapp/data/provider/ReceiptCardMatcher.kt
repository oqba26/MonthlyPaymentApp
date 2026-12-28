package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.utils.normalizeEpochMillis
import com.oqba26.monthlypaymentapp.viewmodel.PersonUiModel

data class CardPersonMatch(
    val personId: String,
    val matchCount: Int,
    val lastTimestamp: Long,
    val lastCardDisplay: String,
)

object ReceiptCardMatcher {

    private val IGNORE_CHARS_REGEX = Regex("[\\s\\-_\u200C\u200E\u200F\u2066-\u2069]+")
    private val MASK_RUN_REGEX = Regex("[*×xX•●?#]+")

    private fun toAsciiDigits(input: String): String =
        input.map { ch ->
            when (ch) {
                in '\u0660'..'\u0669' -> (ch.code - '\u0660'.code + '0'.code).toChar()
                in '\u06F0'..'\u06F9' -> (ch.code - '\u06F0'.code + '0'.code).toChar()
                else -> ch
            }
        }.joinToString("")

    /**
     * کلید استاندارد تطبیق کارت ماسک‌شده (`6 رقم اول + 4 رقم آخر`).
     * اگر شماره کارت ناقص یا مبهم باشد، `null` برمی‌گرداند تا تطبیق اشتباه رخ ندهد.
     */
    fun normalizeCardKey(rawCard: String?): String? {
        if (rawCard.isNullOrBlank()) return null
        val cleaned = toAsciiDigits(rawCard)
            .replace(IGNORE_CHARS_REGEX, "")
            .replace(MASK_RUN_REGEX, "*")

        if (!cleaned.contains('*')) {
            val digits = cleaned.filter { it.isDigit() }
            return if (digits.length == 16) "${digits.take(6)}_${digits.takeLast(4)}" else null
        }

        val parts = cleaned.split('*').filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val firstDigits = parts.first().filter { it.isDigit() }
        val lastDigits = parts.last().filter { it.isDigit() }
        if (firstDigits.length < 6 || lastDigits.length < 4) return null

        return "${firstDigits.take(6)}_${lastDigits.takeLast(4)}"
    }

    /**
     * فقط در محدوده دسته مشخص (`salary` یا `mosque`) و اشخاص فعال همان دسته جست‌وجو می‌کند
     * تا حساب مسجد کاملاً از پرداخت‌های ماهانه جدا بماند.
     */
    fun findMatchingPersonsByCard(
        maskedCard: String?,
        payments: List<PaymentRecord>,
        activePersonIds: Set<String>,
        category: String,
    ): List<CardPersonMatch> {
        val targetKey = normalizeCardKey(maskedCard) ?: return emptyList()
        if (activePersonIds.isEmpty()) return emptyList()

        return payments
            .asSequence()
            .filter { it.category == category }
            .filter { it.personId in activePersonIds }
            .filter { normalizeCardKey(it.receiptCard) == targetKey }
            .groupBy { it.personId }
            .map { (personId, records) ->
                val latest = records.maxByOrNull { record ->
                    val raw = if ((record.createdAt ?: 0L) > 0L) record.createdAt!! else record.timestamp
                    normalizeEpochMillis(raw)
                }
                val latestTs = latest?.let { record ->
                    val raw = if ((record.createdAt ?: 0L) > 0L) record.createdAt!! else record.timestamp
                    normalizeEpochMillis(raw)
                } ?: 0L
                CardPersonMatch(
                    personId = personId,
                    matchCount = records.size,
                    lastTimestamp = latestTs,
                    lastCardDisplay = latest?.receiptCard?.trim().orEmpty(),
                )
            }
            .sortedWith(
                compareByDescending<CardPersonMatch> { it.matchCount }
                    .thenByDescending { it.lastTimestamp }
            )
    }

    /**
     * تعیین می‌کند پس از انتخاب/تشخیص شخص، دیالوگ پرداخت دسته‌جمعی (معوقه) باز شود یا تکی.
     */
    fun shouldOpenBulkDialog(
        person: PersonUiModel,
        category: String,
        receiptAmountToman: Double?,
        defaultPaymentAmount: Double,
    ): Boolean {
        if (category == "mosque") return false
        if (person.unpaidPeriods.size < 2) return false
        if (person.hasPaidThisMonth) return true
        val singleTarget = when {
            person.currentMonthRemainingAmount > 0.0 -> person.currentMonthRemainingAmount
            person.monthlyCommitment > 0.0 -> person.monthlyCommitment
            else -> defaultPaymentAmount
        }
        return receiptAmountToman == null ||
            singleTarget <= 0.0 ||
            receiptAmountToman > singleTarget + 0.5
    }
}
