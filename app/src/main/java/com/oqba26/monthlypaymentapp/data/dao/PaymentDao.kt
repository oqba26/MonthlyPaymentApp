package com.oqba26.monthlypaymentapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {

    @Query("SELECT * FROM payments ORDER BY timestamp DESC")
    fun getAllPaymentsFlow(): Flow<List<PaymentRecord>>

    @Query("SELECT * FROM payments ORDER BY timestamp DESC")
    suspend fun getAllPayments(): List<PaymentRecord>

    @Query("SELECT * FROM payments WHERE personId = :personId ORDER BY timestamp DESC")
    fun getPaymentsForPersonFlow(personId: String): Flow<List<PaymentRecord>>

    @Query("SELECT * FROM payments WHERE id = :paymentId LIMIT 1")
    suspend fun getPaymentById(paymentId: String): PaymentRecord?

    @Query("SELECT * FROM payments WHERE receiptRrn = :rrn")
    suspend fun getPaymentsByReceiptRrn(rrn: String): List<PaymentRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPaymentRecords(payments: List<PaymentRecord>)

    /** ذخیره نام فایل رسید آپلودشده در سرور پس از سینک موفق. */
    @Query("UPDATE payments SET receiptImage = :serverFileName WHERE id = :paymentId")
    suspend fun updateReceiptImage(paymentId: String, serverFileName: String)

    /** پاک‌کردن پرچم نیاز به سینک پس از ارسال موفق به سرور. */
    @Query("UPDATE payments SET needsSync = 0 WHERE id = :paymentId")
    suspend fun markSynced(paymentId: String)

    @Query("DELETE FROM payments WHERE id = :paymentId")
    suspend fun deleteById(paymentId: String)

    @Query("DELETE FROM payments WHERE personId = :personId")
    suspend fun deletePaymentsForPerson(personId: String)

    /** حذف گروهی — برای اعمال [com.oqba26.monthlypaymentapp.data.sync.MergePlan] در یک کوئری. */
    @Query("DELETE FROM payments WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM payments")
    suspend fun deleteAllPaymentRecords()
}