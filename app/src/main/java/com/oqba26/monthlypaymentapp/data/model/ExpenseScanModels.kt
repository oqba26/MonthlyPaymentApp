package com.oqba26.monthlypaymentapp.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ExpenseOcrData(
    val receiptKind: String = "unknown",
    val isSuccessful: Boolean? = null,
    val amountRial: Long? = null,
    val amountToman: Long? = null,
    val dateJalali: String? = null,
    val shamsiYear: Int? = null,
    val shamsiMonth: Int? = null,
    val time: String? = null,
    val dateTime: String? = null,
    val bankName: String? = null,
    val terminalId: String? = null,
    val rrn: String? = null,
    val traceNumber: String? = null,
    val maskedCard: String? = null,
    val destinationCard: String? = null,
    val counterparty: String? = null,
    val suggestedTitle: String? = null,
    val suggestedPaymentMethod: String? = null,
    val description: String? = null,
) {
    fun kindPersianTitle(): String = when (receiptKind) {
        "pos" -> "رسید کارتخوان"
        "card_to_card" -> "رسید کارت‌به‌کارت"
        "bank_transfer" -> "انتقال بانکی / اینترنتی"
        "invoice" -> "فاکتور خرید"
        else -> "رسید / تصویر پرداخت"
    }
}

@Serializable
data class DuplicateExpenseRecord(
    val id: String? = null,
    val title: String? = null,
    val amount: Double? = null,
    val expenseType: String? = null,
    val shamsiYear: Int? = null,
    val shamsiMonth: Int? = null,
    val receiptDateTime: String? = null,
)

@Serializable
data class ExpenseOcrResponse(
    val ok: Boolean = false,
    val modelUsed: String? = null,
    val latencyMs: Long? = null,
    val receipt: ExpenseOcrData? = null,
    val isDuplicate: Boolean = false,
    val duplicateCount: Int = 0,
    val duplicateRecords: List<DuplicateExpenseRecord> = emptyList(),
    val warnings: List<String> = emptyList(),
)

data class ExpenseReceiptAttachment(
    val localImagePath: String? = null,
    val ocr: ExpenseOcrData? = null,
    val isVerified: Boolean = false,
) {
    fun applyTo(existing: ExpenseRecord? = null): ExpenseReceiptFields {
        val r = ocr
        return ExpenseReceiptFields(
            receiptKind = r?.receiptKind?.takeIf { it.isNotBlank() && it != "unknown" } ?: existing?.receiptKind,
            receiptRrn = r?.rrn?.takeIf { it.isNotBlank() } ?: existing?.receiptRrn,
            receiptTrace = r?.traceNumber?.takeIf { it.isNotBlank() } ?: existing?.receiptTrace,
            receiptDateTime = r?.dateTime?.takeIf { it.isNotBlank() } ?: existing?.receiptDateTime,
            receiptCard = r?.maskedCard?.takeIf { it.isNotBlank() } ?: existing?.receiptCard,
            receiptAmountRial = r?.amountRial?.toDouble() ?: existing?.receiptAmountRial,
            receiptTerminalId = r?.terminalId?.takeIf { it.isNotBlank() } ?: existing?.receiptTerminalId,
            receiptBankName = r?.bankName?.takeIf { it.isNotBlank() } ?: existing?.receiptBankName,
            receiptCounterparty = r?.counterparty?.takeIf { it.isNotBlank() } ?: existing?.receiptCounterparty,
            receiptVerified = isVerified || (existing?.receiptVerified == true),
            localImagePath = localImagePath ?: existing?.localReceiptImagePath,
        )
    }
}

data class ExpenseReceiptFields(
    val receiptKind: String? = null,
    val receiptRrn: String? = null,
    val receiptTrace: String? = null,
    val receiptDateTime: String? = null,
    val receiptCard: String? = null,
    val receiptAmountRial: Double? = null,
    val receiptTerminalId: String? = null,
    val receiptBankName: String? = null,
    val receiptCounterparty: String? = null,
    val receiptVerified: Boolean = false,
    val localImagePath: String? = null,
)
