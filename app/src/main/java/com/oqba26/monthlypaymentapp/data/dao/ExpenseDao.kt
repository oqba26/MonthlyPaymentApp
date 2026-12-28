package com.oqba26.monthlypaymentapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    fun getAllExpensesFlow(): Flow<List<ExpenseRecord>>

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    suspend fun getAllExpenses(): List<ExpenseRecord>

    @Query("SELECT * FROM expenses WHERE id = :expenseId LIMIT 1")
    suspend fun getExpenseById(expenseId: String): ExpenseRecord?

    @Query("SELECT * FROM expenses WHERE receiptRrn = :rrn AND receiptRrn IS NOT NULL AND receiptRrn != ''")
    suspend fun getExpensesByReceiptRrn(rrn: String): List<ExpenseRecord>

    @Query("SELECT * FROM expenses WHERE receiptTrace = :trace AND receiptTrace IS NOT NULL AND receiptTrace != ''")
    suspend fun getExpensesByReceiptTrace(trace: String): List<ExpenseRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(expenses: List<ExpenseRecord>)

    @Query("UPDATE expenses SET receiptImage = :serverFileName WHERE id = :expenseId")
    suspend fun updateReceiptImage(expenseId: String, serverFileName: String)

    @Query("UPDATE expenses SET needsSync = 0 WHERE id = :expenseId")
    suspend fun markSynced(expenseId: String)

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteById(expenseId: String)

    @Query("DELETE FROM expenses WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}
