package com.oqba26.monthlypaymentapp.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oqba26.monthlypaymentapp.core.manager.BackupManager
import com.oqba26.monthlypaymentapp.core.manager.ExportManager
import com.oqba26.monthlypaymentapp.core.notification.PaymentAlertSyncCoordinator
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.data.provider.BankProviderStatus
import com.oqba26.monthlypaymentapp.data.provider.CycleReportCalculator
import com.oqba26.monthlypaymentapp.data.provider.DailyBalanceAndReconciliation
import com.oqba26.monthlypaymentapp.data.provider.DailyReconciliationCalculator
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabIncomeRecord
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabReadResult
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabReader
import com.oqba26.monthlypaymentapp.data.remote.VoiceSearchService
import com.oqba26.monthlypaymentapp.data.repository.LocalPersonRepository
import com.oqba26.monthlypaymentapp.data.repository.NetworkRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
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
import dagger.hilt.android.lifecycle.HiltViewModel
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PersonViewModel @Inject constructor(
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

    val dailyReconciliation: StateFlow<DailyBalanceAndReconciliation> = combine(
        localPersonRepository.getAllPersonsFlow(),
        localPersonRepository.getAllPaymentsFlow(),
        _bankIncomes,
        _bankProviderStatus,
        combine(_bankProviderError, _bankLastSyncedAt) { err, syncedAt -> err to syncedAt }
    ) { persons, payments, bankIncomes, status, errorAndTime ->
        DailyReconciliationCalculator.calculate(
            persons = persons,
            payments = payments,
            bankIncomes = bankIncomes,
            providerStatus = status,
            providerError = errorAndTime.first,
            lastSyncedAt = errorAndTime.second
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
                    settingsRepository.salaryCycleOverridesFlow,
                ) { persons, allPayments, year, category, cycleOverrides ->
                    val person = persons.find { (id) -> id == personId }
                    val personCategory = person?.category ?: category
                    val isMosque = (personCategory == "mosque")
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
                    val monthStates = (1..12).map { month ->
                        val payment = paymentsForPersonInYear.find { it.shamsiMonth == month }
                        
                        // بررسی شروع تعهد
                        val isBeforeCommitment = (person != null) &&
                            ((year < person.startYear) || (year == person.startYear && month < person.startMonth))

                        val status = when {
                            payment != null -> MonthStatus.PAID
                            isMosque -> {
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
                        MonthUiModel(month, payment, status)
                    }
                    PersonDetailUiState(person, year, monthStates)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonDetailUiState())

    init {
        refreshPayamHesabIncomes()
        // ۱. منطق همگام‌سازی شبکه به دیتابیس محلی
        viewModelScope.launch {
            settingsRepository.authTokenFlow.collectLatest { token ->
                if (token != null) {
                    networkRepository.observeRealtimeChanges()

                    coroutineScope {
                        launch {
                            combine(
                                networkRepository.getPersonsFlow(),
                                networkRepository.getPaymentsFlow(),
                                networkRepository.hasServerDataFlow(),
                            ) { persons, payments, hasServerData ->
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
                                    initialRealtimeSyncDone = true
                                    true
                                } else false
                            }.collect { isUpdated ->
                                if (isUpdated) {
                                    _toastMessage.emit("اطلاعات با سرور همگام‌سازی شد")
                                }
                            }
                        }
                    }

                    networkRepository.refresh()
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
                    settingsRepository.salaryCycleOverridesFlow
                ) { amount, overrides -> amount to overrides }
            ) { persons, allPayments, query, category, settingsPair ->
                val (defaultPaymentAmount, cycleOverrides) = settingsPair
                val currentMonth = getCurrentShamsiMonth()
                val currentYear = getCurrentShamsiYear()
                val currentDay = getCurrentShamsiDay()
                val effectiveOverrides = if (category == "mosque") emptyMap() else cycleOverrides

                val (targetYear, targetMonth) = getSalaryTargetYearMonth(
                    cycleOverrides = effectiveOverrides,
                    currentYear = currentYear,
                    currentMonth = currentMonth,
                    currentDay = currentDay
                )

                val relevantPayments = allPayments.filter {
                    it.shamsiMonth == targetMonth && it.shamsiYear == targetYear && it.category == category
                }

                val categoryPayments = allPayments.filter { it.category == category }

                val activePersons = persons
                    .asSequence()
                    .filter { !it.isArchived && it.category == category }
                    .sortedWith(compareBy({ it.displayOrder }, { it.createdAt }))
                    .toList()

                val uiModels = activePersons.map { person ->
                    val hasPaid = relevantPayments.any { it.personId == person.id }

                    val personCyclePayments = categoryPayments.filter {
                        it.personId == person.id && isTimestampInCurrentCycle(
                            rawTimestamp = if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp,
                            cycleOverrides = effectiveOverrides
                        )
                    }
                    val latestPayment = personCyclePayments.maxByOrNull { if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp }
                    val lastPaymentTime = latestPayment?.let { if ((it.createdAt ?: 0L) > 0L) it.createdAt!! else it.timestamp }
                    val lastPaymentAmount = if (personCyclePayments.isNotEmpty()) personCyclePayments.sumOf { it.amount } else null
                    
                    val unpaidResult = if (category == "mosque" || person.isAnonymous) {
                        Triple(0, 0.0, emptyList<String>() to emptyList())
                    } else {
                        // Salary logic
                        val debtYear = targetYear
                        val debtStartMonth = when {
                            person.startYear > debtYear -> targetMonth + 1
                            person.startYear == debtYear -> person.startMonth
                            else -> 1
                        }

                        val unpaid = if (debtStartMonth <= targetMonth) {
                            (debtStartMonth..targetMonth).filter { m ->
                                allPayments.none {
                                    it.personId == person.id &&
                                        it.shamsiYear == debtYear &&
                                        it.shamsiMonth == m &&
                                        it.category == category
                                }
                            }
                        } else {
                            emptyList()
                        }
                        val amountPerMonth = if (person.monthlyCommitment > 0) person.monthlyCommitment else defaultPaymentAmount
                        Triple(unpaid.size, unpaid.size * amountPerMonth, unpaid.map { getPersianMonthName(it) } to unpaid)
                    }

                    val (debtCount, totalDebtAmount, unpaidData) = unpaidResult
                    val (unpaidMonthsNames, unpaidMonths) = unpaidData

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
                        debtCount = debtCount,
                        totalDebtAmount = totalDebtAmount,
                        phoneNumber = person.phoneNumber,
                        isAnonymous = person.isAnonymous,
                        monthlyCommitment = person.monthlyCommitment,
                        unpaidMonthsNames = unpaidMonthsNames,
                        unpaidMonths = unpaidMonths,
                        needsSync = person.needsSync,
                        lastPaymentTime = lastPaymentTime,
                        lastPaymentAmount = lastPaymentAmount
                    )
                }

                // محاسبه گزارشات مالی جامع
                val personsMap = persons.associateBy { it.id }
                val totalAllTimeIncome = categoryPayments.sumOf { it.amount }
                val cycleReportsList = CycleReportCalculator.buildCycleReports(
                    categoryPayments = categoryPayments,
                    personsMap = personsMap,
                    category = category,
                    cycleOverrides = effectiveOverrides
                )

                updateDashboard(
                    totalPersonCount = uiModels.size,
                    paymentsThisMonth = relevantPayments,
                    categoryPayments = categoryPayments,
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

                val monthlyReportsList = categoryPayments
                    .groupBy { Pair(it.shamsiYear, it.shamsiMonth) }
                    .entries
                    .sortedWith(compareByDescending<Map.Entry<Pair<Int, Int>, List<PaymentRecord>>> { it.key.first }.thenByDescending { it.key.second })
                    .map { (yearMonth, paymentGroup) ->
                        val (year, month) = yearMonth
                        val totalAmount = paymentGroup.sumOf { it.amount }
                        val payerNames = paymentGroup.mapNotNull { payment ->
                            personsMap[payment.personId]?.let { person ->
                                if (person.isAnonymous && category == "mosque") "خیر ناشناس (${person.name})" else person.name
                            }
                        }.distinct()

                        MonthlyFinancialReport(
                            year = year,
                            month = month,
                            monthName = getPersianMonthName(month),
                            totalAmount = totalAmount,
                            paymentCount = paymentGroup.size,
                            payerNames = payerNames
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

                val archivedPersons = persons.filter { it.isArchived && it.category == category }.map { person ->
                    val displayName = if (person.isAnonymous && category == "mosque") {
                        "خیر ناشناس (${person.name})"
                    } else {
                        person.name
                    }
                    PersonUiModel(
                        id = person.id,
                        name = displayName,
                        hasPaidThisMonth = false,
                        displayOrder = person.displayOrder,
                        createdAt = person.createdAt,
                        isAnonymous = person.isAnonymous,
                        needsSync = person.needsSync
                    )
                }

                PersonListUiState(
                    unpaidPersons = filteredUnpaid,
                    paidPersons = filteredPaid,
                    archivedPersons = archivedPersons,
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

    fun onAddPersonClicked() { _showAddPersonDialog.value = true }
    fun onDismissAddPersonDialog() { _showAddPersonDialog.value = false }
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
                        val finalName = if (event.isAnonymous && event.name.isBlank()) "ناشناس" else event.name
                        
                        val isDuplicate = !event.isAnonymous && persons.any {
                            it.category == _currentCategory.value && it.name.trim().equals(finalName.trim(), ignoreCase = true)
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
                                category = _currentCategory.value,
                                isAnonymous = event.isAnonymous,
                                monthlyCommitment = if (event.isAnonymous) 0.0 else event.monthlyCommitment,
                                startMonth = event.startMonth,
                                startYear = event.startYear,
                                createdAt = System.currentTimeMillis()
                            )
                            localPersonRepository.insertPersonLocally(person)
                            
                            // اگر مبلغ اولیه وارد شده باشد (مخصوصا برای ناشناس)
                            if (event.initialPaymentAmount > 0) {
                                val currentMonth = getCurrentShamsiMonth()
                                val currentYear = getCurrentShamsiYear()
                                val record = createPaymentRecord(
                                    personId = personId,
                                    month = currentMonth,
                                    year = currentYear,
                                    amount = event.initialPaymentAmount,
                                    description = if (event.isAnonymous) "کمک آنی خیر ناشناس" else "پرداخت اولیه"
                                ).copy(category = _currentCategory.value)
                                localPersonRepository.insertPaymentLocally(record)
                            }
                        }
                    }
                }

                is PersonScreenEvent.AddQuickPayment -> {
                    val currentDay = getCurrentShamsiDay()
                    val currentMonth = getCurrentShamsiMonth()
                    val currentYear = getCurrentShamsiYear()
                    val isMosque = _currentCategory.value == "mosque"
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
                    val category = _currentCategory.value

                    val existing = if (!isMosque) {
                        localPersonRepository.getAllPayments().find {
                            it.personId == event.personId && it.shamsiYear == targetYear && it.shamsiMonth == targetMonth && it.category == category
                        }
                    } else null

                    if (existing != null) {
                        val updated = existing.copy(
                            amount = event.amount,
                            description = event.description,
                            paymentMethod = event.paymentMethod,
                            createdAt = existing.createdAt ?: existing.timestamp,
                            timestamp = System.currentTimeMillis()
                        )
                        localPersonRepository.insertPaymentLocally(updated)
                    } else {
                        val record = createPaymentRecord(
                            personId = event.personId,
                            month = targetMonth,
                            year = targetYear,
                            amount = event.amount,
                            description = event.description,
                            paymentMethod = event.paymentMethod
                        ).copy(category = category)
                        localPersonRepository.insertPaymentLocally(record)
                    }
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
                        val finalName = if (event.isAnonymous && event.name.isBlank()) "ناشناس" else event.name
                        val isDuplicate = !event.isAnonymous && persons.any {
                            it.id != event.personId &&
                                it.category == currentPerson.category &&
                                it.name.trim().equals(finalName.trim(), ignoreCase = true)
                        }

                        if (isDuplicate) {
                            _toastMessage.emit("خطا: این نام از قبل وجود دارد.")
                        } else {
                            val updatedPerson = currentPerson.copy(
                                name = finalName,
                                phoneNumber = event.phoneNumber,
                                monthlyCommitment = if (event.isAnonymous) 0.0 else event.monthlyCommitment,
                                startMonth = event.startMonth,
                                startYear = event.startYear,
                                isAnonymous = event.isAnonymous
                            )
                            localPersonRepository.updatePersonLocally(updatedPerson)
                            _toastMessage.emit("اطلاعات شخص با موفقیت بروز شد.")
                        }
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
                    val person = localPersonRepository.getAllPersonsFlow().first().find { it.id == event.personId }
                    val category = person?.category ?: _currentCategory.value
                    val existing = if (category != "mosque") {
                        localPersonRepository.getAllPayments().find {
                            it.personId == event.personId && it.shamsiYear == event.year && it.shamsiMonth == event.month && it.category == category
                        }
                    } else null

                    if (existing != null) {
                        val updated = existing.copy(
                            amount = event.amount,
                            description = event.description,
                            paymentMethod = event.paymentMethod,
                            createdAt = existing.createdAt ?: existing.timestamp,
                            timestamp = System.currentTimeMillis()
                        )
                        localPersonRepository.insertPaymentLocally(updated)
                    } else {
                        val record = createPaymentRecord(
                            personId = event.personId,
                            month = event.month,
                            year = event.year,
                            amount = event.amount,
                            description = event.description,
                            paymentMethod = event.paymentMethod
                        ).copy(category = category)
                        localPersonRepository.insertPaymentLocally(record)
                    }
                }

                is PersonScreenEvent.UpdatePayment -> {
                    val updatedRecord = event.payment.copy(
                        amount = event.newAmount,
                        description = event.newDescription,
                        paymentMethod = event.newPaymentMethod,
                        createdAt = event.payment.createdAt ?: event.payment.timestamp,
                        timestamp = System.currentTimeMillis()
                    )
                    localPersonRepository.insertPaymentLocally(updatedRecord)
                }

                is PersonScreenEvent.DeletePayment -> {
                    val localMatches = if (event.payment.category != "mosque") {
                        localPersonRepository.getAllPayments().filter {
                            it.personId == event.payment.personId &&
                            it.shamsiYear == event.payment.shamsiYear &&
                            it.shamsiMonth == event.payment.shamsiMonth &&
                            it.category == event.payment.category
                        }
                    } else emptyList()

                    val serverMatches = if (event.payment.category != "mosque") {
                        networkRepository.getPaymentsFlow().first().filter {
                            it.personId == event.payment.personId &&
                            it.shamsiYear == event.payment.shamsiYear &&
                            it.shamsiMonth == event.payment.shamsiMonth &&
                            it.category == event.payment.category
                        }
                    } else emptyList()

                    val allIdsToDelete = (localMatches.map { it.id } + serverMatches.map { it.id } + event.payment.id).distinct()

                    allIdsToDelete.forEach { paymentId ->
                        localPersonRepository.deletePaymentLocally(paymentId)
                    }
                    _toastMessage.emit("پرداخت با موفقیت حذف شد")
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
                        val currentMonth = getCurrentShamsiMonth()
                        val currentYear = getCurrentShamsiYear()
                        val currentDateTime = formatTimestampToPersianDateTime(System.currentTimeMillis())
                        val allPayments = localPersonRepository.getAllPayments()

                        event.months.forEach { month ->
                            val monthName = getPersianMonthName(month)
                            val isCurrentMonth = (month == currentMonth) && (event.year == currentYear)
                            val description = if (isCurrentMonth) {
                                "پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
                            } else {
                                "پرداخت برای $monthName در تاریخ $currentDateTime ثبت شد."
                            }

                            val existing = if (category != "mosque") {
                                allPayments.find {
                                    it.personId == event.personId && it.shamsiYear == event.year && it.shamsiMonth == month && it.category == category
                                }
                            } else null

                            if (existing != null) {
                                val updated = existing.copy(
                                    amount = event.amount,
                                    description = description,
                                    paymentMethod = event.paymentMethod,
                                    createdAt = existing.createdAt ?: existing.timestamp,
                                    timestamp = System.currentTimeMillis()
                                )
                                localPersonRepository.insertPaymentLocally(updated)
                            } else {
                                val record = createPaymentRecord(
                                    personId = event.personId,
                                    month = month,
                                    year = event.year,
                                    amount = event.amount,
                                    description = description,
                                    paymentMethod = event.paymentMethod
                                ).copy(category = category)
                                localPersonRepository.insertPaymentLocally(record)
                            }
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
        totalPersonCount: Int,
        paymentsThisMonth: List<PaymentRecord>,
        categoryPayments: List<PaymentRecord>,
        cycleReports: List<CycleFinancialReport>,
        cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap()
    ) {
        val paidCount = paymentsThisMonth.map { it.personId }.distinct().size
        val totalIncome = paymentsThisMonth.sumOf { it.amount }
        val cyclePayments = categoryPayments.filter { payment ->
            val time = if ((payment.createdAt ?: 0L) > 0L) payment.createdAt!! else payment.timestamp
            isTimestampInCurrentCycle(time, cycleOverrides = cycleOverrides)
        }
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
            totalCycleIncome = totalCycleIncome,
            previousCycleIncome = prevCycleReport?.totalAmount ?: 0.0,
            previousCycleTitle = prevCycle.formatTitle(cycleOverrides),
            progress = progress
        )
    }

    private fun createPaymentRecord(
        personId: String,
        month: Int,
        year: Int,
        amount: Double,
        description: String,
        paymentMethod: String = PaymentMethod.POS.code
    ): PaymentRecord {
        val now = System.currentTimeMillis()
        return PaymentRecord(
            personId = personId,
            amount = amount,
            shamsiYear = year,
            shamsiMonth = month,
            timestamp = now,
            createdAt = now,
            description = description,
            paymentMethod = paymentMethod
        )
    }
}
