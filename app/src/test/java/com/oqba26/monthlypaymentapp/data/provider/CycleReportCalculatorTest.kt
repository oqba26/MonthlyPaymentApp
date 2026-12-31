package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.decodeCycleOverrides
import com.oqba26.monthlypaymentapp.utils.encodeCycleOverrides
import com.oqba26.monthlypaymentapp.utils.getCollectionCycleForTimestamp
import com.oqba26.monthlypaymentapp.utils.getSalaryTargetYearMonth
import com.oqba26.monthlypaymentapp.utils.isCurrentSalaryMonthOpen
import com.oqba26.monthlypaymentapp.utils.isTimestampInCurrentCycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import saman.zamani.persiandate.PersianDate

class CycleReportCalculatorTest {

    private fun shamsiNoonMillis(year: Int, month: Int, day: Int): Long {
        return shamsiMillis(year, month, day, 12)
    }

    private fun shamsiMillis(year: Int, month: Int, day: Int, hour: Int): Long {
        return PersianDate().apply {
            shYear = year
            shMonth = month
            shDay = day
            this.hour = hour
            minute = 0
            second = 0
        }.time
    }

    @Test
    fun cycleKeyMaps28thAnd27thBoundariesAccuratelyIncludingYearRollover() {
        val aban27 = shamsiNoonMillis(1405, 8, 27)
        val aban28 = shamsiNoonMillis(1405, 8, 28)
        val esfand28 = shamsiNoonMillis(1405, 12, 28)
        val farvardin27 = shamsiNoonMillis(1406, 1, 27)
        val farvardin28 = shamsiNoonMillis(1406, 1, 28)

        assertEquals(CollectionCycleKey(1405, 7), getCollectionCycleForTimestamp(aban27))
        assertEquals(CollectionCycleKey(1405, 8), getCollectionCycleForTimestamp(aban28))
        assertEquals(CollectionCycleKey(1405, 12), getCollectionCycleForTimestamp(esfand28))
        assertEquals(CollectionCycleKey(1405, 12), getCollectionCycleForTimestamp(farvardin27))
        assertEquals(CollectionCycleKey(1406, 1), getCollectionCycleForTimestamp(farvardin28))

        assertTrue(isTimestampInCurrentCycle(esfand28, referenceMillis = farvardin27))
        assertFalse(isTimestampInCurrentCycle(esfand28, referenceMillis = farvardin28))
    }

