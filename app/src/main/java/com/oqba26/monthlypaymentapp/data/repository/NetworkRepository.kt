package com.oqba26.monthlypaymentapp.data.repository

import android.util.Log
import com.oqba26.monthlypaymentapp.data.model.AppSettingRecord
import com.oqba26.monthlypaymentapp.data.model.AppSettingUpsertPayload
import com.oqba26.monthlypaymentapp.data.model.AuthRequest
import com.oqba26.monthlypaymentapp.data.model.AuthResponse
import com.oqba26.monthlypaymentapp.data.model.DeviceRecord
import com.oqba26.monthlypaymentapp.data.model.ExpenseOcrResponse
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.data.provider.DefaultCommitmentResolver
import com.oqba26.monthlypaymentapp.data.remote.ApiClient
import com.oqba26.monthlypaymentapp.data.remote.PocketBaseClient
import com.oqba26.monthlypaymentapp.data.remote.PocketBaseHttpException
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.JwtUtils
import com.oqba26.monthlypaymentapp.utils.SecurityHashUtils
import com.oqba26.monthlypaymentapp.utils.decodeCommitmentHistory
import com.oqba26.monthlypaymentapp.utils.decodeCycleOverrides
import com.oqba26.monthlypaymentapp.utils.encodeCommitmentHistory
import com.oqba26.monthlypaymentapp.utils.encodeCycleOverrides
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import java.util.Collections
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

