package com.oqba26.monthlypaymentapp.data.provider

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.net.toUri

data class PayamHesabIncomeRecord(
    val id: Long,
    val bankName: String,
    val amountRial: Long,
    val amountToman: Double,
    val subtype: String,
    val timestamp: Long,
    val title: String,
    val rawMessage: String
)

data class PayamHesabLatestBalance(
    val bankName: String,
    val balanceRial: Long,
    val balanceToman: Double,
    val timestamp: Long,
    val title: String,
    val rawMessage: String,
)

data class PayamHesabExcludedSummary(
    val bankName: String,
    val incomeRial: Long,
    val expenseRial: Long,
    val netRial: Long,
    val netToman: Double,
    val count: Int,
)

data class PayamHesabPersonalSummary(
    val bankName: String,
    val incomeRial: Long,
    val incomeToman: Double,
    val expenseRial: Long,
    val netRial: Long,
    val netToman: Double,
    val count: Int,
)

sealed interface PayamHesabPersonalSummaryResult {
    data class Available(val summary: PayamHesabPersonalSummary) : PayamHesabPersonalSummaryResult
    data object NotInstalled : PayamHesabPersonalSummaryResult
    data object PermissionDenied : PayamHesabPersonalSummaryResult
    data class Error(val message: String) : PayamHesabPersonalSummaryResult
}

sealed interface PayamHesabLatestBalanceResult {
    data class Available(val balance: PayamHesabLatestBalance) : PayamHesabLatestBalanceResult
    data object NotFound : PayamHesabLatestBalanceResult
    data object NotInstalled : PayamHesabLatestBalanceResult
    data object PermissionDenied : PayamHesabLatestBalanceResult
    data class Error(val message: String) : PayamHesabLatestBalanceResult
}

sealed interface PayamHesabExcludedSummaryResult {
    data class Available(val summary: PayamHesabExcludedSummary) : PayamHesabExcludedSummaryResult
    data object NotInstalled : PayamHesabExcludedSummaryResult
    data object PermissionDenied : PayamHesabExcludedSummaryResult
    data class Error(val message: String) : PayamHesabExcludedSummaryResult
}

sealed interface PayamHesabReadResult {
    data class Success(val records: List<PayamHesabIncomeRecord>) : PayamHesabReadResult
    data object NotInstalled : PayamHesabReadResult
    data object PermissionDenied : PayamHesabReadResult
    data class Error(val message: String) : PayamHesabReadResult
}

