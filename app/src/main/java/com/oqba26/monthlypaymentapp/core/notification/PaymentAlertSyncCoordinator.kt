package com.oqba26.monthlypaymentapp.core.notification

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.data.remote.ApiClient
import com.oqba26.monthlypaymentapp.data.remote.PocketBaseHttpException
import com.oqba26.monthlypaymentapp.data.repository.LocalPersonRepository
import com.oqba26.monthlypaymentapp.data.repository.NetworkRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import com.oqba26.monthlypaymentapp.utils.getDeviceHardwareId
import com.oqba26.monthlypaymentapp.utils.getDeviceModelName
import com.oqba26.monthlypaymentapp.utils.normalizeEpochMillis
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class PaymentAlertSyncCoordinator @Inject constructor(
    private val localRepo: LocalPersonRepository,
    private val settingsRepo: SettingsRepository,
    private val networkRepo: NetworkRepository,
    private val notificationManager: PaymentNotificationManager,
    @param:ApplicationContext private val context: Context,
) {
    private val syncMutex = Mutex()
    private val notifiedPaymentIds = LinkedHashSet<String>()

    @Volatile
    private var resyncRequested = false

    @Volatile
    var isAppInForeground: Boolean = false

    suspend fun syncFromServerAndNotify(debounceMs: Long = 0L) {
        if (syncMutex.isLocked) {
            resyncRequested = true
            return
        }
        if (debounceMs > 0L) {
            delay(debounceMs.milliseconds)
        }
        syncMutex.withLock {
            do {
                resyncRequested = false
                executeSyncFromServerLocked()
            } while (resyncRequested)
        }
    }

    private suspend fun executeSyncFromServerLocked() {
        val token = settingsRepo.authTokenFlow.first() ?: return
        ApiClient.pocketBase.authToken = token
        if (!networkRepo.ensureValidAuthToken()) return

        val notificationsEnabled = settingsRepo.realtimeNotificationsEnabledFlow.first()
        if (!notificationsEnabled) return
        if (!isEligibleAdminDevice(fetchFromServerIfEmpty = true)) return

        try {
            fetchAndProcessRemotePaymentsLocked()
        } catch (e: PocketBaseHttpException) {
            if (e.isAuthError && networkRepo.ensureValidAuthToken(forceRefresh = true)) {
                fetchAndProcessRemotePaymentsLocked()
            } else {
                throw e
            }
        }
    }

    private suspend fun fetchAndProcessRemotePaymentsLocked() {
        val remotePayments = ApiClient.pocketBase.getRecords<PaymentRecord>(
            "payments",
            sort = "-timestamp",
            perPage = 100,
        )
        if (remotePayments.isEmpty()) return

        val remotePersons = ApiClient.pocketBase.getAllRecords<Person>("persons")
        processRemotePaymentsLocked(remotePersons, remotePayments)
        localRepo.upsertPartialFromServer(remotePersons, remotePayments)
    }

    suspend fun handleRealtimeServerSnapshot(
        remotePersons: List<Person>,
        remotePayments: List<PaymentRecord>,
    ) {
        if (remotePayments.isEmpty()) return
        syncMutex.withLock {
            val notificationsEnabled = settingsRepo.realtimeNotificationsEnabledFlow.first()
            if (!notificationsEnabled) return
            if (!isEligibleAdminDevice(fetchFromServerIfEmpty = false)) return
            processRemotePaymentsLocked(remotePersons, remotePayments)
        }
    }

    suspend fun syncFcmTokenIfPossible(forceToken: String? = null): Boolean {
        return try {
            val authToken = settingsRepo.authTokenFlow.first() ?: return true
            ApiClient.pocketBase.authToken = authToken

            val deviceId = getDeviceHardwareId(context)
            val deviceName = getDeviceModelName()
            val isMaster = settingsRepo.isMasterDeviceFlow.first()
            val notificationsEnabled = settingsRepo.realtimeNotificationsEnabledFlow.first()
            if (!notificationsEnabled) {
                return networkRepo.updateDeviceFcmToken(
                    deviceId = deviceId,
                    fcmToken = "",
                    deviceName = deviceName,
                    isMaster = isMaster,
                )
            }

            val fcmToken = forceToken ?: fetchFcmTokenSafely() ?: return false
            if (fcmToken.isNotBlank()) {
                networkRepo.updateDeviceFcmToken(
                    deviceId = deviceId,
                    fcmToken = fcmToken,
                    deviceName = deviceName,
                    isMaster = isMaster,
                )
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "همگام‌سازی توکن FCM انجام نشد (احتمالاً محدودیت شبکه/گوگل): ${e.message}")
            false
        }
    }

    private suspend fun processRemotePaymentsLocked(
        remotePersons: List<Person>,
        remotePayments: List<PaymentRecord>,
    ) {
        val now = System.currentTimeMillis()
        val oneDayAgo = now - ONE_DAY_MILLIS
        val personsMap = remotePersons.associateBy(Person::id)
        val alertItems = remotePayments.mapNotNull { payment ->
            buildAlertItemIfNew(
                payment = payment,
                personsMap = personsMap,
                now = now,
                oneDayAgo = oneDayAgo,
            )
        }

        if (alertItems.isNotEmpty() && !isAppInForeground) {
            notificationManager.showGroupedPaymentNotifications(alertItems)
        }
    }

    private suspend fun buildAlertItemIfNew(
        payment: PaymentRecord,
        personsMap: Map<String, Person>,
        now: Long,
        oneDayAgo: Long,
    ): PaymentAlertItem? {
        val ts = normalizeEpochMillis(payment.timestamp)
        if (ts < oneDayAgo) return null
        if (payment.id in notifiedPaymentIds) return null

        val localPayment = localRepo.getPaymentById(payment.id)
        if (localPayment != null) return null

        rememberNotifiedId(payment.id)
        val personName = personsMap[payment.personId]?.name
            ?: localRepo.getPersonById(payment.personId)?.name
            ?: "مشتری"

        return PaymentAlertItem(
            paymentId = payment.id,
            personId = payment.personId,
            personName = personName,
            amount = payment.amount,
            shamsiYear = payment.shamsiYear,
            shamsiMonth = payment.shamsiMonth,
            category = payment.category,
            timestamp = ts.takeIf { it > 0L } ?: now,
            description = payment.description,
            paymentMethod = payment.paymentMethod,
        )
    }

    private suspend fun isEligibleAdminDevice(fetchFromServerIfEmpty: Boolean): Boolean {
        if (settingsRepo.isMasterDeviceFlow.first()) return true

        val deviceId = getDeviceHardwareId(context)
        val cachedDevices = networkRepo.getDevicesFlow().first()
        val devices = if (cachedDevices.isEmpty() && fetchFromServerIfEmpty) {
            when (val res = networkRepo.fetchDevicesFromServer()) {
                is NetworkRepository.DevicesLookupResult.Loaded -> res.devices
                NetworkRepository.DevicesLookupResult.NetworkError -> emptyList()
            }
        } else {
            cachedDevices
        }
        return devices.any { (_, dId, _, isAdmin) -> (dId == deviceId) && isAdmin }
    }

    private fun rememberNotifiedId(id: String) {
        notifiedPaymentIds.add(id)
        if (notifiedPaymentIds.size > MAX_TRACKED_IDS) {
            val iterator = notifiedPaymentIds.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
    }

    private suspend fun fetchFcmTokenSafely(): String? {
        return try {
            FirebaseMessaging.getInstance().token.awaitNullable()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "دریافت توکن FCM ناموفق بود: ${e.message}")
            null
        }
    }

    private suspend fun <T> Task<T>.awaitNullable(): T? =
        suspendCancellableCoroutine { cont ->
            addOnCompleteListener { task ->
                if (!cont.isActive) return@addOnCompleteListener
                if (task.isSuccessful) {
                    cont.resume(task.result)
                } else {
                    Log.w(TAG, "Task failed while getting FCM token", task.exception)
                    cont.resume(null)
                }
            }
        }

    private companion object {
        const val TAG = "PaymentAlertSyncCoord"
        const val ONE_DAY_MILLIS = 24 * 60 * 60 * 1000L
        const val MAX_TRACKED_IDS = 500
    }
}