class NetworkRepository(
    private val settingsRepository: SettingsRepository? = null,
) {

    companion object {
        const val APP_SETTING_SALARY_CYCLE_OVERRIDES = "salary_cycle_overrides"
        const val APP_SETTING_DEFAULT_PAYMENT_AMOUNT = "default_payment_amount"
        const val APP_SETTING_COMMITMENT_HISTORY = "default_commitment_history"
        const val APP_SETTING_CARD_NUMBERS = "card_numbers"
        const val APP_SETTING_REVOKED_DEVICES = "revoked_devices"
        const val APP_SETTING_MASTER_KEY_HASH = "master_key_hash"
        const val APP_SETTING_MOSQUE_SHARED_ACCOUNT = "mosque_shared_account_config"
    }

    sealed interface MasterKeyLookupResult {
        data class Loaded(val hash: String?) : MasterKeyLookupResult
        data object NetworkError : MasterKeyLookupResult
    }

    sealed interface DevicesLookupResult {
        data class Loaded(val devices: List<DeviceRecord>) : DevicesLookupResult
        data object NetworkError : DevicesLookupResult
    }

    private val pocketBase = ApiClient.pocketBase
    private val _personsFlow = MutableStateFlow<List<Person>>(emptyList())
    private val _paymentsFlow = MutableStateFlow<List<PaymentRecord>>(emptyList())
    private val _expensesFlow = MutableStateFlow<List<ExpenseRecord>>(emptyList())
    private val _devicesFlow = MutableStateFlow<List<DeviceRecord>>(emptyList())
    private val _revokedDeviceIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    private val _masterKeyHash = MutableStateFlow<String?>(null)
    fun getDevicesFlow(): Flow<List<DeviceRecord>> = _devicesFlow.asStateFlow()
    fun getRevokedDeviceIdsFlow(): Flow<Set<String>> = _revokedDeviceIdsFlow.asStateFlow()
    fun getExpensesFlow(): Flow<List<ExpenseRecord>> = _expensesFlow.asStateFlow()

    @Volatile
    private var isObservingRealtime = false
    private var realtimeJob: Job? = null

    private val refreshMutex = Mutex()
    private val authRefreshMutex = Mutex()
    private val deletedPaymentIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val deletedPersonIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val deletedExpenseIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val repositoryScope = CoroutineScope(Dispatchers.IO)

    /**
     * تا وقتی حداقل یک [refresh] موفق انجام نشده باشد `false` است.
     */
    private val _hasServerData = MutableStateFlow(value = false)
    fun hasServerDataFlow(): Flow<Boolean> = _hasServerData.asStateFlow()

    init {
        settingsRepository?.authTokenFlow?.let { authFlow ->
            repositoryScope.launch {
                authFlow.collect { token ->
                    pocketBase.authToken = token
                }
            }
        }
    }

    fun setAuthToken(token: String?) {
        pocketBase.authToken = token
    }

    /**
     * در صورت نزدیک‌شدن به انقضا (یا درخواست اجباری پس از 401/403) توکن کاربر را با `auth-refresh`
     * تمدید می‌کند. در خطاهای شبکه نشست فعلی حفظ می‌شود؛ اما اگر سرور صراحتاً نشست را نامعتبر/منقضی
     * اعلام کند (401/403/404)، نشست پاک می‌شود تا کاربر مجدداً وارد شود.
     */
    suspend fun ensureValidAuthToken(forceRefresh: Boolean = false): Boolean = authRefreshMutex.withLock {
        val settingsRepo = settingsRepository
        val currentToken = pocketBase.authToken?.takeIf { it.isNotBlank() }
            ?: settingsRepo?.authTokenFlow?.first()?.takeIf { it.isNotBlank() }
            ?: return@withLock false

        pocketBase.authToken = currentToken

        if (!forceRefresh && !JwtUtils.shouldRefreshToken(currentToken)) {
            return@withLock true
        }

        return@withLock try {
            val refreshed = pocketBase.authRefresh(PocketBaseClient.AUTH_COLLECTION)
            val userId = refreshed.record?.get("id")?.jsonPrimitive?.content
                ?: settingsRepo?.userIdFlow?.first()
            settingsRepo?.saveAuthData(refreshed.token, userId)
            Log.d("PocketBase", "توکن احراز هویت با موفقیت تمدید شد")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: PocketBaseHttpException) {
            if (e.statusCode == 401 || e.statusCode == 403 || e.statusCode == 404) {
                Log.w("PocketBase", "نشست کاربری منقضی یا نامعتبر شده است (${e.statusCode})؛ هدایت به صفحه ورود")
                invalidateExpiredSession()
                false
            } else {
                Log.w("PocketBase", "خطای موقت سرور هنگام تمدید توکن (${e.statusCode})")
                true
            }
        } catch (e: Exception) {
            Log.w("PocketBase", "عدم دسترسی به سرور هنگام تمدید توکن (آفلاین): ${e.message}")
            true
        }
    }

    private suspend fun invalidateExpiredSession() {
        withContext(NonCancellable) {
            settingsRepository?.saveAuthData(null, null)
            clearSessionData()
        }
    }

    private suspend fun <T> executeAuthenticated(
        tag: String,
        fallback: T,
        block: suspend () -> T,
    ): T {
        if (!ensureValidAuthToken()) return fallback
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: PocketBaseHttpException) {
            if (e.isAuthError && ensureValidAuthToken(forceRefresh = true)) {
                try {
                    block()
                } catch (retryError: CancellationException) {
                    throw retryError
                } catch (retryError: Exception) {
                    Log.e("PocketBase", "$tag retry error", retryError)
                    fallback
                }
            } else {
                Log.e("PocketBase", "$tag auth/http error (${e.statusCode})", e)
                fallback
            }
        } catch (e: Exception) {
            Log.e("PocketBase", "$tag error", e)
            fallback
        }
    }

    // --- Realtime Operations ---
    fun observeRealtimeChanges() {
        if (isObservingRealtime) return
        isObservingRealtime = true
        realtimeJob = repositoryScope.launch {
            var hasConnectedOnce = false
            try {
                while (true) {
                    try {
                        pocketBase.listenRealtimeEvents(listOf("persons", "payments", "expenses", "devices", "app_settings")).collect { event ->
                            Log.d("PocketBase-Realtime", "Change detected in PocketBase: ${event.event} / ${event.action}")
                            if (event.event == "PB_CONNECT") {
                                // در اتصال اول اگر داده‌ای دریافت نشده و refresh اولیه هم در حال اجرا نیست، همگام‌سازی کن؛
                                // در اتصال‌های مجدد بعدی همیشه refresh انجام شود تا رویدادهای ازدست‌رفته جبران شوند.
                                if (hasConnectedOnce || (!_hasServerData.value && !refreshMutex.isLocked)) {
                                    refresh()
                                }
                                hasConnectedOnce = true
                            } else {
                                refresh()
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: PocketBaseHttpException) {
                        Log.e("PocketBase-Realtime", "Realtime HTTP error (${e.statusCode})", e)
                        if (e.isAuthError) {
                            val stillValid = ensureValidAuthToken(forceRefresh = true)
                            if (!stillValid) break
                        }
                    } catch (e: Exception) {
                        Log.e("PocketBase-Realtime", "Realtime connection error, retrying...", e)
                    }
                    delay(3000.milliseconds)
                }
            } finally {
                isObservingRealtime = false
            }
        }
    }

    fun clearSessionData() {
        realtimeJob?.cancel()
        realtimeJob = null
        isObservingRealtime = false
        pocketBase.authToken = null
        _hasServerData.value = false
        _personsFlow.value = emptyList()
        _paymentsFlow.value = emptyList()
        _expensesFlow.value = emptyList()
        _devicesFlow.value = emptyList()
        _revokedDeviceIdsFlow.value = emptySet()
        _masterKeyHash.value = null
    }

    // --- Auth Operations ---
    suspend fun register(request: AuthRequest): AuthResponse? {
        return try {
            pocketBase.createUser(PocketBaseClient.AUTH_COLLECTION, request.email, request.password)
            val authResp = pocketBase.authWithPassword(PocketBaseClient.AUTH_COLLECTION, request.email, request.password)
            val userId = authResp.record?.get("id")?.jsonPrimitive?.content
            AuthResponse(token = authResp.token, userId = userId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "register error", e)
            null
        }
    }

    suspend fun login(request: AuthRequest): AuthResponse? {
        return try {
            val authResp = pocketBase.authWithPassword(PocketBaseClient.AUTH_COLLECTION, request.email, request.password)
            val userId = authResp.record?.get("id")?.jsonPrimitive?.content
            AuthResponse(token = authResp.token, userId = userId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "login error", e)
            null
        }
    }

    // --- Person Operations ---
    suspend fun addPerson(person: Person): Boolean {
        val trimmedName = person.name.trim()
        if (trimmedName.isEmpty()) {
            Log.w("PocketBase", "addPerson skipped: blank name")
            return false
        }
        return executeAuthenticated("addPerson", false) {
            val personToUpsert = if (person.id.isEmpty()) {
                person.copy(id = UUID.randomUUID().toString(), name = trimmedName, createdAt = System.currentTimeMillis())
            } else {
                person.copy(name = trimmedName)
            }
            val safeId = PocketBaseClient.escapeFilterValue(personToUpsert.id)
            pocketBase.upsertRecord("persons", "id='$safeId'", personToUpsert)
            true
        }
    }

    suspend fun deletePersonAndPayments(personId: String): Boolean {
        deletedPersonIds.add(personId)
        _personsFlow.update { list -> list.filterNot { it.id == personId } }
        _paymentsFlow.update { list -> list.filterNot { it.personId == personId } }

        return executeAuthenticated("deletePerson", false) {
            val safeId = PocketBaseClient.escapeFilterValue(personId)
            val paymentsDeleted = pocketBase.deleteRecordByFilter("payments", "personId='$safeId'")
            if (!paymentsDeleted) {
                Log.w("PocketBase", "deletePerson aborted: failed to delete all payments for $personId")
                return@executeAuthenticated false
            }
            val personDeleted = pocketBase.deleteRecordByFilter("persons", "id='$safeId'")
            personDeleted
        }
    }

    @Suppress("unused")
    suspend fun updatePerson(
        personId: String,
        name: String,
        phoneNumber: String?,
        monthlyCommitment: Double,
        startMonth: Int,
        startYear: Int,
    ): Int {
        return try {
            val trimmedName = name.trim()
            if (trimmedName.isEmpty()) return 400

            val safeId = PocketBaseClient.escapeFilterValue(personId)
            val currentPerson = _personsFlow.value.find { it.id == personId }
                ?: pocketBase.getRecords<Person>("persons", filter = "id='$safeId'").firstOrNull()
                ?: return 404
            val currentCategory = currentPerson.category

            // بررسی تکراری بودن نام در همان دسته‌بندی (به جز خودِ این شخص)
            val isDuplicate = _personsFlow.value.any {
                (it.id != personId) &&
                    (it.category == currentCategory) &&
                    it.name.trim().equals(trimmedName, ignoreCase = true)
            }
            if (isDuplicate) return 409

            val updatedPerson = currentPerson.copy(
                name = trimmedName,
                phoneNumber = phoneNumber?.trim(),
                monthlyCommitment = monthlyCommitment,
                startMonth = startMonth,
                startYear = startYear,
            )
            pocketBase.upsertRecord("persons", "id='$safeId'", updatedPerson)
            200
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "updatePerson error", e)
            500
        }
    }

    fun getPersonsFlow(): Flow<List<Person>> = _personsFlow.asStateFlow()

    // --- Payment Operations ---
    suspend fun addPayment(paymentRecord: PaymentRecord): Boolean {
        return upsertPaymentReturningRecord(paymentRecord) != null
    }

    suspend fun upsertPaymentReturningRecord(paymentRecord: PaymentRecord): PaymentRecord? {
        return executeAuthenticated<PaymentRecord?>("upsertPayment", null) {
            val localFile = paymentRecord.localReceiptImagePath
                ?.takeIf { it.isNotBlank() }
                ?.let { java.io.File(it) }
                ?.takeIf { it.exists() && it.length() > 0L }
            pocketBase.upsertPayment(paymentRecord, receiptImageFile = localFile)
        }
    }

    suspend fun scanReceipt(imageFile: java.io.File): Result<com.oqba26.monthlypaymentapp.data.model.ReceiptOcrResponse> {
        if (!ensureValidAuthToken()) {
            return Result.failure(IllegalStateException("نشست کاربری فعال نیست؛ لطفاً دوباره وارد شوید"))
        }
        val firstAttempt = com.oqba26.monthlypaymentapp.data.remote.ReceiptOcrService.scanReceipt(
            imageFile = imageFile,
            authToken = pocketBase.authToken
        )
        val err = firstAttempt.exceptionOrNull()
        if (err is PocketBaseHttpException && err.isAuthError && ensureValidAuthToken(forceRefresh = true)) {
            return com.oqba26.monthlypaymentapp.data.remote.ReceiptOcrService.scanReceipt(
                imageFile = imageFile,
                authToken = pocketBase.authToken
            )
        }
        return firstAttempt
    }

    suspend fun downloadReceiptImage(
        paymentId: String,
        serverFileName: String,
        targetFile: java.io.File,
    ): Result<java.io.File> {
        ensureValidAuthToken()
        return com.oqba26.monthlypaymentapp.data.remote.ReceiptOcrService.downloadReceiptImage(
            paymentId = paymentId,
            serverFileName = serverFileName,
            targetFile = targetFile,
            authToken = pocketBase.authToken
        )
    }

    suspend fun deletePayment(paymentId: String): Boolean {
        deletedPaymentIds.add(paymentId)
        _paymentsFlow.update { list -> list.filterNot { it.id == paymentId } }

        val safeId = PocketBaseClient.escapeFilterValue(paymentId)
        val maxRetries = 2
        for (retries in 1..maxRetries) {
            val ok = executeAuthenticated("deletePayment attempt=$retries", false) {
                pocketBase.deleteRecordByFilter("payments", "id='$safeId'")
            }
            if (ok) {
                _paymentsFlow.update { list -> list.filterNot { it.id == paymentId } }
                Log.d("PocketBase", "deletePayment Success: $paymentId")
                return true
            }
            if (retries < maxRetries) {
                delay((1000L * retries).milliseconds)
            }
        }
        return false
    }

    fun getPaymentsFlow(): Flow<List<PaymentRecord>> = _paymentsFlow.asStateFlow()

    // --- Expense Operations ---
    suspend fun upsertExpenseReturningRecord(expense: ExpenseRecord): ExpenseRecord? {
        return executeAuthenticated<ExpenseRecord?>("upsertExpense", null) {
            val localFile = expense.localReceiptImagePath
                ?.takeIf { it.isNotBlank() }
                ?.let { java.io.File(it) }
                ?.takeIf { it.exists() && it.length() > 0L }
            pocketBase.upsertExpense(expense, receiptImageFile = localFile)
        }
    }

    suspend fun deleteExpense(expenseId: String): Boolean {
        deletedExpenseIds.add(expenseId)
        _expensesFlow.update { list -> list.filterNot { it.id == expenseId } }

        val safeId = PocketBaseClient.escapeFilterValue(expenseId)
        val maxRetries = 2
        for (retries in 1..maxRetries) {
            val ok = executeAuthenticated("deleteExpense attempt=$retries", false) {
                pocketBase.deleteRecordByFilter("expenses", "id='$safeId'")
            }
            if (ok) {
                _expensesFlow.update { list -> list.filterNot { it.id == expenseId } }
                return true
            }
            if (retries < maxRetries) {
                delay((1000L * retries).milliseconds)
            }
        }
        return false
    }

    suspend fun scanExpenseReceipt(imageFile: java.io.File): Result<ExpenseOcrResponse> {
        if (!ensureValidAuthToken()) {
            return Result.failure(IllegalStateException("نشست کاربری فعال نیست؛ لطفاً دوباره وارد شوید"))
        }
        val firstAttempt = com.oqba26.monthlypaymentapp.data.remote.ReceiptOcrService.scanExpenseReceipt(
            imageFile = imageFile,
            authToken = pocketBase.authToken
        )
        val err = firstAttempt.exceptionOrNull()
        if (err is PocketBaseHttpException && err.isAuthError && ensureValidAuthToken(forceRefresh = true)) {
            return com.oqba26.monthlypaymentapp.data.remote.ReceiptOcrService.scanExpenseReceipt(
                imageFile = imageFile,
                authToken = pocketBase.authToken
            )
        }
        return firstAttempt
    }

    suspend fun downloadExpenseReceiptImage(
        expenseId: String,
        serverFileName: String,
        targetFile: java.io.File,
    ): Result<java.io.File> {
        ensureValidAuthToken()
        return com.oqba26.monthlypaymentapp.data.remote.ReceiptOcrService.downloadExpenseReceiptImage(
            expenseId = expenseId,
            serverFileName = serverFileName,
            targetFile = targetFile,
            authToken = pocketBase.authToken
        )
    }

    /**
     * واکشی کامل داده‌ها از سرور.
     */
    suspend fun refresh(): Boolean = refreshMutex.withLock {
        executeAuthenticated("refresh", false) {
            executeRefreshLocked()
        }
    }

    private suspend fun executeRefreshLocked(verifiedAuth: Boolean = false): Boolean {
        val rawPersons = pocketBase.getAllRecords<Person>("persons")
        val rawPayments = pocketBase.getAllRecords<PaymentRecord>("payments", sort = "-timestamp")
        val rawExpenses = try {
            pocketBase.getAllRecords<ExpenseRecord>("expenses", sort = "-timestamp")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PocketBase", "Failed to fetch expenses: ${e.message}")
            null
        }

        // حذف رکوردهایی که سرور دیگر آن‌ها را برنمی‌گرداند از لیست حذفیات موقت
        deletedPersonIds.removeAll { id -> rawPersons.none { it.id == id } }
        deletedPaymentIds.removeAll { id -> rawPayments.none { it.id == id } }
        if (rawExpenses != null) {
            deletedExpenseIds.removeAll { id -> rawExpenses.none { it.id == id } }
        }

        // محافظت در برابر پاسخ خالی اشتباهی (مثل توکن قدیمی کالکشن users که HTTP 200 با لیست خالی برمی‌گرداند):
        // قبل از اینکه لیست خالی به‌عنوان «حذف همه‌ی اطلاعات» به دیتابیس محلی برود، نشست pay_users را اجباراً بررسی می‌کنیم.
        if (rawPersons.isEmpty() && !verifiedAuth) {
            Log.w("PocketBase", "سرور لیست اشخاص خالی برگرداند؛ بررسی اجباری اعتبار توکن pay_users")
            if (!ensureValidAuthToken(forceRefresh = true)) {
                return false
            }
            return executeRefreshLocked(verifiedAuth = true)
        }

        val persons = rawPersons.filterNot { it.id in deletedPersonIds }
        val payments = rawPayments.filterNot { it.id in deletedPaymentIds || it.personId in deletedPersonIds }

        _personsFlow.value = persons
        _paymentsFlow.value = payments
        if (rawExpenses != null) {
            _expensesFlow.value = rawExpenses.filterNot { it.id in deletedExpenseIds }
        }

        refreshDevicesOnly()
        refreshAppSettings(persons, payments)
        _hasServerData.value = true

        Log.d("PocketBase", "Refresh Success: ${persons.size} persons, ${payments.size} payments, ${_expensesFlow.value.size} expenses, ${_devicesFlow.value.size} devices")
        return true
    }

    private suspend fun refreshAppSettings(
        persons: List<Person>,
        payments: List<PaymentRecord>,
    ) {
        val records = try {
            pocketBase.getAllRecords<AppSettingRecord>("app_settings")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PocketBase", "Failed to fetch app_settings: ${e.message}")
            null
        }

        if (records != null) {
            val overrideRecord = records.find { it.key == APP_SETTING_SALARY_CYCLE_OVERRIDES }
            val overrides = if (overrideRecord != null) {
                decodeCycleOverrides(overrideRecord.value)
            } else {
                emptyMap()
            }
            settingsRepository?.saveSalaryCycleOverrides(overrides)
        }

        val settingsRepo = settingsRepository ?: return
        syncMasterKeyFromAppSettings(records, settingsRepo)

        if (records != null) {
            val revokedRecord = records.find { it.key == APP_SETTING_REVOKED_DEVICES }
            val revokedSet = revokedRecord?.value?.let(::decodeStringSetJson) ?: emptySet()
            _revokedDeviceIdsFlow.value = revokedSet
        }

        if (settingsRepo.isCardNumbersPendingSync()) {
            val localCards = settingsRepo.getCardNumbers()
            if (saveCardNumbers(localCards)) {
                settingsRepo.setCardNumbersPendingSync(false)
            }
        } else {
            val cardRecord = records?.find { it.key == APP_SETTING_CARD_NUMBERS }
            if (cardRecord != null) {
                val remoteCards = if (cardRecord.value.isBlank()) {
                    emptyList()
                } else {
                    cardRecord.value.split("|").map { it.trim() }.filter { it.isNotBlank() }
                }
                settingsRepo.saveCardNumbers(remoteCards)
            } else if (records != null) {
                val localCards = settingsRepo.getCardNumbers()
                if (localCards.isNotEmpty() && saveCardNumbers(localCards)) {
                    settingsRepo.setCardNumbersPendingSync(false)
                }
            }
        }

        if (settingsRepo.isCommitmentHistoryPendingSync()) {
            val localHistory = settingsRepo.getDefaultCommitmentHistory()
            if (localHistory.isNotEmpty() && saveDefaultCommitmentHistory(localHistory)) {
                settingsRepo.setCommitmentHistoryPendingSync(false)
            }
        } else {
            val historyRecord = records?.find { it.key == APP_SETTING_COMMITMENT_HISTORY }
            if (historyRecord != null) {
                val decoded = decodeCommitmentHistory(historyRecord.value)
                if (decoded.isNotEmpty()) {
                    settingsRepo.saveDefaultCommitmentHistory(decoded)
                }
            }
        }

        if (settingsRepo.isMosqueSharedAccountPendingSync()) {
            val localConfig = settingsRepo.getMosqueSharedAccountConfig()
            if (saveMosqueSharedAccountConfig(localConfig)) {
                settingsRepo.setMosqueSharedAccountPendingSync(false)
            }
        } else {
            val sharedRecord = records?.find { it.key == APP_SETTING_MOSQUE_SHARED_ACCOUNT }
            if (sharedRecord != null && sharedRecord.value.isNotBlank()) {
                runCatching {
                    val obj = Json.decodeFromString<Map<String, String>>(sharedRecord.value)
                    MosqueSharedAccountConfig(
                        personalShareInitial = obj["personalShareInitial"]?.toDoubleOrNull() ?: 0.0,
                        personalShareStartAt = obj["personalShareStartAt"]?.toLongOrNull() ?: 0L,
                        salaryHeldInBank = obj["salaryHeldInBank"]?.toDoubleOrNull() ?: 0.0,
                        updatedAt = obj["updatedAt"]?.toLongOrNull() ?: 0L,
                    )
                }.getOrNull()?.let { remoteConfig ->
                    settingsRepo.saveMosqueSharedAccountConfig(remoteConfig)
                }
            }
        }

        if (settingsRepo.isDefaultPaymentAmountPendingSync()) {
            val localAmount = settingsRepo.getSavedDefaultPaymentAmount()
            if (localAmount != null && localAmount > 0.0) {
                if (saveDefaultPaymentAmount(localAmount)) {
                    settingsRepo.setDefaultPaymentAmountPendingSync(false)
                }
                return
            }
        }

        val serverRecord = records?.find { it.key == APP_SETTING_DEFAULT_PAYMENT_AMOUNT }
        val explicitServerAmount = DefaultCommitmentResolver.parsePositiveAmount(serverRecord?.value)
        if (explicitServerAmount != null) {
            settingsRepo.saveDefaultPaymentAmount(explicitServerAmount)
            return
        }

        val inferredAmount = DefaultCommitmentResolver.inferFromServerPayments(persons, payments)
        if (inferredAmount != null && inferredAmount > 0.0) {
            settingsRepo.saveDefaultPaymentAmount(inferredAmount)
            if (records != null) {
                saveDefaultPaymentAmount(inferredAmount)
            }
        }
    }

    private suspend fun syncMasterKeyFromAppSettings(
        records: List<AppSettingRecord>?,
        settingsRepo: SettingsRepository,
    ) {
        if (records == null) return
        val masterHashRecord = records.find { it.key == APP_SETTING_MASTER_KEY_HASH }
        if (masterHashRecord != null && SecurityHashUtils.isHashed(masterHashRecord.value)) {
            _masterKeyHash.value = masterHashRecord.value
            settingsRepo.saveMasterKeyHash(masterHashRecord.value)
            return
        }
        if (settingsRepo.isMasterDeviceFlow.first()) {
            val migratedHash = settingsRepo.getOrMigrateMasterKeyHash()
                ?: SecurityHashUtils.hashSecret(SettingsRepository.DEFAULT_MASTER_KEY)
            if (saveMasterKeyHash(migratedHash)) {
                settingsRepo.saveMasterKeyHash(migratedHash)
            }
        }
    }

    suspend fun fetchMasterKeyHashFromServer(): MasterKeyLookupResult {
        return executeAuthenticated<MasterKeyLookupResult>(
            tag = "fetchMasterKeyHashFromServer",
            fallback = MasterKeyLookupResult.NetworkError,
        ) {
            val record = pocketBase.getRecords<AppSettingRecord>(
                collectionName = "app_settings",
                perPage = 1,
                filter = "key='$APP_SETTING_MASTER_KEY_HASH'"
            ).firstOrNull()
            val hash = record?.value?.takeIf { SecurityHashUtils.isHashed(it) }
            if (hash != null) {
                _masterKeyHash.value = hash
                settingsRepository?.saveMasterKeyHash(hash)
            }
            MasterKeyLookupResult.Loaded(hash)
        }
    }

    suspend fun saveMasterKeyHash(hash: String): Boolean {
        if (!SecurityHashUtils.isHashed(hash)) return false
        return executeAuthenticated("saveMasterKeyHash", false) {
            val payload = AppSettingUpsertPayload(
                key = APP_SETTING_MASTER_KEY_HASH,
                value = hash,
                updatedAt = System.currentTimeMillis(),
            )
            pocketBase.upsertRecord(
                collectionName = "app_settings",
                filterQuery = "key='$APP_SETTING_MASTER_KEY_HASH'",
                body = payload
            )
            _masterKeyHash.value = hash
            true
        }
    }

    suspend fun fetchDevicesFromServer(): DevicesLookupResult {
        return executeAuthenticated<DevicesLookupResult>(
            tag = "fetchDevicesFromServer",
            fallback = DevicesLookupResult.NetworkError,
        ) {
            val rawDevices = pocketBase.getAllRecords<DeviceRecord>("devices", sort = "-lastActive")
            _devicesFlow.value = rawDevices
            DevicesLookupResult.Loaded(rawDevices)
        }
    }

    suspend fun demoteCurrentDeviceAdmin(
        deviceId: String,
        deviceName: String,
    ): Boolean {
        return executeAuthenticated("demoteCurrentDeviceAdmin", false) {
            val safeDeviceId = PocketBaseClient.escapeFilterValue(deviceId)
            val existing = pocketBase.getRecords<DeviceRecord>("devices", filter = "deviceId='$safeDeviceId'")
            if (existing.isEmpty()) return@executeAuthenticated true
            val current = existing.first()
            val updated = current.copy(
                deviceName = deviceName.ifBlank { current.deviceName },
                isAdmin = false,
                lastActive = System.currentTimeMillis(),
            )
            pocketBase.updateRecord("devices", current.id, updated)
            refreshDevicesOnly()
            true
        }
    }

    suspend fun saveDefaultPaymentAmount(amount: Double): Boolean {
        if (amount <= 0.0) return false
        return executeAuthenticated("saveDefaultPaymentAmount", false) {
            val encoded = if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()
            val payload = AppSettingUpsertPayload(
                key = APP_SETTING_DEFAULT_PAYMENT_AMOUNT,
                value = encoded,
                updatedAt = System.currentTimeMillis(),
            )
            pocketBase.upsertRecord(
                collectionName = "app_settings",
                filterQuery = "key='$APP_SETTING_DEFAULT_PAYMENT_AMOUNT'",
                body = payload
            )
            true
        }
    }

    suspend fun saveDefaultCommitmentHistory(history: Map<Int, Double>): Boolean {
        if (history.isEmpty()) return false
        return executeAuthenticated("saveDefaultCommitmentHistory", false) {
            val encoded = encodeCommitmentHistory(history)
            val payload = AppSettingUpsertPayload(
                key = APP_SETTING_COMMITMENT_HISTORY,
                value = encoded,
                updatedAt = System.currentTimeMillis(),
            )
            pocketBase.upsertRecord(
                collectionName = "app_settings",
                filterQuery = "key='$APP_SETTING_COMMITMENT_HISTORY'",
                body = payload
            )
            true
        }
    }

    suspend fun saveCardNumbers(cards: List<String>): Boolean {
        return executeAuthenticated("saveCardNumbers", false) {
            val encoded = cards.map { it.trim() }.filter { it.isNotBlank() }.joinToString("|")
            val payload = AppSettingUpsertPayload(
                key = APP_SETTING_CARD_NUMBERS,
                value = encoded,
                updatedAt = System.currentTimeMillis(),
            )
            pocketBase.upsertRecord(
                collectionName = "app_settings",
                filterQuery = "key='$APP_SETTING_CARD_NUMBERS'",
                body = payload
            )
            true
        }
    }

    suspend fun saveRevokedDeviceIds(revokedIds: Set<String>): Boolean {
        return executeAuthenticated("saveRevokedDeviceIds", false) {
            val encoded = Json.encodeToString(revokedIds.sorted())
            val payload = AppSettingUpsertPayload(
                key = APP_SETTING_REVOKED_DEVICES,
                value = encoded,
                updatedAt = System.currentTimeMillis(),
            )
            pocketBase.upsertRecord(
                collectionName = "app_settings",
                filterQuery = "key='$APP_SETTING_REVOKED_DEVICES'",
                body = payload
            )
            _revokedDeviceIdsFlow.value = revokedIds
            true
        }
    }

    suspend fun fetchRevokedDeviceIdsFromServer(): Set<String>? {
        return executeAuthenticated<Set<String>?>(
            tag = "fetchRevokedDeviceIdsFromServer",
            fallback = null,
        ) {
            val record = pocketBase.getRecords<AppSettingRecord>(
                collectionName = "app_settings",
                perPage = 1,
                filter = "key='$APP_SETTING_REVOKED_DEVICES'"
            ).firstOrNull()
            val set = record?.value?.let(::decodeStringSetJson) ?: emptySet()
            _revokedDeviceIdsFlow.value = set
            set
        }
    }

    private fun decodeStringSetJson(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        return try {
            Json.decodeFromString<List<String>>(raw)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    suspend fun saveSalaryCycleOverrides(overrides: Map<CollectionCycleKey, Long>): Boolean {
        return executeAuthenticated("saveSalaryCycleOverrides", false) {
            val encoded = encodeCycleOverrides(overrides)
            val payload = AppSettingUpsertPayload(
                key = APP_SETTING_SALARY_CYCLE_OVERRIDES,
                value = encoded,
                updatedAt = System.currentTimeMillis(),
            )
            pocketBase.upsertRecord(
                collectionName = "app_settings",
                filterQuery = "key='$APP_SETTING_SALARY_CYCLE_OVERRIDES'",
                body = payload
            )
            true
        }
    }

    private suspend fun refreshDevicesOnly() {
        val rawDevices = try {
            pocketBase.getAllRecords<DeviceRecord>("devices", sort = "-lastActive")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PocketBase", "Failed to fetch devices: ${e.message}")
            return
        }
        _devicesFlow.value = rawDevices
    }

    suspend fun registerOrUpdateCurrentDevice(
        deviceId: String,
        deviceName: String,
        isMaster: Boolean = false,
        fcmToken: String? = null,
    ): DeviceRecord? {
        return executeAuthenticated<DeviceRecord?>("registerOrUpdateCurrentDevice", null) {
            val safeDeviceId = PocketBaseClient.escapeFilterValue(deviceId)
            val existing = pocketBase.getRecords<DeviceRecord>("devices", filter = "deviceId='$safeDeviceId'")
            if (existing.isNotEmpty()) {
                val current = existing.first()
                val updated = current.copy(
                    deviceName = deviceName,
                    lastActive = System.currentTimeMillis(),
                    isAdmin = isMaster || current.isAdmin,
                    allowBackup = isMaster || current.allowBackup,
                    allowLogout = isMaster || current.allowLogout,
                    fcmToken = fcmToken ?: current.fcmToken,
                )
                pocketBase.updateRecord("devices", current.id, updated)
                refreshDevicesOnly()
                updated
            } else {
                val newRecord = DeviceRecord(
                    deviceId = deviceId,
                    deviceName = deviceName,
                    isAdmin = isMaster,
                    allowBackup = isMaster,
                    allowLogout = isMaster,
                    lastActive = System.currentTimeMillis(),
                    fcmToken = fcmToken ?: "",
                )
                val created = pocketBase.createRecord("devices", newRecord)
                refreshDevicesOnly()
                created
            }
        }
    }

    suspend fun updateDeviceFcmToken(
        deviceId: String,
        fcmToken: String,
        deviceName: String = "",
        isMaster: Boolean = false,
    ): Boolean {
        return executeAuthenticated("updateDeviceFcmToken", false) {
            val safeDeviceId = PocketBaseClient.escapeFilterValue(deviceId)
            val existing = pocketBase.getRecords<DeviceRecord>("devices", filter = "deviceId='$safeDeviceId'")
            if (existing.isEmpty()) {
                if (fcmToken.isBlank()) return@executeAuthenticated true
                val newRecord = DeviceRecord(
                    deviceId = deviceId,
                    deviceName = deviceName,
                    isAdmin = isMaster,
                    allowBackup = isMaster,
                    allowLogout = isMaster,
                    lastActive = System.currentTimeMillis(),
                    fcmToken = fcmToken,
                )
                pocketBase.createRecord("devices", newRecord)
                refreshDevicesOnly()
                return@executeAuthenticated true
            }

            val current = existing.first()
            val targetIsAdmin = isMaster || current.isAdmin
            if ((current.fcmToken == fcmToken) && (current.isAdmin == targetIsAdmin)) {
                return@executeAuthenticated true
            }

            val updated = current.copy(
                deviceName = deviceName.ifBlank { current.deviceName },
                isAdmin = targetIsAdmin,
                allowBackup = isMaster || current.allowBackup,
                allowLogout = isMaster || current.allowLogout,
                fcmToken = fcmToken,
                lastActive = System.currentTimeMillis(),
            )
            pocketBase.updateRecord("devices", current.id, updated)
            refreshDevicesOnly()
            true
        }
    }

    suspend fun updateDevicePermissions(
        recordId: String,
        isAdmin: Boolean,
        allowBackup: Boolean,
        allowLogout: Boolean,
    ): Boolean {
        return executeAuthenticated("updateDevicePermissions", false) {
            val existing = _devicesFlow.value.find { it.id == recordId } ?: return@executeAuthenticated false
            val updated = existing.copy(
                isAdmin = isAdmin,
                allowBackup = allowBackup,
                allowLogout = allowLogout,
            )
            pocketBase.updateRecord("devices", recordId, updated)
            refreshDevicesOnly()
            true
        }
    }

    suspend fun saveMosqueSharedAccountConfig(config: MosqueSharedAccountConfig): Boolean {
        return executeAuthenticated("saveMosqueSharedAccountConfig", false) {
            val map = mapOf(
                "personalShareInitial" to config.personalShareInitial.toString(),
                "personalShareStartAt" to config.personalShareStartAt.toString(),
                "salaryHeldInBank" to config.salaryHeldInBank.toString(),
                "updatedAt" to config.updatedAt.toString(),
            )
            val payload = AppSettingUpsertPayload(
                key = APP_SETTING_MOSQUE_SHARED_ACCOUNT,
                value = Json.encodeToString(map),
                updatedAt = System.currentTimeMillis(),
            )
            pocketBase.upsertRecord(
                collectionName = "app_settings",
                filterQuery = "key='$APP_SETTING_MOSQUE_SHARED_ACCOUNT'",
                body = payload,
            )
            true
        }
    }

    suspend fun deleteDeviceRecord(recordId: String): Boolean {
        return executeAuthenticated("deleteDeviceRecord", false) {
            val safeRecordId = PocketBaseClient.escapeFilterValue(recordId)
            pocketBase.deleteRecordByFilter("devices", "id='$safeRecordId'")
            refreshDevicesOnly()
            true
        }
    }
}
