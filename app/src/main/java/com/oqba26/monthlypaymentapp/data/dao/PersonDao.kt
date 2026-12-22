package com.oqba26.monthlypaymentapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.oqba26.monthlypaymentapp.data.model.Person
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {

    @Query("SELECT * FROM persons ORDER BY displayOrder ASC")
    fun getAllPersonsFlow(): Flow<List<Person>>

    @Query("SELECT * FROM persons ORDER BY displayOrder ASC")
    suspend fun getAllPersons(): List<Person>

    @Query("SELECT * FROM persons WHERE id = :id LIMIT 1")
    fun getPersonByIdFlow(id: String): Flow<Person?>

    @Query("SELECT * FROM persons WHERE id = :id LIMIT 1")
    suspend fun getPersonById(id: String): Person?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(persons: List<Person>)

    @Query("UPDATE persons SET isArchived = :isArchived, needsSync = 1 WHERE id = :personId")
    suspend fun updateArchivedStatus(personId: String, isArchived: Boolean)

    @Query("UPDATE persons SET displayOrder = :displayOrder WHERE id = :personId")
    suspend fun updateDisplayOrder(personId: String, displayOrder: Int)

    /** پاک‌کردن پرچم نیاز به سینک پس از ارسال موفق به سرور. */
    @Query("UPDATE persons SET needsSync = 0 WHERE id = :personId")
    suspend fun markSynced(personId: String)

    @Query("DELETE FROM persons WHERE id = :personId")
    suspend fun deleteById(personId: String)

    /** حذف گروهی — برای اعمال [com.oqba26.monthlypaymentapp.data.sync.MergePlan] در یک کوئری. */
    @Query("DELETE FROM persons WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM persons")
    suspend fun deleteAll()
}