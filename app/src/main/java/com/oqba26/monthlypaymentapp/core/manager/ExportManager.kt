package com.oqba26.monthlypaymentapp.core.manager

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.ExpenseType
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExportManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    fun exportYearlyReport(
        year: Int,
        persons: List<Person>,
        payments: List<PaymentRecord>,
        category: String = "salary",
    ): Boolean {
        val csvContent = StringBuilder()
        csvContent.append('\uFEFF')
        csvContent.append("نام,")
        (1..12).forEach { csvContent.append("${getPersianMonthName(it)},") }
        csvContent.append("مجموع\n")

        persons.filter { !it.isArchived && it.category == category }.forEach { person ->
            val safeName = "\"${person.name.replace("\"", "\"\"")}\""
            csvContent.append("$safeName,")
            var total = 0.0
            (1..12).forEach { month ->
                val monthAmount = payments
                    .filter { it.personId == person.id && it.shamsiMonth == month && it.category == category }
                    .sumOf { it.amount }
                if (monthAmount > 0.0) {
                    csvContent.append("${monthAmount.toLong()},")
                    total += monthAmount
                } else {
                    csvContent.append("-,")
                }
            }
            csvContent.append("${total.toLong()}\n")
        }

        return try {
            val fileName = "Report_${category}_$year.csv"
            val file = File(context.cacheDir, fileName)
            FileOutputStream(file).use { it.write(csvContent.toString().toByteArray(Charsets.UTF_8)) }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "اشتراک‌گذاری گزارش سال $year")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Log.e("ExportManager", "خطا در خروجی و اشتراک‌گذاری گزارش سالانه $year", e)
            false
        }
    }

    fun shareReceipt(payment: PaymentRecord, personName: String) {
        val methodTitle = PaymentMethod.fromCode(payment.paymentMethod).persianTitle
        val message = """
            📜 رسید پرداخت ماهانه
            👤 نام: $personName
            📅 بابت: ${getPersianMonthName(payment.shamsiMonth)} ${payment.shamsiYear.toString().toPersianDigits()}
            💰 مبلغ: ${formatNumberAsPersian(payment.amount)} تومان
            💳 روش پرداخت: $methodTitle
            📝 توضیحات: ${payment.description ?: "---"}
            ✅ با موفقیت ثبت شد.
        """.trimIndent()

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "اشتراک‌گذاری رسید")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun exportExpensesCsv(
        expenses: List<ExpenseRecord>,
        label: String,
    ): Boolean {
        val csv = StringBuilder()
        csv.append('\uFEFF')
        csv.append("نوع,عنوان,مبلغ (تومان),روش پرداخت,سال,ماه,تاریخ ثبت,بانک,طرف حساب,شماره مرجع,کد پیگیری,توضیحات\n")

        fun q(value: String?): String = "\"${(value ?: "").replace("\"", "\"\"")}\""

        expenses.sortedByDescending { it.timestamp }.forEach { exp ->
            val typeTitle = ExpenseType.title(exp.expenseType)
            val methodTitle = PaymentMethod.fromCode(exp.paymentMethod).persianTitle
            val dateText = exp.receiptDateTime?.takeIf { it.isNotBlank() }
                ?: formatTimestampToPersianDateTime(exp.timestamp)
            csv.append(
                listOf(
                    q(typeTitle),
                    q(exp.title),
                    exp.amount.toLong().toString(),
                    q(methodTitle),
                    exp.shamsiYear.toString(),
                    getPersianMonthName(exp.shamsiMonth),
                    q(dateText),
                    q(exp.receiptBankName),
                    q(exp.receiptCounterparty),
                    q(exp.receiptRrn),
                    q(exp.receiptTrace),
                    q(exp.description),
                ).joinToString(",")
            )
            csv.append('\n')
        }

        return try {
            val safeLabel = label.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.ifBlank { "all" }
            val file = File(context.cacheDir, "Expenses_${safeLabel}.csv")
            FileOutputStream(file).use { it.write(csv.toString().toByteArray(Charsets.UTF_8)) }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "اشتراک‌گذاری گزارش خرج‌کردها")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Log.e("ExportManager", "خطا در خروجی CSV خرج‌کردها", e)
            false
        }
    }
}