    @Test
    fun buildCycleReportsGroupsByCollectionTimestampRegardlessOfCommitmentMonth() {
        val refNewCycleStart = shamsiNoonMillis(1405, 9, 28)
        val aban28 = shamsiNoonMillis(1405, 8, 28)
        val azar27 = shamsiNoonMillis(1405, 9, 27)

        val persons = mapOf(
            "p1" to Person(id = "p1", name = "علی", category = "salary"),
            "p2" to Person(id = "p2", name = "رضا", category = "salary")
        )

        val payments = listOf(
            // Collected in previous cycle (28 Aban - 27 Azar) for Mehr (month 7)
            PaymentRecord(
                id = "pay-old-month", personId = "p1", amount = 200_000.0,
                shamsiYear = 1405, shamsiMonth = 7,
                timestamp = aban28, createdAt = aban28,
                category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            // Collected in previous cycle (28 Aban - 27 Azar) for Azar (month 9)
            PaymentRecord(
                id = "pay-cur-month", personId = "p2", amount = 350_000.0,
                shamsiYear = 1405, shamsiMonth = 9,
                timestamp = azar27, createdAt = azar27,
                category = "salary", paymentMethod = PaymentMethod.CARD_POSTBANK.code
            ),
            // Collected in current cycle (28 Azar - 27 Dey)
            PaymentRecord(
                id = "pay-new-cycle", personId = "p1", amount = 100_000.0,
                shamsiYear = 1405, shamsiMonth = 10,
                timestamp = refNewCycleStart, createdAt = refNewCycleStart,
                category = "salary", paymentMethod = PaymentMethod.CASH.code
            )
        )

        val reports = CycleReportCalculator.buildCycleReports(
            categoryPayments = payments,
            personsMap = persons,
            category = "salary",
            referenceMillis = refNewCycleStart
        )

        assertEquals(2, reports.size)

        val currentReport = reports[0]
        assertTrue(currentReport.isCurrentCycle)
        assertEquals(1405, currentReport.startYear)
        assertEquals(9, currentReport.startMonth)
        assertEquals(100_000.0, currentReport.totalAmount, 0.01)
        assertEquals(1, currentReport.paymentCount)

        val previousReport = reports[1]
        assertFalse(previousReport.isCurrentCycle)
        assertEquals(1405, previousReport.startYear)
        assertEquals(8, previousReport.startMonth)
        assertEquals(550_000.0, previousReport.totalAmount, 0.01)
        assertEquals(2, previousReport.paymentCount)
        assertEquals(200_000.0, previousReport.posTotal, 0.01)
        assertEquals(350_000.0, previousReport.cardPostBankTotal, 0.01)
    }

    @Test
    fun buildCycleReportsUsesCreatedAtOverEditedTimestampAndBreaksDownMethods() {
        val refMillis = shamsiNoonMillis(1405, 9, 29)
        val createdInPrevCycle = shamsiNoonMillis(1405, 8, 29)

        val persons = mapOf(
            "p1" to Person(id = "p1", name = "مهدی", category = "salary")
        )

        val payments = listOf(
            // Edited in cycle 9, but originally created in cycle 8 (passed as epoch seconds)
            PaymentRecord(
                id = "edited-1", personId = "p1", amount = 120_000.0,
                shamsiYear = 1405, shamsiMonth = 8,
                timestamp = refMillis,
                createdAt = createdInPrevCycle / 1000L,
                category = "salary", paymentMethod = PaymentMethod.CARD_OTHER.code
            ),
            PaymentRecord(
                id = "cash-1", personId = "p1", amount = 80_000.0,
                shamsiYear = 1405, shamsiMonth = 8,
                timestamp = createdInPrevCycle,
                createdAt = null,
                category = "salary", paymentMethod = PaymentMethod.CASH.code
            )
        )

        val reports = CycleReportCalculator.buildCycleReports(
            categoryPayments = payments,
            personsMap = persons,
            category = "salary",
            referenceMillis = refMillis
        )

        assertEquals(1, reports.size)
        val report = reports[0]
        assertFalse(report.isCurrentCycle)
        assertEquals(1405, report.startYear)
        assertEquals(8, report.startMonth)
        assertEquals(200_000.0, report.totalAmount, 0.01)
        assertEquals(120_000.0, report.cardOtherTotal, 0.01)
        assertEquals(80_000.0, report.cashTotal, 0.01)
    }

    @Test
    fun buildCycleReportsHandlesAnonymousMosqueDonorAndMissingPerson() {
        val refMillis = shamsiNoonMillis(1405, 9, 5)
        val persons = mapOf(
            "m1" to Person(id = "m1", name = "کد ۱", category = "mosque", isAnonymous = true)
        )
        val payments = listOf(
            PaymentRecord(
                id = "m-pay1", personId = "m1", amount = 500_000.0,
                shamsiYear = 1405, shamsiMonth = 9,
                timestamp = refMillis, createdAt = refMillis,
                category = "mosque", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "m-pay2", personId = "unknown", amount = 100_000.0,
                shamsiYear = 1405, shamsiMonth = 9,
                timestamp = refMillis, createdAt = refMillis,
                category = "mosque", paymentMethod = PaymentMethod.CASH.code
            )
        )

        val reports = CycleReportCalculator.buildCycleReports(
            categoryPayments = payments,
            personsMap = persons,
            category = "mosque",
            referenceMillis = refMillis
        )

        assertEquals(1, reports.size)
        assertEquals(600_000.0, reports[0].totalAmount, 0.01)
        assertTrue(reports[0].details.any { it.personName == "خیر ناشناس (کد ۱)" })
        assertTrue(reports[0].details.any { it.personName == "نامشخص" })
    }

    @Test
    fun earlyOpenSplitsCycleAtExactTimestampIncludesOverduesAndAutoResetsNextMonth() {
        val azar20Morning = shamsiMillis(1405, 9, 20, 10)
        val azar20OpenedAt = shamsiMillis(1405, 9, 20, 14)
        val azar20Afternoon = shamsiMillis(1405, 9, 20, 15)
        val azar25 = shamsiMillis(1405, 9, 25, 11)

        val overrides = mapOf(CollectionCycleKey(1405, 9) to azar20OpenedAt)

        // Encode / decode round-trip check
        val decoded = decodeCycleOverrides(encodeCycleOverrides(overrides))
        assertEquals(overrides, decoded)

        // Target month behavior: Azar (9) is open on Azar 20, but Dey (10) resets to waiting on Dey 1
        assertFalse(isCurrentSalaryMonthOpen(emptyMap(), currentYear = 1405, currentMonth = 9, currentDay = 20))
        assertEquals(1405 to 8, getSalaryTargetYearMonth(emptyMap(), currentYear = 1405, currentMonth = 9, currentDay = 20))

        assertTrue(isCurrentSalaryMonthOpen(overrides, currentYear = 1405, currentMonth = 9, currentDay = 20))
        assertEquals(1405 to 9, getSalaryTargetYearMonth(overrides, currentYear = 1405, currentMonth = 9, currentDay = 20))

        // On 1 Dey, Azar's override does not open Dey automatically
        assertFalse(isCurrentSalaryMonthOpen(overrides, currentYear = 1405, currentMonth = 10, currentDay = 1))
        assertEquals(1405 to 9, getSalaryTargetYearMonth(overrides, currentYear = 1405, currentMonth = 10, currentDay = 1))

        val persons = mapOf(
            "p1" to Person(id = "p1", name = "علی", category = "salary"),
            "p2" to Person(id = "p2", name = "رضا", category = "salary")
        )
        val payments = listOf(
            // Paid BEFORE early open toggle -> belongs to Aban cycle
            PaymentRecord(
                id = "before-open", personId = "p1", amount = 200_000.0,
                shamsiYear = 1405, shamsiMonth = 8,
                timestamp = azar20Morning, createdAt = azar20Morning,
                category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            // Paid AFTER early open toggle for Azar -> belongs to new Azar cycle
            PaymentRecord(
                id = "after-open-cur", personId = "p1", amount = 300_000.0,
                shamsiYear = 1405, shamsiMonth = 9,
                timestamp = azar20Afternoon, createdAt = azar20Afternoon,
                category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            // Overdue Mehr payment collected AFTER early open toggle -> also belongs to new Azar cycle
            PaymentRecord(
                id = "after-open-overdue", personId = "p2", amount = 250_000.0,
                shamsiYear = 1405, shamsiMonth = 7,
                timestamp = azar25, createdAt = azar25,
                category = "salary", paymentMethod = PaymentMethod.CASH.code
            )
        )

        val salaryReports = CycleReportCalculator.buildCycleReports(
            categoryPayments = payments,
            personsMap = persons,
            category = "salary",
            referenceMillis = azar25,
            cycleOverrides = overrides
        )

        assertEquals(2, salaryReports.size)
        val currentAzarCycle = salaryReports[0]
        assertTrue(currentAzarCycle.isCurrentCycle)
        assertEquals(1405, currentAzarCycle.startYear)
        assertEquals(9, currentAzarCycle.startMonth)
        assertEquals(550_000.0, currentAzarCycle.totalAmount, 0.01)
        assertEquals(2, currentAzarCycle.paymentCount)
        assertTrue(currentAzarCycle.title.contains("۲۰ آذر"))
        assertTrue(currentAzarCycle.title.contains("۲۷ دی"))

        val prevAbanCycle = salaryReports[1]
        assertFalse(prevAbanCycle.isCurrentCycle)
        assertEquals(1405, prevAbanCycle.startYear)
        assertEquals(8, prevAbanCycle.startMonth)
        assertEquals(200_000.0, prevAbanCycle.totalAmount, 0.01)
        assertTrue(prevAbanCycle.title.contains("۲۸ آبان"))
        assertTrue(prevAbanCycle.title.contains("۲۰ آذر"))

        // Mosque category ignores salary overrides and stays strictly 28th-to-27th
        val mosqueReports = CycleReportCalculator.buildCycleReports(
            categoryPayments = payments.map { it.copy(category = "mosque") },
            personsMap = persons,
            category = "mosque",
            referenceMillis = azar25,
            cycleOverrides = overrides
        )
        assertEquals(1, mosqueReports.size)
        assertEquals(8, mosqueReports[0].startMonth)
        assertEquals(750_000.0, mosqueReports[0].totalAmount, 0.01)
    }

    @Test
    fun buildCycleReportsGroupsPaymentsByPersonAndSumsTotals() {
        val aban25 = shamsiMillis(1405, 8, 25, 10)
        val aban26 = shamsiMillis(1405, 8, 26, 12)
        val persons = mapOf(
            "p1" to Person(id = "p1", name = "ایوب عابدی", category = "salary"),
            "p2" to Person(id = "p2", name = "علی رضایی", category = "salary")
        )
        val payments = listOf(
            PaymentRecord(
                id = "m5", personId = "p1", amount = 300_000.0,
                shamsiYear = 1405, shamsiMonth = 5,
                timestamp = aban25, createdAt = aban25,
                category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "m6", personId = "p1", amount = 300_000.0,
                shamsiYear = 1405, shamsiMonth = 6,
                timestamp = aban25, createdAt = aban25,
                category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "m7", personId = "p1", amount = 300_000.0,
                shamsiYear = 1405, shamsiMonth = 7,
                timestamp = aban25, createdAt = aban25,
                category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "p2-m8", personId = "p2", amount = 450_000.0,
                shamsiYear = 1405, shamsiMonth = 8,
                timestamp = aban26, createdAt = aban26,
                category = "salary", paymentMethod = PaymentMethod.CASH.code
            )
        )

        val reports = CycleReportCalculator.buildCycleReports(
            categoryPayments = payments,
            personsMap = persons,
            category = "salary",
            referenceMillis = aban26
        )

        assertEquals(1, reports.size)
        val cycle = reports[0]
        assertEquals(4, cycle.paymentCount)
        assertEquals(2, cycle.personGroups.size)

        // Most recent payer first (p2 on Aban 26, then p1 on Aban 25)
        assertEquals("p2", cycle.personGroups[0].personId)
        assertEquals(1, cycle.personGroups[0].payments.size)
        assertEquals(450_000.0, cycle.personGroups[0].totalAmount, 0.01)

        val ayoubGroup = cycle.personGroups[1]
        assertEquals("p1", ayoubGroup.personId)
        assertEquals("ایوب عابدی", ayoubGroup.personName)
        assertEquals(3, ayoubGroup.payments.size)
        assertEquals(900_000.0, ayoubGroup.totalAmount, 0.01)
        assertEquals(listOf(7, 6, 5), ayoubGroup.payments.map { it.targetMonth })
    }

    @Test
    fun buildCycleReportsTracksCommittedAndNonCommittedBreakdownAndAnonymousNames() {
        val dey9 = shamsiNoonMillis(1405, 10, 9)
        val persons = mapOf(
            "c1" to Person(id = "c1", name = "حسن تاجی", category = "salary"),
            "o1" to Person(id = "o1", name = "ناشناس", category = "salary_other", isAnonymous = true),
            "o2" to Person(id = "o2", name = "کارت ۸۲۹۱", category = "salary_other", isAnonymous = true)
        )
        val payments = listOf(
            PaymentRecord(
                id = "c-pay", personId = "c1", amount = 9_600_000.0,
                shamsiYear = 1405, shamsiMonth = 9, timestamp = dey9, createdAt = dey9,
                category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "o-pay-1", personId = "o1", amount = 1_100_000.0,
                shamsiYear = 1405, shamsiMonth = 10, timestamp = dey9, createdAt = dey9,
                category = "salary_other", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "o-pay-2", personId = "o2", amount = 900_000.0,
                shamsiYear = 1405, shamsiMonth = 10, timestamp = dey9, createdAt = dey9,
                category = "salary_other", paymentMethod = PaymentMethod.POS.code
            )
        )

        val report = CycleReportCalculator.buildCycleReports(
            categoryPayments = payments,
            personsMap = persons,
            category = "salary",
            referenceMillis = dey9
        ).single()

        assertEquals(11_600_000.0, report.totalAmount, 0.01)
        assertEquals(9_600_000.0, report.committedTotal, 0.01)
        assertEquals(2_000_000.0, report.nonCommittedTotal, 0.01)

        val byId = report.personGroups.associateBy { it.personId }
        assertEquals("ناشناس", byId["o1"]?.personName)
        assertEquals(true, byId["o1"]?.isNonCommitted)
        assertEquals("ناشناس (کارت ۸۲۹۱)", byId["o2"]?.personName)
        assertEquals(true, byId["o2"]?.isNonCommitted)
        assertEquals("حسن تاجی", byId["c1"]?.personName)
        assertEquals(false, byId["c1"]?.isNonCommitted)
    }
}