@Singleton
class PayamHesabReader @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    suspend fun readIncomes(fromMillis: Long, toMillis: Long): PayamHesabReadResult =
        withContext(Dispatchers.IO) {
            if (!isProviderAvailable()) {
                return@withContext PayamHesabReadResult.NotInstalled
            }

            val uri = CONTENT_URI_STRING.toUri().buildUpon()
                .appendQueryParameter("from", fromMillis.toString())
                .appendQueryParameter("to", toMillis.toString())
                .build()

            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                    ?: return@withContext PayamHesabReadResult.Error("پاسخی از برنامه پیام‌حساب دریافت نشد.")

                val items = mutableListOf<PayamHesabIncomeRecord>()
                cursor.use { c ->
                    val idIdx = c.getColumnIndex("_id")
                    val bankIdx = c.getColumnIndex("bankName")
                    val amountIdx = c.getColumnIndex("amount")
                    val subtypeIdx = c.getColumnIndex("subtype")
                    val timestampIdx = c.getColumnIndex("timestamp")
                    val titleIdx = c.getColumnIndex("title")
                    val rawIdx = c.getColumnIndex("rawMessage")

                    while (c.moveToNext()) {
                        val subtype = if (subtypeIdx >= 0) c.getString(subtypeIdx).orEmpty() else ""
                        if (subtype !in ALLOWED_SUBTYPES) continue

                        val amountRial = if (amountIdx >= 0) c.getLong(amountIdx) else 0L
                        val amountToman = amountRial / 10.0

                        items += PayamHesabIncomeRecord(
                            id = if (idIdx >= 0) c.getLong(idIdx) else 0L,
                            bankName = if (bankIdx >= 0) c.getString(bankIdx).orEmpty() else "",
                            amountRial = amountRial,
                            amountToman = amountToman,
                            subtype = subtype,
                            timestamp = if (timestampIdx >= 0) c.getLong(timestampIdx) else 0L,
                            title = if (titleIdx >= 0) c.getString(titleIdx).orEmpty() else "",
                            rawMessage = if (rawIdx >= 0) c.getString(rawIdx).orEmpty() else ""
                        )
                    }
                }
                PayamHesabReadResult.Success(items)
            } catch (_: SecurityException) {
                PayamHesabReadResult.PermissionDenied
            } catch (_: IllegalArgumentException) {
                PayamHesabReadResult.NotInstalled
            } catch (e: Exception) {
                PayamHesabReadResult.Error(e.message ?: "خطای نامشخص در خواندن اطلاعات بانکی")
            }
        }

    suspend fun readExpenses(fromMillis: Long, toMillis: Long): PayamHesabReadResult =
        withContext(Dispatchers.IO) {
            if (!isProviderAvailable()) {
                return@withContext PayamHesabReadResult.NotInstalled
            }

            val uri = EXPENSES_CONTENT_URI_STRING.toUri().buildUpon()
                .appendQueryParameter("from", fromMillis.toString())
                .appendQueryParameter("to", toMillis.toString())
                .build()

            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                    ?: return@withContext PayamHesabReadResult.Error("پاسخی از بخش برداشت‌های پیام‌حساب دریافت نشد.")

                val items = mutableListOf<PayamHesabIncomeRecord>()
                cursor.use { c ->
                    val idIdx = c.getColumnIndex("_id")
                    val bankIdx = c.getColumnIndex("bankName")
                    val amountIdx = c.getColumnIndex("amount")
                    val subtypeIdx = c.getColumnIndex("subtype")
                    val timestampIdx = c.getColumnIndex("timestamp")
                    val titleIdx = c.getColumnIndex("title")
                    val rawIdx = c.getColumnIndex("rawMessage")

                    while (c.moveToNext()) {
                        val subtype = if (subtypeIdx >= 0) c.getString(subtypeIdx).orEmpty() else ""
                        if (subtype !in ALLOWED_EXPENSE_SUBTYPES) continue

                        val amountRial = if (amountIdx >= 0) c.getLong(amountIdx) else 0L
                        val amountToman = amountRial / 10.0

                        items += PayamHesabIncomeRecord(
                            id = if (idIdx >= 0) c.getLong(idIdx) else 0L,
                            bankName = if (bankIdx >= 0) c.getString(bankIdx).orEmpty() else "",
                            amountRial = amountRial,
                            amountToman = amountToman,
                            subtype = subtype,
                            timestamp = if (timestampIdx >= 0) c.getLong(timestampIdx) else 0L,
                            title = if (titleIdx >= 0) c.getString(titleIdx).orEmpty() else "",
                            rawMessage = if (rawIdx >= 0) c.getString(rawIdx).orEmpty() else ""
                        )
                    }
                }
                PayamHesabReadResult.Success(items)
            } catch (_: SecurityException) {
                PayamHesabReadResult.PermissionDenied
            } catch (_: IllegalArgumentException) {
                PayamHesabReadResult.Error("نسخه فعلی پیام‌حساب از خروجی برداشت‌ها پشتیبانی نمی‌کند؛ آن را به‌روزرسانی کنید.")
            } catch (e: Exception) {
                PayamHesabReadResult.Error(e.message ?: "خطای نامشخص در خواندن برداشت‌های بانکی")
            }
        }

    suspend fun readLatestPostBankBalance(): PayamHesabLatestBalanceResult =
        withContext(Dispatchers.IO) {
            if (!isProviderAvailable()) {
                return@withContext PayamHesabLatestBalanceResult.NotInstalled
            }

            val uri = LATEST_BALANCE_URI_STRING.toUri().buildUpon()
                .appendQueryParameter("bankName", POST_BANK_PERSIAN_NAME)
                .build()

            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                    ?: return@withContext PayamHesabLatestBalanceResult.Error("پاسخی برای موجودی پست‌بانک دریافت نشد.")

                cursor.use { c ->
                    if (!c.moveToFirst()) {
                        return@withContext PayamHesabLatestBalanceResult.NotFound
                    }
                    val bankIdx = c.getColumnIndex("bankName")
                    val balIdx = c.getColumnIndex("balanceAfter")
                    val tsIdx = c.getColumnIndex("timestamp")
                    val titleIdx = c.getColumnIndex("title")
                    val rawIdx = c.getColumnIndex("rawMessage")
                    val bank = if (bankIdx >= 0) c.getString(bankIdx).orEmpty() else POST_BANK_PERSIAN_NAME
                    // اطمینان دوطرفه که هیچ‌گاه موجودی بانک ملت برنگردد
                    if (bank.isNotBlank() && !bank.contains("پست")) {
                        return@withContext PayamHesabLatestBalanceResult.NotFound
                    }
                    val balanceRial = if (balIdx >= 0 && !c.isNull(balIdx)) c.getLong(balIdx) else {
                        return@withContext PayamHesabLatestBalanceResult.NotFound
                    }
                    PayamHesabLatestBalanceResult.Available(
                        PayamHesabLatestBalance(
                            bankName = bank,
                            balanceRial = balanceRial,
                            balanceToman = balanceRial / 10.0,
                            timestamp = if (tsIdx >= 0) c.getLong(tsIdx) else 0L,
                            title = if (titleIdx >= 0) c.getString(titleIdx).orEmpty() else "",
                            rawMessage = if (rawIdx >= 0) c.getString(rawIdx).orEmpty() else "",
                        )
                    )
                }
            } catch (_: SecurityException) {
                PayamHesabLatestBalanceResult.PermissionDenied
            } catch (_: IllegalArgumentException) {
                PayamHesabLatestBalanceResult.Error("نسخه فعلی پیام‌حساب از خواندن آخرین موجودی پست‌بانک پشتیبانی نمی‌کند؛ آن را به‌روزرسانی کنید.")
            } catch (e: Exception) {
                PayamHesabLatestBalanceResult.Error(e.message ?: "خطا در خواندن آخرین موجودی پست‌بانک")
            }
        }

    suspend fun readPostBankExcludedSummary(): PayamHesabExcludedSummaryResult =
        withContext(Dispatchers.IO) {
            if (!isProviderAvailable()) {
                return@withContext PayamHesabExcludedSummaryResult.NotInstalled
            }

            val uri = EXCLUDED_SUMMARY_URI_STRING.toUri().buildUpon()
                .appendQueryParameter("bankName", POST_BANK_PERSIAN_NAME)
                .build()

            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                    ?: return@withContext PayamHesabExcludedSummaryResult.Error("پاسخی برای مبالغ امانی دریافت نشد.")

                cursor.use { c ->
                    if (!c.moveToFirst()) {
                        return@withContext PayamHesabExcludedSummaryResult.Available(
                            PayamHesabExcludedSummary(POST_BANK_PERSIAN_NAME, 0L, 0L, 0L, 0.0, 0)
                        )
                    }
                    val bankIdx = c.getColumnIndex("bankName")
                    val incIdx = c.getColumnIndex("incomeSum")
                    val expIdx = c.getColumnIndex("expenseSum")
                    val netIdx = c.getColumnIndex("netAmount")
                    val cntIdx = c.getColumnIndex("count")
                    val netRial = if (netIdx >= 0) c.getLong(netIdx) else 0L
                    PayamHesabExcludedSummaryResult.Available(
                        PayamHesabExcludedSummary(
                            bankName = if (bankIdx >= 0) c.getString(bankIdx).orEmpty() else POST_BANK_PERSIAN_NAME,
                            incomeRial = if (incIdx >= 0) c.getLong(incIdx) else 0L,
                            expenseRial = if (expIdx >= 0) c.getLong(expIdx) else 0L,
                            netRial = netRial,
                            netToman = netRial / 10.0,
                            count = if (cntIdx >= 0) c.getInt(cntIdx) else 0,
                        )
                    )
                }
            } catch (_: SecurityException) {
                PayamHesabExcludedSummaryResult.PermissionDenied
            } catch (_: IllegalArgumentException) {
                PayamHesabExcludedSummaryResult.Error("نسخه فعلی پیام‌حساب از خروجی مبالغ امانی پشتیبانی نمی‌کند؛ آن را به‌روزرسانی کنید.")
            } catch (e: Exception) {
                PayamHesabExcludedSummaryResult.Error(e.message ?: "خطا در خواندن مبالغ امانی پست‌بانک")
            }
        }

    suspend fun readPostBankPersonalSummary(
        fromMillis: Long? = null,
        toMillis: Long? = null,
    ): PayamHesabPersonalSummaryResult =
        withContext(Dispatchers.IO) {
            if (!isProviderAvailable()) {
                return@withContext PayamHesabPersonalSummaryResult.NotInstalled
            }

            val builder = PERSONAL_SUMMARY_URI_STRING.toUri().buildUpon()
                .appendQueryParameter("bankName", POST_BANK_PERSIAN_NAME)
            if (fromMillis != null && toMillis != null) {
                builder.appendQueryParameter("from", fromMillis.toString())
                builder.appendQueryParameter("to", toMillis.toString())
            }
            val uri = builder.build()

            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                    ?: return@withContext PayamHesabPersonalSummaryResult.Error("پاسخی برای مبالغ شخصی دریافت نشد.")

                cursor.use { c ->
                    if (!c.moveToFirst()) {
                        return@withContext PayamHesabPersonalSummaryResult.Available(
                            PayamHesabPersonalSummary(POST_BANK_PERSIAN_NAME, 0L, 0.0, 0L, 0L, 0.0, 0)
                        )
                    }
                    val bankIdx = c.getColumnIndex("bankName")
                    val incIdx = c.getColumnIndex("incomeSum")
                    val expIdx = c.getColumnIndex("expenseSum")
                    val netIdx = c.getColumnIndex("netAmount")
                    val cntIdx = c.getColumnIndex("count")
                    val bank = if (bankIdx >= 0) c.getString(bankIdx).orEmpty() else POST_BANK_PERSIAN_NAME
                    if (bank.isNotBlank() && !bank.contains("پست")) {
                        return@withContext PayamHesabPersonalSummaryResult.Available(
                            PayamHesabPersonalSummary(POST_BANK_PERSIAN_NAME, 0L, 0.0, 0L, 0L, 0.0, 0)
                        )
                    }
                    val incomeRial = if (incIdx >= 0) c.getLong(incIdx) else 0L
                    val netRial = if (netIdx >= 0) c.getLong(netIdx) else 0L
                    PayamHesabPersonalSummaryResult.Available(
                        PayamHesabPersonalSummary(
                            bankName = bank,
                            incomeRial = incomeRial,
                            incomeToman = incomeRial / 10.0,
                            expenseRial = if (expIdx >= 0) c.getLong(expIdx) else 0L,
                            netRial = netRial,
                            netToman = netRial / 10.0,
                            count = if (cntIdx >= 0) c.getInt(cntIdx) else 0,
                        )
                    )
                }
            } catch (_: SecurityException) {
                PayamHesabPersonalSummaryResult.PermissionDenied
            } catch (_: IllegalArgumentException) {
                PayamHesabPersonalSummaryResult.Error("نسخه فعلی پیام‌حساب از خروجی مبالغ شخصی پشتیبانی نمی‌کند؛ آن را به‌روزرسانی کنید.")
            } catch (e: Exception) {
                PayamHesabPersonalSummaryResult.Error(e.message ?: "خطا در خواندن مبالغ شخصی پست‌بانک")
            }
        }

    private fun isProviderAvailable(): Boolean {
        return try {
            val pm = context.packageManager
            val providerInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveContentProvider(
                    AUTHORITY,
                    PackageManager.ComponentInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(AUTHORITY, 0)
            }
            if (providerInfo != null) return true

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    PAYAM_HESAB_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(PAYAM_HESAB_PACKAGE, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val PAYAM_HESAB_PACKAGE = "com.oqba26.payamhesab"
        const val AUTHORITY = "com.oqba26.payamhesab.provider"
        const val CONTENT_URI_STRING = "content://$AUTHORITY/incomes"
        const val EXPENSES_CONTENT_URI_STRING = "content://$AUTHORITY/expenses"
        const val LATEST_BALANCE_URI_STRING = "content://$AUTHORITY/latest_balance"
        const val EXCLUDED_SUMMARY_URI_STRING = "content://$AUTHORITY/excluded_summary"
        const val PERSONAL_SUMMARY_URI_STRING = "content://$AUTHORITY/personal_summary"
        const val POST_BANK_PERSIAN_NAME = "پست بانک"

        const val SUBTYPE_SHAPARAK = "SHAPARAK_SETTLEMENT"
        const val SUBTYPE_CARD_TO_CARD = "CARD_TO_CARD"
        const val SUBTYPE_ACCOUNT_DEPOSIT = "ACCOUNT_DEPOSIT"

        const val SUBTYPE_POS_PURCHASE = "POS_PURCHASE"
        const val SUBTYPE_CARD_WITHDRAW = "CARD_WITHDRAW"
        const val SUBTYPE_ACCOUNT_WITHDRAW = "ACCOUNT_WITHDRAW"

        /**
         * فقط واریزی‌های معتبر برای مغایرت‌گیری حقوق ماهانه خوانده می‌شوند؛
         * برگشت عملیات (REVERSAL)، برداشت‌ها و بانک ملت آگاهانه کنار گذاشته می‌شوند.
         */
        val ALLOWED_SUBTYPES = setOf(
            SUBTYPE_SHAPARAK,
            SUBTYPE_CARD_TO_CARD,
            SUBTYPE_ACCOUNT_DEPOSIT
        )

        /** برداشت‌های کارت/حساب مشترک پست‌بانک برای مغایرت‌گیری خرج‌کردها */
        val ALLOWED_EXPENSE_SUBTYPES = setOf(
            SUBTYPE_POS_PURCHASE,
            SUBTYPE_CARD_WITHDRAW,
            SUBTYPE_ACCOUNT_WITHDRAW
        )
    }
}
