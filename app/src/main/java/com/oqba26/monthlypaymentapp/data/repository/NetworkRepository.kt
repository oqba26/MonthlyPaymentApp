package com.oqba26.monthlypaymentapp.data.repository

import android.util.Log
import com.oqba26.monthlypaymentapp.data.model.AppSettingRecord
import com.oqba26.monthlypaymentapp.data.model.AppSettingUpsertPayload
import com.oqba26.monthlypaymentapp.data.model.AuthRequest
import com.oqba26.monthlypaymentapp.data.model.AuthResponse
import com.oqba26.monthlypaymentapp.data.model.DeviceRecord
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.data.provider.DefaultCommitmentResolver
import com.oqba26.monthlypaymentapp.data.remote.ApiClient
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.decodeCycleOverrides
import com.oqba26.monthlypaymentapp.utils.encodeCycleOverrides
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Collections
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

class NetworkRepository(
    private val settingsRepository: SettingsRepository? = null,
) {

    companion object {
        const val APP_SETTING_SALARY_CYCLE_OVERRIDES = "salary_cycle_overrides"
        const val APP_SETTING_DEFAULT_PAYMENT_AMOUNT = "default_payment_amount"
    }

    private val pocketBase = ApiClient.pocketBase
    private val _personsFlow = MutableStateFlow<List<Person>>(emptyList())
    private val _paymentsFlow = MutableStateFlow<List<PaymentRecord>>(emptyList())
    private val _devicesFlow = MutableStateFlow<List<DeviceRecord>>(emptyList())
    fun getDevicesFlow(): Flow<List<DeviceRecord>> = _devicesFlow.asStateFlow()

    @Volatile
    private var isObservingRealtime = false
    private var realtimeJob: Job? = null

    private val refreshMutex = Mutex()
    private val deletedPaymentIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val deletedPersonIds = Collections.synchronizedSet(mutableSetOf<String>())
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

    // --- Realtime Operations ---
    fun observeRealtimeChanges() {
        if (isObservingRealtime) return
        isObservingRealtime = true
        realtimeJob = repositoryScope.launch {
            var hasConnectedOnce = false
            try {
                while (true) {
                    try {
                        pocketBase.listenRealtimeEvents(listOf("persons", "payments", "devices", "app_settings")).collect { event ->
                            Log.d("PocketBase-Realtime", "Change detected in PocketBase: ${event.event} / ${event.action}")
                            if (event.event == "PB_CONNECT") {
                                // اتصال اول همزمان با refresh اولیهٔ ViewModel است؛ فقط در اتصال مجدد refresh بزن
                                if (hasConnectedOnce) {
                                    refresh()
                                } else {
                                    hasConnectedOnce = true
                                }
                            } else {
                                refresh()
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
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
        _devicesFlow.value = emptyList()
    }

    // --- Auth Operations ---
    suspend fun register(request: AuthRequest): AuthResponse? {
        return try {
            pocketBase.createUser("users", request.email, request.password)
            val authResp = pocketBase.authWithPassword("users", request.email, request.password)
            val userId = authResp.record?.get("id")?.toString()?.replace("\"", "")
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
            val authResp = pocketBase.authWithPassword("users", request.email, request.password)
            val userId = authResp.record?.get("id")?.toString()?.replace("\"", "")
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
        return try {
            val trimmedName = person.name.trim()
            if (trimmedName.isEmpty()) {
                Log.w("PocketBase", "addPerson skipped: blank name")
                return false
            }

            val personToUpsert = if (person.id.isEmpty()) {
                person.copy(id = UUID.randomUUID().toString(), name = trimmedName, createdAt = System.currentTimeMillis())
            } else {
                person.copy(name = trimmedName)
            }

            pocketBase.upsertRecord("persons", "id='${personToUpsert.id}'", personToUpsert)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "addPerson error", e)
            false
        }
    }

    suspend fun deletePersonAndPayments(personId: String): Boolean {
        deletedPersonIds.add(personId)
        _personsFlow.update { list -> list.filterNot { it.id == personId } }
        _paymentsFlow.update { list -> list.filterNot { it.personId == personId } }

        return try {
            pocketBase.deleteRecordByFilter("payments", "personId='$personId'")
            pocketBase.deleteRecordByFilter("persons", "id='$personId'")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "deletePerson error", e)
            false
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

            val currentPerson = _personsFlow.value.find { it.id == personId }
                ?: pocketBase.getRecords<Person>("persons", filter = "id='$personId'").firstOrNull()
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
            pocketBase.upsertRecord("persons", "id='$personId'", updatedPerson)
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
        return try {
            pocketBase.upsertRecord("payments", "id='${paymentRecord.id}'", paymentRecord)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "addPayment error", e)
            false
        }
    }

    suspend fun deletePayment(paymentId: String): Boolean {
        deletedPaymentIds.add(paymentId)
        _paymentsFlow.update { list -> list.filterNot { it.id == paymentId } }

        val maxRetries = 2
        for (retries in 1..maxRetries) {
            try {
                val ok = pocketBase.deleteRecordByFilter("payments", "id='$paymentId'")
                if (ok) {
                    _paymentsFlow.update { list -> list.filterNot { it.id == paymentId } }
                    Log.d("PocketBase", "deletePayment Success: $paymentId")
                    return true
                } else {
                    Log.w("PocketBase", "deletePayment failed on attempt $retries: $paymentId")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PocketBase", "deletePayment error (Attempt $retries): ${e.message}", e)
                if (retries < maxRetries) {
                    delay((1000L * retries).milliseconds)
                }
            }
        }
        return false
    }

    fun getPaymentsFlow(): Flow<List<PaymentRecord>> = _paymentsFlow.asStateFlow()

    /**
     * واکشی کامل داده‌ها از سرور.
     */
    suspend fun refresh(): Boolean = refreshMutex.withLock {
        return@withLock try {
            val rawPersons = pocketBase.getAllRecords<Person>("persons")
            val rawPayments = pocketBase.getAllRecords<PaymentRecord>("payments", sort = "-timestamp")

            // حذف رکوردهایی که سرور دیگر آن‌ها را برنمی‌گرداند از لیست حذفیات موقت
            deletedPersonIds.removeAll { id -> rawPersons.none { it.id == id } }
            deletedPaymentIds.removeAll { id -> rawPayments.none { it.id == id } }

            val persons = rawPersons.filterNot { it.id in deletedPersonIds }
            val payments = rawPayments.filterNot { it.id in deletedPaymentIds || it.personId in deletedPersonIds }

            _personsFlow.value = persons
            _paymentsFlow.value = payments

            refreshDevicesOnly()
            refreshAppSettings(persons, payments)
            _hasServerData.value = true

            Log.d("PocketBase", "Refresh Success: ${persons.size} persons, ${payments.size} payments, ${_devicesFlow.value.size} devices")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "refresh error", e)
            false
        }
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

    suspend fun saveDefaultPaymentAmount(amount: Double): Boolean {
        if (amount <= 0.0) return false
        return try {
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "saveDefaultPaymentAmount error", e)
            false
        }
    }

    suspend fun saveSalaryCycleOverrides(overrides: Map<CollectionCycleKey, Long>): Boolean {
        return try {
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "saveSalaryCycleOverrides error", e)
            false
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
        return try {
            val existing = pocketBase.getRecords<DeviceRecord>("devices", filter = "deviceId='$deviceId'")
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "registerOrUpdateCurrentDevice error", e)
            null
        }
    }

    suspend fun updateDeviceFcmToken(
        deviceId: String,
        fcmToken: String,
        deviceName: String = "",
        isMaster: Boolean = false,
    ): Boolean {
        return try {
            val existing = pocketBase.getRecords<DeviceRecord>("devices", filter = "deviceId='$deviceId'")
            if (existing.isEmpty()) {
                if (fcmToken.isBlank()) return true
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
                return true
            }

            val current = existing.first()
            val targetIsAdmin = isMaster || current.isAdmin
            if ((current.fcmToken == fcmToken) && (current.isAdmin == targetIsAdmin)) return true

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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "updateDeviceFcmToken error", e)
            false
        }
    }

    suspend fun updateDevicePermissions(
        recordId: String,
        isAdmin: Boolean,
        allowBackup: Boolean,
        allowLogout: Boolean,
    ): Boolean {
        return try {
            val existing = _devicesFlow.value.find { it.id == recordId } ?: return false
            val updated = existing.copy(
                isAdmin = isAdmin,
                allowBackup = allowBackup,
                allowLogout = allowLogout,
            )
            pocketBase.updateRecord("devices", recordId, updated)
            refreshDevicesOnly()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "updateDevicePermissions error", e)
            false
        }
    }

    suspend fun deleteDeviceRecord(recordId: String): Boolean {
        return try {
            pocketBase.deleteRecordByFilter("devices", "id='$recordId'")
            refreshDevicesOnly()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PocketBase", "deleteDeviceRecord error", e)
            false
        }
    }
}
