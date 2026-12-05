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

        const val SUBTYPE_SHAPARAK = "SHAPARAK_SETTLEMENT"
        const val SUBTYPE_CARD_TO_CARD = "CARD_TO_CARD"
        const val SUBTYPE_ACCOUNT_DEPOSIT = "ACCOUNT_DEPOSIT"

        /**
         * فقط واریزی‌های معتبر برای مغایرت‌گیری حقوق ماهانه خوانده می‌شوند؛
         * برگشت عملیات (REVERSAL)، برداشت‌ها و بانک ملت آگاهانه کنار گذاشته می‌شوند.
         */
        val ALLOWED_SUBTYPES = setOf(
            SUBTYPE_SHAPARAK,
            SUBTYPE_CARD_TO_CARD,
            SUBTYPE_ACCOUNT_DEPOSIT
        )
    }
}
