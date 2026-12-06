package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultCommitmentResolverTest {

    @Test
    fun explicitServerSettingTakesPrecedenceOverPayments() {
        val persons = listOf(Person(id = "p1", name = "علی", category = "salary"))
        val payments = listOf(
            PaymentRecord(
                id = "pay1",
                personId = "p1",
                amount = 200_000.0,
                shamsiYear = 1405,
                shamsiMonth = 9,
                timestamp = 1_000L,
                category = "salary",
            )
        )

        val resolved = DefaultCommitmentResolver.resolve(
            serverSettingValue = "300000",
            persons = persons,
            payments = payments,
        )

        assertEquals(300_000.0, resolved!!, 0.01)
    }

    @Test
    fun infersLatestMonthCommitmentWhenServerSettingMissing() {
        val persons = listOf(
            Person(id = "p1", name = "علی", category = "salary"),
            Person(id = "p2", name = "رضا", category = "salary"),
            Person(id = "p3", name = "حسین", category = "mosque", monthlyCommitment = 500_000.0),
        )
        val payments = listOf(
            PaymentRecord(
                id = "old1",
                personId = "p1",
                amount = 200_000.0,
                shamsiYear = 1405,
                shamsiMonth = 7,
                timestamp = 1_000L,
                category = "salary",
            ),
            PaymentRecord(
                id = "new1",
                personId = "p1",
                amount = 300_000.0,
                shamsiYear = 1405,
                shamsiMonth = 9,
                timestamp = 2_000L,
                category = "salary",
            ),
            PaymentRecord(
                id = "new2",
                personId = "p2",
                amount = 300_000.0,
                shamsiYear = 1405,
                shamsiMonth = 9,
                timestamp = 3_000L,
                category = "salary",
            ),
            PaymentRecord(
                id = "mosque1",
                personId = "p3",
                amount = 500_000.0,
                shamsiYear = 1405,
                shamsiMonth = 9,
                timestamp = 4_000L,
                category = "mosque",
            ),
        )

        val resolved = DefaultCommitmentResolver.resolve(
            serverSettingValue = null,
            persons = persons,
            payments = payments,
        )

        assertEquals(300_000.0, resolved!!, 0.01)
    }

    @Test
    fun stripsSurplusTagWhenInferringCommitmentFromPayments() {
        val persons = listOf(Person(id = "p1", name = "علی", category = "salary"))
        val payments = listOf(
            PaymentRecord(
                id = "pay-surplus",
                personId = "p1",
                amount = 400_000.0,
                shamsiYear = 1405,
                shamsiMonth = 9,
                timestamp = 5_000L,
                description = "پرداخت ماه جاری - ۱۰۰٬۰۰۰ تومان مازاد بر تعهد",
                category = "salary",
            )
        )

        val resolved = DefaultCommitmentResolver.resolve(
            serverSettingValue = "",
            persons = persons,
            payments = payments,
        )

        assertEquals(300_000.0, resolved!!, 0.01)
    }

    @Test
    fun restoresDeficitTagWhenInferringCommitmentFromPayments() {
        val persons = listOf(Person(id = "p1", name = "علی", category = "salary"))
        val payments = listOf(
            PaymentRecord(
                id = "pay-deficit",
                personId = "p1",
                amount = 200_000.0,
                shamsiYear = 1405,
                shamsiMonth = 9,
                timestamp = 5_000L,
                description = "پرداخت ماه جاری - ۱۰۰٬۰۰۰ تومان کسری از تعهد",
                category = "salary",
            )
        )

        val resolved = DefaultCommitmentResolver.resolve(
            serverSettingValue = "",
            persons = persons,
            payments = payments,
        )

        assertEquals(300_000.0, resolved!!, 0.01)
    }

    @Test
    fun returnsNullWhenNoEligibleSalaryPaymentsOrSetting() {
        val resolved = DefaultCommitmentResolver.resolve(
            serverSettingValue = "0",
            persons = emptyList(),
            payments = emptyList(),
        )

        assertNull(resolved)
    }
}
