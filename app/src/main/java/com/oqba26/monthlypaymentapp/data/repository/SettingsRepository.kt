package com.oqba26.monthlypaymentapp.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.SecurityHashUtils
import com.oqba26.monthlypaymentapp.utils.decodeCommitmentHistory
import com.oqba26.monthlypaymentapp.utils.decodeCycleOverrides
import com.oqba26.monthlypaymentapp.utils.encodeCommitmentHistory
import com.oqba26.monthlypaymentapp.utils.encodeCycleOverrides
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class MosqueSharedAccountConfig(
    val personalShareInitial: Double = 0.0,
    val personalShareStartAt: Long = 0L,
    val salaryHeldInBank: Double = 0.0,
    val updatedAt: Long = 0L,
) {
    val isConfigured: Boolean get() = personalShareStartAt > 0L
}

class SettingsRepository(context: Context) {

    private val dataStore = context.dataStore

    companion object {
        val DEFAULT_PAYMENT_AMOUNT = doublePreferencesKey("default_payment_amount")
        val SELECTED_FONT_NAME = stringPreferencesKey("selected_font_name")
        val AUTH_TOKEN_KEY = stringPreferencesKey("auth_token")
        val USER_ID_KEY = stringPreferencesKey("user_id")
        val REMINDER_DAY = stringPreferencesKey("reminder_day")
        val CARD_NUMBERS = stringPreferencesKey("card_numbers")
        val IGNORED_CONTACT_SUGGESTIONS = stringPreferencesKey("ignored_contact_suggestions")
        val IS_OPERATOR_MODE = booleanPreferencesKey("is_operator_mode")
        val ADMIN_PIN = stringPreferencesKey("admin_pin")
        val ADMIN_PIN_HASH = stringPreferencesKey("admin_pin_hash")
        val MASTER_KEY = stringPreferencesKey("master_key")
        val MASTER_KEY_HASH = stringPreferencesKey("master_key_hash")
        val IS_MASTER_DEVICE = booleanPreferencesKey("is_master_device")
        val MASTER_DEVICE_ID = stringPreferencesKey("master_device_id")
        val ALLOW_OPERATOR_BACKUP = booleanPreferencesKey("allow_operator_backup")
        val ALLOW_OPERATOR_LOGOUT = booleanPreferencesKey("allow_operator_logout")
        val REALTIME_NOTIFICATIONS_ENABLED = booleanPreferencesKey("realtime_notifications_enabled")
        val SALARY_CYCLE_OVERRIDES = stringPreferencesKey("salary_cycle_overrides")
        val PENDING_DEFAULT_PAYMENT_AMOUNT_SYNC = booleanPreferencesKey("pending_default_payment_amount_sync")
        val DEFAULT_COMMITMENT_HISTORY = stringPreferencesKey("default_commitment_history")
        val PENDING_COMMITMENT_HISTORY_SYNC = booleanPreferencesKey("pending_commitment_history_sync")
        val PENDING_CARD_NUMBERS_SYNC = booleanPreferencesKey("pending_card_numbers_sync")

        /** آخرین versionCodeی که با آن اجرا شده — مبنای تشخیص ارتقای نسخه برای گرفتن snapshot. */
        val LAST_RUN_VERSION_CODE = intPreferencesKey("last_run_version_code")

        val AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val AUTO_BACKUP_FOLDER_LABEL = stringPreferencesKey("auto_backup_folder_label")

        val MOSQUE_PERSONAL_SHARE_INITIAL = doublePreferencesKey("mosque_personal_share_initial")
        val MOSQUE_PERSONAL_SHARE_START_AT = longPreferencesKey("mosque_personal_share_start_at")
        val MOSQUE_SALARY_HELD_IN_BANK = doublePreferencesKey("mosque_salary_held_in_bank")
        val MOSQUE_SHARED_ACCOUNT_UPDATED_AT = longPreferencesKey("mosque_shared_account_updated_at")
        val PENDING_MOSQUE_SHARED_ACCOUNT_SYNC = booleanPreferencesKey("pending_mosque_shared_account_sync")

        const val FALLBACK_AMOUNT = 200000.0
        const val DEFAULT_FONT = "Estedad"
        const val DEFAULT_ADMIN_PIN = "1234"
        const val DEFAULT_MASTER_KEY = "Admin@2026"
    }

    suspend fun getLastRunVersionCode(): Int? = dataStore.data.first()[LAST_RUN_VERSION_CODE]

