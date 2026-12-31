@file:Suppress("unused")

package com.oqba26.monthlypaymentapp.data.repository

import androidx.room.withTransaction
import com.oqba26.monthlypaymentapp.data.dao.ExpenseDao
import com.oqba26.monthlypaymentapp.data.dao.PaymentDao
import com.oqba26.monthlypaymentapp.data.dao.PersonDao
import com.oqba26.monthlypaymentapp.data.dao.SyncQueueDao
import com.oqba26.monthlypaymentapp.data.database.AppDatabase
import com.oqba26.monthlypaymentapp.data.model.BackupData
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.data.model.SyncQueue
import com.oqba26.monthlypaymentapp.data.model.SyncOperation
import com.oqba26.monthlypaymentapp.data.model.SyncType
import com.oqba26.monthlypaymentapp.data.sync.SyncMerger
import kotlinx.coroutines.flow.Flow
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class LocalPersonRepository(
    private val personDao: PersonDao,
    private val paymentDao: PaymentDao,
    private val syncQueueDao: SyncQueueDao,
    private val expenseDao: ExpenseDao,
    private val database: AppDatabase
) {
    private val recentlyDeletedPaymentIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val recentlyDeletedPersonIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val recentlyDeletedExpenseIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val recentlySyncedPersonIds = ConcurrentHashMap<String, Long>()
    private val recentlySyncedPaymentIds = ConcurrentHashMap<String, Long>()
    private val recentlySyncedExpenseIds = ConcurrentHashMap<String, Long>()
    // Reads
    fun getAllPersonsFlow(): Flow<List<Person>> = personDao.getAllPersonsFlow()
    fun getAllPaymentsFlow(): Flow<List<PaymentRecord>> = paymentDao.getAllPaymentsFlow()
    fun getAllExpensesFlow(): Flow<List<ExpenseRecord>> = expenseDao.getAllExpensesFlow()
    fun getPersonByIdFlow(personId: String): Flow<Person?> = personDao.getPersonByIdFlow(personId)
    fun getPaymentsForPersonFlow(personId: String): Flow<List<PaymentRecord>> =
        paymentDao.getPaymentsForPersonFlow(personId)

    suspend fun getPaymentById(paymentId: String): PaymentRecord? = paymentDao.getPaymentById(paymentId)
    suspend fun getExpenseById(expenseId: String): ExpenseRecord? = expenseDao.getExpenseById(expenseId)
    suspend fun getPaymentsByReceiptRrn(rrn: String): List<PaymentRecord> =
        if (rrn.isBlank()) emptyList() else paymentDao.getPaymentsByReceiptRrn(rrn)
    suspend fun getExpensesByReceiptRrn(rrn: String): List<ExpenseRecord> =
        if (rrn.isBlank()) emptyList() else expenseDao.getExpensesByReceiptRrn(rrn)
    suspend fun getExpensesByReceiptTrace(trace: String): List<ExpenseRecord> =
        if (trace.isBlank()) emptyList() else expenseDao.getExpensesByReceiptTrace(trace)
    suspend fun updatePaymentReceiptImage(paymentId: String, serverFileName: String) {
        if (serverFileName.isNotBlank()) {
            paymentDao.updateReceiptImage(paymentId, serverFileName)
        }
    }
    suspend fun updateExpenseReceiptImage(expenseId: String, serverFileName: String) {
        if (serverFileName.isNotBlank()) {
            expenseDao.updateReceiptImage(expenseId, serverFileName)
        }
    }
    suspend fun getPersonById(personId: String): Person? = personDao.getPersonById(personId)

    /**
     * ادغام غیرمخربِ داده‌ی سرور با داده‌ی محلی.
     *
     * جانشین `syncAll` قبلی است که اول `deleteAll()` می‌زد و بعد داده‌ی سرور را درج می‌کرد؛
     * آن رفتار هر تغییر محلیِ هنوز-ارسال-نشده را نابود می‌کرد.
     *
     * اینجا هیچ `deleteAll`ی وجود ندارد. تصمیمِ «چه چیزی حذف شود» را [SyncMerger] می‌گیرد
     * (که تست واحد دارد) و رکوردهای موجود در صف سینک یا دارای `needsSync` را کنار می‌گذارد.
     *
     * فقط با داده‌ی **معتبرِ** سرور صدا زده شود — یعنی بعد از اینکه
     * [com.oqba26.monthlypaymentapp.data.repository.NetworkRepository.refresh] مقدار `true` برگردانده باشد.
     */
    suspend fun mergeFromServer(persons: List<Person>, payments: List<PaymentRecord>) {
        database.withTransaction {
            // خواندن با تابع suspend و نه collect کردن Flow:
            // collect کردن Flow روم داخل تراکنش خطر deadlock دارد.
            val localPersons = personDao.getAllPersons()
            val localPayments = paymentDao.getAllPayments()
            val pendingIds = syncQueueDao.getAllPending().map { it.entityId }.toSet() + recentlyDeletedPersonIds + recentlyDeletedPaymentIds

            val personPlan = SyncMerger.planPersons(localPersons, persons, pendingIds)
            val paymentPlan = SyncMerger.planPayments(localPayments, payments, pendingIds)

            if (personPlan.upserts.isNotEmpty()) personDao.insertAll(personPlan.upserts)
            if (paymentPlan.upserts.isNotEmpty()) paymentDao.insertAllPaymentRecords(paymentPlan.upserts)

            // پاک‌سازی آی‌دی‌های حذف‌شده که سرور هم دیگر آن‌ها را برنمی‌گرداند
            recentlyDeletedPersonIds.removeAll { id -> persons.none { it.id == id } }
            recentlyDeletedPaymentIds.removeAll { id -> payments.none { it.id == id } }

            // خودترمیمی: فقط رکوردهای محلی که نیاز به سینک دارند (آفلاین ایجاد شده‌اند) و در سرور نیستند ارسال شوند
            val nowMs = System.currentTimeMillis()
            val serverPersonIds = persons.map { it.id }.toSet()
            val syncedPersonGraceIds = SyncMerger.activeRecentlySyncedIds(
                entries = recentlySyncedPersonIds,
                serverIds = serverPersonIds,
                nowMs = nowMs,
                graceMs = RECENTLY_SYNCED_GRACE_MS
            )
            recentlySyncedPersonIds.keys.retainAll(syncedPersonGraceIds)

            val offlinePersons = localPersons.filter { it.needsSync && it.id !in serverPersonIds && it.id !in pendingIds }
            for (p in offlinePersons) {
                personDao.insertAll(listOf(p))
                syncQueueDao.insert(SyncQueue(entityId = p.id, type = SyncType.PERSON, operation = SyncOperation.INSERT))
            }
            // محافظت نهایی: اگر سرور لیست اشخاص را کاملاً خالی برگرداند ولی روی گوشی داده وجود دارد،
            // احتمالاً توکن/قاعده دسترسی سرور پاسخ خالی برگردانده است؛ هیچ رکورد محلی پاک نمی‌شود.
            if (persons.isEmpty() && localPersons.isNotEmpty()) {
                return@withTransaction
            }

            // رکوردهایی که قبلاً سینک شده بودند ولی روی سرور حذف شده‌اند، از دیتابیس محلی هم حذف می‌شوند
            val deletedPersonIds = localPersons
                .filter { !it.needsSync && it.id !in serverPersonIds && it.id !in pendingIds && it.id !in syncedPersonGraceIds }
                .map { it.id }
            if (deletedPersonIds.isNotEmpty()) {
                personDao.deleteByIds(deletedPersonIds)
            }

            val deletedPersonIdSet = deletedPersonIds.toSet()
            val serverPaymentIds = payments.map { it.id }.toSet()
            val syncedPaymentGraceIds = SyncMerger.activeRecentlySyncedIds(
                entries = recentlySyncedPaymentIds,
                serverIds = serverPaymentIds,
                nowMs = nowMs,
                graceMs = RECENTLY_SYNCED_GRACE_MS
            )
            recentlySyncedPaymentIds.keys.retainAll(syncedPaymentGraceIds)

            val offlinePayments = localPayments.filter { it.needsSync && it.id !in serverPaymentIds && it.id !in pendingIds }
            for (p in offlinePayments) {
                paymentDao.insertAllPaymentRecords(listOf(p))
                syncQueueDao.insert(SyncQueue(entityId = p.id, type = SyncType.PAYMENT, operation = SyncOperation.INSERT))
            }
            val deletedPaymentIds = localPayments
                .filter {
                    !it.needsSync &&
                        it.id !in pendingIds &&
                        it.id !in syncedPaymentGraceIds &&
                        (it.id !in serverPaymentIds || it.personId in deletedPersonIdSet)
                }
                .map { it.id }
            if (deletedPaymentIds.isNotEmpty()) {
                paymentDao.deleteByIds(deletedPaymentIds)
            }

            // پرداخت‌های چندمرحله‌ای (پرداخت جزئی / علی‌الحساب) در یک ماه مجاز هستند،
            // بنابراین رکوردهای هم‌ماه حذف نمی‌شوند و مجموع آن‌ها ملاک تسویه قرار می‌گیرد.
        }
    }

    /**
     * درج/به‌روزرسانی غیرمخرب برای سینک‌های جزئی (مثل پوش نوتیفیکیشن FCM و Worker).
     * برخلاف [mergeFromServer]، هیچ رکورد محلیِ قدیمی‌تری را به خاطر نبودن در لیستِ جزئی حذف نمی‌کند.
     */
    suspend fun upsertPartialFromServer(persons: List<Person>, payments: List<PaymentRecord>) {
        if (persons.isEmpty() && payments.isEmpty()) return
        database.withTransaction {
            val pendingIds = syncQueueDao.getAllPending().map { it.entityId }.toSet() +
                recentlyDeletedPersonIds +
                recentlyDeletedPaymentIds

            if (persons.isNotEmpty()) {
                val localPersons = personDao.getAllPersons()
                val personPlan = SyncMerger.planPersons(localPersons, persons, pendingIds)
                if (personPlan.upserts.isNotEmpty()) {
                    personDao.insertAll(personPlan.upserts)
                }
            }

            if (payments.isNotEmpty()) {
                val localPayments = paymentDao.getAllPayments()
                val paymentPlan = SyncMerger.planPayments(localPayments, payments, pendingIds)
                if (paymentPlan.upserts.isNotEmpty()) {
                    paymentDao.insertAllPaymentRecords(paymentPlan.upserts)
                }
            }
        }
    }

    suspend fun mergeExpensesFromServer(expenses: List<ExpenseRecord>) {
        database.withTransaction {
            val localExpenses = expenseDao.getAllExpenses()
            val pendingIds = syncQueueDao.getAllPending().map { it.entityId }.toSet() + recentlyDeletedExpenseIds

            val plan = SyncMerger.planExpenses(localExpenses, expenses, pendingIds)
            if (plan.upserts.isNotEmpty()) expenseDao.insertAll(plan.upserts)

            recentlyDeletedExpenseIds.removeAll { id -> expenses.none { it.id == id } }

            val nowMs = System.currentTimeMillis()
            val serverIds = expenses.map { it.id }.toSet()
            val graceIds = SyncMerger.activeRecentlySyncedIds(
                entries = recentlySyncedExpenseIds,
                serverIds = serverIds,
                nowMs = nowMs,
                graceMs = RECENTLY_SYNCED_GRACE_MS
            )
            recentlySyncedExpenseIds.keys.retainAll(graceIds)

            val offlineExpenses = localExpenses.filter { it.needsSync && it.id !in serverIds && it.id !in pendingIds }
            for (e in offlineExpenses) {
                expenseDao.insertAll(listOf(e))
                syncQueueDao.insert(SyncQueue(entityId = e.id, type = SyncType.EXPENSE, operation = SyncOperation.INSERT))
            }

            val deletedIds = localExpenses
                .filter { !it.needsSync && it.id !in serverIds && it.id !in pendingIds && it.id !in graceIds }
                .map { it.id }
            if (deletedIds.isNotEmpty()) {
                expenseDao.deleteByIds(deletedIds)
            }
        }
    }

    // Backup/Restore
    suspend fun getDataForBackup(): BackupData {
        val persons = personDao.getAllPersons()
        val payments = paymentDao.getAllPayments()
        val expenses = expenseDao.getAllExpenses()
        return BackupData(persons = persons, payments = payments, expenses = expenses)
    }

    /**
     * بازگردانی کامل از یک نسخه‌ی پشتیبان.
     *
     * برخلاف [mergeFromServer]، این عملیات عمداً مخرب است — کاربر صریحاً خواسته وضعیت فعلی
     * با نسخه‌ی پشتیبان جایگزین شود. صدازننده باید قبلش snapshot بگیرد
     * ([com.oqba26.monthlypaymentapp.core.manager.BackupManager.restoreSnapshot] این کار را می‌کند).
     *
     * صف سینک هم بازسازی می‌شود. قبلاً دست‌نخورده می‌ماند و دو مشکل داشت:
     *  - آیتم‌های قدیمی به رکوردهای پاک‌شده اشاره می‌کردند.
     *  - داده‌ی بازیابی‌شده هرگز به سرور نمی‌رفت، پس اولین سینکِ بعدی دوباره پاکش می‌کرد.
     */
    suspend fun restoreBackup(
        backupData: BackupData,
        extraServerPersonIds: Set<String> = emptySet(),
        extraServerPaymentIds: Set<String> = emptySet(),
        extraServerExpenseIds: Set<String> = emptySet(),
    ) {
        recentlyDeletedPersonIds.clear()
        recentlyDeletedPaymentIds.clear()
        recentlyDeletedExpenseIds.clear()
        recentlySyncedPersonIds.clear()
        recentlySyncedPaymentIds.clear()
        recentlySyncedExpenseIds.clear()
        database.withTransaction {
            val existingPersonIds = personDao.getAllPersons().map { it.id }.toSet()
            val existingPaymentIds = paymentDao.getAllPayments().map { it.id }.toSet()
            val existingExpenseIds = expenseDao.getAllExpenses().map { it.id }.toSet()

            personDao.deleteAll()
            paymentDao.deleteAllPaymentRecords()
            expenseDao.deleteAll()
            syncQueueDao.deleteAll()

            val safePersons = backupData.persons.map { p ->
                val name = p.name.trim()
                val id = p.id.ifBlank { UUID.randomUUID().toString() }
                p.copy(id = id, name = name, needsSync = true)
            }
            val safePayments = backupData.payments.map { it.copy(needsSync = true) }
            val safeExpenses = backupData.expenses.map { e ->
                val id = e.id.ifBlank { UUID.randomUUID().toString() }
                e.copy(id = id, needsSync = true)
            }

            val restoredPersonIds = safePersons.map { it.id }.toSet()
            val restoredPaymentIds = safePayments.map { it.id }.toSet()
            val restoredExpenseIds = safeExpenses.map { it.id }.toSet()

            val removedPersonIds = (existingPersonIds + extraServerPersonIds) - restoredPersonIds
            val removedPaymentIds = (existingPaymentIds + extraServerPaymentIds) - restoredPaymentIds
            val removedExpenseIds = (existingExpenseIds + extraServerExpenseIds) - restoredExpenseIds

            recentlyDeletedPersonIds.addAll(removedPersonIds)
            recentlyDeletedPaymentIds.addAll(removedPaymentIds)
            recentlyDeletedExpenseIds.addAll(removedExpenseIds)

            personDao.insertAll(safePersons)
            paymentDao.insertAllPaymentRecords(safePayments)
            if (safeExpenses.isNotEmpty()) expenseDao.insertAll(safeExpenses)

            // حذف رکوردهایی که روی گوشی یا سرور بوده ولی در نسخه پشتیبان نیستند
            // تا در سینک بعدی دوباره برنگردند.
            removedExpenseIds.forEach { id ->
                syncQueueDao.insert(
                    SyncQueue(entityId = id, type = SyncType.EXPENSE, operation = SyncOperation.DELETE)
                )
            }
            removedPaymentIds.forEach { id ->
                syncQueueDao.insert(
                    SyncQueue(entityId = id, type = SyncType.PAYMENT, operation = SyncOperation.DELETE)
                )
            }
            removedPersonIds.forEach { id ->
                syncQueueDao.insert(
                    SyncQueue(entityId = id, type = SyncType.PERSON, operation = SyncOperation.DELETE)
                )
            }

            // همه‌ی رکوردهای بازیابی‌شده باید دوباره به سرور برسند.
            safePersons.forEach {
                syncQueueDao.insert(
                    SyncQueue(entityId = it.id, type = SyncType.PERSON, operation = SyncOperation.INSERT)
                )
            }
            safePayments.forEach {
                syncQueueDao.insert(
                    SyncQueue(entityId = it.id, type = SyncType.PAYMENT, operation = SyncOperation.INSERT)
                )
            }
            safeExpenses.forEach {
                syncQueueDao.insert(
                    SyncQueue(entityId = it.id, type = SyncType.EXPENSE, operation = SyncOperation.INSERT)
                )
            }
        }
    }

    // Local-First Write Operations
    suspend fun insertPersonLocally(person: Person) {
        database.withTransaction {
            personDao.insertAll(listOf(person.copy(needsSync = true)))
            syncQueueDao.insert(SyncQueue(entityId = person.id, type = SyncType.PERSON, operation = SyncOperation.INSERT))
        }
    }

    suspend fun updatePersonLocally(person: Person) {
        database.withTransaction {
            personDao.insertAll(listOf(person.copy(needsSync = true)))
            syncQueueDao.insert(SyncQueue(entityId = person.id, type = SyncType.PERSON, operation = SyncOperation.UPDATE))
        }
    }

    /**
     * تغییر دسته شخص (مثلاً انتقال بین «متعهد» و «غیرمتعهد») به صورت اتمی
     * همراه با انتقال همه پرداخت‌های ثبت‌شده‌ی او و افزودن به صف همگام‌سازی.
     */
    suspend fun updatePersonCategoryLocally(
        updatedPerson: Person,
        updatedPayments: List<PaymentRecord>
    ) {
        database.withTransaction {
            personDao.insertAll(listOf(updatedPerson.copy(needsSync = true)))
            syncQueueDao.insert(SyncQueue(entityId = updatedPerson.id, type = SyncType.PERSON, operation = SyncOperation.UPDATE))
            if (updatedPayments.isNotEmpty()) {
                val syncedList = updatedPayments.map { it.copy(needsSync = true) }
                paymentDao.insertAllPaymentRecords(syncedList)
                syncedList.forEach { payment ->
                    syncQueueDao.insert(SyncQueue(entityId = payment.id, type = SyncType.PAYMENT, operation = SyncOperation.INSERT))
                }
            }
        }
    }

    suspend fun archivePersonLocally(personId: String, isArchived: Boolean) {
        database.withTransaction {
            personDao.updateArchivedStatus(personId, isArchived)
            syncQueueDao.insert(SyncQueue(entityId = personId, type = SyncType.PERSON, operation = SyncOperation.UPDATE))
        }
    }

    suspend fun deletePersonLocally(personId: String) {
        recentlySyncedPersonIds.remove(personId)
        recentlyDeletedPersonIds.add(personId)
        database.withTransaction {
            personDao.deleteById(personId)
            paymentDao.deletePaymentsForPerson(personId)
            syncQueueDao.insert(SyncQueue(entityId = personId, type = SyncType.PERSON, operation = SyncOperation.DELETE))
        }
    }

    suspend fun insertPaymentLocally(payment: PaymentRecord) {
        database.withTransaction {
            paymentDao.insertAllPaymentRecords(listOf(payment.copy(needsSync = true)))
            syncQueueDao.insert(SyncQueue(entityId = payment.id, type = SyncType.PAYMENT, operation = SyncOperation.INSERT))
        }
    }

    suspend fun deletePaymentLocally(paymentId: String) {
        recentlySyncedPaymentIds.remove(paymentId)
        recentlyDeletedPaymentIds.add(paymentId)
        database.withTransaction {
            paymentDao.deleteById(paymentId)
            syncQueueDao.insert(SyncQueue(entityId = paymentId, type = SyncType.PAYMENT, operation = SyncOperation.DELETE))
        }
    }

    suspend fun insertExpenseLocally(expense: ExpenseRecord) {
        database.withTransaction {
            expenseDao.insertAll(listOf(expense.copy(needsSync = true)))
            syncQueueDao.insert(SyncQueue(entityId = expense.id, type = SyncType.EXPENSE, operation = SyncOperation.INSERT))
        }
    }

    suspend fun updateExpenseLocally(expense: ExpenseRecord) {
        database.withTransaction {
            expenseDao.insertAll(listOf(expense.copy(needsSync = true)))
            syncQueueDao.insert(SyncQueue(entityId = expense.id, type = SyncType.EXPENSE, operation = SyncOperation.UPDATE))
        }
    }

    suspend fun deleteExpenseLocally(expenseId: String) {
        recentlySyncedExpenseIds.remove(expenseId)
        recentlyDeletedExpenseIds.add(expenseId)
        database.withTransaction {
            expenseDao.deleteById(expenseId)
            syncQueueDao.insert(SyncQueue(entityId = expenseId, type = SyncType.EXPENSE, operation = SyncOperation.DELETE))
        }
    }

    /** خواندن یک‌باره (نه Flow) — برای استفاده داخل تراکنش و در [com.oqba26.monthlypaymentapp.data.sync.SyncManager]. */
    suspend fun getAllPersons(): List<Person> = personDao.getAllPersons()
    suspend fun getAllPayments(): List<PaymentRecord> = paymentDao.getAllPayments()
    suspend fun getAllExpenses(): List<ExpenseRecord> = expenseDao.getAllExpenses()

    fun getSyncQueueFlow() = syncQueueDao.getAllPendingFlow()
    suspend fun getPendingSyncItems() = syncQueueDao.getAllPending()
    suspend fun removeSyncItem(item: SyncQueue) = syncQueueDao.delete(item)

    /**
     * ثبت پایان موفق سینک یک آیتم: آیتم از صف حذف می‌شود و اگر تغییری جدیدتر
     * در صف باقی نمانده باشد، پرچم `needsSync` روی رکورد محلی پاک می‌گردد تا در آینده
     * حذف‌های سرور باعث بازگشت اشتباهی رکورد نشوند.
     */
    suspend fun completeSyncItem(item: SyncQueue, nowMs: Long = System.currentTimeMillis()) {
        database.withTransaction {
            syncQueueDao.delete(item)
            if (item.operation != SyncOperation.DELETE &&
                syncQueueDao.countPendingForEntity(item.entityId, item.type) == 0
            ) {
                when (item.type) {
                    SyncType.PERSON -> {
                        personDao.markSynced(item.entityId)
                        recentlySyncedPersonIds[item.entityId] = nowMs
                    }
                    SyncType.PAYMENT -> {
                        paymentDao.markSynced(item.entityId)
                        recentlySyncedPaymentIds[item.entityId] = nowMs
                    }
                    SyncType.EXPENSE -> {
                        expenseDao.markSynced(item.entityId)
                        recentlySyncedExpenseIds[item.entityId] = nowMs
                    }
                }
            }
        }
    }

    /** ثبت تلاش ناموفق روی آیتم صف — آیتم نگه داشته می‌شود تا دور بعد. */
    suspend fun recordSyncAttempt(itemId: String, attemptCount: Int, at: Long) =
        syncQueueDao.recordAttempt(itemId, attemptCount, at)

    /** حذف چند آیتم صف با هم — برای زمانی که coalesce آن‌ها را بی‌اثر تشخیص می‌دهد. */
    suspend fun removeSyncItems(items: List<SyncQueue>) {
        database.withTransaction { items.forEach { syncQueueDao.delete(it) } }
    }
    suspend fun clearSyncQueue() = syncQueueDao.deleteAll()

    private companion object {
        const val RECENTLY_SYNCED_GRACE_MS = 15_000L
    }
}