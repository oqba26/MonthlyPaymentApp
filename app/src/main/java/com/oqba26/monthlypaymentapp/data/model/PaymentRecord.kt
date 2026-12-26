package com.oqba26.monthlypaymentapp.data.model

import android.annotation.SuppressLint
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.util.UUID

@SuppressLint("UnsafeOptInUsageError")
@Serializable
@Entity(tableName = "payments")
data class PaymentRecord(
    @PrimaryKey 
    @SerialName("id") val id: String = UUID.randomUUID().toString(),
    
    @SerialName("personId") val personId: String,
    
    @SerialName("amount") val amount: Double,
    
    @SerialName("shamsiYear") val shamsiYear: Int,
    
    @SerialName("shamsiMonth") val shamsiMonth: Int,
    
    @SerialName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    
    @SerialName("description") val description: String? = "",

    @SerialName("createdAt") val createdAt: Long? = null,

    @SerialName("category") val category: String = "salary",

    @SerialName("paymentMethod") val paymentMethod: String = PaymentMethod.POS.code,

    @SerialName("receiptRrn") val receiptRrn: String? = null,

    @SerialName("receiptTrace") val receiptTrace: String? = null,

    @SerialName("receiptDateTime") val receiptDateTime: String? = null,

    @SerialName("receiptCard") val receiptCard: String? = null,

    @SerialName("receiptAmountRial") val receiptAmountRial: Double? = null,

    @SerialName("receiptTerminalId") val receiptTerminalId: String? = null,

    @SerialName("receiptVerified") val receiptVerified: Boolean = false,

    @SerialName("receiptImage") val receiptImage: String? = null,

    @Transient
    val localReceiptImagePath: String? = null,

    @Transient
    val needsSync: Boolean = false
)
