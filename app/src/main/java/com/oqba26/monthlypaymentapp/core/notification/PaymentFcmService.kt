package com.oqba26.monthlypaymentapp.core.notification

import android.util.Log
import com.oqba26.monthlypaymentapp.BuildConfig
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.oqba26.monthlypaymentapp.core.worker.PaymentSyncWorker
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class PaymentFcmService : FirebaseMessagingService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface PaymentFcmEntryPoint {
        fun paymentAlertSyncCoordinator(): PaymentAlertSyncCoordinator
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "FCM token refreshed")
        }
        val coordinator = EntryPointAccessors.fromApplication(
            applicationContext,
            PaymentFcmEntryPoint::class.java,
        ).paymentAlertSyncCoordinator()

        val synced = try {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(FCM_SYNC_TIMEOUT_MS) {
                    coordinator.syncFcmTokenIfPossible(forceToken = token)
                } ?: false
            }
        } catch (e: Exception) {
            Log.w(TAG, "خطا در ثبت فوری توکن FCM جدید؛ ارسال به صف WorkManager", e)
            false
        }
        if (!synced) {
            PaymentSyncWorker.enqueueOneTime(applicationContext)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val type = message.data["type"]
        if (type != null && type != "payment_created") return

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "FCM push received: type=$type")
        }
        val coordinator = EntryPointAccessors.fromApplication(
            applicationContext,
            PaymentFcmEntryPoint::class.java,
        ).paymentAlertSyncCoordinator()

        val completed = try {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(FCM_SYNC_TIMEOUT_MS) {
                    // کمی صبر تا اگر چند ماه همزمان ثبت می‌شوند، همه با هم دریافت و در یک نوتیف تجمیع شوند
                    coordinator.syncFromServerAndNotify(debounceMs = 700L)
                    true
                } ?: false
            }
        } catch (e: Exception) {
            Log.e(TAG, "خطا در پردازش پوش نوتیفیکیشن پرداخت", e)
            false
        }
        if (!completed) {
            PaymentSyncWorker.enqueueOneTime(applicationContext)
        }
    }

    private companion object {
        const val TAG = "PaymentFcmService"
        const val FCM_SYNC_TIMEOUT_MS = 8_500L
    }
}
