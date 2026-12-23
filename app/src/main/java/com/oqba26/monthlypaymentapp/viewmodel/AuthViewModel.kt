package com.oqba26.monthlypaymentapp.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oqba26.monthlypaymentapp.core.worker.PaymentSyncWorker
import com.oqba26.monthlypaymentapp.data.model.AuthRequest
import com.oqba26.monthlypaymentapp.data.repository.NetworkRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import com.oqba26.monthlypaymentapp.utils.getDeviceHardwareId
import com.oqba26.monthlypaymentapp.utils.getDeviceModelName
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

sealed interface AuthState {
    data object Loading : AuthState
    data object Authenticated : AuthState
    data object Unauthenticated : AuthState
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val networkRepository: NetworkRepository,
    private val settingsRepository: SettingsRepository,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage = _toastMessage.asSharedFlow()

    val authState: StateFlow<AuthState> = settingsRepository.authTokenFlow
        .map { token ->
            if (token != null) AuthState.Authenticated else AuthState.Unauthenticated
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuthState.Loading)

    fun login(request: AuthRequest) = viewModelScope.launch {
        val response = networkRepository.login(request)
        if ((response != null) && response.token.isNotBlank()) {
            networkRepository.setAuthToken(response.token)
            val isMaster = settingsRepository.isMasterDeviceFlow.first()
            val deviceId = getDeviceHardwareId(context)
            if (!isMaster) {
                val revokedIds = networkRepository.fetchRevokedDeviceIdsFromServer()
                if (revokedIds != null && deviceId in revokedIds) {
                    networkRepository.clearSessionData()
                    _toastMessage.emit("دسترسی این دستگاه توسط مدیر مسدود شده است.")
                    return@launch
                }
            }
            settingsRepository.saveAuthData(response.token, response.userId)
            _toastMessage.emit("ورود موفقیت‌آمیز بود")
            networkRepository.refresh()
        } else {
            _toastMessage.emit("نام کاربری یا رمز عبور اشتباه است.")
        }
    }

    fun register(request: AuthRequest) = viewModelScope.launch {
        val response = networkRepository.register(request)
        if (response != null && response.token.isNotBlank()) {
            settingsRepository.saveAuthData(response.token, response.userId)
            _toastMessage.emit("ثبت نام و ورود موفقیت‌آمیز بود")
            networkRepository.refresh()
        } else {
            _toastMessage.emit("خطا در ثبت نام.")
        }
    }

    fun logout() = viewModelScope.launch {
        val deviceId = getDeviceHardwareId(context)
        val deviceName = getDeviceModelName()
        val isMaster = settingsRepository.isMasterDeviceFlow.first()
        withTimeoutOrNull(3.seconds) {
            networkRepository.updateDeviceFcmToken(
                deviceId = deviceId,
                fcmToken = "",
                deviceName = deviceName,
                isMaster = isMaster,
            )
        }
        PaymentSyncWorker.cancel(context)
        networkRepository.clearSessionData()
        settingsRepository.saveAuthData(null, null)
        _toastMessage.emit("از حساب کاربری خارج شدید.")
    }
}
