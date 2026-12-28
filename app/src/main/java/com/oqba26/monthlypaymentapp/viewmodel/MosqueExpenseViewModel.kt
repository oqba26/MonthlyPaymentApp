package com.oqba26.monthlypaymentapp.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oqba26.monthlypaymentapp.core.manager.ExportManager
import com.oqba26.monthlypaymentapp.data.model.ExpenseOcrResponse
import com.oqba26.monthlypaymentapp.data.model.ExpenseReceiptAttachment
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.ExpenseType
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.provider.BankProviderStatus
import com.oqba26.monthlypaymentapp.data.provider.DailyReconciliationCalculator
import com.oqba26.monthlypaymentapp.data.provider.ExpenseReconciliationCalculator
import com.oqba26.monthlypaymentapp.data.provider.ExpenseReconciliationState
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabExcludedSummaryResult
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabIncomeRecord
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabLatestBalance
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabLatestBalanceResult
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabPersonalSummaryResult
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabReadResult
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabReader
import com.oqba26.monthlypaymentapp.data.repository.LocalPersonRepository
import com.oqba26.monthlypaymentapp.data.repository.MosqueSharedAccountConfig
import com.oqba26.monthlypaymentapp.data.repository.NetworkRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import com.oqba26.monthlypaymentapp.utils.ReceiptImageHelper
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getDayBoundsMillis
import com.oqba26.monthlypaymentapp.utils.matchesPersianSearch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

enum class ExpensePeriodFilter {
    MONTH,
    ALL
}

data class MosqueExpensesUiState(
    val periodFilter: ExpensePeriodFilter = ExpensePeriodFilter.MONTH,
    val selectedYear: Int = getCurrentShamsiYear(),
    val selectedMonth: Int = getCurrentShamsiMonth(),
    val searchQuery: String = "",
    val mosqueExpenses: List<ExpenseRecord> = emptyList(),
    val personalExpenses: List<ExpenseRecord> = emptyList(),
    val allFilteredExpenses: List<ExpenseRecord> = emptyList(),
    val mosqueExpenseTotal: Double = 0.0,
    val personalExpenseTotal: Double = 0.0,
    val mosqueIncomeTotal: Double = 0.0,
    val mosqueNetBalance: Double = 0.0,
    val combinedExpenseTotal: Double = 0.0,
)

data class SharedPostBankLiveState(
    val latestBalance: PayamHesabLatestBalance? = null,
    val balanceStatus: BankProviderStatus = BankProviderStatus.IDLE,
    val balanceError: String? = null,
    val excludedNetToman: Double = 0.0,
    val excludedCount: Int = 0,
    val personalNetFromBankToman: Double = 0.0,
    val personalFromBankCount: Int = 0,
    val config: MosqueSharedAccountConfig = MosqueSharedAccountConfig(),
    val personalCardExpensesAfterStart: Double = 0.0,
    val todayMosquePosTotal: Double = 0.0,
    val todaySalaryPosTotal: Double = 0.0,
) {
    val personalShareRemaining: Double
        get() = config.personalShareInitial + personalNetFromBankToman - personalCardExpensesAfterStart

    val todayCombinedPosTotal: Double
        get() = todayMosquePosTotal + todaySalaryPosTotal

    val mosqueRealBankBalance: Double?
        get() = latestBalance?.let {
            it.balanceToman - personalShareRemaining - excludedNetToman - config.salaryHeldInBank
        }
}

