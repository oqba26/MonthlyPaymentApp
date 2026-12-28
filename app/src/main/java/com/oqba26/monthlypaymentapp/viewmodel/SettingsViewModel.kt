package com.oqba26.monthlypaymentapp.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oqba26.monthlypaymentapp.core.manager.BackupManager
import com.oqba26.monthlypaymentapp.core.manager.SnapshotInfo
import com.oqba26.monthlypaymentapp.data.model.BackupData
import com.oqba26.monthlypaymentapp.data.model.DeviceRecord
import com.oqba26.monthlypaymentapp.data.repository.LocalPersonRepository
import com.oqba26.monthlypaymentapp.data.repository.NetworkRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import android.content.Context
import android.net.Uri
import android.util.Log
import com.oqba26.monthlypaymentapp.core.notification.PaymentAlertSyncCoordinator
import com.oqba26.monthlypaymentapp.core.worker.PaymentSyncWorker
import com.oqba26.monthlypaymentapp.utils.CYCLE_START_DAY
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.OFFICIAL_START_PERIOD_KEY
import com.oqba26.monthlypaymentapp.utils.SecurityHashUtils
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiDay
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getDeviceHardwareId
import com.oqba26.monthlypaymentapp.utils.getDeviceModelName
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.getSalaryTargetYearMonth
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val localPersonRepository: LocalPersonRepository,
    private val backupManager: BackupManager,
    private val networkRepository: NetworkRepository,
    private val paymentAlertSyncCoordinator: PaymentAlertSyncCoordinator,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        // اگر JSON قدیمی بود و کلیدی نباشد، مقدار پیش‌فرض اعمال می‌شود
    }

    val defaultPaymentAmount: StateFlow<Double> = settingsRepository.defaultPaymentAmountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SettingsRepository.FALLBACK_AMOUNT)

    val selectedFont: StateFlow<String> = settingsRepository.selectedFontFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SettingsRepository.DEFAULT_FONT)

    val reminderDay: StateFlow<Int?> = settingsRepository.reminderDayFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val cardNumbers: StateFlow<List<String>> = settingsRepository.cardNumbersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val currentDeviceId: String by lazy { getDeviceHardwareId(context) }

    val isOperatorMode: StateFlow<Boolean> = settingsRepository.isOperatorModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = false)

    val isMasterDevice: StateFlow<Boolean> = settingsRepository.isMasterDeviceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = false)

    val isServerAdmin: StateFlow<Boolean> = combine(
        settingsRepository.isMasterDeviceFlow,
        networkRepository.getDevicesFlow(),
    ) { isMaster, devices ->
        isMaster || devices.any { it.deviceId == currentDeviceId && it.isAdmin }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = false)

    val isDefaultMasterKeyActive: StateFlow<Boolean> = settingsRepository.isDefaultMasterKeyActiveFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = false)

    val realtimeNotificationsEnabled: StateFlow<Boolean> = settingsRepository.realtimeNotificationsEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val salaryCycleOverrides: StateFlow<Map<CollectionCycleKey, Long>> = settingsRepository.salaryCycleOverridesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = emptyMap())

    private val _isUpdatingEarlyOpen = MutableStateFlow(false)
    val isUpdatingEarlyOpen: StateFlow<Boolean> = _isUpdatingEarlyOpen.asStateFlow()

    fun setCurrentMonthEarlyOpen(enabled: Boolean) {
        if (_isUpdatingEarlyOpen.value) return
        viewModelScope.launch {
            if (!canModifyAdminSettings()) {
                _toastMessage.emit("دسترسی مجاز نیست")
                return@launch
            }
            val currentDay = getCurrentShamsiDay()
            if (currentDay >= CYCLE_START_DAY) {
                _toastMessage.emit("ماه جاری از روز ۲۸م به صورت خودکار باز است.")
                return@launch
            }

            val currentYear = getCurrentShamsiYear()
            val currentMonth = getCurrentShamsiMonth()
            val currentKey = CollectionCycleKey(currentYear, currentMonth)
            val currentOverrides = settingsRepository.salaryCycleOverridesFlow.first()
            val updatedOverrides = if (enabled) {
                if (currentOverrides.containsKey(currentKey)) {
                    currentOverrides
                } else {
                    currentOverrides + (currentKey to System.currentTimeMillis())
                }
            } else {
                currentOverrides - currentKey
            }

            _isUpdatingEarlyOpen.value = true
            try {
                val synced = networkRepository.saveSalaryCycleOverrides(updatedOverrides)
                if (synced) {
                    settingsRepository.saveSalaryCycleOverrides(updatedOverrides)
                    val monthName = getPersianMonthName(currentMonth)
                    _toastMessage.emit(
                        if (enabled) "پرداخت و دوره ماه $monthName برای همه دستگاه‌ها باز شد"
                        else "باز شدن زودهنگام ماه $monthName بسته شد (باز شدن خودکار در ۲۸م)"
                    )
                } else {
                    _toastMessage.emit("خطا در ثبت روی سرور؛ لطفاً اتصال اینترنت را بررسی کنید.")
                }
            } finally {
                _isUpdatingEarlyOpen.value = false
            }
        }
    }

    fun toggleRealtimeNotifications(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setRealtimeNotificationsEnabled(enabled)
            if (enabled) {
                PaymentSyncWorker.schedule(context)
            } else {
                PaymentSyncWorker.cancel(context)
            }
            paymentAlertSyncCoordinator.syncFcmTokenIfPossible()
        }
    }

    val allowOperatorBackup: StateFlow<Boolean> = settingsRepository.allowOperatorBackupFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = false)

    val allowOperatorLogout: StateFlow<Boolean> = settingsRepository.allowOperatorLogoutFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue = false)

    val allDevices: StateFlow<List<DeviceRecord>> = networkRepository.getDevicesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val revokedDeviceIds: StateFlow<Set<String>> = networkRepository.getRevokedDeviceIdsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage = _toastMessage.asSharedFlow()

    fun initDeviceSession(deviceId: String, deviceName: String) {
        viewModelScope.launch {
            val isMaster = settingsRepository.isMasterDeviceFlow.first()
            networkRepository.registerOrUpdateCurrentDevice(deviceId, deviceName, isMaster = isMaster)
            paymentAlertSyncCoordinator.syncFcmTokenIfPossible()
        }
    }

    /**
     * تأیید رمز ارشد در برابر هش ثبت‌شده روی سرور و ارتقای این دستگاه به مدیر ارشد.
     * در صورت موفقیت `null` و در غیر این صورت متن خطا را برمی‌گرداند.
     */
    suspend fun verifyAndActivateMasterDevice(
        enteredKey: String,
        currentDeviceId: String,
        currentDeviceName: String,
    ): String? {
        if (enteredKey.isBlank()) return "رمز ارشد نمی‌تواند خالی باشد"

        val serverLookup = networkRepository.fetchMasterKeyHashFromServer()
        if (serverLookup is NetworkRepository.MasterKeyLookupResult.NetworkError) {
            return "امکان تأیید با سرور وجود ندارد؛ اتصال اینترنت را بررسی کنید"
        }

        val serverHash = (serverLookup as NetworkRepository.MasterKeyLookupResult.Loaded).hash
        if (serverHash != null) {
            if (!SecurityHashUtils.verifySecret(enteredKey, serverHash)) {
                return "رمز ارشد (Master Key) نادرست است"
            }
            settingsRepository.saveMasterKeyHash(serverHash)
        } else {
            val devicesLookup = networkRepository.fetchDevicesFromServer()
            if (devicesLookup is NetworkRepository.DevicesLookupResult.NetworkError) {
                return "امکان بررسی وضعیت دستگاه‌ها از سرور وجود ندارد"
            }
            val devices = (devicesLookup as NetworkRepository.DevicesLookupResult.Loaded).devices
            val currentDeviceIsAdmin = devices.any { it.deviceId == currentDeviceId && it.isAdmin }
            val hasAnyOtherServerAdmin = devices.any { it.deviceId != currentDeviceId && it.isAdmin }
            if (hasAnyOtherServerAdmin && !currentDeviceIsAdmin) {
                return "رمز ارشد هنوز روی سرور ثبت نشده است؛ ابتدا برنامه را روی دستگاه مدیر کل باز کنید یا رمز ارشد را تنظیم نمایید"
            }

            val localHash = settingsRepository.getOrMigrateMasterKeyHash()
            val validFirstSetup = if (localHash != null) {
                SecurityHashUtils.verifySecret(enteredKey, localHash)
            } else {
                enteredKey == SettingsRepository.DEFAULT_MASTER_KEY
            }
            if (!validFirstSetup) {
                return "رمز ارشد (Master Key) نادرست است"
            }

            val hashToStore = localHash ?: SecurityHashUtils.hashSecret(enteredKey)
            if (!networkRepository.saveMasterKeyHash(hashToStore)) {
                return "خطا در ثبت رمز ارشد روی سرور؛ دوباره تلاش کنید"
            }
            settingsRepository.saveMasterKeyHash(hashToStore)
        }

        settingsRepository.setMasterDevice(isMaster = true, currentDeviceId)
        settingsRepository.setOperatorMode(false)
        networkRepository.registerOrUpdateCurrentDevice(currentDeviceId, currentDeviceName, isMaster = true)
        paymentAlertSyncCoordinator.syncFcmTokenIfPossible()
        _toastMessage.emit("این دستگاه به عنوان دستگاه مدیر ارشد تأیید و فعال شد")
        return null
    }

    fun toggleDeviceAdmin(device: DeviceRecord) {
        viewModelScope.launch {
            if (!isMasterDevice.value) return@launch
            val newAdmin = !device.isAdmin
            networkRepository.updateDevicePermissions(device.id, isAdmin = newAdmin, allowBackup = device.allowBackup, allowLogout = device.allowLogout)
            val name = device.deviceName.ifBlank { "دستگاه" }
            _toastMessage.emit(if (newAdmin) "دسترسی مدیریت به $name داده شد" else "دسترسی مدیریت از $name گرفته شد")
        }
    }

    fun toggleDeviceBackup(device: DeviceRecord) {
        viewModelScope.launch {
            if (!isMasterDevice.value) return@launch
            val newBackup = !device.allowBackup
            networkRepository.updateDevicePermissions(device.id, isAdmin = device.isAdmin, allowBackup = newBackup, allowLogout = device.allowLogout)
            val name = device.deviceName.ifBlank { "دستگاه" }
            _toastMessage.emit(if (newBackup) "دسترسی پشتیبان‌گیری برای $name فعال شد" else "دسترسی پشتیبان‌گیری برای $name غیرفعال شد")
        }
    }

    fun toggleDeviceLogout(device: DeviceRecord) {
        viewModelScope.launch {
            if (!isMasterDevice.value) return@launch
            val newLogout = !device.allowLogout
            networkRepository.updateDevicePermissions(device.id, isAdmin = device.isAdmin, allowBackup = device.allowBackup, allowLogout = newLogout)
            val name = device.deviceName.ifBlank { "دستگاه" }
            _toastMessage.emit(if (newLogout) "دسترسی خروج از حساب برای $name فعال شد" else "دسترسی خروج از حساب برای $name غیرفعال شد")
        }
    }

    fun deleteDevice(device: DeviceRecord) {
        viewModelScope.launch {
            if (!isMasterDevice.value) return@launch
            networkRepository.deleteDeviceRecord(device.id)
            _toastMessage.emit("دستگاه از لیست حذف شد")
        }
    }

    fun revokeDevice(device: DeviceRecord) {
        viewModelScope.launch {
            if (!isMasterDevice.value) return@launch
            val currentRevoked = revokedDeviceIds.value
            val updated = currentRevoked + device.deviceId
            val synced = networkRepository.saveRevokedDeviceIds(updated)
            if (synced) {
                // پاک کردن توکن اعلان دستگاه مسدودشده تا نوتیفیکیشن هم دریافت نکند
                networkRepository.updateDeviceFcmToken(
                    deviceId = device.deviceId,
                    fcmToken = "",
                    deviceName = device.deviceName,
                    isMaster = false
                )
                val name = device.deviceName.ifBlank { "دستگاه" }
                _toastMessage.emit("دستگاه $name از حساب خارج و مسدود شد")
            } else {
                _toastMessage.emit("خطا در ثبت مسدودیت روی سرور؛ اتصال اینترنت را بررسی کنید")
            }
        }
    }

    fun unrevokeDevice(device: DeviceRecord) {
        viewModelScope.launch {
            if (!isMasterDevice.value) return@launch
            val updated = revokedDeviceIds.value - device.deviceId
            val synced = networkRepository.saveRevokedDeviceIds(updated)
            if (synced) {
                val name = device.deviceName.ifBlank { "دستگاه" }
                _toastMessage.emit("اجازه ورود مجدد برای $name فعال شد")
            } else {
                _toastMessage.emit("خطا در ثبت روی سرور؛ اتصال اینترنت را بررسی کنید")
            }
        }
    }

    fun deactivateMasterDevice(currentDeviceId: String, currentDeviceName: String) {
        viewModelScope.launch {
            settingsRepository.setMasterDevice(isMaster = false)
            val synced = networkRepository.demoteCurrentDeviceAdmin(currentDeviceId, currentDeviceName)
            if (synced) {
                settingsRepository.setOperatorMode(true)
            }
            paymentAlertSyncCoordinator.syncFcmTokenIfPossible()
            _toastMessage.emit("وضعیت مدیر ارشد از این دستگاه لغو شد")
        }
    }

    /**
     * تغییر رمز ارشد و ذخیره هش نمک‌دار آن روی سرور برای اعتبارسنجی مشترک در همه‌ی دستگاه‌ها.
     */
    suspend fun changeMasterKey(oldKey: String, newKey: String): String? {
        if (!isMasterDevice.value) return "فقط دستگاه مدیر ارشد مجاز به تغییر رمز ارشد است"
        if (newKey.length < 6) return "رمز ارشد جدید باید حداقل ۶ کاراکتر باشد"

        val serverLookup = networkRepository.fetchMasterKeyHashFromServer()
        if (serverLookup is NetworkRepository.MasterKeyLookupResult.NetworkError) {
            return "امکان ارتباط با سرور برای تغییر رمز ارشد وجود ندارد"
        }

        val currentHash = (serverLookup as NetworkRepository.MasterKeyLookupResult.Loaded).hash
            ?: settingsRepository.getOrMigrateMasterKeyHash()

        val oldMatches = if (currentHash != null) {
            SecurityHashUtils.verifySecret(oldKey, currentHash)
        } else {
            oldKey == SettingsRepository.DEFAULT_MASTER_KEY
        }
        if (!oldMatches) return "رمز ارشد فعلی نادرست است"

        val newHash = SecurityHashUtils.hashSecret(newKey)
        if (!networkRepository.saveMasterKeyHash(newHash)) {
            return "خطا در ثبت رمز ارشد روی سرور؛ اتصال اینترنت را بررسی کنید"
        }
        settingsRepository.saveMasterKeyHash(newHash)
        _toastMessage.emit("رمز ارشد با موفقیت به‌روزرسانی و همگام‌سازی شد")
        return null
    }

    fun enableOperatorMode() {
        viewModelScope.launch {
            settingsRepository.setOperatorMode(true)
            _toastMessage.emit("حالت اپراتور (محدود) فعال شد")
        }
    }

    private suspend fun isServerAdminNow(): Boolean {
        if (settingsRepository.isMasterDeviceFlow.first()) return true
        val devices = networkRepository.getDevicesFlow().first()
        return devices.any { it.deviceId == currentDeviceId && it.isAdmin }
    }

    private suspend fun canModifyAdminSettings(): Boolean {
        if (settingsRepository.isMasterDeviceFlow.first()) return true
        if (settingsRepository.isOperatorModeFlow.first()) return false
        val devices = networkRepository.getDevicesFlow().first()
        return devices.isEmpty() || devices.any { it.deviceId == currentDeviceId && it.isAdmin }
    }

    suspend fun unlockAdminModeWithPin(enteredPin: String): String? {
        if (!isServerAdminNow()) {
            return "این دستگاه در پنل مدیر مجوز دسترسی مدیریت ندارد"
        }
        if (!settingsRepository.verifyAdminPin(enteredPin)) {
            return "رمز عبور اشتباه است"
        }
        settingsRepository.setOperatorMode(false)
        _toastMessage.emit("حالت مدیریت فعال شد")
        return null
    }

    suspend fun changeAdminPin(currentPin: String, newPin: String): String? {
        if (!isServerAdminNow()) {
            return "این دستگاه مجوز تغییر رمز مدیریت را ندارد"
        }
        if (!settingsRepository.verifyAdminPin(currentPin)) {
            return "رمز فعلی اشتباه است"
        }
        if (newPin.length < 4) {
            return "رمز جدید باید حداقل ۴ رقم باشد"
        }
        settingsRepository.setAdminPin(newPin)
        _toastMessage.emit("رمز مدیریت با موفقیت تغییر یافت")
        return null
    }

    fun saveReminderDay(day: String) {
        viewModelScope.launch {
            val dayInt = day.toIntOrNull()
            if (dayInt == null || dayInt in 1..31) {
                settingsRepository.saveReminderDay(dayInt)
                _toastMessage.emit(if (dayInt == null) "یادآور غیرفعال شد" else "یادآور برای روز $day ماه تنظیم شد")
            } else {
                _toastMessage.emit("روز وارد شده نامعتبر است (۱ تا ۳۱)")
            }
        }
    }

    fun addCardNumber(cardNumber: String) {
        viewModelScope.launch {
            if (!canModifyAdminSettings()) {
                _toastMessage.emit("دسترسی مجاز نیست")
                return@launch
            }
            if (cardNumber.isBlank()) return@launch
            val current = cardNumbers.value.toMutableList()
            if (!current.contains(cardNumber)) {
                current.add(cardNumber)
                settingsRepository.saveCardNumbers(current)
                val synced = networkRepository.saveCardNumbers(current)
                settingsRepository.setCardNumbersPendingSync(!synced)
                _toastMessage.emit(
                    if (synced) "شماره کارت اضافه و روی سرور همگام‌سازی شد"
                    else "شماره کارت ذخیره شد (در انتظار همگام‌سازی با سرور)"
                )
            }
        }
    }

    fun removeCardNumber(cardNumber: String) {
        viewModelScope.launch {
            if (!canModifyAdminSettings()) {
                _toastMessage.emit("دسترسی مجاز نیست")
                return@launch
            }
            val current = cardNumbers.value.toMutableList()
            if (current.remove(cardNumber)) {
                settingsRepository.saveCardNumbers(current)
                val synced = networkRepository.saveCardNumbers(current)
                settingsRepository.setCardNumbersPendingSync(!synced)
                _toastMessage.emit(
                    if (synced) "شماره کارت حذف و روی سرور همگام‌سازی شد"
                    else "شماره کارت حذف شد (در انتظار همگام‌سازی با سرور)"
                )
            }
        }
    }

    fun saveDefaultPaymentAmount(amount: String) {
        viewModelScope.launch {
            if (!canModifyAdminSettings()) {
                _toastMessage.emit("دسترسی مجاز نیست")
                return@launch
            }
            val amountAsDouble = amount.toDoubleOrNull() ?: return@launch
            if (amountAsDouble <= 0.0) {
                _toastMessage.emit("مبلغ پیش‌فرض باید بیشتر از صفر باشد")
                return@launch
            }
            val oldAmount = settingsRepository.getSavedDefaultPaymentAmount() ?: SettingsRepository.FALLBACK_AMOUNT
            val currentOverrides = settingsRepository.salaryCycleOverridesFlow.first()
            val (effectiveYear, effectiveMonth) = getSalaryTargetYearMonth(cycleOverrides = currentOverrides)
            val effectivePeriodKey = maxOf(effectiveYear * 100 + effectiveMonth, OFFICIAL_START_PERIOD_KEY)

            val updatedHistory = settingsRepository.getDefaultCommitmentHistory().toMutableMap()
            if (updatedHistory.isEmpty() && oldAmount > 0.0 && effectivePeriodKey > OFFICIAL_START_PERIOD_KEY) {
                updatedHistory[OFFICIAL_START_PERIOD_KEY] = oldAmount
            }
            updatedHistory[effectivePeriodKey] = amountAsDouble

            settingsRepository.saveDefaultPaymentAmount(amountAsDouble)
            settingsRepository.saveDefaultCommitmentHistory(updatedHistory)
            val syncedAmount = networkRepository.saveDefaultPaymentAmount(amountAsDouble)
            val syncedHistory = networkRepository.saveDefaultCommitmentHistory(updatedHistory)
            settingsRepository.setDefaultPaymentAmountPendingSync(!syncedAmount)
            settingsRepository.setCommitmentHistoryPendingSync(!syncedHistory)
            val effectiveLabel = "${getPersianMonthName(effectiveMonth)} ${effectiveYear.toString().toPersianDigits()}"
            _toastMessage.emit(
                if (syncedAmount && syncedHistory) {
                    "مبلغ پیش‌فرض از $effectiveLabel به بعد ذخیره و همگام‌سازی شد (ماه‌های قبل تغییر نکردند)"
                } else {
                    "مبلغ پیش‌فرض از $effectiveLabel به بعد ذخیره شد (در انتظار همگام‌سازی با سرور)"
                }
            )
        }
    }

    fun onFontSelected(fontName: String) {
        viewModelScope.launch {
            settingsRepository.saveSelectedFont(fontName)
            _toastMessage.emit("فونت برنامه به $fontName تغییر یافت. برای مشاهده تغییرات برنامه را مجدد اجرا کنید.")
        }
    }

    suspend fun createBackupJsonSuspend(): String {
        val backupData = localPersonRepository.getDataForBackup()
        return json.encodeToString(backupData)
    }

    // ---------------------------------------------- نسخه‌های پشتیبان خودکار (تور نجات)

    private val _snapshots = MutableStateFlow<List<SnapshotInfo>>(emptyList())
    val snapshots: StateFlow<List<SnapshotInfo>> = _snapshots.asStateFlow()

    val externalBackupFolderLabel: StateFlow<String?> = settingsRepository.autoBackupFolderLabelFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun configureExternalBackupFolder(treeUri: Uri) {
        viewModelScope.launch {
            val result = backupManager.configureExternalBackupTree(treeUri)
            result.onSuccess { cfg ->
                val msg = when {
                    cfg.existingSnapshotCount > 0 ->
                        "پوشه «${cfg.folderLabel}» متصل شد (${cfg.existingSnapshotCount.toString().toPersianDigits()} نسخه پشتیبان موجود پیدا شد)."
                    cfg.initialBackupCreated ->
                        "پوشه «${cfg.folderLabel}» متصل شد و اولین نسخه پشتیبان ذخیره شد."
                    else ->
                        "پوشه «${cfg.folderLabel}» برای پشتیبان‌گیری خودکار متصل شد."
                }
                _toastMessage.emit(msg)
                loadSnapshots()
            }.onFailure { err ->
                Log.e("SettingsViewModel", "خطا در اتصال پوشه خارجی پشتیبان", err)
                _toastMessage.emit(err.message ?: "خطا در اتصال پوشه پشتیبان خارجی")
            }
        }
    }

    fun clearExternalBackupFolder() {
        viewModelScope.launch {
            backupManager.clearExternalBackupTree()
            _toastMessage.emit("اتصال پوشه پشتیبان خارجی حذف شد (فایل‌ها روی گوشی باقی می‌مانند).")
            loadSnapshots()
        }
    }

    fun loadSnapshots() {
        viewModelScope.launch { _snapshots.value = backupManager.listSnapshots() }
    }

    fun restoreSnapshot(info: SnapshotInfo) {
        viewModelScope.launch {
            val serverPersonIds = networkRepository.getPersonsFlow().first().map { it.id }.toSet()
            val serverPaymentIds = networkRepository.getPaymentsFlow().first().map { it.id }.toSet()
            val serverExpenseIds = networkRepository.getExpensesFlow().first().map { it.id }.toSet()
            val ok = backupManager.restoreSnapshot(
                snapshot = info,
                extraServerPersonIds = serverPersonIds,
                extraServerPaymentIds = serverPaymentIds,
                extraServerExpenseIds = serverExpenseIds,
            )
            _toastMessage.emit(
                if (ok) "اطلاعات از نسخه‌ی خودکار بازگردانی شد. لطفاً برنامه را مجدد اجرا کنید."
                else "بازگردانی ناموفق بود؛ فایل پشتیبان سالم نیست."
            )
            loadSnapshots()
        }
    }

    fun restoreFromBackupJson(jsonString: String) {
        viewModelScope.launch {
            try {
                val backupData = json.decodeFromString<BackupData>(jsonString)
                // قبل از جایگزینی، وضعیت فعلی نگه داشته می‌شود تا راه برگشت بسته نشود.
                backupManager.createSnapshot(BackupManager.REASON_BEFORE_RESTORE)
                val serverPersonIds = networkRepository.getPersonsFlow().first().map { it.id }.toSet()
                val serverPaymentIds = networkRepository.getPaymentsFlow().first().map { it.id }.toSet()
                val serverExpenseIds = networkRepository.getExpensesFlow().first().map { it.id }.toSet()
                localPersonRepository.restoreBackup(
                    backupData = backupData,
                    extraServerPersonIds = serverPersonIds,
                    extraServerPaymentIds = serverPaymentIds,
                    extraServerExpenseIds = serverExpenseIds,
                )
                _toastMessage.emit("اطلاعات با موفقیت بازیابی شد! لطفاً برنامه را مجدد اجرا کنید.")
            } catch (e: Exception) {
                Log.w("SettingsViewModel", "خطا در بازیابی فایل پشتیبان JSON", e)
                _toastMessage.emit("خطا در بازیابی اطلاعات: فایل نامعتبر است.")
            }
        }
    }
}