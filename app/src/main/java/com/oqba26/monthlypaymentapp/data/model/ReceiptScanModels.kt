package com.oqba26.monthlypaymentapp.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ReceiptData(
    val isSuccessful: Boolean? = null,
    val isReprint: Boolean = false,
    val transactionType: String? = null,
    val amountRial: Long? = null,
    val amountToman: Long? = null,
    val dateJalali: String? = null,
    val time: String? = null,
    val dateTime: String? = null,
    val terminalId: String? = null,
    val terminalMatches: Boolean = false,
    val merchantId: String? = null,
    val rrn: String? = null,
    val rrnValid: Boolean = false,
    val traceNumber: String? = null,
    val bankName: String? = null,
    val maskedCard: String? = null,
)

@Serializable
data class DuplicateReceiptRecord(
    val id: String? = null,
    val personId: String? = null,
    val amount: Double? = null,
    val shamsiYear: Int? = null,
    val shamsiMonth: Int? = null,
    val receiptDateTime: String? = null,
)

@Serializable
data class ReceiptOcrResponse(
    val ok: Boolean = false,
    val modelUsed: String? = null,
    val latencyMs: Long? = null,
    val receipt: ReceiptData? = null,
    val isDuplicate: Boolean = false,
    val duplicateCount: Int = 0,
    val duplicateRecords: List<DuplicateReceiptRecord> = emptyList(),
    val warnings: List<String> = emptyList(),
)

/**
 * اطلاعات رسید اسکن‌شده که همراه با ثبت/ویرایش پرداخت به ViewModel تحویل داده می‌شود.
 * حتی در حالت آفلاین که [receipt] خالی است، [localImagePath] نگه‌داری و بعداً روی سرور آپلود می‌شود.
 */
data class ReceiptAttachment(
    val localImagePath: String? = null,
    val receipt: ReceiptData? = null,
    val isVerified: Boolean = false,
) {
    fun toPaymentFields(existing: PaymentRecord? = null): ReceiptPaymentFields {
        val r = receipt
        return ReceiptPaymentFields(
            receiptRrn = r?.rrn?.takeIf { it.isNotBlank() } ?: existing?.receiptRrn,
            receiptTrace = r?.traceNumber?.takeIf { it.isNotBlank() } ?: existing?.receiptTrace,
            receiptDateTime = r?.dateTime?.takeIf { it.isNotBlank() } ?: existing?.receiptDateTime,
            receiptCard = r?.maskedCard?.takeIf { it.isNotBlank() } ?: existing?.receiptCard,
            receiptAmountRial = r?.amountRial?.toDouble() ?: existing?.receiptAmountRial,
            receiptTerminalId = r?.terminalId?.takeIf { it.isNotBlank() } ?: existing?.receiptTerminalId,
            receiptVerified = isVerified || (existing?.receiptVerified == true),
            localImagePath = localImagePath ?: existing?.localReceiptImagePath,
        )
    }
}

data class ReceiptPaymentFields(
    val receiptRrn: String? = null,
    val receiptTrace: String? = null,
    val receiptDateTime: String? = null,
    val receiptCard: String? = null,
    val receiptAmountRial: Double? = null,
    val receiptTerminalId: String? = null,
    val receiptVerified: Boolean = false,
    val localImagePath: String? = null,
)