    suspend fun saveLastRunVersionCode(versionCode: Int) {
        dataStore.edit { it[LAST_RUN_VERSION_CODE] = versionCode }
    }

    val reminderDayFlow: Flow<Int?> = dataStore.data.map {
        it[REMINDER_DAY]?.toIntOrNull()
    }

    val cardNumbersFlow: Flow<List<String>> = dataStore.data.map {
        val raw = it[CARD_NUMBERS] ?: ""
        if (raw.isBlank()) emptyList() else raw.split("|")
    }

    suspend fun saveCardNumbers(cards: List<String>) {
        dataStore.edit { it[CARD_NUMBERS] = cards.joinToString("|") }
    }

    suspend fun getCardNumbers(): List<String> {
        val raw = dataStore.data.first()[CARD_NUMBERS] ?: ""
        return if (raw.isBlank()) emptyList() else raw.split("|").filter { it.isNotBlank() }
    }

    suspend fun isCardNumbersPendingSync(): Boolean =
        dataStore.data.first()[PENDING_CARD_NUMBERS_SYNC] ?: false

    suspend fun setCardNumbersPendingSync(pending: Boolean) {
        dataStore.edit { it[PENDING_CARD_NUMBERS_SYNC] = pending }
    }

    suspend fun saveReminderDay(day: Int?) {
        dataStore.edit { preferences ->
            if (day != null) {
                preferences[REMINDER_DAY] = day.toString()
            } else {
                preferences.remove(REMINDER_DAY)
            }
        }
    }

    val defaultPaymentAmountFlow: Flow<Double> = dataStore.data.map {
        it[DEFAULT_PAYMENT_AMOUNT] ?: FALLBACK_AMOUNT
    }

    val selectedFontFlow: Flow<String> = dataStore.data.map {
        it[SELECTED_FONT_NAME] ?: DEFAULT_FONT
    }

    suspend fun saveDefaultPaymentAmount(amount: Double) {
        dataStore.edit { it[DEFAULT_PAYMENT_AMOUNT] = amount }
    }

    suspend fun getSavedDefaultPaymentAmount(): Double? =
        dataStore.data.first()[DEFAULT_PAYMENT_AMOUNT]

    suspend fun isDefaultPaymentAmountPendingSync(): Boolean =
        dataStore.data.first()[PENDING_DEFAULT_PAYMENT_AMOUNT_SYNC] ?: false

    suspend fun setDefaultPaymentAmountPendingSync(pending: Boolean) {
        dataStore.edit { it[PENDING_DEFAULT_PAYMENT_AMOUNT_SYNC] = pending }
    }

    val defaultCommitmentHistoryFlow: Flow<Map<Int, Double>> = dataStore.data.map {
        decodeCommitmentHistory(it[DEFAULT_COMMITMENT_HISTORY] ?: "")
    }

    suspend fun getDefaultCommitmentHistory(): Map<Int, Double> =
        decodeCommitmentHistory(dataStore.data.first()[DEFAULT_COMMITMENT_HISTORY] ?: "")

    suspend fun saveDefaultCommitmentHistory(history: Map<Int, Double>) {
        dataStore.edit { it[DEFAULT_COMMITMENT_HISTORY] = encodeCommitmentHistory(history) }
    }

    suspend fun isCommitmentHistoryPendingSync(): Boolean =
        dataStore.data.first()[PENDING_COMMITMENT_HISTORY_SYNC] ?: false

    suspend fun setCommitmentHistoryPendingSync(pending: Boolean) {
        dataStore.edit { it[PENDING_COMMITMENT_HISTORY_SYNC] = pending }
    }

    suspend fun saveSelectedFont(fontName: String) {
        dataStore.edit { it[SELECTED_FONT_NAME] = fontName }
    }

    val authTokenFlow: Flow<String?> = dataStore.data.map {
        it[AUTH_TOKEN_KEY]
    }

    @Suppress("unused")
    val userIdFlow: Flow<String?> = dataStore.data.map {
        it[USER_ID_KEY]
    }

    suspend fun saveAuthData(token: String?, userId: String?) {
        dataStore.edit { preferences ->
            if (token != null) {
                preferences[AUTH_TOKEN_KEY] = token
            } else {
                preferences.remove(AUTH_TOKEN_KEY)
            }
            if (userId != null) {
                preferences[USER_ID_KEY] = userId
            } else {
                preferences.remove(USER_ID_KEY)
            }
        }
    }

