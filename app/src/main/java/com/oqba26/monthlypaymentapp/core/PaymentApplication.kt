package com.oqba26.monthlypaymentapp.core

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.oqba26.monthlypaymentapp.BuildConfig
import com.oqba26.monthlypaymentapp.core.manager.BackupManager
import com.oqba26.monthlypaymentapp.core.notification.PaymentAlertSyncCoordinator
import com.oqba26.monthlypaymentapp.core.service.RealtimeSyncService
import com.oqba26.monthlypaymentapp.core.worker.PaymentSyncWorker
import com.oqba26.monthlypaymentapp.data.repository.NetworkRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import com.oqba26.monthlypaymentapp.data.sync.SyncManager
import com.oqba26.monthlypaymentapp.utils.getDeviceHardwareId
import com.oqba26.monthlypaymentapp.utils.getDeviceModelName
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PaymentApplication : Application() {
    @Inject
    lateinit var syncManager: SyncManager

    @Inject
    lateinit var backupManager: BackupManager

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var networkRepository: NetworkRepository

    @Inject
    lateinit var paymentAlertSyncCoordinator: PaymentAlertSyncCoordinator

    private val appScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        registerForegroundTracker()
        syncManager.startSync()
        snapshotOnUpgrade()
        setupBackgroundSync()
    }

    private fun registerForegroundTracker() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                paymentAlertSyncCoordinator.isAppInForeground = startedActivities > 0
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                paymentAlertSyncCoordinator.isAppInForeground = startedActivities > 0
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun setupBackgroundSync() {
        appScope.launch {
            try {
                // اطمینان از متوقف شدن سرویس قدیمی و حذف نوتیفیکیشن ثابت
                RealtimeSyncService.stop(this@PaymentApplication)

                settingsRepository.authTokenFlow
                    .map { it != null }
                    .distinctUntilChanged()
                    .collectLatest { isLoggedIn ->
                        if (isLoggedIn) {
                            val token = settingsRepository.authTokenFlow.first() ?: return@collectLatest
                            networkRepository.setAuthToken(token)
                            if (!networkRepository.ensureValidAuthToken()) return@collectLatest

                            val isEnabled = settingsRepository.realtimeNotificationsEnabledFlow.first()
                            if (isEnabled) {
                                PaymentSyncWorker.schedule(this@PaymentApplication)
                            } else {
                                PaymentSyncWorker.cancel(this@PaymentApplication)
                            }

                            val deviceId = getDeviceHardwareId(this@PaymentApplication)
                            val deviceName = getDeviceModelName()
                            val isMaster = settingsRepository.isMasterDeviceFlow.first()
                            networkRepository.registerOrUpdateCurrentDevice(deviceId, deviceName, isMaster = isMaster)
                            paymentAlertSyncCoordinator.syncFcmTokenIfPossible()

                            combine(
                                networkRepository.getDevicesFlow(),
                                networkRepository.getRevokedDeviceIdsFlow(),
                            ) { devices, revokedIds -> devices to revokedIds }.collectLatest { (devices, revokedIds) ->
                                val isMaster = settingsRepository.isMasterDeviceFlow.first()
                                if (!isMaster && deviceId in revokedIds) {
                                    Log.w("PaymentApplication", "دسترسی این دستگاه توسط مدیر مسدود شده است؛ خروج خودکار.")
                                    PaymentSyncWorker.cancel(this@PaymentApplication)
                                    networkRepository.clearSessionData()
                                    settingsRepository.saveAuthData(null, null)
                                    return@collectLatest
                                }
                                val myDevice = devices.find { (_, dId) -> dId == deviceId }
                                if ((myDevice != null) && !isMaster) {
                                    settingsRepository.setOperatorMode(!myDevice.isAdmin)
                                    settingsRepository.setAllowOperatorBackup(myDevice.allowBackup)
                                    settingsRepository.setAllowOperatorLogout(myDevice.allowLogout)
                                }
                            }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PaymentApplication", "خطا در زمان‌بندی همگام‌سازی پس‌زمینه", e)
            }
        }
    }

    /**
     * اولین اجرا بعد از هر ارتقای نسخه، یک نسخه‌ی پشتیبان می‌گیرد.
     *
     * ارتقای نسخه همان لحظه‌ای است که مهاجرت دیتابیس اجرا می‌شود؛ اگر آنجا چیزی خراب شد،
     * این فایل تنها راه برگشت داده‌ی کاربر است.
     */
    private fun snapshotOnUpgrade() {
        appScope.launch {
            try {
                val current = BuildConfig.VERSION_CODE
                val last = settingsRepository.getLastRunVersionCode()
                if (last != current) {
                    if (last != null) {
                        // اجرای اول بعد از نصب، داده‌ای برای پشتیبان‌گیری ندارد؛ فقط
                        // ارتقای واقعی (last != null) ارزش snapshot دارد.
                        backupManager.createSnapshot(BackupManager.REASON_APP_UPGRADE)
                    }
                    settingsRepository.saveLastRunVersionCode(current)
                }
            } catch (e: Exception) {
                Log.e("PaymentApplication", "snapshot ارتقای نسخه ناموفق بود", e)
            }
        }
    }
}
