package com.oqba26.monthlypaymentapp.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oqba26.monthlypaymentapp.core.manager.BackupManager
import com.oqba26.monthlypaymentapp.core.manager.ExportManager
import com.oqba26.monthlypaymentapp.core.notification.PaymentAlertSyncCoordinator
import com.oqba26.monthlypaymentapp.data.model.PaymentCategory
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.data.model.ReceiptAttachment
import com.oqba26.monthlypaymentapp.data.model.ReceiptOcrResponse
import com.oqba26.monthlypaymentapp.data.provider.BankProviderStatus
import com.oqba26.monthlypaymentapp.data.provider.CycleReportCalculator
import com.oqba26.monthlypaymentapp.data.provider.DailyBalanceAndReconciliation
import com.oqba26.monthlypaymentapp.data.provider.DailyReconciliationCalculator
import com.oqba26.monthlypaymentapp.data.provider.ReceiptBatchAttachHelper
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabIncomeRecord
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabPersonalSummaryResult
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabReadResult
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabReader
import com.oqba26.monthlypaymentapp.data.provider.PaymentCommitmentHelper
import com.oqba26.monthlypaymentapp.data.provider.ReceiptCardMatcher
import com.oqba26.monthlypaymentapp.data.remote.VoiceSearchService
import com.oqba26.monthlypaymentapp.data.repository.LocalPersonRepository
import com.oqba26.monthlypaymentapp.data.repository.NetworkRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import com.oqba26.monthlypaymentapp.ui.screens.buildDescriptionWithSurplus
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.OFFICIAL_START_MONTH
import com.oqba26.monthlypaymentapp.utils.OFFICIAL_START_YEAR
import com.oqba26.monthlypaymentapp.utils.ReceiptImageHelper
import com.oqba26.monthlypaymentapp.utils.YearMonthPeriod
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getCurrentCollectionCycle
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiDay
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getDayBoundsMillis
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.getSalaryTargetYearMonth
import com.oqba26.monthlypaymentapp.utils.isCurrentSalaryMonthOpen
import com.oqba26.monthlypaymentapp.utils.isTimestampInCurrentCycle
import com.oqba26.monthlypaymentapp.utils.matchesPersianSearch
import com.oqba26.monthlypaymentapp.utils.normalizeEpochMillis
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PersonViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val networkRepository: NetworkRepository,
    private val localPersonRepository: LocalPersonRepository,
    private val settingsRepository: SettingsRepository,
    private val exportManager: ExportManager,
    private val backupManager: BackupManager,
    private val voiceSearchService: VoiceSearchService,
    private val payamHesabReader: PayamHesabReader,
    private val paymentAlertSyncCoordinator: PaymentAlertSyncCoordinator,
) : ViewModel() {

    /** فقط یک بار در هر اجرا snapshot قبل از ادغام گرفته می‌شود. */
    private var snapshotTakenThisSession = false
    private var initialRealtimeSyncDone = false

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _isProcessingVoice = MutableStateFlow(false)
    val isProcessingVoice: StateFlow<Boolean> = _isProcessingVoice.asStateFlow()

    private val _isRefreshing = MutableStateFlow(value = false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _selectedPersonId = MutableStateFlow<String?>(null)
    private val _selectedYear = MutableStateFlow(getCurrentShamsiYear())
    private val _currentCategory = MutableStateFlow("salary")
    val currentCategory: StateFlow<String> = _currentCategory.asStateFlow()

    private val _dashboardData = MutableStateFlow(DashboardUiModel())
    val dashboardData: StateFlow<DashboardUiModel> = _dashboardData.asStateFlow()

    val defaultPaymentAmountFlow = settingsRepository.defaultPaymentAmountFlow
    val cardNumbersFlow = settingsRepository.cardNumbersFlow
    val salaryCycleOverrides: StateFlow<Map<CollectionCycleKey, Long>> =
        settingsRepository.salaryCycleOverridesFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage = _toastMessage.asSharedFlow()

    private val _infoMessage = MutableSharedFlow<String>()
    val infoMessage = _infoMessage.asSharedFlow()

    private val _uiState = MutableStateFlow(PersonListUiState())
    val uiState: StateFlow<PersonListUiState> = _uiState.asStateFlow()

    private val _financialReportData = MutableStateFlow(FinancialReportData())
    val financialReportData: StateFlow<FinancialReportData> = _financialReportData.asStateFlow()

    private val _showFinancialReportDialog = MutableStateFlow(false)
    val showFinancialReportDialog: StateFlow<Boolean> = _showFinancialReportDialog.asStateFlow()

    private val _financialReportInitialTab = MutableStateFlow(0)
    val financialReportInitialTab: StateFlow<Int> = _financialReportInitialTab.asStateFlow()

    private val _showAddPersonDialog = MutableStateFlow(false)
    val showAddPersonDialog: StateFlow<Boolean> = _showAddPersonDialog.asStateFlow()

    private val _addPersonAsNonCommitted = MutableStateFlow(false)
    val addPersonAsNonCommitted: StateFlow<Boolean> = _addPersonAsNonCommitted.asStateFlow()

    private val _personForPaymentDialog = MutableStateFlow<PersonUiModel?>(null)
    val personForPaymentDialog: StateFlow<PersonUiModel?> = _personForPaymentDialog.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _showDailyReconciliationDialog = MutableStateFlow(false)
    val showDailyReconciliationDialog: StateFlow<Boolean> = _showDailyReconciliationDialog.asStateFlow()

    private val _bankIncomes = MutableStateFlow<List<PayamHesabIncomeRecord>>(emptyList())
    private val _bankProviderStatus = MutableStateFlow(BankProviderStatus.IDLE)
    private val _bankProviderError = MutableStateFlow<String?>(null)
    private val _bankLastSyncedAt = MutableStateFlow<Long?>(null)
    private val _todayPersonalBankIncome = MutableStateFlow(0.0 to 0)

    val dailyReconciliation: StateFlow<DailyBalanceAndReconciliation> = combine(
        localPersonRepository.getAllPersonsFlow(),
        localPersonRepository.getAllPaymentsFlow(),
        _bankIncomes,
        _bankProviderStatus,
        combine(_bankProviderError, _bankLastSyncedAt, _todayPersonalBankIncome) { err, syncedAt, personal ->
            Triple(err, syncedAt, personal)
        }
    ) { persons, payments, bankIncomes, status, meta ->
        DailyReconciliationCalculator.calculate(
            persons = persons,
            payments = payments,
            bankIncomes = bankIncomes,
            providerStatus = status,
            providerError = meta.first,
            lastSyncedAt = meta.second,
            todayPersonalBankIncomeTotal = meta.third.first,
            todayPersonalBankIncomeCount = meta.third.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DailyBalanceAndReconciliation())

    val personDetailState: StateFlow<PersonDetailUiState> = _selectedPersonId
        .flatMapLatest { personId ->
            if (personId == null) {
                flowOf(PersonDetailUiState())
            } else {
                combine(
                    localPersonRepository.getAllPersonsFlow(),
                    localPersonRepository.getAllPaymentsFlow(),
                    _selectedYear,
                    _currentCategory,
                    combine(
                        settingsRepository.defaultPaymentAmountFlow,
                        settingsRepository.salaryCycleOverridesFlow,
                        settingsRepository.defaultCommitmentHistoryFlow
                    ) { defaultAmount, overrides, history -> Triple(defaultAmount, overrides, history) },
                ) { persons, allPayments, year, category, settingsTriple ->
                    val (defaultPaymentAmount, cycleOverrides, commitmentHistory) = settingsTriple
                    val person = persons.find { (id) -> id == personId }
                    val personCategory = person?.category ?: category
                    val isMosque = (personCategory == PaymentCategory.MOSQUE)
                    val isNonCommitted = (personCategory == PaymentCategory.SALARY_OTHER)
                    val isFlexible = isMosque || isNonCommitted
                    val paymentsForPersonInYear = allPayments.filter {
                        (it.personId == personId) && (it.shamsiYear == year) && (it.category == personCategory)
                    }
                    val currentYear = getCurrentShamsiYear()
                    val currentMonth = getCurrentShamsiMonth()
                    val currentDay = getCurrentShamsiDay()
                    val isSalaryCurrentMonthOpen = isCurrentSalaryMonthOpen(
                        cycleOverrides = cycleOverrides,
                        currentYear = currentYear,
                        currentMonth = currentMonth,
                        currentDay = currentDay
                    )
                    val officialStart = YearMonthPeriod(OFFICIAL_START_YEAR, OFFICIAL_START_MONTH)
                    val monthStates = (1..12).map { month ->
                        val monthPayments = paymentsForPersonInYear
                            .filter { it.shamsiMonth == month }
                            .sortedByDescending { DailyReconciliationCalculator.effectivePaymentTimeMillis(it) }
                        val payment = monthPayments.firstOrNull()
                        val paidAmount = monthPayments.sumOf { it.amount }
                        val commitment = if (isFlexible || person == null || person.isAnonymous) {
                            0.0
                        } else {
                            PaymentCommitmentHelper.resolveCommitmentForPeriod(
                                year = year,
                                month = month,
                                personMonthlyCommitment = person.monthlyCommitment,
                                defaultAmount = defaultPaymentAmount,
                                commitmentHistory = commitmentHistory
                            )
                        }
                        val remainingAmount = PaymentCommitmentHelper.calculateMonthRemaining(commitment, paidAmount)

                        // بررسی شروع تعهد (حداقل فروردین ۱۴۰۵)
                        val thisPeriod = YearMonthPeriod(year, month)
                        val personStart = person?.let { YearMonthPeriod(it.startYear, it.startMonth.coerceIn(1, 12)) }
                        val effectiveStart = personStart?.let { maxOf(it, officialStart) } ?: officialStart
                        val isBeforeCommitment = (person != null) && (thisPeriod < effectiveStart)

                        val status = when {
                            monthPayments.isNotEmpty() -> {
                                if (!isFlexible && commitment > 0.0 && remainingAmount > 0.0) {
                                    MonthStatus.PARTIAL
                                } else {
                                    MonthStatus.PAID
                                }
                            }
                            isFlexible -> {
                                if (year == currentYear && month == currentMonth) {
                                    MonthStatus.AVAILABLE
                                } else {
                                    MonthStatus.NOT_COMMITTED
                                }
                            }
                            isBeforeCommitment -> MonthStatus.NOT_COMMITTED
                            year < currentYear -> MonthStatus.PAST_YEAR
                            year > currentYear -> MonthStatus.FUTURE_YEAR
                            month > currentMonth || (month == currentMonth && !isSalaryCurrentMonthOpen) -> MonthStatus.FUTURE_MONTH
                            else -> MonthStatus.AVAILABLE
                        }
                        MonthUiModel(
                            month = month,
                            payment = payment,
                            status = status,
                            payments = monthPayments,
                            paidAmount = paidAmount,
                            commitmentAmount = commitment,
                            remainingAmount = remainingAmount
                        )
                    }
                    val knownCards = allPayments
                        .asSequence()
                        .filter { it.personId == personId && it.category == personCategory }
                        .mapNotNull { payment ->
                            val key = ReceiptCardMatcher.normalizeCardKey(payment.receiptCard) ?: return@mapNotNull null
                            Triple(key, payment.receiptCard!!.trim(), DailyReconciliationCalculator.effectivePaymentTimeMillis(payment))
                        }
                        .groupBy { it.first }
                        .map { (key, entries) ->
                            val latest = entries.maxByOrNull { it.third }
                            PersonKnownCard(
                                cardKey = key,
                                displayCard = latest?.second.orEmpty(),
                                usageCount = entries.size,
                                lastTimestamp = latest?.third ?: 0L
                            )
                        }
                        .sortedByDescending { it.lastTimestamp }
                    val unverifiedPosPayments = ReceiptBatchAttachHelper.findUnverifiedPosPayments(
                        payments = allPayments,
                        personId = personId,
                        category = personCategory,
                    )
                    PersonDetailUiState(person, year, monthStates, knownCards, unverifiedPosPayments)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonDetailUiState())

    init {
        refreshPayamHesabIncomes()
        // ۱. منطق همگام‌سازی شبکه به دیتابیس محلی
        viewModelScope.launch {
            settingsRepository.authTokenFlow
                .map { it != null }
                .distinctUntilChanged()
                .collectLatest { isLoggedIn ->
                    if (isLoggedIn) {
                        val token = settingsRepository.authTokenFlow.first() ?: return@collectLatest
                        networkRepository.setAuthToken(token)
                        networkRepository.observeRealtimeChanges()

                        coroutineScope {
                            launch {
                                combine(
                                    networkRepository.getPersonsFlow(),
                                    networkRepository.getPaymentsFlow(),
                                    networkRepository.getExpensesFlow(),
                                    networkRepository.hasServerDataFlow(),
                                ) { persons, payments, expenses, hasServerData ->
                                    if (hasServerData) {
                                        if (!snapshotTakenThisSession) {
                                            // آخرین خط دفاع: قبل از اولین ادغام هر اجرا، وضعیت فعلی
                                            // ذخیره می‌شود تا اگر با وجود همه‌ی محافظت‌ها چیزی خراب شد،
                                            // کاربر بتواند از تنظیمات برش گرداند.
                                            backupManager.createSnapshot(BackupManager.REASON_BEFORE_SYNC)
                                            snapshotTakenThisSession = true
                                        }
                                        if (initialRealtimeSyncDone) {
                                            paymentAlertSyncCoordinator.handleRealtimeServerSnapshot(persons, payments)
                                        }
                                        localPersonRepository.mergeFromServer(persons, payments)
                                        localPersonRepository.mergeExpensesFromServer(expenses)
                                        initialRealtimeSyncDone = true
                                        true
                                    } else false
                                }.collect { isUpdated ->
                                    if (isUpdated) {
                                        _toastMessage.emit("اطلاعات با سرور همگام‌سازی شد")
                                    }
                                }
                            }

                            launch {
                                networkRepository.refresh()
                            }
                        }
                    } else {
                        initialRealtimeSyncDone = false
                        snapshotTakenThisSession = false
                    }
                }
        }

        // ۲. منطق نمایش UI
        viewModelScope.launch {
            combine(
                localPersonRepository.getAllPersonsFlow(),
                localPersonRepository.getAllPaymentsFlow(),
                _searchQuery,
                _currentCategory,
                combine(
                    settingsRepository.defaultPaymentAmountFlow,
                    settingsRepository.salaryCycleOverridesFlow,
                    settingsRepository.defaultCommitmentHistoryFlow
                ) { amount, overrides, history -> Triple(amount, overrides, history) }
            ) { persons, allPayments, query, category, settingsTriple ->
                val (defaultPaymentAmount, cycleOverrides, commitmentHistory) = settingsTriple
                val currentMonth = getCurrentShamsiMonth()
                val currentYear = getCurrentShamsiYear()
                val currentDay = getCurrentShamsiDay()
                val effectiveOverrides = if (category == "mosque") emptyMap() else cycleOverrides

                val (targetYear, targetMonth) = if (category == "mosque") {
                    currentYear to currentMonth
                } else {
                    getSalaryTargetYearMonth(
                        cycleOverrides = effectiveOverrides,
                        currentYear = currentYear,
                        currentMonth = currentMonth,
                        currentDay = currentDay
                    )
                }

                val relevantPayments = allPayments.filter {
                    it.shamsiMonth == targetMonth && it.shamsiYear == targetYear && it.category == category
                }
                val nonCommittedMonthPayments = if (category == PaymentCategory.SALARY) {
                    allPayments.filter {
                        it.shamsiMonth == targetMonth &&
                            it.shamsiYear == targetYear &&
                            it.category == PaymentCategory.SALARY_OTHER
                    }
                } else {
                    emptyList()
                }

                val categoryPayments = allPayments.filter { it.category == category }
                val nonCommittedPayments = if (category == PaymentCategory.SALARY) {
                    allPayments.filter { it.category == PaymentCategory.SALARY_OTHER }
                } else {
                    emptyList()
                }
                val reportPayments = if (category == PaymentCategory.SALARY) {
                    categoryPayments + nonCommittedPayments
                } else {
                    categoryPayments
                }

                val activePersons = persons
                    .asSequence()
                    .filter { !it.isArchived && it.category == category }
                    .sortedWith(compareBy({ it.displayOrder }, { it.createdAt }))
                    .toList()

                val activeNonCommittedPersons = if (category == PaymentCategory.SALARY) {
                    persons
                        .asSequence()
                        .filter { !it.isArchived && it.category == PaymentCategory.SALARY_OTHER }
                        .toList()
                } else {
                    emptyList()
                }

                val uiModels = activePersons.map { person ->
                    val personTargetMonthPayments = relevantPayments.filter { it.personId == person.id }
                    val personCommitment = if (category == "mosque" || person.isAnonymous) {
                        0.0
                    } else {
                        PaymentCommitmentHelper.resolveCommitmentForPeriod(
                            year = targetYear,
                            month = targetMonth,
                            personMonthlyCommitment = person.monthlyCommitment,
                            defaultAmount = defaultPaymentAmount,
                            commitmentHistory = commitmentHistory
                        )
                    }
                    val currentMonthPaidAmount = personTargetMonthPayments.sumOf { it.amount }
                    val currentMonthRemainingAmount = PaymentCommitmentHelper.calculateMonthRemaining(
                        commitmentAmount = personCommitment,
                        paidAmount = currentMonthPaidAmount
                    )
                    val hasPaid = PaymentCommitmentHelper.isMonthSettled(
                        commitmentAmount = personCommitment,
                        paidAmount = currentMonthPaidAmount,
                        hasAnyPayment = personTargetMonthPayments.isNotEmpty()
                    )

                    val personCyclePayments = categoryPayments.filter {
                        it.personId == person.id && isTimestampInCurrentCycle(
                            rawTimestamp = if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp,
                            cycleOverrides = effectiveOverrides
                        )
                    }
                    val latestPayment = personCyclePayments.maxByOrNull {
                        normalizeEpochMillis(if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp)
                    }
                    val lastPaymentTime = latestPayment?.let {
                        normalizeEpochMillis(if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp)
                    }?.takeIf { it > 0L }
                    val lastPaymentAmount = if (personCyclePayments.isNotEmpty()) personCyclePayments.sumOf { it.amount } else null
                    val lastPaymentMethod = latestPayment?.paymentMethod
                    val lastPaymentHasVerifiedReceipt = personCyclePayments.any { it.receiptVerified }
                    val lastPaymentHasReceiptImage = personCyclePayments.any {
                        !it.receiptImage.isNullOrBlank() || !it.localReceiptImagePath.isNullOrBlank()
                    }

                    val unpaidCalc = if (category == "mosque" || person.isAnonymous) {
                        com.oqba26.monthlypaymentapp.data.provider.UnpaidPeriodsCalculation()
                    } else {
                        PaymentCommitmentHelper.computeUnpaidPeriods(
                            personId = person.id,
                            personStartYear = person.startYear,
                            personStartMonth = person.startMonth,
                            personMonthlyCommitment = person.monthlyCommitment,
                            category = category,
                            targetYear = targetYear,
                            targetMonth = targetMonth,
                            defaultAmount = defaultPaymentAmount,
                            commitmentHistory = commitmentHistory,
                            allPayments = categoryPayments,
                        )
                    }

                    val displayName = if (person.isAnonymous && category == "mosque") {
                        "خیر ناشناس (${person.name})"
                    } else {
                        person.name
                    }

                    PersonUiModel(
                        id = person.id,
                        name = displayName,
                        hasPaidThisMonth = hasPaid,
                        displayOrder = person.displayOrder,
                        createdAt = person.createdAt,
                        debtCount = unpaidCalc.debtCount,
                        totalDebtAmount = unpaidCalc.totalDebtAmount,
                        phoneNumber = person.phoneNumber,
                        isAnonymous = person.isAnonymous,
                        monthlyCommitment = person.monthlyCommitment,
                        unpaidMonthsNames = unpaidCalc.unpaidMonthsNames,
                        unpaidMonths = unpaidCalc.unpaidMonths,
                        unpaidMonthRemainingAmounts = unpaidCalc.unpaidMonthRemainingAmounts,
                        unpaidPeriods = unpaidCalc.unpaidPeriods,
                        unpaidPeriodRemainingAmounts = unpaidCalc.unpaidPeriodRemainingAmounts,
                        unpaidPeriodCommitmentAmounts = unpaidCalc.unpaidPeriodCommitmentAmounts,
                        currentMonthPaidAmount = currentMonthPaidAmount,
                        currentMonthRemainingAmount = currentMonthRemainingAmount,
                        needsSync = person.needsSync,
                        lastPaymentTime = lastPaymentTime,
                        lastPaymentAmount = lastPaymentAmount,
                        lastPaymentMethod = lastPaymentMethod,
                        lastPaymentHasVerifiedReceipt = lastPaymentHasVerifiedReceipt,
                        lastPaymentHasReceiptImage = lastPaymentHasReceiptImage,
                        category = person.category
                    )
                }

                val nonCommittedModels = activeNonCommittedPersons.map { person ->
                    val personAllPayments = nonCommittedPayments.filter { it.personId == person.id }
                    val latestPayment = personAllPayments.maxByOrNull {
                        normalizeEpochMillis(if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp)
                    }
                    val lastPaymentTime = latestPayment?.let {
                        normalizeEpochMillis(if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp)
                    }?.takeIf { it > 0L }
                    val personCyclePayments = personAllPayments.filter {
                        isTimestampInCurrentCycle(
                            rawTimestamp = if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp,
                            cycleOverrides = effectiveOverrides
                        )
                    }
                    val displayAmount = when {
                        personCyclePayments.isNotEmpty() -> personCyclePayments.sumOf { it.amount }
                        latestPayment != null -> latestPayment.amount
                        else -> null
                    }
                    val latestHasVerified = latestPayment?.receiptVerified == true
                    val latestHasImage = latestPayment != null && (
                        !latestPayment.receiptImage.isNullOrBlank() ||
                            !latestPayment.localReceiptImagePath.isNullOrBlank()
                        )
                    val displayName = PaymentCategory.formatPersonDisplayName(person)

                    PersonUiModel(
                        id = person.id,
                        name = displayName,
                        hasPaidThisMonth = personCyclePayments.isNotEmpty(),
                        displayOrder = person.displayOrder,
                        createdAt = person.createdAt,
                        debtCount = 0,
                        totalDebtAmount = 0.0,
                        phoneNumber = person.phoneNumber,
                        isAnonymous = person.isAnonymous,
                        monthlyCommitment = 0.0,
                        needsSync = person.needsSync,
                        lastPaymentTime = lastPaymentTime,
                        lastPaymentAmount = displayAmount,
                        lastPaymentMethod = latestPayment?.paymentMethod,
                        lastPaymentHasVerifiedReceipt = latestHasVerified,
                        lastPaymentHasReceiptImage = latestHasImage,
                        category = person.category,
                        totalPaymentsCount = personAllPayments.size
                    )
                }.sortedWith(
                    compareByDescending<PersonUiModel> { it.lastPaymentTime ?: 0L }
                        .thenByDescending { it.createdAt ?: 0L }
                )

                // محاسبه گزارشات مالی جامع (برای حقوق شامل متعهد + غیرمتعهد؛ بدهی فقط متعهدین)
                val personsMap = persons.associateBy { it.id }
                val totalAllTimeIncome = reportPayments.sumOf { it.amount }
                val cycleReportsList = CycleReportCalculator.buildCycleReports(
                    categoryPayments = reportPayments,
                    personsMap = personsMap,
                    category = category,
                    cycleOverrides = effectiveOverrides
                )

                updateDashboard(
                    paidCount = uiModels.count { it.hasPaidThisMonth },
                    totalPersonCount = uiModels.size,
                    paymentsThisMonth = relevantPayments + nonCommittedMonthPayments,
                    nonCommittedMonthIncome = nonCommittedMonthPayments.sumOf { it.amount },
                    categoryPayments = reportPayments,
                    nonCommittedPayments = nonCommittedPayments,
                    nonCommittedCount = activeNonCommittedPersons.size,
                    cycleReports = cycleReportsList,
                    cycleOverrides = effectiveOverrides
                )

                val (rawPaidModels, unpaidModels) = uiModels.partition { it.hasPaidThisMonth }
                val paidModels = rawPaidModels.sortedByDescending { it.lastPaymentTime ?: 0L }

                val debtorsList = unpaidModels.filter { it.debtCount > 0 }.map { personModel ->
                    DebtorDetail(
                        personId = personModel.id,
                        personName = personModel.name,
                        debtCount = personModel.debtCount,
                        totalDebtAmount = personModel.totalDebtAmount,
                        unpaidMonthsNames = personModel.unpaidMonthsNames
                    )
                }
                val totalOverdueDebt = debtorsList.sumOf { it.totalDebtAmount }

                val monthlyReportsList = reportPayments
                    .groupBy { Pair(it.shamsiYear, it.shamsiMonth) }
                    .entries
                    .sortedWith(compareByDescending<Map.Entry<Pair<Int, Int>, List<PaymentRecord>>> { it.key.first }.thenByDescending { it.key.second })
                    .map { (yearMonth, paymentGroup) ->
                        val (year, month) = yearMonth
                        val totalAmount = paymentGroup.sumOf { it.amount }
                        val committedTotal = paymentGroup.filter { it.category != PaymentCategory.SALARY_OTHER }.sumOf { it.amount }
                        val nonCommittedTotal = paymentGroup.filter { it.category == PaymentCategory.SALARY_OTHER }.sumOf { it.amount }
                        val payerNames = paymentGroup.mapNotNull { payment ->
                            personsMap[payment.personId]?.let { person ->
                                val baseName = PaymentCategory.formatPersonDisplayName(person)
                                if (payment.category == PaymentCategory.SALARY_OTHER) "$baseName (غیرمتعهد)" else baseName
                            }
                        }.distinct()

                        MonthlyFinancialReport(
                            year = year,
                            month = month,
                            monthName = getPersianMonthName(month),
                            totalAmount = totalAmount,
                            paymentCount = paymentGroup.size,
                            payerNames = payerNames,
                            committedTotal = committedTotal,
                            nonCommittedTotal = nonCommittedTotal
                        )
                    }

                _financialReportData.value = FinancialReportData(
                    totalAllTimeIncome = totalAllTimeIncome,
                    totalOverdueDebt = totalOverdueDebt,
                    totalDebtorsCount = debtorsList.size,
                    debtors = debtorsList,
                    monthlyReports = monthlyReportsList,
                    cycleReports = cycleReportsList
                )

                val filteredPaid = if (query.isBlank()) paidModels else paidModels.filter { matchesPersianSearch(it.name, query) }
                val filteredUnpaid = if (query.isBlank()) unpaidModels else unpaidModels.filter { matchesPersianSearch(it.name, query) }
                val filteredNonCommitted = if (query.isBlank()) nonCommittedModels else nonCommittedModels.filter { matchesPersianSearch(it.name, query) }

                val archivedPersons = persons.filter { p ->
                    p.isArchived && if (category == PaymentCategory.SALARY) {
                        PaymentCategory.isSalaryFamily(p.category)
                    } else {
                        p.category == category
                    }
                }.map { person ->
                    PersonUiModel(
                        id = person.id,
                        name = PaymentCategory.formatPersonDisplayName(person),
                        hasPaidThisMonth = false,
                        displayOrder = person.displayOrder,
                        createdAt = person.createdAt,
                        isAnonymous = person.isAnonymous,
                        needsSync = person.needsSync,
                        category = person.category
                    )
                }

                PersonListUiState(
                    unpaidPersons = filteredUnpaid,
                    paidPersons = filteredPaid,
                    nonCommittedPersons = filteredNonCommitted,
                    archivedPersons = archivedPersons,
                    allActivePersons = unpaidModels + paidModels,
                    activeCategory = category,
                    payments = allPayments
                )
            }.collect { newUiState ->
                _uiState.value = newUiState
            }
        }
    }

    fun onSearchQueryChange(query: String) { _searchQuery.value = query }

    fun setRecordingVoice(isRecording: Boolean) {
        _isRecordingVoice.value = isRecording
    }

    fun processVoiceSearch(audioFile: java.io.File) {
        viewModelScope.launch {
            _isProcessingVoice.value = true
            val result = voiceSearchService.transcribeAudio(audioFile)
            result.fold(
                onSuccess = { recognizedText ->
                    if (recognizedText.isNotBlank()) {
                        _searchQuery.value = recognizedText
                    } else {
                        _toastMessage.emit("صدایی تشخیص داده نشد")
                    }
                },
                onFailure = { error ->
                    _toastMessage.emit(error.message ?: "خطا در برقراری ارتباط با سرویس صوتی")
                }
            )
            _isProcessingVoice.value = false
        }
    }

    fun onAddPersonClicked(asNonCommitted: Boolean = false) {
        _addPersonAsNonCommitted.value = asNonCommitted
        _showAddPersonDialog.value = true
    }
    fun onDismissAddPersonDialog() {
        _showAddPersonDialog.value = false
        _addPersonAsNonCommitted.value = false
    }
    fun onQuickPayClicked(person: PersonUiModel) { _personForPaymentDialog.value = person }
    fun onDismissPaymentDialog() { _personForPaymentDialog.value = null }
    fun onShowFinancialReport(initialTab: Int = 0) {
        _financialReportInitialTab.value = initialTab
        _showFinancialReportDialog.value = true
    }
    fun onDismissFinancialReport() { _showFinancialReportDialog.value = false }

    fun onShowDailyReconciliation() {
        _showDailyReconciliationDialog.value = true
        refreshPayamHesabIncomes()
    }

    fun onDismissDailyReconciliation() {
        _showDailyReconciliationDialog.value = false
    }

    fun refreshPayamHesabIncomes() {
        viewModelScope.launch {
            _bankProviderStatus.value = BankProviderStatus.LOADING
            _bankProviderError.value = null
            val (todayStart, todayEnd) = getDayBoundsMillis()
            when (val result = payamHesabReader.readIncomes(todayStart, todayEnd)) {
                is PayamHesabReadResult.Success -> {
                    _bankIncomes.value = result.records
                    _bankProviderStatus.value = BankProviderStatus.AVAILABLE
                    _bankLastSyncedAt.value = System.currentTimeMillis()
                }
                is PayamHesabReadResult.NotInstalled -> {
                    _bankIncomes.value = emptyList()
                    _bankProviderStatus.value = BankProviderStatus.NOT_INSTALLED
                }
                is PayamHesabReadResult.PermissionDenied -> {
                    _bankIncomes.value = emptyList()
                    _bankProviderStatus.value = BankProviderStatus.PERMISSION_DENIED
                }
                is PayamHesabReadResult.Error -> {
                    _bankIncomes.value = emptyList()
                    _bankProviderStatus.value = BankProviderStatus.ERROR
                    _bankProviderError.value = result.message
                }
            }
            when (val pRes = payamHesabReader.readPostBankPersonalSummary(todayStart, todayEnd)) {
                is PayamHesabPersonalSummaryResult.Available -> {
                    _todayPersonalBankIncome.value = pRes.summary.incomeToman to pRes.summary.count
                }
                else -> {
                    _todayPersonalBankIncome.value = 0.0 to 0
                }
            }
        }
    }

    fun onEvent(event: PersonScreenEvent) {
        viewModelScope.launch {
            when (event) {
                is PersonScreenEvent.MovePersonNew -> {
                    val fromIndex = event.fromIndex
                    val toIndex = event.toIndex
                    val list = if (event.listType == PersonListType.UNPAID) _uiState.value.unpaidPersons else _uiState.value.paidPersons
                    if (fromIndex !in list.indices || toIndex !in list.indices) return@launch

                    val reorderedList = list.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
                    _uiState.update {
                        if (event.listType == PersonListType.UNPAID) it.copy(unpaidPersons = reorderedList)
                        else it.copy(paidPersons = reorderedList)
                    }
                }

                is PersonScreenEvent.AddPerson -> {
                    if (event.isAnonymous || event.name.isNotBlank()) {
                        val persons = localPersonRepository.getAllPersonsFlow().first()
                        val targetCategory = when {
                            _currentCategory.value == PaymentCategory.MOSQUE -> PaymentCategory.MOSQUE
                            event.isNonCommitted -> PaymentCategory.SALARY_OTHER
                            else -> _currentCategory.value
                        }
                        val finalName = if (event.isAnonymous && event.name.isBlank()) "ناشناس" else event.name.trim()
                        val isDuplicate = !event.isAnonymous && persons.any {
                            it.category == targetCategory && it.name.trim().equals(finalName, ignoreCase = true)
                        }

                        if (isDuplicate) {
                            _toastMessage.emit("خطا: این نام از قبل وجود دارد.")
                        } else {
                            val personId = java.util.UUID.randomUUID().toString()
                            val person = Person(
                                id = personId,
                                name = finalName,
                                phoneNumber = event.phoneNumber,
                                displayOrder = 0,
                                category = targetCategory,
                                isAnonymous = event.isAnonymous,
                                monthlyCommitment = if (event.isAnonymous || targetCategory == PaymentCategory.SALARY_OTHER) 0.0 else event.monthlyCommitment,
                                startMonth = event.startMonth,
                                startYear = event.startYear,
                                createdAt = System.currentTimeMillis()
                            )
                            localPersonRepository.insertPersonLocally(person)

                            // اگر مبلغ اولیه وارد شده باشد (مخصوصا برای ناشناس یا غیرمتعهد)
                            if (event.initialPaymentAmount > 0) {
                                val currentMonth = getCurrentShamsiMonth()
                                val currentYear = getCurrentShamsiYear()
                                val currentDay = getCurrentShamsiDay()
                                val (targetYear, targetMonth) = if (targetCategory == PaymentCategory.MOSQUE) {
                                    currentYear to currentMonth
                                } else {
                                    getSalaryTargetYearMonth(
                                        cycleOverrides = salaryCycleOverrides.value,
                                        currentYear = currentYear,
                                        currentMonth = currentMonth,
                                        currentDay = currentDay
                                    )
                                }
                                val initialDesc = when {
                                    targetCategory == PaymentCategory.MOSQUE && event.isAnonymous -> "کمک آنی خیر ناشناس"
                                    targetCategory == PaymentCategory.SALARY_OTHER && event.isAnonymous -> "پرداخت غیرمتعهد ناشناس"
                                    targetCategory == PaymentCategory.SALARY_OTHER -> "پرداخت غیرمتعهد"
                                    else -> "پرداخت اولیه"
                                }
                                val record = createPaymentRecord(
                                    personId = personId,
                                    month = targetMonth,
                                    year = targetYear,
                                    amount = event.initialPaymentAmount,
                                    description = initialDesc,
                                    paymentMethod = event.initialPaymentMethod
                                ).copy(category = targetCategory)
                                localPersonRepository.insertPaymentLocally(record)
                            }
                        }
                    }
                }

                is PersonScreenEvent.AddQuickPayment -> {
                    if (event.amount <= 0.0) {
                        _toastMessage.emit("مبلغ پرداخت باید بیشتر از صفر باشد.")
                        return@launch
                    }
                    val currentDay = getCurrentShamsiDay()
                    val currentMonth = getCurrentShamsiMonth()
                    val currentYear = getCurrentShamsiYear()
                    val targetPerson = localPersonRepository.getPersonById(event.personId)
                    val category = targetPerson?.category ?: _currentCategory.value
                    val isMosque = category == "mosque"
                    val (targetYear, targetMonth) = if (isMosque) {
                        currentYear to currentMonth
                    } else {
                        getSalaryTargetYearMonth(
                            cycleOverrides = salaryCycleOverrides.value,
                            currentYear = currentYear,
                            currentMonth = currentMonth,
                            currentDay = currentDay
                        )
                    }

                    val record = createPaymentRecord(
                        personId = event.personId,
                        month = targetMonth,
                        year = targetYear,
                        amount = event.amount,
                        description = event.description,
                        paymentMethod = event.paymentMethod,
                        receiptAttachment = event.receiptAttachment,
                        paymentTimestamp = event.paymentTimestamp
                    ).copy(category = category)
                    localPersonRepository.insertPaymentLocally(record)
                }

                is PersonScreenEvent.SelectPerson -> {
                    _selectedPersonId.value = event.personId
                    _selectedYear.value = getCurrentShamsiYear()
                }

                is PersonScreenEvent.DeletePerson -> {
                    localPersonRepository.deletePersonLocally(event.personId)
                }

                is PersonScreenEvent.ArchivePerson -> {
                    localPersonRepository.archivePersonLocally(event.personId, true)
                    _toastMessage.emit("شخص به آرشیو انتقال یافت.")
                }

                is PersonScreenEvent.RestorePerson -> {
                    localPersonRepository.archivePersonLocally(event.personId, false)
                    _toastMessage.emit("شخص از آرشیو بازیابی شد.")
                }

                is PersonScreenEvent.UpdatePerson -> {
                    val persons = localPersonRepository.getAllPersonsFlow().first()
                    val currentPerson = persons.find { it.id == event.personId }
                    if (currentPerson != null) {
                        val finalName = if (event.isAnonymous && event.name.isBlank()) "ناشناس" else event.name.trim()
                        val isDuplicate = !event.isAnonymous && persons.any {
                            it.id != event.personId &&
                                it.category == currentPerson.category &&
                                it.name.trim().equals(finalName, ignoreCase = true)
                        }

                        if (isDuplicate) {
                            _toastMessage.emit("خطا: این نام از قبل وجود دارد.")
                        } else {
                            val updatedPerson = currentPerson.copy(
                                name = finalName,
                                phoneNumber = event.phoneNumber,
                                monthlyCommitment = if (event.isAnonymous || currentPerson.category == PaymentCategory.SALARY_OTHER) 0.0 else event.monthlyCommitment,
                                startMonth = event.startMonth,
                                startYear = event.startYear,
                                isAnonymous = event.isAnonymous
                            )
                            localPersonRepository.updatePersonLocally(updatedPerson)
                            _toastMessage.emit("اطلاعات شخص با موفقیت بروز شد.")
                        }
                    }
                }

                is PersonScreenEvent.TogglePersonCommitment -> {
                    val persons = localPersonRepository.getAllPersonsFlow().first()
                    val currentPerson = persons.find { it.id == event.personId }
                    if (currentPerson != null && PaymentCategory.isSalaryFamily(currentPerson.category)) {
                        val newCategory = if (event.makeCommitted) PaymentCategory.SALARY else PaymentCategory.SALARY_OTHER
                        if (currentPerson.category == newCategory) return@launch
                        val candidateName = event.updatedName?.trim()?.takeIf { it.isNotEmpty() } ?: currentPerson.name.trim()
                        if (event.makeCommitted && (candidateName.isBlank() || candidateName == "ناشناس")) {
                            _toastMessage.emit("برای افزودن به لیست متعهدها، نام شخص را وارد کنید.")
                            return@launch
                        }
                        val isDuplicate = (event.makeCommitted || !currentPerson.isAnonymous) && persons.any {
                            it.id != currentPerson.id &&
                                it.category == newCategory &&
                                it.name.trim().equals(candidateName, ignoreCase = true)
                        }
                        if (isDuplicate) {
                            _toastMessage.emit("خطا: نام مشابهی در لیست مقصد وجود دارد.")
                            return@launch
                        }
                        val updatedPerson = currentPerson.copy(
                            name = candidateName,
                            category = newCategory,
                            isAnonymous = if (event.makeCommitted) false else currentPerson.isAnonymous,
                            startMonth = if (event.makeCommitted) event.startMonth else currentPerson.startMonth,
                            startYear = if (event.makeCommitted) event.startYear else currentPerson.startYear,
                            monthlyCommitment = if (event.makeCommitted) currentPerson.monthlyCommitment else 0.0
                        )
                        val personPayments = localPersonRepository.getAllPayments()
                            .filter { it.personId == currentPerson.id && PaymentCategory.isSalaryFamily(it.category) }
                            .map { it.copy(category = newCategory) }
                        localPersonRepository.updatePersonCategoryLocally(updatedPerson, personPayments)
                        _toastMessage.emit(
                            if (event.makeCommitted) "شخص به لیست متعهدها اضافه شد."
                            else "شخص به لیست غیرمتعهد منتقل شد."
                        )
                    }
                }

                is PersonScreenEvent.ChangeYear -> {
                    val currentYear = getCurrentShamsiYear()
                    if (event.offset == 1) {
                        if (_selectedYear.value < currentYear) _selectedYear.update { it + 1 }
                        else _infoMessage.emit("امکان مشاهده سال آینده وجود ندارد.")
                    } else {
                        _selectedYear.update { it - 1 }
                    }
                }

                is PersonScreenEvent.AddPaymentForMonth -> {
                    if (event.amount <= 0.0) {
                        _toastMessage.emit("مبلغ پرداخت باید بیشتر از صفر باشد.")
                        return@launch
                    }
                    val person = localPersonRepository.getAllPersonsFlow().first().find { it.id == event.personId }
                    val category = person?.category ?: _currentCategory.value
                    val record = createPaymentRecord(
                        personId = event.personId,
                        month = event.month,
                        year = event.year,
                        amount = event.amount,
                        description = event.description,
                        paymentMethod = event.paymentMethod,
                        receiptAttachment = event.receiptAttachment,
                        paymentTimestamp = event.paymentTimestamp
                    ).copy(category = category)
                    localPersonRepository.insertPaymentLocally(record)
                }

                is PersonScreenEvent.UpdatePayment -> {
                    if (event.newAmount <= 0.0) {
                        _toastMessage.emit("مبلغ پرداخت باید بیشتر از صفر باشد.")
                        return@launch
                    }
                    val preservedCreatedAt = event.paymentTimestamp?.takeIf { it > 0L }
                        ?: event.payment.createdAt?.takeIf { it > 0L }
                        ?: event.payment.timestamp
                    val receiptFields = event.receiptAttachment?.toPaymentFields(event.payment)
                    val permanentPath = receiptFields?.localImagePath?.let { path ->
                        ReceiptImageHelper.copyToPermanentReceiptFile(appContext, path, event.payment.id) ?: path
                    } ?: event.payment.localReceiptImagePath
                    val updatedRecord = event.payment.copy(
                        amount = event.newAmount,
                        description = event.newDescription,
                        paymentMethod = event.newPaymentMethod,
                        createdAt = preservedCreatedAt,
                        timestamp = System.currentTimeMillis(),
                        receiptRrn = receiptFields?.receiptRrn ?: event.payment.receiptRrn,
                        receiptTrace = receiptFields?.receiptTrace ?: event.payment.receiptTrace,
                        receiptDateTime = receiptFields?.receiptDateTime ?: event.payment.receiptDateTime,
                        receiptCard = receiptFields?.receiptCard ?: event.payment.receiptCard,
                        receiptAmountRial = receiptFields?.receiptAmountRial ?: event.payment.receiptAmountRial,
                        receiptTerminalId = receiptFields?.receiptTerminalId ?: event.payment.receiptTerminalId,
                        receiptVerified = receiptFields?.receiptVerified ?: event.payment.receiptVerified,
                        receiptImage = if (event.receiptAttachment?.localImagePath != null) null else event.payment.receiptImage,
                        localReceiptImagePath = permanentPath
                    )
                    localPersonRepository.insertPaymentLocally(updatedRecord)
                }

                is PersonScreenEvent.DeletePayment -> {
                    localPersonRepository.deletePaymentLocally(event.payment.id)
                    _toastMessage.emit("پرداخت با موفقیت حذف شد")
                }

                is PersonScreenEvent.AttachReceiptToPayments -> {
                    val targets = event.payments.distinctBy { it.id }
                    if (targets.isEmpty()) {
                        _toastMessage.emit("هیچ پرداختی انتخاب نشده است.")
                        return@launch
                    }
                    val sourceTempPath = event.receiptAttachment.localImagePath
                    val now = System.currentTimeMillis()
                    targets.forEach { payment ->
                        val receiptFields = event.receiptAttachment.toPaymentFields(payment)
                        val permanentPath = sourceTempPath?.let { path ->
                            ReceiptImageHelper.copyToPermanentReceiptFile(appContext, path, payment.id) ?: path
                        } ?: payment.localReceiptImagePath
                        val updatedRecord = payment.copy(
                            createdAt = payment.createdAt?.takeIf { it > 0L } ?: payment.timestamp,
                            timestamp = now,
                            receiptRrn = receiptFields.receiptRrn ?: payment.receiptRrn,
                            receiptTrace = receiptFields.receiptTrace ?: payment.receiptTrace,
                            receiptDateTime = receiptFields.receiptDateTime ?: payment.receiptDateTime,
                            receiptCard = receiptFields.receiptCard ?: payment.receiptCard,
                            receiptAmountRial = receiptFields.receiptAmountRial ?: payment.receiptAmountRial,
                            receiptTerminalId = receiptFields.receiptTerminalId ?: payment.receiptTerminalId,
                            receiptVerified = receiptFields.receiptVerified || payment.receiptVerified,
                            receiptImage = if (sourceTempPath != null) null else payment.receiptImage,
                            localReceiptImagePath = permanentPath
                        )
                        localPersonRepository.insertPaymentLocally(updatedRecord)
                    }
                    if (!sourceTempPath.isNullOrBlank()) {
                        ReceiptImageHelper.deleteTempScanSafely(sourceTempPath)
                    }
                    _toastMessage.emit("رسید به ${targets.size.toString().toPersianDigits()} پرداخت با موفقیت پیوست شد.")
                }

                is PersonScreenEvent.ToggleSelection -> {
                    _selectedIds.update { current ->
                        if (current.contains(event.personId)) {
                            val newSet = current - event.personId
                            if (newSet.isEmpty()) _isSelectionMode.value = false
                            newSet
                        } else {
                            _isSelectionMode.value = true
                            current + event.personId
                        }
                    }
                }

                is PersonScreenEvent.ClearSelection -> {
                    _selectedIds.value = emptySet()
                    _isSelectionMode.value = false
                }

                is PersonScreenEvent.ExportYearlyReport -> exportYearlyReport(event.year)

                is PersonScreenEvent.AddBulkPayments -> {
                    try {
                        val person = localPersonRepository.getAllPersonsFlow().first().find { it.id == event.personId }
                        val category = person?.category ?: _currentCategory.value
                        val defaultAmount = defaultPaymentAmountFlow.first()
                        val commitmentHistory = settingsRepository.defaultCommitmentHistoryFlow.first()
                        val currentMonth = getCurrentShamsiMonth()
                        val currentYear = getCurrentShamsiYear()
                        val currentDateTime = formatTimestampToPersianDateTime(System.currentTimeMillis())
                        val allPayments = localPersonRepository.getAllPayments()

                        val resolvedPeriodAmounts: List<Triple<Int, Int, Double>> = when {
                            event.periodAmounts.isNotEmpty() -> {
                                event.periodAmounts.entries
                                    .filter { it.key > 0 && it.value > 0.0 }
                                    .sortedBy { it.key }
                                    .map { (periodKey, amount) ->
                                        val period = YearMonthPeriod.fromPeriodKey(periodKey)
                                        Triple(period.year, period.month, amount)
                                    }
                            }
                            event.monthAmounts.isNotEmpty() -> {
                                event.monthAmounts.entries
                                    .filter { it.value > 0.0 }
                                    .sortedBy { it.key }
                                    .map { (month, amount) -> Triple(event.year, month, amount) }
                            }
                            else -> {
                                val sortedMonths = event.months.distinct().sorted()
                                val surplusTargetMonth = sortedMonths.lastOrNull()
                                sortedMonths.mapNotNull { month ->
                                    val monthAmount = if (month == surplusTargetMonth && event.surplusAmount > 0.0) {
                                        event.amount + event.surplusAmount
                                    } else {
                                        event.amount
                                    }
                                    if (monthAmount > 0.0) Triple(event.year, month, monthAmount) else null
                                }
                            }
                        }

                        resolvedPeriodAmounts.forEach { (year, month, monthAmount) ->
                            val monthName = getPersianMonthName(month)
                            val isCurrentMonth = (month == currentMonth) && (year == currentYear)
                            val commitment = if (!PaymentCategory.isSalaryFamily(category) || category == PaymentCategory.SALARY_OTHER || person?.isAnonymous == true) {
                                0.0
                            } else {
                                PaymentCommitmentHelper.resolveCommitmentForPeriod(
                                    year = year,
                                    month = month,
                                    personMonthlyCommitment = person?.monthlyCommitment ?: 0.0,
                                    defaultAmount = defaultAmount,
                                    commitmentHistory = commitmentHistory
                                )
                            }
                            val alreadyPaid = if (category != "mosque") {
                                allPayments
                                    .filter {
                                        it.personId == event.personId &&
                                            it.shamsiYear == year &&
                                            it.shamsiMonth == month &&
                                            it.category == category
                                    }
                                    .sumOf { it.amount }
                            } else 0.0

                            val remainingCommitment = if (commitment > 0.0) {
                                (commitment - alreadyPaid).coerceAtLeast(0.0)
                            } else {
                                0.0
                            }

                            val periodLabel = if (year == currentYear) monthName else "$monthName ${year.toString().toPersianDigits()}"
                            val baseDescription = when {
                                alreadyPaid > 0.0 && isCurrentMonth ->
                                    "تکمیل پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
                                alreadyPaid > 0.0 ->
                                    "تکمیل پرداخت برای $periodLabel در تاریخ $currentDateTime ثبت شد."
                                isCurrentMonth ->
                                    "پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
                                else ->
                                    "پرداخت برای $periodLabel در تاریخ $currentDateTime ثبت شد."
                            }
                            val description = buildDescriptionWithSurplus(baseDescription, monthAmount, remainingCommitment)

                            val record = createPaymentRecord(
                                personId = event.personId,
                                month = month,
                                year = year,
                                amount = monthAmount,
                                description = description,
                                paymentMethod = event.paymentMethod,
                                receiptAttachment = event.receiptAttachment
                            ).copy(category = category)
                            localPersonRepository.insertPaymentLocally(record)
                        }
                    } catch (_: Exception) {
                        _toastMessage.emit("خطا در ثبت پرداخت‌های دسته جمعی")
                    }
                }

                is PersonScreenEvent.SetCategory -> {
                    _currentCategory.value = event.category
                    _selectedIds.value = emptySet()
                    _isSelectionMode.value = false
                }

                is PersonScreenEvent.CommitReorder -> {
                    val list = if (event.listType == PersonListType.UNPAID) _uiState.value.unpaidPersons else _uiState.value.paidPersons
                    if (list.size < 2) return@launch
                    try {
                        list.forEachIndexed { index, personUi ->
                            val newOrder = (index + 1) * 10_000L
                            if (personUi.displayOrder != newOrder) {
                                val person = localPersonRepository.getAllPersonsFlow().first().find { it.id == personUi.id }
                                person?.let {
                                    localPersonRepository.updatePersonLocally(it.copy(displayOrder = newOrder))
                                }
                            }
                        }
                    } catch (_: Exception) {
                        _toastMessage.emit("خطا در ذخیره ترتیب")
                    }
                }

                is PersonScreenEvent.MoveSelected -> {
                    val selected = _selectedIds.value
                    if (selected.isEmpty()) return@launch
                    val currentList = if (event.listType == PersonListType.UNPAID) {
                        _uiState.value.unpaidPersons
                    } else {
                        _uiState.value.paidPersons
                    }
                    if (currentList.size < 2) return@launch

                    val mutable = currentList.toMutableList()
                    var moved = false
                    if (event.direction < 0) {
                        for (i in 1 until mutable.size) {
                            if (mutable[i].id in selected && mutable[i - 1].id !in selected) {
                                val temp = mutable[i - 1]
                                mutable[i - 1] = mutable[i]
                                mutable[i] = temp
                                moved = true
                            }
                        }
                    } else if (event.direction > 0) {
                        for (i in mutable.size - 2 downTo 0) {
                            if (mutable[i].id in selected && mutable[i + 1].id !in selected) {
                                val temp = mutable[i + 1]
                                mutable[i + 1] = mutable[i]
                                mutable[i] = temp
                                moved = true
                            }
                        }
                    }
                    if (moved) {
                        _uiState.update {
                            if (event.listType == PersonListType.UNPAID) it.copy(unpaidPersons = mutable)
                            else it.copy(paidPersons = mutable)
                        }
                    }
                }

                PersonScreenEvent.RefreshData -> {
                    _isRefreshing.value = true
                    val success = networkRepository.refresh()
                    if (success) {
                        val persons = networkRepository.getPersonsFlow().first()
                        val payments = networkRepository.getPaymentsFlow().first()
                        localPersonRepository.mergeFromServer(persons, payments)
                        _toastMessage.emit("اطلاعات با سرور با موفقیت همگام‌سازی شد")
                    } else {
                        _toastMessage.emit("خطا در همگام‌سازی با سرور")
                    }
                    _isRefreshing.value = false
                }
            }
        }
    }

    private fun exportYearlyReport(year: Int) {
        viewModelScope.launch {
            val category = _currentCategory.value
            val persons = localPersonRepository.getAllPersonsFlow().first()
            val payments = localPersonRepository.getAllPaymentsFlow().first().filter { it.shamsiYear == year }
            if (!exportManager.exportYearlyReport(year, persons, payments, category)) {
                _toastMessage.emit("خطا در ایجاد گزارش")
            }
        }
    }

    fun shareReceipt(payment: PaymentRecord, personName: String) {
        exportManager.shareReceipt(payment, personName)
    }

    private fun updateDashboard(
        paidCount: Int,
        totalPersonCount: Int,
        paymentsThisMonth: List<PaymentRecord>,
        nonCommittedMonthIncome: Double = 0.0,
        categoryPayments: List<PaymentRecord>,
        nonCommittedPayments: List<PaymentRecord> = emptyList(),
        nonCommittedCount: Int = 0,
        cycleReports: List<CycleFinancialReport>,
        cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap()
    ) {
        val totalIncome = paymentsThisMonth.sumOf { it.amount }
        val cyclePayments = categoryPayments.filter { payment ->
            val time = if ((payment.createdAt ?: 0L) > 0L) payment.createdAt!! else payment.timestamp
            isTimestampInCurrentCycle(time, cycleOverrides = cycleOverrides)
        }
        val nonCommittedCycleIncome = nonCommittedPayments.filter { payment ->
            val time = if ((payment.createdAt ?: 0L) > 0L) payment.createdAt!! else payment.timestamp
            isTimestampInCurrentCycle(time, cycleOverrides = cycleOverrides)
        }.sumOf { it.amount }
        val totalCycleIncome = cyclePayments.sumOf { it.amount }
        val prevCycle = getCurrentCollectionCycle(cycleOverrides = cycleOverrides).previous()
        val prevCycleReport = cycleReports.find {
            it.startYear == prevCycle.startYear && it.startMonth == prevCycle.startMonth
        }
        val progress = if (totalPersonCount > 0) paidCount.toFloat() / totalPersonCount.toFloat() else 0f
        _dashboardData.value = DashboardUiModel(
            paidCount = paidCount,
            totalCount = totalPersonCount,
            totalIncome = totalIncome,
            nonCommittedMonthIncome = nonCommittedMonthIncome,
            totalCycleIncome = totalCycleIncome,
            nonCommittedCycleIncome = nonCommittedCycleIncome,
            nonCommittedCount = nonCommittedCount,
            previousCycleIncome = prevCycleReport?.totalAmount ?: 0.0,
            previousCycleTitle = prevCycle.formatTitle(cycleOverrides),
            progress = progress
        )
    }

    suspend fun scanReceipt(
        imageFile: File,
        excludePaymentId: String? = null,
        excludePaymentIds: Set<String> = emptySet(),
    ): Result<ReceiptOcrResponse> {
        val result = networkRepository.scanReceipt(imageFile)
        val resp = result.getOrNull() ?: return result
        val rrn = resp.receipt?.rrn?.takeIf { it.isNotBlank() && resp.receipt.rrnValid } ?: return result
        val allExcluded = if (excludePaymentId != null) excludePaymentIds + excludePaymentId else excludePaymentIds
        val localMatches = localPersonRepository.getPaymentsByReceiptRrn(rrn)
            .filter { it.id !in allExcluded }
        val serverMatches = resp.duplicateRecords
            .filter { it.id == null || it.id !in allExcluded }
        val mergedDuplicates = (serverMatches + localMatches.map { p ->
            com.oqba26.monthlypaymentapp.data.model.DuplicateReceiptRecord(
                id = p.id,
                personId = p.personId,
                amount = p.amount,
                shamsiYear = p.shamsiYear,
                shamsiMonth = p.shamsiMonth,
                receiptDateTime = p.receiptDateTime,
            )
        }).distinctBy { it.id ?: "${it.personId}-${it.shamsiYear}-${it.shamsiMonth}-${it.amount}" }
        val hasDuplicate = localMatches.isNotEmpty() || serverMatches.isNotEmpty()
        return Result.success(
            resp.copy(
                isDuplicate = hasDuplicate,
                duplicateCount = maxOf(serverMatches.size, localMatches.size),
                duplicateRecords = mergedDuplicates,
                warnings = if (localMatches.isNotEmpty() && !resp.isDuplicate) {
                    listOf("این شماره مرجع قبلاً روی این گوشی ثبت شده است (احتمال ثبت تکراری).") + resp.warnings
                } else {
                    resp.warnings
                }
            )
        )
    }

    fun unlinkKnownCard(personId: String, cardKey: String) {
        viewModelScope.launch {
            val person = localPersonRepository.getPersonById(personId) ?: return@launch
            val matching = localPersonRepository.getAllPayments().filter { p ->
                p.personId == personId &&
                    p.category == person.category &&
                    ReceiptCardMatcher.normalizeCardKey(p.receiptCard) == cardKey
            }
            if (matching.isEmpty()) return@launch
            matching.forEach { payment ->
                localPersonRepository.insertPaymentLocally(
                    payment.copy(receiptCard = null)
                )
            }
            _toastMessage.emit("اتصال کارت با موفقیت حذف شد.")
        }
    }

    suspend fun matchPersonsByReceiptCard(
        maskedCard: String?,
        category: String,
    ): List<com.oqba26.monthlypaymentapp.data.provider.CardPersonMatch> {
        val allPersons = localPersonRepository.getAllPersonsFlow().first()
        val activeIds = allPersons
            .filter { !it.isArchived && it.category == category }
            .map { it.id }
            .toSet()
        val allPayments = localPersonRepository.getAllPayments()
        return ReceiptCardMatcher.findMatchingPersonsByCard(
            maskedCard = maskedCard,
            payments = allPayments,
            activePersonIds = activeIds,
            category = category,
        )
    }

    suspend fun downloadReceiptImage(
        paymentId: String,
        serverFileName: String,
        targetFile: File,
    ): Result<File> = networkRepository.downloadReceiptImage(paymentId, serverFileName, targetFile)

    private fun createPaymentRecord(
        personId: String,
        month: Int,
        year: Int,
        amount: Double,
        description: String,
        paymentMethod: String = PaymentMethod.POS.code,
        receiptAttachment: ReceiptAttachment? = null,
        paymentTimestamp: Long? = null
    ): PaymentRecord {
        val now = System.currentTimeMillis()
        val effectivePaymentTime = paymentTimestamp?.takeIf { it > 0L } ?: now
        val id = java.util.UUID.randomUUID().toString()
        val receiptFields = receiptAttachment?.toPaymentFields()
        val permanentPath = receiptFields?.localImagePath?.let { path ->
            ReceiptImageHelper.copyToPermanentReceiptFile(appContext, path, id) ?: path
        }
        return PaymentRecord(
            id = id,
            personId = personId,
            amount = amount,
            shamsiYear = year,
            shamsiMonth = month,
            timestamp = effectivePaymentTime,
            createdAt = effectivePaymentTime,
            description = description,
            paymentMethod = paymentMethod,
            receiptRrn = receiptFields?.receiptRrn,
            receiptTrace = receiptFields?.receiptTrace,
            receiptDateTime = receiptFields?.receiptDateTime,
            receiptCard = receiptFields?.receiptCard,
            receiptAmountRial = receiptFields?.receiptAmountRial,
            receiptTerminalId = receiptFields?.receiptTerminalId,
            receiptVerified = receiptFields?.receiptVerified ?: false,
            localReceiptImagePath = permanentPath
        )
    }
}