@HiltViewModel
class MosqueExpenseViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val localRepo: LocalPersonRepository,
    private val networkRepo: NetworkRepository,
    private val settingsRepo: SettingsRepository,
    private val exportManager: ExportManager,
    private val payamHesabReader: PayamHesabReader,
) : ViewModel() {

    /**
     * فقط صاحب دستگاه ارشد اجازه مشاهده مغایرت‌گیری برداشت کارت با پیام‌حساب را دارد.
     * اپراتورها و دستگاه‌های غیراصیل هیچ دسترسی به این بخش ندارند.
     */
    val isMasterDevice: StateFlow<Boolean> = settingsRepo.isMasterDeviceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * فقط صاحب دستگاه ارشد یا کاربر در حالت ادمین اجازه دسترسی به خرج‌کردها را دارد؛
     * اپراتورها این تب و گزینه‌های آن را نمی‌بینند.
     */
    val isOwnerAdmin: StateFlow<Boolean> = combine(
        settingsRepo.isMasterDeviceFlow,
        settingsRepo.isOperatorModeFlow,
    ) { isMaster, isOperator ->
        isMaster || !isOperator
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _periodFilter = MutableStateFlow(ExpensePeriodFilter.MONTH)
    private val _selectedYear = MutableStateFlow(getCurrentShamsiYear())
    private val _selectedMonth = MutableStateFlow(getCurrentShamsiMonth())
    private val _searchQuery = MutableStateFlow("")

    private val _bankWithdrawals = MutableStateFlow<List<PayamHesabIncomeRecord>>(emptyList())
    private val _bankStatus = MutableStateFlow(BankProviderStatus.IDLE)
    private val _bankError = MutableStateFlow<String?>(null)
    private val _bankLastSyncedAt = MutableStateFlow<Long?>(null)

    private val _latestPostBankBalance = MutableStateFlow<PayamHesabLatestBalance?>(null)
    private val _latestBalanceStatus = MutableStateFlow(BankProviderStatus.IDLE)
    private val _latestBalanceError = MutableStateFlow<String?>(null)
    private val _excludedNetToman = MutableStateFlow(0.0)
    private val _excludedCount = MutableStateFlow(0)
    private val _personalNetFromBankToman = MutableStateFlow(0.0)
    private val _personalFromBankCount = MutableStateFlow(0)

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage = _toastMessage.asSharedFlow()

    val uiState: StateFlow<MosqueExpensesUiState> = combine(
        localRepo.getAllExpensesFlow(),
        localRepo.getAllPaymentsFlow(),
        combine(_periodFilter, _selectedYear, _selectedMonth) { f, y, m -> Triple(f, y, m) },
        _searchQuery,
    ) { expenses, payments, filterTriple, query ->
        val (periodFilter, year, month) = filterTriple

        val periodExpenses = when (periodFilter) {
            ExpensePeriodFilter.ALL -> expenses
            ExpensePeriodFilter.MONTH -> expenses.filter {
                it.shamsiYear == year && it.shamsiMonth == month
            }
        }
        val mosqueIncomeTotal = payments
            .filter { it.category == "mosque" }
            .filter {
                periodFilter == ExpensePeriodFilter.ALL ||
                    (it.shamsiYear == year && it.shamsiMonth == month)
            }
            .sumOf { it.amount }

        val mosqueAll = periodExpenses.filter { it.expenseType != ExpenseType.PERSONAL }
        val personalAll = periodExpenses.filter { it.expenseType == ExpenseType.PERSONAL }

        val mosqueExpenseTotal = mosqueAll.sumOf { it.amount }
        val personalExpenseTotal = personalAll.sumOf { it.amount }

        fun matchesQuery(e: ExpenseRecord): Boolean {
            if (query.isBlank()) return true
            return matchesPersianSearch(e.title, query) ||
                matchesPersianSearch(e.description.orEmpty(), query) ||
                matchesPersianSearch(e.receiptCounterparty.orEmpty(), query) ||
                matchesPersianSearch(e.receiptBankName.orEmpty(), query) ||
                e.receiptRrn.orEmpty().contains(query.trim()) ||
                e.receiptTrace.orEmpty().contains(query.trim()) ||
                e.receiptCard.orEmpty().contains(query.trim())
        }

        MosqueExpensesUiState(
            periodFilter = periodFilter,
            selectedYear = year,
            selectedMonth = month,
            searchQuery = query,
            mosqueExpenses = mosqueAll.filter(::matchesQuery).sortedByDescending { it.timestamp },
            personalExpenses = personalAll.filter(::matchesQuery).sortedByDescending { it.timestamp },
            allFilteredExpenses = periodExpenses.sortedByDescending { it.timestamp },
            mosqueExpenseTotal = mosqueExpenseTotal,
            personalExpenseTotal = personalExpenseTotal,
            mosqueIncomeTotal = mosqueIncomeTotal,
            mosqueNetBalance = mosqueIncomeTotal - mosqueExpenseTotal,
            combinedExpenseTotal = mosqueExpenseTotal + personalExpenseTotal,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MosqueExpensesUiState())

    val reconciliationState: StateFlow<ExpenseReconciliationState> = combine(
        localRepo.getAllExpensesFlow(),
        _bankWithdrawals,
        _bankStatus,
        combine(_bankError, _bankLastSyncedAt, isMasterDevice) { err, ts, isMaster -> Triple(err, ts, isMaster) },
    ) { expenses, withdrawals, status, meta ->
        val (err, ts, isMaster) = meta
        if (!isMaster) {
            ExpenseReconciliationState()
        } else {
            ExpenseReconciliationCalculator.calculate(
                expenses = expenses,
                bankWithdrawals = withdrawals,
                providerStatus = status,
                providerError = err,
                lastSyncedAt = ts,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExpenseReconciliationState())

    val sharedPostBankLiveState: StateFlow<SharedPostBankLiveState> = combine(
        isMasterDevice,
        combine(_latestPostBankBalance, _latestBalanceStatus, _latestBalanceError) { b, s, e -> Triple(b, s, e) },
        combine(
            combine(_excludedNetToman, _excludedCount) { net, cnt -> net to cnt },
            combine(_personalNetFromBankToman, _personalFromBankCount) { net, cnt -> net to cnt },
            settingsRepo.mosqueSharedAccountConfigFlow
        ) { exPair, perPair, cfg -> Triple(exPair, perPair, cfg) },
        localRepo.getAllExpensesFlow(),
        localRepo.getAllPaymentsFlow(),
    ) { isMaster, balTriple, cfgTriple, expenses, payments ->
        if (!isMaster) return@combine SharedPostBankLiveState()

        val (balance, status, error) = balTriple
        val (exPair, perPair, config) = cfgTriple
        val (excludedNet, excludedCnt) = exPair
        val (personalBankNet, personalBankCnt) = perPair

        val startAt = config.personalShareStartAt
        val personalCardAfterStart = if (startAt > 0L) {
            expenses.filter { e ->
                if (e.expenseType != ExpenseType.PERSONAL) return@filter false
                val method = PaymentMethod.fromCode(e.paymentMethod)
                if (method != PaymentMethod.POS && method != PaymentMethod.CARD_POSTBANK) return@filter false
                val raw = if ((e.createdAt ?: 0L) > 0L) e.createdAt!! else e.timestamp
                val ms = if (raw in 1L..99_999_999_999L) raw * 1000L else raw
                ms >= startAt
            }.sumOf { it.amount }
        } else 0.0

        val (todayStart, todayEnd) = getDayBoundsMillis()
        var mosquePos = 0.0
        var salaryPos = 0.0
        for (p in payments) {
            val method = PaymentMethod.fromCode(p.paymentMethod)
            if (method != PaymentMethod.POS) continue
            val t = DailyReconciliationCalculator.effectivePaymentTimeMillis(p)
            if (t !in todayStart until todayEnd) continue
            when (p.category) {
                "mosque" -> mosquePos += p.amount
                "salary" -> salaryPos += p.amount
            }
        }

        SharedPostBankLiveState(
            latestBalance = balance,
            balanceStatus = status,
            balanceError = error,
            excludedNetToman = excludedNet,
            excludedCount = excludedCnt,
            personalNetFromBankToman = personalBankNet,
            personalFromBankCount = personalBankCnt,
            config = config,
            personalCardExpensesAfterStart = personalCardAfterStart,
            todayMosquePosTotal = mosquePos,
            todaySalaryPosTotal = salaryPos,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SharedPostBankLiveState())

    init {
        viewModelScope.launch {
            isMasterDevice.collect { isMaster ->
                if (!isMaster) {
                    _bankWithdrawals.value = emptyList()
                    _bankStatus.value = BankProviderStatus.IDLE
                    _bankError.value = null
                    _bankLastSyncedAt.value = null
                    _latestPostBankBalance.value = null
                    _latestBalanceStatus.value = BankProviderStatus.IDLE
                    _latestBalanceError.value = null
                    _excludedNetToman.value = 0.0
                    _excludedCount.value = 0
                    _personalNetFromBankToman.value = 0.0
                    _personalFromBankCount.value = 0
                }
            }
        }
    }

    fun setPeriodFilter(filter: ExpensePeriodFilter) {
        _periodFilter.value = filter
    }

    fun shiftMonth(delta: Int) {
        var y = _selectedYear.value
        var m = _selectedMonth.value + delta
        while (m < 1) {
            m += 12
            y -= 1
        }
        while (m > 12) {
            m -= 12
            y += 1
        }
        _selectedYear.value = y
        _selectedMonth.value = m
        _periodFilter.value = ExpensePeriodFilter.MONTH
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    /**
     * بررسی فقط‌خواندنی برداشت‌های امروز از پیام‌حساب برای نمایش مغایرت.
     * هیچ رکوردی به‌صورت خودکار ثبت/ویرایش/حذف نمی‌شود و فقط روی دستگاه مدیر ارشد اجرا می‌شود.
     */
    fun refreshBankWithdrawals() {
        if (!isMasterDevice.value) return
        viewModelScope.launch {
            if (!isMasterDevice.value) return@launch
            _bankStatus.value = BankProviderStatus.LOADING
            _bankError.value = null
            val (todayStart, todayEnd) = getDayBoundsMillis()
            when (val res = payamHesabReader.readExpenses(todayStart, todayEnd)) {
                is PayamHesabReadResult.Success -> {
                    _bankWithdrawals.value = res.records
                    _bankStatus.value = BankProviderStatus.AVAILABLE
                    _bankLastSyncedAt.value = System.currentTimeMillis()
                }
                is PayamHesabReadResult.NotInstalled -> {
                    _bankWithdrawals.value = emptyList()
                    _bankStatus.value = BankProviderStatus.NOT_INSTALLED
                }
                is PayamHesabReadResult.PermissionDenied -> {
                    _bankWithdrawals.value = emptyList()
                    _bankStatus.value = BankProviderStatus.PERMISSION_DENIED
                }
                is PayamHesabReadResult.Error -> {
                    _bankWithdrawals.value = emptyList()
                    _bankStatus.value = BankProviderStatus.ERROR
                    _bankError.value = res.message
                }
            }

            // خواندن آخرین موجودی فقط پست‌بانک (کاملاً جدا از بانک ملت)
            _latestBalanceStatus.value = BankProviderStatus.LOADING
            _latestBalanceError.value = null
            when (val balRes = payamHesabReader.readLatestPostBankBalance()) {
                is PayamHesabLatestBalanceResult.Available -> {
                    _latestPostBankBalance.value = balRes.balance
                    _latestBalanceStatus.value = BankProviderStatus.AVAILABLE
                }
                is PayamHesabLatestBalanceResult.NotFound -> {
                    _latestPostBankBalance.value = null
                    _latestBalanceStatus.value = BankProviderStatus.ERROR
                    _latestBalanceError.value = "پیامک مانده حساب پست‌بانک در پیام‌حساب پیدا نشد."
                }
                is PayamHesabLatestBalanceResult.NotInstalled -> {
                    _latestPostBankBalance.value = null
                    _latestBalanceStatus.value = BankProviderStatus.NOT_INSTALLED
                }
                is PayamHesabLatestBalanceResult.PermissionDenied -> {
                    _latestPostBankBalance.value = null
                    _latestBalanceStatus.value = BankProviderStatus.PERMISSION_DENIED
                }
                is PayamHesabLatestBalanceResult.Error -> {
                    _latestPostBankBalance.value = null
                    _latestBalanceStatus.value = BankProviderStatus.ERROR
                    _latestBalanceError.value = balRes.message
                }
            }

            // خواندن خالص تراکنش‌های امانی / مساجد دیگر (علامت‌خورده در پیام‌حساب)
            when (val exRes = payamHesabReader.readPostBankExcludedSummary()) {
                is PayamHesabExcludedSummaryResult.Available -> {
                    _excludedNetToman.value = exRes.summary.netToman
                    _excludedCount.value = exRes.summary.count
                }
                else -> {
                    _excludedNetToman.value = 0.0
                    _excludedCount.value = 0
                }
            }

            // خواندن خالص تراکنش‌های شخصی (علامت‌خورده در پیام‌حساب)
            when (val perRes = payamHesabReader.readPostBankPersonalSummary()) {
                is PayamHesabPersonalSummaryResult.Available -> {
                    _personalNetFromBankToman.value = perRes.summary.netToman
                    _personalFromBankCount.value = perRes.summary.count
                }
                else -> {
                    _personalNetFromBankToman.value = 0.0
                    _personalFromBankCount.value = 0
                }
            }
        }
    }

    fun saveSharedAccountConfig(
        personalShareInitial: Double,
        salaryHeldInBank: Double,
        resetStartToNow: Boolean,
    ) {
        if (!isMasterDevice.value) return
        viewModelScope.launch {
            val current = settingsRepo.getMosqueSharedAccountConfig()
            val now = System.currentTimeMillis()
            val newStartAt = if (resetStartToNow || current.personalShareStartAt <= 0L) now else current.personalShareStartAt
            val config = MosqueSharedAccountConfig(
                personalShareInitial = personalShareInitial,
                personalShareStartAt = newStartAt,
                salaryHeldInBank = salaryHeldInBank.coerceAtLeast(0.0),
                updatedAt = now,
            )
            settingsRepo.saveMosqueSharedAccountConfig(config)
            val synced = networkRepo.saveMosqueSharedAccountConfig(config)
            settingsRepo.setMosqueSharedAccountPendingSync(!synced)
            _toastMessage.emit(
                if (synced) "تنظیمات سهم حساب مشترک ذخیره و همگام‌سازی شد."
                else "تنظیمات روی گوشی ذخیره شد (در اتصال بعدی همگام می‌شود)."
            )
        }
    }

    suspend fun scanExpenseReceipt(imageFile: File): Result<ExpenseOcrResponse> {
        return networkRepo.scanExpenseReceipt(imageFile)
    }

    suspend fun ensureLocalReceiptImage(expense: ExpenseRecord): File? {
        val local = expense.localReceiptImagePath?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (local != null && local.exists() && local.length() > 0L) return local

        val cached = ReceiptImageHelper.getCachedReceiptFile(appContext, "exp_${expense.id}")
        if (cached.exists() && cached.length() > 0L) return cached

        val serverFile = expense.receiptImage?.takeIf { it.isNotBlank() } ?: return null
        val downloaded = networkRepo.downloadExpenseReceiptImage(expense.id, serverFile, cached)
        return downloaded.getOrNull()
    }

    fun addExpense(
        title: String,
        amount: Double,
        expenseType: String,
        paymentMethod: String,
        shamsiYear: Int,
        shamsiMonth: Int,
        description: String,
        receiptAttachment: ExpenseReceiptAttachment?,
    ) {
        viewModelScope.launch {
            val cleanTitle = title.trim().ifBlank { "خرج‌کرد" }
            if (amount <= 0.0) {
                _toastMessage.emit("مبلغ باید بیشتر از صفر باشد.")
                return@launch
            }
            val now = System.currentTimeMillis()
            val expenseId = UUID.randomUUID().toString()
            val receiptFields = receiptAttachment?.applyTo()
            val permanentPath = receiptFields?.localImagePath?.let { tempPath ->
                ReceiptImageHelper.copyToPermanentReceiptFile(appContext, tempPath, "exp_$expenseId").also {
                    ReceiptImageHelper.deleteTempScanSafely(tempPath)
                }
            }

            val record = ExpenseRecord(
                id = expenseId,
                title = cleanTitle,
                amount = amount,
                expenseType = if (expenseType == ExpenseType.PERSONAL) ExpenseType.PERSONAL else ExpenseType.MOSQUE,
                paymentMethod = paymentMethod,
                description = description.trim(),
                shamsiYear = shamsiYear,
                shamsiMonth = shamsiMonth,
                timestamp = now,
                createdAt = now,
                receiptKind = receiptFields?.receiptKind,
                receiptRrn = receiptFields?.receiptRrn,
                receiptTrace = receiptFields?.receiptTrace,
                receiptDateTime = receiptFields?.receiptDateTime,
                receiptCard = receiptFields?.receiptCard,
                receiptAmountRial = receiptFields?.receiptAmountRial,
                receiptTerminalId = receiptFields?.receiptTerminalId,
                receiptBankName = receiptFields?.receiptBankName,
                receiptCounterparty = receiptFields?.receiptCounterparty,
                receiptVerified = receiptFields?.receiptVerified ?: false,
                localReceiptImagePath = permanentPath,
                needsSync = true,
            )
            localRepo.insertExpenseLocally(record)
            _toastMessage.emit("${ExpenseType.title(record.expenseType)} ثبت شد.")
        }
    }

    fun updateExpense(
        existing: ExpenseRecord,
        title: String,
        amount: Double,
        expenseType: String,
        paymentMethod: String,
        shamsiYear: Int,
        shamsiMonth: Int,
        description: String,
        receiptAttachment: ExpenseReceiptAttachment?,
    ) {
        viewModelScope.launch {
            val cleanTitle = title.trim().ifBlank { existing.title.ifBlank { "خرج‌کرد" } }
            if (amount <= 0.0) {
                _toastMessage.emit("مبلغ باید بیشتر از صفر باشد.")
                return@launch
            }
            val receiptFields = receiptAttachment?.applyTo(existing)
            val newTemp = receiptAttachment?.localImagePath
            val permanentPath = if (!newTemp.isNullOrBlank() && newTemp != existing.localReceiptImagePath) {
                ReceiptImageHelper.copyToPermanentReceiptFile(appContext, newTemp, "exp_${existing.id}").also {
                    ReceiptImageHelper.deleteTempScanSafely(newTemp)
                }
            } else {
                existing.localReceiptImagePath
            }
            val hasNewImage = permanentPath != existing.localReceiptImagePath

            val updated = existing.copy(
                title = cleanTitle,
                amount = amount,
                expenseType = if (expenseType == ExpenseType.PERSONAL) ExpenseType.PERSONAL else ExpenseType.MOSQUE,
                paymentMethod = paymentMethod,
                description = description.trim(),
                shamsiYear = shamsiYear,
                shamsiMonth = shamsiMonth,
                receiptKind = receiptFields?.receiptKind ?: existing.receiptKind,
                receiptRrn = receiptFields?.receiptRrn ?: existing.receiptRrn,
                receiptTrace = receiptFields?.receiptTrace ?: existing.receiptTrace,
                receiptDateTime = receiptFields?.receiptDateTime ?: existing.receiptDateTime,
                receiptCard = receiptFields?.receiptCard ?: existing.receiptCard,
                receiptAmountRial = receiptFields?.receiptAmountRial ?: existing.receiptAmountRial,
                receiptTerminalId = receiptFields?.receiptTerminalId ?: existing.receiptTerminalId,
                receiptBankName = receiptFields?.receiptBankName ?: existing.receiptBankName,
                receiptCounterparty = receiptFields?.receiptCounterparty ?: existing.receiptCounterparty,
                receiptVerified = receiptFields?.receiptVerified ?: existing.receiptVerified,
                receiptImage = if (hasNewImage) null else existing.receiptImage,
                localReceiptImagePath = permanentPath,
                needsSync = true,
            )
            localRepo.updateExpenseLocally(updated)
            _toastMessage.emit("خرج‌کرد ویرایش شد.")
        }
    }

    fun deleteExpense(expenseId: String) {
        viewModelScope.launch {
            localRepo.deleteExpenseLocally(expenseId)
            _toastMessage.emit("خرج‌کرد حذف شد.")
        }
    }

    fun exportCsv(scope: String) {
        viewModelScope.launch {
            val state = uiState.value
            val list = when (scope) {
                ExpenseType.MOSQUE -> state.mosqueExpenses
                ExpenseType.PERSONAL -> state.personalExpenses
                else -> state.allFilteredExpenses
            }
            if (list.isEmpty()) {
                _toastMessage.emit("خرج‌کردی برای خروجی گرفتن وجود ندارد.")
                return@launch
            }
            val periodTag = if (state.periodFilter == ExpensePeriodFilter.ALL) {
                "all"
            } else {
                "${state.selectedYear}_${state.selectedMonth}"
            }
            val ok = exportManager.exportExpensesCsv(list, "${scope}_$periodTag")
            if (!ok) {
                _toastMessage.emit("خطا در ساخت فایل خروجی CSV.")
            }
        }
    }
}
