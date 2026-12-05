package com.oqba26.monthlypaymentapp.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class AppSettingRecord(
    @SerialName("id") val id: String = "",
    @SerialName("key") val key: String,
    @SerialName("value") val value: String = "",
    @SerialName("updatedAt") val updatedAt: Long = 0L,
)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class AppSettingUpsertPayload(
    @SerialName("key") val key: String,
    @SerialName("value") val value: String = "",
    @SerialName("updatedAt") val updatedAt: Long = 0L,
)
