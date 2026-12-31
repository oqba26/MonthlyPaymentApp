@file:OptIn(InternalSerializationApi::class)

package com.oqba26.monthlypaymentapp.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

object PaymentCategory {
    const val SALARY = "salary"
    const val SALARY_OTHER = "salary_other"
    const val MOSQUE = "mosque"

    fun isSalaryFamily(category: String): Boolean =
        category == SALARY || category == SALARY_OTHER

    fun formatPersonDisplayName(person: Person): String = when {
        person.isAnonymous && person.category == MOSQUE -> "خیر ناشناس (${person.name})"
        person.isAnonymous && person.category == SALARY_OTHER -> {
            val trimmed = person.name.trim()
            if (trimmed.isEmpty() || trimmed == "ناشناس") "ناشناس" else "ناشناس ($trimmed)"
        }
        else -> person.name
    }
}

@Serializable
@Entity(tableName = "persons")
data class Person(
    @PrimaryKey 
    @SerialName("id") val id: String = "",
    
    @SerialName("name") val name: String,
    
    @SerialName("isArchived") val isArchived: Boolean = false,
    
    @SerialName("displayOrder") val displayOrder: Long? = 0L,
    
    @SerialName("createdAt") val createdAt: Long? = 0L,

    @SerialName("phoneNumber") val phoneNumber: String? = "",

    @SerialName("category") val category: String = "salary",
    
    @SerialName("isAnonymous") val isAnonymous: Boolean = false,

    @SerialName("monthlyCommitment") val monthlyCommitment: Double = 0.0,

    @SerialName("startMonth") val startMonth: Int = 1,

    @SerialName("startYear") val startYear: Int = 1403,

    @Transient
    val needsSync: Boolean = false
)
