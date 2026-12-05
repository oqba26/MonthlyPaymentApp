package com.oqba26.monthlypaymentapp.core.notification

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class PaymentFcmService : FirebaseMessagingService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface PaymentFcmEntryPoint {
        fun paymentAlertSyncCoordinator(): PaymentAlertSyncCoordinator
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        val coordinator = EntryPointAccessors.fromApplication(
            applicationContext,
            PaymentFcmEntryPoint::class.java,
        ).paymentAlertSyncCoordinator()

        serviceScope.launch {
            coordinator.syncFcmTokenIfPossible(forceToken = token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val type = message.data["type"]
        if (type != null && type != "payment_created") return

        Log.d(TAG, "FCM push received: ${message.data}")
        val coordinator = EntryPointAccessors.fromApplication(
            applicationContext,
            PaymentFcmEntryPoint::class.java,
        ).paymentAlertSyncCoordinator()

        try {
            // کمی صبر تا اگر چند ماه همزمان ثبت می‌شوند، همه با هم دریافت و در یک نوتیف تجمیع شوند
            runBlocking(Dispatchers.IO) {
                coordinator.syncFromServerAndNotify(debounceMs = 700L)
            }
        } catch (e: Exception) {
            Log.e(TAG, "خطا در پردازش پوش نوتیفیکیشن پرداخت", e)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "PaymentFcmService"
    }
}
