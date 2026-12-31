package com.oqba26.monthlypaymentapp.data.provider

import com.oqba26.monthlypaymentapp.data.database.MIGRATION_18_19
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.ui.screens.buildDescriptionWithSurplus
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DailyReconciliationCalculatorTest {

    private fun noonOnOffsetDays(dayOffset: Int): Long {
        return Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 3, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, dayOffset)
        }.timeInMillis
    }

    @Test
    fun calculateDailyBalanceCountsOnlySalaryPaymentsAndExcludesMosque() {
        val now = noonOnOffsetDays(0)
        val yesterday = noonOnOffsetDays(-1)

        val persons = listOf(
            Person(id = "p1", name = "علی", category = "salary"),
            Person(id = "p2", name = "رضا", category = "salary"),
            Person(id = "m1", name = "خیر مسجد", category = "mosque")
        )

        val payments = listOf(
            PaymentRecord(
                id = "pay1", personId = "p1", amount = 200_000.0, shamsiYear = 1405, shamsiMonth = 9,
                timestamp = now, createdAt = now, category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "pay2", personId = "p2", amount = 150_000.0, shamsiYear = 1405, shamsiMonth = 9,
                timestamp = now, createdAt = now, category = "salary", paymentMethod = PaymentMethod.CARD_POSTBANK.code
            ),
            PaymentRecord(
                id = "pay3", personId = "p1", amount = 50_000.0, shamsiYear = 1405, shamsiMonth = 8,
                timestamp = now, createdAt = now, category = "salary", paymentMethod = PaymentMethod.CASH.code
            ),
            // پرداخت مسجد امروز نباید در تراز حقوق وارد شود
            PaymentRecord(
                id = "mosque1", personId = "m1", amount = 900_000.0, shamsiYear = 1405, shamsiMonth = 9,
                timestamp = now, createdAt = now, category = "mosque", paymentMethod = PaymentMethod.POS.code
            ),
            // کارتخوان دیروز حقوق
            PaymentRecord(
                id = "yestPos", personId = "p2", amount = 300_000.0, shamsiYear = 1405, shamsiMonth = 9,
                timestamp = yesterday, createdAt = yesterday, category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            // کارتخوان دیروز مسجد نباید در کارتخوان دیروز حقوق وارد شود
            PaymentRecord(
                id = "yestMosque", personId = "m1", amount = 400_000.0, shamsiYear = 1405, shamsiMonth = 9,
                timestamp = yesterday, createdAt = yesterday, category = "mosque", paymentMethod = PaymentMethod.POS.code
            )
        )

        val bankIncomes = listOf(
            PayamHesabIncomeRecord(
                id = 1L, bankName = "پست بانک", amountRial = 7_000_000L, amountToman = 700_000.0,
                subtype = PayamHesabReader.SUBTYPE_SHAPARAK, timestamp = now, title = "واریز پایا", rawMessage = ""
            ),
            PayamHesabIncomeRecord(
                id = 2L, bankName = "پست بانک", amountRial = 1_500_000L, amountToman = 150_000.0,
                subtype = PayamHesabReader.SUBTYPE_CARD_TO_CARD, timestamp = now, title = "واریز به کارت", rawMessage = ""
            ),
            // برگشت عملیات نباید در شاپرک یا کارت‌به‌کارت شمرده شود
            PayamHesabIncomeRecord(
                id = 3L, bankName = "پست بانک", amountRial = 5_000_000L, amountToman = 500_000.0,
                subtype = "REVERSAL", timestamp = now, title = "برگشت عملیات", rawMessage = ""
            )
        )

        val result = DailyReconciliationCalculator.calculate(
            persons = persons,
            payments = payments,
            bankIncomes = bankIncomes,
            providerStatus = BankProviderStatus.AVAILABLE,
            nowMillis = now
        )

        assertEquals(400_000.0, result.todayTotal, 0.01)
        assertEquals(200_000.0, result.todayPosTotal, 0.01)
        assertEquals(150_000.0, result.todayCardPostBankTotal, 0.01)
        assertEquals(0.0, result.todayCardOtherTotal, 0.01)
        assertEquals(50_000.0, result.todayCashTotal, 0.01)
        assertEquals(3, result.todayCount)

        // حقوق دیروز جدا و مسجد دیروز جدا ولی جمع پوز مشترک برای شاپرک و کنترل شبانه هر دو را شامل می‌شود
        assertEquals(300_000.0, result.yesterdayPosTotal, 0.01)
        assertEquals(400_000.0, result.yesterdayMosquePosTotal, 0.01)
        assertEquals(700_000.0, result.yesterdayCombinedPosTotal, 0.01)
        assertTrue(result.isShaparakBalanced)
        assertEquals(0.0, result.shaparakVsYesterdayPosDiff, 0.01)

        assertTrue(result.isCardToCardBalanced)
        assertEquals(0.0, result.cardToCardBankVsAppDiff, 0.01)
        assertFalse(result.hasBankMismatch)

        assertEquals(0.0, result.manualPosDiff(1_100_000.0)!!, 0.01)
        assertEquals(20_000.0, result.manualPosDiff(1_120_000.0)!!, 0.01)
    }

    @Test
    fun calculateDetectsShaparakDiscrepancyAccurately() {
        val now = noonOnOffsetDays(0)
        val yesterday = noonOnOffsetDays(-1)

        val persons = listOf(Person(id = "p1", name = "علی", category = "salary"))
        val payments = listOf(
            PaymentRecord(
                id = "yestPos", personId = "p1", amount = 500_000.0, shamsiYear = 1405, shamsiMonth = 9,
                timestamp = yesterday, createdAt = yesterday, category = "salary", paymentMethod = PaymentMethod.POS.code
            )
        )
        val bankIncomes = listOf(
            PayamHesabIncomeRecord(
                id = 1L, bankName = "پست بانک", amountRial = 4_500_000L, amountToman = 450_000.0,
                subtype = PayamHesabReader.SUBTYPE_SHAPARAK, timestamp = now, title = "واریز پایا", rawMessage = ""
            )
        )

        val result = DailyReconciliationCalculator.calculate(
            persons = persons,
            payments = payments,
            bankIncomes = bankIncomes,
            providerStatus = BankProviderStatus.AVAILABLE,
            nowMillis = now
        )

        assertFalse(result.isShaparakBalanced)
        assertEquals(-50_000.0, result.shaparakVsYesterdayPosDiff, 0.01)
    }

    @Test
    fun buildDescriptionWithSurplusAppendsAndUpdatesWithoutDuplication() {
        val first = buildDescriptionWithSurplus("پرداخت ماه جاری", 250_000.0, 200_000.0)
        assertTrue(first.contains("مازاد بر تعهد"))
        assertTrue(first.startsWith("پرداخت ماه جاری - "))

        val edited = buildDescriptionWithSurplus(first, 300_000.0, 200_000.0)
        assertEquals(1, Regex("مازاد بر تعهد").findAll(edited).count())

        val reduced = buildDescriptionWithSurplus(edited, 200_000.0, 200_000.0)
        assertEquals("پرداخت ماه جاری", reduced)
    }

    @Test
    fun legacyJsonWithoutPaymentMethodDefaultsToPosAndMigration18To19IsValid() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val legacyJson = """
            {
              "id": "rec-1",
              "personId": "p1",
              "amount": 200000.0,
              "shamsiYear": 1405,
              "shamsiMonth": 9,
              "timestamp": 1700000000000
            }
        """.trimIndent()

        val record = json.decodeFromString<PaymentRecord>(legacyJson)
        assertEquals(PaymentMethod.POS.code, record.paymentMethod)
        assertEquals(18, MIGRATION_18_19.startVersion)
        assertEquals(19, MIGRATION_18_19.endVersion)
    }

    @Test
    fun calculateIncludesSalaryOtherInShaparakAndCardToCardReconciliation() {
        val now = noonOnOffsetDays(0)
        val yesterday = noonOnOffsetDays(-1)

        val persons = listOf(
            Person(id = "c1", name = "حسن تاجی", category = "salary"),
            Person(id = "o1", name = "ناشناس", category = "salary_other", isAnonymous = true),
            Person(id = "o2", name = "کارت ۸۲۹۱", category = "salary_other", isAnonymous = true)
        )

        val payments = listOf(
            PaymentRecord(
                id = "y-committed", personId = "c1", amount = 8_300_000.0, shamsiYear = 1405, shamsiMonth = 9,
                timestamp = yesterday, createdAt = yesterday, category = "salary", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "y-other-1", personId = "o1", amount = 1_100_000.0, shamsiYear = 1405, shamsiMonth = 10,
                timestamp = yesterday, createdAt = yesterday, category = "salary_other", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "y-other-2", personId = "o2", amount = 900_000.0, shamsiYear = 1405, shamsiMonth = 10,
                timestamp = yesterday, createdAt = yesterday, category = "salary_other", paymentMethod = PaymentMethod.POS.code
            ),
            PaymentRecord(
                id = "t-other-card", personId = "o2", amount = 250_000.0, shamsiYear = 1405, shamsiMonth = 10,
                timestamp = now, createdAt = now, category = "salary_other", paymentMethod = PaymentMethod.CARD_POSTBANK.code
            )
        )

        val bankIncomes = listOf(
            PayamHesabIncomeRecord(
                id = 1L, bankName = "پست بانک", amountRial = 103_000_000L, amountToman = 10_300_000.0,
                subtype = PayamHesabReader.SUBTYPE_SHAPARAK, timestamp = now, title = "واریز شاپرک", rawMessage = ""
            ),
            PayamHesabIncomeRecord(
                id = 2L, bankName = "پست بانک", amountRial = 2_500_000L, amountToman = 250_000.0,
                subtype = PayamHesabReader.SUBTYPE_CARD_TO_CARD, timestamp = now, title = "واریز به کارت", rawMessage = ""
            )
        )

        val result = DailyReconciliationCalculator.calculate(
            persons = persons,
            payments = payments,
            bankIncomes = bankIncomes,
            providerStatus = BankProviderStatus.AVAILABLE,
            nowMillis = now
        )

        assertEquals(8_300_000.0, result.yesterdayPosTotal, 0.01)
        assertEquals(2_000_000.0, result.yesterdaySalaryOtherPosTotal, 0.01)
        assertEquals(10_300_000.0, result.yesterdayCombinedPosTotal, 0.01)
        assertTrue(result.isShaparakBalanced)
        assertEquals(0.0, result.shaparakVsYesterdayPosDiff, 0.01)

        assertEquals(250_000.0, result.todaySalaryOtherCardPostBankTotal, 0.01)
        assertEquals(250_000.0, result.todayCombinedCardPostBankTotal, 0.01)
        assertTrue(result.isCardToCardBalanced)
        assertFalse(result.hasBankMismatch)
        assertEquals(1, result.todayCount)
        assertTrue(result.todayPayments.single().isNonCommitted)
        assertEquals("ناشناس (کارت ۸۲۹۱)", result.todayPayments.single().personName)
    }
}