    val ignoredContactSuggestionsFlow: Flow<Set<String>> = dataStore.data.map {
        val raw = it[IGNORED_CONTACT_SUGGESTIONS] ?: ""
        if (raw.isBlank()) emptySet() else raw.split(",").toSet()
    }

    suspend fun ignoreContactSuggestion(personId: String) {
        dataStore.edit { preferences ->
            val current = preferences[IGNORED_CONTACT_SUGGESTIONS] ?: ""
            val set = if (current.isBlank()) mutableSetOf() else current.split(",").toMutableSet()
            set.add(personId)
            preferences[IGNORED_CONTACT_SUGGESTIONS] = set.joinToString(",")
        }
    }

    val isOperatorModeFlow: Flow<Boolean> = dataStore.data.map {
        it[IS_OPERATOR_MODE] ?: false
    }

    val isDefaultMasterKeyActiveFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        val hash = prefs[MASTER_KEY_HASH]
        val legacyPlain = prefs[MASTER_KEY]
        when {
            hash != null -> SecurityHashUtils.verifySecret(DEFAULT_MASTER_KEY, hash)
            legacyPlain != null -> legacyPlain == DEFAULT_MASTER_KEY
            else -> true
        }
    }

    suspend fun setOperatorMode(isOperator: Boolean) {
        dataStore.edit { it[IS_OPERATOR_MODE] = isOperator }
    }

    suspend fun verifyAdminPin(enteredPin: String): Boolean {
        val prefs = dataStore.data.first()
        val storedHash = prefs[ADMIN_PIN_HASH]
        if (storedHash != null) {
            return SecurityHashUtils.verifySecret(enteredPin, storedHash)
        }
        val legacyPin = prefs[ADMIN_PIN]
        if (legacyPin != null) {
            val matches = enteredPin == legacyPin
            // مهاجرت خودکار رمز متنی قدیمی به هش نمک‌دار
            dataStore.edit {
                it[ADMIN_PIN_HASH] = SecurityHashUtils.hashSecret(legacyPin)
                it.remove(ADMIN_PIN)
            }
            return matches
        }
        return enteredPin == DEFAULT_ADMIN_PIN
    }

    suspend fun setAdminPin(pin: String) {
        val hash = SecurityHashUtils.hashSecret(pin)
        dataStore.edit {
            it[ADMIN_PIN_HASH] = hash
            it.remove(ADMIN_PIN)
        }
    }

    val isMasterDeviceFlow: Flow<Boolean> = dataStore.data.map {
        it[IS_MASTER_DEVICE] ?: false
    }

    val masterKeyHashFlow: Flow<String?> = dataStore.data.map {
        it[MASTER_KEY_HASH]
    }

    suspend fun saveMasterKeyHash(hash: String) {
        dataStore.edit {
            it[MASTER_KEY_HASH] = hash
            it.remove(MASTER_KEY)
        }
    }

    /**
     * اگر قبلاً رمز ارشد به‌صورت متنی در نسخه‌های قدیمی ذخیره شده باشد، آن را به هش تبدیل و پاک می‌کند.
     */
    suspend fun getOrMigrateMasterKeyHash(): String? {
        val prefs = dataStore.data.first()
        val existingHash = prefs[MASTER_KEY_HASH]
        if (existingHash != null && SecurityHashUtils.isHashed(existingHash)) {
            return existingHash
        }
        val legacyPlain = prefs[MASTER_KEY] ?: return null
        val migrated = SecurityHashUtils.hashSecret(legacyPlain)
        dataStore.edit {
            it[MASTER_KEY_HASH] = migrated
            it.remove(MASTER_KEY)
        }
        return migrated
    }

    val allowOperatorBackupFlow: Flow<Boolean> = dataStore.data.map {
        it[ALLOW_OPERATOR_BACKUP] ?: false
    }

    val allowOperatorLogoutFlow: Flow<Boolean> = dataStore.data.map {
        it[ALLOW_OPERATOR_LOGOUT] ?: false
    }

    suspend fun setMasterDevice(isMaster: Boolean, deviceId: String? = null) {
        dataStore.edit {
            it[IS_MASTER_DEVICE] = isMaster
            if (deviceId != null) {
                it[MASTER_DEVICE_ID] = deviceId
            } else if (!isMaster) {
                it.remove(MASTER_DEVICE_ID)
            }
        }
    }

    suspend fun setAllowOperatorBackup(allow: Boolean) {
        dataStore.edit { it[ALLOW_OPERATOR_BACKUP] = allow }
    }

    suspend fun setAllowOperatorLogout(allow: Boolean) {
        dataStore.edit { it[ALLOW_OPERATOR_LOGOUT] = allow }
    }

    val realtimeNotificationsEnabledFlow: Flow<Boolean> = dataStore.data.map {
        it[REALTIME_NOTIFICATIONS_ENABLED] ?: true
    }

    suspend fun setRealtimeNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[REALTIME_NOTIFICATIONS_ENABLED] = enabled }
    }

    val salaryCycleOverridesFlow: Flow<Map<CollectionCycleKey, Long>> = dataStore.data.map {
        decodeCycleOverrides(it[SALARY_CYCLE_OVERRIDES] ?: "")
    }

    suspend fun saveSalaryCycleOverrides(overrides: Map<CollectionCycleKey, Long>) {
        dataStore.edit { it[SALARY_CYCLE_OVERRIDES] = encodeCycleOverrides(overrides) }
    }

    val autoBackupTreeUriFlow: Flow<String?> = dataStore.data.map {
        it[AUTO_BACKUP_TREE_URI]?.takeIf { s -> s.isNotBlank() }
    }

    val autoBackupFolderLabelFlow: Flow<String?> = dataStore.data.map {
        it[AUTO_BACKUP_FOLDER_LABEL]?.takeIf { s -> s.isNotBlank() }
    }

    suspend fun getAutoBackupTreeUri(): String? =
        dataStore.data.first()[AUTO_BACKUP_TREE_URI]?.takeIf { it.isNotBlank() }

    suspend fun setAutoBackupTreeUri(uriString: String, folderLabel: String) {
        dataStore.edit {
            it[AUTO_BACKUP_TREE_URI] = uriString
            it[AUTO_BACKUP_FOLDER_LABEL] = folderLabel
        }
    }

    suspend fun clearAutoBackupTreeUri() {
        dataStore.edit {
            it.remove(AUTO_BACKUP_TREE_URI)
            it.remove(AUTO_BACKUP_FOLDER_LABEL)
        }
    }

    suspend fun hasValidAutoBackupTreePermission(context: Context): Boolean {
        val uriString = getAutoBackupTreeUri() ?: return false
        return try {
            val target = android.net.Uri.parse(uriString)
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == target && perm.isReadPermission && perm.isWritePermission
            }
        } catch (_: Exception) {
            false
        }
    }

    val mosqueSharedAccountConfigFlow: Flow<MosqueSharedAccountConfig> = dataStore.data.map { prefs ->
        MosqueSharedAccountConfig(
            personalShareInitial = prefs[MOSQUE_PERSONAL_SHARE_INITIAL] ?: 0.0,
            personalShareStartAt = prefs[MOSQUE_PERSONAL_SHARE_START_AT] ?: 0L,
            salaryHeldInBank = prefs[MOSQUE_SALARY_HELD_IN_BANK] ?: 0.0,
            updatedAt = prefs[MOSQUE_SHARED_ACCOUNT_UPDATED_AT] ?: 0L,
        )
    }

    suspend fun getMosqueSharedAccountConfig(): MosqueSharedAccountConfig =
        mosqueSharedAccountConfigFlow.first()

    suspend fun saveMosqueSharedAccountConfig(config: MosqueSharedAccountConfig) {
        dataStore.edit { prefs ->
            prefs[MOSQUE_PERSONAL_SHARE_INITIAL] = config.personalShareInitial
            prefs[MOSQUE_PERSONAL_SHARE_START_AT] = config.personalShareStartAt
            prefs[MOSQUE_SALARY_HELD_IN_BANK] = config.salaryHeldInBank
            prefs[MOSQUE_SHARED_ACCOUNT_UPDATED_AT] = config.updatedAt
        }
    }

    suspend fun isMosqueSharedAccountPendingSync(): Boolean =
        dataStore.data.first()[PENDING_MOSQUE_SHARED_ACCOUNT_SYNC] ?: false

    suspend fun setMosqueSharedAccountPendingSync(pending: Boolean) {
        dataStore.edit { it[PENDING_MOSQUE_SHARED_ACCOUNT_SYNC] = pending }
    }
}
