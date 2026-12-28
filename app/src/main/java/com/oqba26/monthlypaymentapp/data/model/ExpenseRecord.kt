@file:OptIn(InternalSerializationApi::class)

package com.oqba26.monthlypaymentapp.data.model

import android.annotation.SuppressLint
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.util.UUID

object ExpenseType {
    const val MOSQUE = "mosque"
    const val PERSONAL = "personal"

    fun title(type: String): String = when (type) {
        PERSONAL -> "خرج شخصی"
        else -> "خرج مسجد"
    }
}

@SuppressLint("UnsafeOptInUsageError")
@Serializable
@Entity(tableName = "expenses")
data class ExpenseRecord(
    @PrimaryKey
    @SerialName("id") val id: String = UUID.randomUUID().toString(),

    @SerialName("title") val title: String = "",

    @SerialName("amount") val amount: Double = 0.0,

    /** "mosque" یا "personal" */
    @SerialName("expenseType") val expenseType: String = ExpenseType.MOSQUE,

    @SerialName("paymentMethod") val paymentMethod: String = PaymentMethod.CARD_POSTBANK.code,

    @SerialName("description") val description: String? = "",

    @SerialName("shamsiYear") val shamsiYear: Int = 1405,

    @SerialName("shamsiMonth") val shamsiMonth: Int = 1,

    @SerialName("timestamp") val timestamp: Long = System.currentTimeMillis(),

    @SerialName("createdAt") val createdAt: Long? = null,

    /** "pos" | "card_to_card" | "bank_transfer" | "invoice" | null */
    @SerialName("receiptKind") val receiptKind: String? = null,

    @SerialName("receiptRrn") val receiptRrn: String? = null,

    @SerialName("receiptTrace") val receiptTrace: String? = null,

    @SerialName("receiptDateTime") val receiptDateTime: String? = null,

    @SerialName("receiptCard") val receiptCard: String? = null,

    @SerialName("receiptAmountRial") val receiptAmountRial: Double? = null,

    @SerialName("receiptTerminalId") val receiptTerminalId: String? = null,

    @SerialName("receiptBankName") val receiptBankName: String? = null,

    @SerialName("receiptCounterparty") val receiptCounterparty: String? = null,

    @SerialName("receiptVerified") val receiptVerified: Boolean = false,

    @SerialName("receiptImage") val receiptImage: String? = null,

    @Transient
    val localReceiptImagePath: String? = null,

    @Transient
    val needsSync: Boolean = false,
)
