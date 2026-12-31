package com.oqba26.monthlypaymentapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.oqba26.monthlypaymentapp.data.model.PaymentCategory
import com.oqba26.monthlypaymentapp.data.provider.DailyBalanceAndReconciliation
import com.oqba26.monthlypaymentapp.ui.components.*
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDate
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiDay
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.getSalaryTargetYearMonth
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import com.oqba26.monthlypaymentapp.viewmodel.CycleFinancialReport
import com.oqba26.monthlypaymentapp.viewmodel.CyclePaymentDetail
import com.oqba26.monthlypaymentapp.viewmodel.CyclePersonGroup
import com.oqba26.monthlypaymentapp.viewmodel.DashboardUiModel
import com.oqba26.monthlypaymentapp.viewmodel.FinancialReportData
import com.oqba26.monthlypaymentapp.viewmodel.PersonListType
import com.oqba26.monthlypaymentapp.viewmodel.PersonScreenEvent
import com.oqba26.monthlypaymentapp.viewmodel.PersonUiModel
import com.oqba26.monthlypaymentapp.viewmodel.PersonViewModel
import com.oqba26.monthlypaymentapp.viewmodel.ContactViewModel
import org.burnoutcrew.reorderable.ReorderableItem
import org.burnoutcrew.reorderable.detectReorderAfterLongPress
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun PersonScreen(
    viewModel: PersonViewModel,
    contactViewModel: ContactViewModel = hiltViewModel(),
    navController: NavController,
    onOpenNonCommitted: (() -> Unit)? = null,
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val dashboardData by viewModel.dashboardData.collectAsState()
    val financialReportData by viewModel.financialReportData.collectAsState()
    val showFinancialReportDialog by viewModel.showFinancialReportDialog.collectAsState()
    val financialReportInitialTab by viewModel.financialReportInitialTab.collectAsState()
    val defaultPaymentAmount by viewModel.defaultPaymentAmountFlow.collectAsState(initial = 0.0)
    val cardNumbers by viewModel.cardNumbersFlow.collectAsState(initial = emptyList())
    val personForPaymentDialog by viewModel.personForPaymentDialog.collectAsState()
    val contactState by contactViewModel.uiState.collectAsState()
    
    val personForSmsDialog = contactState.personForSmsDialog
    
    val isAddPersonDialogShown by viewModel.showAddPersonDialog.collectAsState()
    val addPersonAsNonCommitted by viewModel.addPersonAsNonCommitted.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val currentCategory by viewModel.currentCategory.collectAsState()
    val dailyReconciliation by viewModel.dailyReconciliation.collectAsState()
    val showDailyReconciliationDialog by viewModel.showDailyReconciliationDialog.collectAsState()

    var personToArchive by remember { mutableStateOf<PersonUiModel?>(null) }
    var personForBulkPayment by remember { mutableStateOf<PersonUiModel?>(null) }

    val reorderableState = rememberReorderableLazyListState(
        onMove = { from, to ->
            if (searchQuery.isBlank()) {
                val headerOffset = if (currentCategory == "mosque") 1 else 0
                val fromIdx = from.index - headerOffset
                val toIdx = to.index - headerOffset
                
                if (fromIdx in uiState.unpaidPersons.indices && toIdx in uiState.unpaidPersons.indices) {
                    viewModel.onEvent(
                        PersonScreenEvent.MovePersonNew(
                            fromIndex = fromIdx,
                            toIndex = toIdx,
                            listType = PersonListType.UNPAID
                        )
                    )
                }
            }
        },
        onDragEnd = { _, _ ->
            if (searchQuery.isBlank()) {
                viewModel.onEvent(PersonScreenEvent.CommitReorder(PersonListType.UNPAID))
            }
        }
    )

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = { viewModel.onEvent(PersonScreenEvent.RefreshData) }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DashboardCard(
                    data = dashboardData,
                    financialReportData = financialReportData,
                    isMosqueCategory = (currentCategory == "mosque"),
                    dailyReconciliation = dailyReconciliation,
                    onOpenDailyReconciliation = { viewModel.onShowDailyReconciliation() },
                    onOpenCycleReports = { viewModel.onShowFinancialReport(initialTab = 1) },
                    onOpenNonCommitted = onOpenNonCommitted
                )

                AppSearchBar(
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            LazyColumn(
                state = reorderableState.listState,
                modifier = Modifier
                    .fillMaxSize()
                    .reorderable(reorderableState)
            ) {
                if (currentCategory == "mosque" && uiState.unpaidPersons.isNotEmpty()) {
                    item {
                        Text(
                            text = "لیست خیرین",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                itemsIndexed(uiState.unpaidPersons, key = { _, person -> person.id }) { index, person ->
                    ReorderableItem(reorderableState, key = person.id) { isDragging ->
                        val elevation = animateFloatAsState(if (isDragging) 8f else 0f, label = "").value
                        
                        PersonListItem(
                            person = person,
                            index = index + 1,
                            isSelectionMode = isSelectionMode,
                            isSelected = selectedIds.contains(person.id),
                            reorderableState = reorderableState,
                            modifier = Modifier.graphicsLayer(translationY = elevation),
                            onPersonClick = {
                                if (isSelectionMode) {
                                    viewModel.onEvent(PersonScreenEvent.ToggleSelection(person.id))
                                } else {
                                    navController.navigate("person_detail/${person.id}")
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) {
                                    viewModel.onEvent(PersonScreenEvent.ToggleSelection(person.id))
                                }
                            },
                            onQuickPayClick = { viewModel.onQuickPayClicked(it) },
                            onArchiveClick = { selectedPerson ->
                                personToArchive = selectedPerson
                            },
                            onSmsClick = { selectedPerson ->
                                contactViewModel.onSmsClicked(selectedPerson)
                            },
                            onDebtClick = { selectedPerson ->
                                personForBulkPayment = selectedPerson
                            }
                        )
                    }
                }

                if (currentCategory == "mosque" && uiState.paidPersons.isNotEmpty()) {
                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp), thickness = 0.5.dp)
                        Text(
                            text = "لیست تسویه شدگان",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    itemsIndexed(uiState.paidPersons, key = { _, person -> person.id }) { index, person ->
                        PersonListItem(
                            person = person,
                            index = index + 1 + uiState.unpaidPersons.size,
                            isSelectionMode = isSelectionMode,
                            isSelected = selectedIds.contains(person.id),
                            onPersonClick = {
                                if (isSelectionMode) {
                                    viewModel.onEvent(PersonScreenEvent.ToggleSelection(person.id))
                                } else {
                                    navController.navigate("person_detail/${person.id}")
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) {
                                    viewModel.onEvent(PersonScreenEvent.ToggleSelection(person.id))
                                }
                            },
                            onQuickPayClick = { },
                            onArchiveClick = { selectedPerson ->
                                personToArchive = selectedPerson
                            },
                            onSmsClick = { selectedPerson ->
                                contactViewModel.onSmsClicked(selectedPerson)
                            },
                            onDebtClick = { selectedPerson ->
                                personForBulkPayment = selectedPerson
                            }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(60.dp)) }
            }
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Dialogs
    personForPaymentDialog?.let { person ->
        val currentCategory by viewModel.currentCategory.collectAsState()
        val salaryCycleOverrides by viewModel.salaryCycleOverrides.collectAsState()
        val isMosque = currentCategory == "mosque"
        val currentDay = getCurrentShamsiDay()
        val currentMonth = getCurrentShamsiMonth()
        val targetMonth = if (isMosque) {
            currentMonth
        } else {
            getSalaryTargetYearMonth(
                cycleOverrides = salaryCycleOverrides,
                currentMonth = currentMonth,
                currentDay = currentDay
            ).second
        }

        val monthName = getPersianMonthName(targetMonth)
        val initialTimestamp = remember(person.id) { System.currentTimeMillis() }
        val currentDateTime = formatTimestampToPersianDateTime(initialTimestamp)
        
        val isCurrentMonth = targetMonth == currentMonth
        val initialDesc = if (isMosque) {
            "پرداخت کمک به مسجد در تاریخ $currentDateTime ثبت شد."
        } else if (isCurrentMonth) {
            "پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
        } else {
            "پرداخت برای $monthName در تاریخ $currentDateTime ثبت شد."
        }

        val commitment = if (person.monthlyCommitment > 0) person.monthlyCommitment else defaultPaymentAmount
        val targetAmount = if (!isMosque && person.currentMonthRemainingAmount > 0.0) {
            person.currentMonthRemainingAmount
        } else {
            commitment
        }
        val effectiveInitialDesc = if (!isMosque && person.currentMonthPaidAmount > 0.0 && person.currentMonthRemainingAmount > 0.0) {
            if (isCurrentMonth) {
                "تکمیل پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
            } else {
                "تکمیل پرداخت برای $monthName در تاریخ $currentDateTime ثبت شد."
            }
        } else {
            initialDesc
        }
        AddPaymentDialog(
            personName = person.name,
            defaultAmount = targetAmount,
            commitmentAmount = if (isMosque) 0.0 else targetAmount,
            initialDescription = effectiveInitialDesc,
            initialTimestampMillis = initialTimestamp,
            onScanReceipt = { file -> viewModel.scanReceipt(file) },
            onConfirm = { amount, description, paymentMethod, receiptAttachment, paymentTimestamp ->
                viewModel.onEvent(
                    PersonScreenEvent.AddQuickPayment(
                        personId = person.id,
                        amount = amount,
                        description = description,
                        paymentMethod = paymentMethod,
                        receiptAttachment = receiptAttachment,
                        paymentTimestamp = paymentTimestamp
                    )
                )
                viewModel.onDismissPaymentDialog()
            },
            onDismiss = { viewModel.onDismissPaymentDialog() }
        )
    }

    personForSmsDialog?.let { person ->
        SelectCardDialog(
            cardNumbers = cardNumbers,
            onCardSelected = { card ->
                contactViewModel.sendSmsReminder(person, card)
                contactViewModel.onDismissSmsDialog()
            },
            onDismiss = { contactViewModel.onDismissSmsDialog() }
        )
    }

    if (isAddPersonDialogShown) {
        val currentCategory by viewModel.currentCategory.collectAsState()
        AddNewPersonDialog(
            isMosqueCategory = currentCategory == "mosque",
            initialIsNonCommitted = addPersonAsNonCommitted,
            allowNonCommittedToggle = currentCategory != "mosque",
            onConfirm = { name, phone, isAnon, commitment, month, year, initialPayment, initialPaymentMethod, isNonCommitted ->
                viewModel.onEvent(
                    PersonScreenEvent.AddPerson(
                        name = name,
                        phoneNumber = phone,
                        isAnonymous = isAnon,
                        monthlyCommitment = commitment,
                        startMonth = month,
                        startYear = year,
                        initialPaymentAmount = initialPayment,
                        initialPaymentMethod = initialPaymentMethod,
                        isNonCommitted = isNonCommitted
                    )
                )
                viewModel.onDismissAddPersonDialog()
            },
            onDismiss = { viewModel.onDismissAddPersonDialog() },
            onSearchContact = { name ->
                contactViewModel.findSimilarContacts(name)
            }
        )
    }

    personToArchive?.let { person ->
        ArchiveConfirmationDialog(
            personName = person.name,
            onConfirm = {
                viewModel.onEvent(PersonScreenEvent.ArchivePerson(person.id))
                personToArchive = null
            },
            onDismiss = { personToArchive = null }
        )
    }

    personForBulkPayment?.let { person: PersonUiModel ->
        val currentCategory by viewModel.currentCategory.collectAsState()
        val isMosque = currentCategory == "mosque"
        val commitment = if (person.monthlyCommitment > 0) person.monthlyCommitment else defaultPaymentAmount
        BulkPaymentDialog(
            availablePeriods = person.unpaidPeriods,
            defaultAmount = commitment,
            commitmentAmount = if (isMosque) 0.0 else commitment,
            periodRemainingAmounts = person.unpaidPeriodRemainingAmounts,
            periodCommitmentAmounts = person.unpaidPeriodCommitmentAmounts,
            onScanReceipt = { file -> viewModel.scanReceipt(file) },
            onConfirm = { periodAmounts: Map<Int, Double>, paymentMethod: String, receiptAttachment ->
                viewModel.onEvent(
                    PersonScreenEvent.AddBulkPayments(
                        personId = person.id,
                        months = emptyList(),
                        year = 0,
                        amount = commitment,
                        paymentMethod = paymentMethod,
                        periodAmounts = periodAmounts,
                        receiptAttachment = receiptAttachment
                    )
                )
                personForBulkPayment = null
            },
            onDismiss = { personForBulkPayment = null }
        )
    }

    if (showFinancialReportDialog) {
        FinancialReportDialog(
            data = financialReportData,
            initialTab = financialReportInitialTab,
            isMosqueCategory = currentCategory == "mosque",
            onDismiss = { viewModel.onDismissFinancialReport() }
        )
    }

    if (showDailyReconciliationDialog && currentCategory != "mosque") {
        DailyReconciliationDialog(
            data = dailyReconciliation,
            onRefreshBank = { viewModel.refreshPayamHesabIncomes() },
            onDismiss = { viewModel.onDismissDailyReconciliation() }
        )
    }
}

// دیالوگ‌های این صفحه به کامپوننت اختصاصی ui.components.PersonDialogs منتقل شدند.

@Composable
fun DashboardCard(
    data: DashboardUiModel,
    financialReportData: FinancialReportData,
    isMosqueCategory: Boolean = false,
    dailyReconciliation: DailyBalanceAndReconciliation = DailyBalanceAndReconciliation(),
    onOpenDailyReconciliation: () -> Unit = {},
    onOpenCycleReports: () -> Unit = {},
    onOpenNonCommitted: (() -> Unit)? = null
) {
    val animatedProgress by animateFloatAsState(
        targetValue = data.progress,
        animationSpec = tween(durationMillis = 1000),
        label = "ProgressAnimation"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("وضعیت پرداخت‌های ماه جاری", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("باقیمانده: ${(data.totalCount - data.paidCount).toString().toPersianDigits()}", style = MaterialTheme.typography.bodySmall)
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaterialTheme.shapes.medium)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isMosqueCategory) "کمک‌های جمع‌آوری شده ماه جاری" else "حقوق جمع‌آوری شده ماه جاری",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text("${formatNumberAsPersian(data.totalIncome)} تومان", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            }
            if (!isMosqueCategory && data.nonCommittedMonthIncome > 0.0) {
                Text(
                    text = "متعهدین: ${formatNumberAsPersian(data.totalIncome - data.nonCommittedMonthIncome)} • غیرمتعهد: ${formatNumberAsPersian(data.nonCommittedMonthIncome)} تومان",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenCycleReports() }
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isMosqueCategory) "کمک‌های جمع‌آوری شده دوره جاری" else "حقوق جمع‌آوری شده دوره جاری",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${formatNumberAsPersian(data.totalCycleIncome)} تومان", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "سوابق دوره‌های وصول",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (!isMosqueCategory && data.nonCommittedCycleIncome > 0.0) {
                    Text(
                        text = "دوره جاری — متعهدین: ${formatNumberAsPersian(data.totalCycleIncome - data.nonCommittedCycleIncome)} • غیرمتعهد: ${formatNumberAsPersian(data.nonCommittedCycleIncome)} تومان",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (data.previousCycleTitle.isNotEmpty()) {
                    Text(
                        text = "دوره قبل (${data.previousCycleTitle}): ${formatNumberAsPersian(data.previousCycleIncome)} تومان • لمس برای کل دوره‌ها",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!isMosqueCategory && data.nonCommittedCount > 0 && onOpenNonCommitted != null) {
                Text(
                    text = "افراد غیرمتعهد: ${data.nonCommittedCount.toString().toPersianDigits()} نفر • مشاهده لیست",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onOpenNonCommitted() }
                        .padding(vertical = 2.dp)
                )
            }

            if (financialReportData.totalOverdueDebt > 0 || financialReportData.debtors.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🔴 مجموع بدهی‌های معوقه:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "${formatNumberAsPersian(financialReportData.totalOverdueDebt)} تومان",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (!isMosqueCategory) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDailyReconciliation() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تراز امروز: ${formatNumberAsPersian(dailyReconciliation.todayTotal)} تومان (${dailyReconciliation.todayCount.toString().toPersianDigits()} مورد)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val bankHint = when {
                                dailyReconciliation.hasBankMismatch -> {
                                    val parts = buildList {
                                        if (!dailyReconciliation.isShaparakBalanced) {
                                            add("شاپرک: ${formatNumberAsPersian(kotlin.math.abs(dailyReconciliation.shaparakVsYesterdayPosDiff))} ت")
                                        }
                                        if (!dailyReconciliation.isCardToCardBalanced) {
                                            add("کارت‌به‌کارت: ${formatNumberAsPersian(kotlin.math.abs(dailyReconciliation.cardToCardBankVsAppDiff))} ت")
                                        }
                                    }
                                    "⚠️ مغایرت با پیام‌حساب (${parts.joinToString(" • ")})"
                                }
                                else -> "لمس برای تراز روزانه"
                            }
                            Text(
                                text = bankHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (dailyReconciliation.hasBankMismatch) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        TextButton(onClick = onOpenDailyReconciliation) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("تراز روزانه", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FinancialReportDialog(
    data: FinancialReportData,
    initialTab: Int = 0,
    isMosqueCategory: Boolean = false,
    onDismiss: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📊 گزارش آمار و درآمدهای مالی",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            label = {
                                Text(
                                    text = if (isMosqueCategory) "بر اساس ماه پرداخت" else "بر اساس ماه تعهد",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            label = {
                                Text(
                                    text = "دوره‌های وصول",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("💰 کل درآمدهای تمام زمان‌ها:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text("${formatNumberAsPersian(data.totalAllTimeIncome)} تومان", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("🔴 کل بدهی‌های معوقه فعلی:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                                        Text("${formatNumberAsPersian(data.totalOverdueDebt)} تومان (${data.totalDebtorsCount.toString().toPersianDigits()} نفر)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }

                        if (selectedTab == 0) {
                            if (data.debtors.isNotEmpty()) {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "لیست بدهکاران (${data.totalDebtorsCount.toString().toPersianDigits()} نفر):",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            val debtorNamesText = data.debtors.joinToString("، ") {
                                                "${it.personName} (${formatNumberAsPersian(it.totalDebtAmount)})"
                                            }
                                            Text(
                                                text = debtorNamesText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Column {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text(
                                        text = "تفکیک درآمد ماهانه ماه‌های گذشته",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }

                            if (data.monthlyReports.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("هیچ دریافتی تا کنون ثبت نشده است.", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            } else {
                                items(data.monthlyReports) { report ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${report.monthName} ${report.year.toString().toPersianDigits()}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = MaterialTheme.shapes.small
                                                ) {
                                                    Text(
                                                        text = "${formatNumberAsPersian(report.totalAmount)} تومان (${report.paymentCount.toString().toPersianDigits()} پرداخت)",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }

                                            if (report.payerNames.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "پرداخت‌کنندگان: ${report.payerNames.joinToString("، ")}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text(
                                        text = "جمع واقعی دریافتی هر دوره",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "بر اساس تاریخ ثبت دریافتی (به‌طور پیش‌فرض ۲۸م تا ۲۷م، یا از زمان باز شدن دستی)، بدون در نظر گرفتن اینکه پرداخت بابت کدام ماه بوده است.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (data.cycleReports.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("هیچ دریافتی تا کنون ثبت نشده است.", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            } else {
                                items(
                                    items = data.cycleReports,
                                    key = { "${it.startYear}-${it.startMonth}" }
                                ) { cycle ->
                                    CycleReportCard(cycle = cycle)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CycleReportCard(cycle: CycleFinancialReport) {
    var expanded by remember(cycle.startYear, cycle.startMonth) { mutableStateOf(false) }
    val personGroups = remember(cycle) {
        cycle.personGroups.ifEmpty {
            cycle.details
                .groupBy { it.personId.ifBlank { it.personName } }
                .entries
                .asSequence()
                .map { (groupKey, payments) ->
                    CyclePersonGroup(
                        personId = groupKey,
                        personName = payments.first().personName,
                        totalAmount = payments.sumOf { it.amount },
                        latestTimestampMillis = payments.maxOf { it.timestampMillis },
                        payments = payments
                    )
                }
                .sortedByDescending { it.latestTimestampMillis }
                .toList()
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (cycle.isCurrentCycle) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = cycle.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (cycle.isCurrentCycle) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "جاری",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "بستن جزئیات" else "نمایش جزئیات",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val countSummary = if (personGroups.isNotEmpty() && personGroups.size != cycle.paymentCount) {
                        "${cycle.paymentCount.toString().toPersianDigits()} دریافتی • ${personGroups.size.toString().toPersianDigits()} نفر"
                    } else {
                        "${cycle.paymentCount.toString().toPersianDigits()} دریافتی ثبت‌شده"
                    }
                    Text(
                        text = countSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "${formatNumberAsPersian(cycle.totalAmount)} تومان",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (cycle.nonCommittedTotal > 0.0) {
                    Text(
                        text = "متعهدین: ${formatNumberAsPersian(cycle.committedTotal)} • غیرمتعهد: ${formatNumberAsPersian(cycle.nonCommittedTotal)} تومان",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }

                val methodParts = buildList {
                    if (cycle.posTotal > 0) add("کارتخوان: ${formatNumberAsPersian(cycle.posTotal)}")
                    if (cycle.cardPostBankTotal > 0) add("کارت پست‌بانک: ${formatNumberAsPersian(cycle.cardPostBankTotal)}")
                    if (cycle.cardOtherTotal > 0) add("کارت سایر: ${formatNumberAsPersian(cycle.cardOtherTotal)}")
                    if (cycle.cashTotal > 0) add("نقدی: ${formatNumberAsPersian(cycle.cashTotal)}")
                }
                if (methodParts.isNotEmpty()) {
                    Text(
                        text = methodParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (expanded && personGroups.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    personGroups.forEachIndexed { index, group ->
                        CyclePersonGroupRow(
                            cycleYear = cycle.startYear,
                            cycleMonth = cycle.startMonth,
                            group = group
                        )
                        if (index < personGroups.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CyclePersonGroupRow(
    cycleYear: Int,
    cycleMonth: Int,
    group: CyclePersonGroup
) {
    if (group.payments.size <= 1) {
        val detail = group.payments.firstOrNull() ?: return
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = detail.personName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (detail.isNonCommitted) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "غیرمتعهد",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "بابت ${detail.targetMonthName} ${detail.targetYear.toString().toPersianDigits()} • ${detail.paymentMethod.shortTitle} • ${formatTimestampToPersianDate(detail.timestampMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${formatNumberAsPersian(detail.amount)} ت",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        return
    }

    var personExpanded by remember(cycleYear, cycleMonth, group.personId) { mutableStateOf(false) }
    val summaryText = remember(group.payments) { formatCyclePersonSummary(group.payments) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { personExpanded = !personExpanded }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = group.personName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${group.payments.size.toString().toPersianDigits()} مورد",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${formatNumberAsPersian(group.totalAmount)} ت",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (personExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (personExpanded) "بستن جزئیات شخص" else "نمایش جزئیات شخص",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(visible = personExpanded) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    group.payments.forEachIndexed { idx, detail ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "بابت ${detail.targetMonthName} ${detail.targetYear.toString().toPersianDigits()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${detail.paymentMethod.shortTitle} • ${formatTimestampToPersianDate(detail.timestampMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${formatNumberAsPersian(detail.amount)} ت",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (idx < group.payments.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatCyclePersonSummary(payments: List<CyclePaymentDetail>): String {
    val distinctYears = payments.map { it.targetYear }.distinct()
    val monthsPart = if (distinctYears.size == 1) {
        val monthNames = payments.map { it.targetMonthName }.distinct()
        "بابت ${monthNames.joinToString("، ")} ${distinctYears.first().toString().toPersianDigits()}"
    } else {
        val monthYearLabels = payments.map {
            "${it.targetMonthName} ${it.targetYear.toString().toPersianDigits()}"
        }.distinct()
        "بابت ${monthYearLabels.joinToString("، ")}"
    }
    val methodsPart = payments.map { it.paymentMethod.shortTitle }.distinct().joinToString("، ")
    val distinctDates = payments.map { formatTimestampToPersianDate(it.timestampMillis) }.distinct()
    val datePart = if (distinctDates.size == 1) {
        distinctDates.first()
    } else {
        "${distinctDates.first()} (+${(distinctDates.size - 1).toString().toPersianDigits()} تاریخ)"
    }
    return "$monthsPart • $methodsPart • $datePart"
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PersonListItem(
    person: PersonUiModel,
    index: Int,
    modifier: Modifier = Modifier,
    listType: PersonListType = PersonListType.UNPAID,
    isNonCommittedList: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    reorderableState: org.burnoutcrew.reorderable.ReorderableLazyListState? = null,
    onPersonClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onQuickPayClick: (PersonUiModel) -> Unit,
    onArchiveClick: (PersonUiModel) -> Unit,
    onSmsClick: (PersonUiModel) -> Unit,
    onDebtClick: (PersonUiModel) -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .combinedClickable(
                onClick = onPersonClick,
                onLongClick = onLongClick
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer 
                            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onPersonClick() },
                    modifier = Modifier.padding(end = 8.dp)
                )
            }

            if (listType == PersonListType.PAID && person.hasPaidThisMonth) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Paid",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp).padding(end = 2.dp)
                )
            }

            val dragModifier = if (reorderableState != null && !isSelectionMode) {
                Modifier.detectReorderAfterLongPress(reorderableState)
            } else Modifier

            Text(
                text = "${index.toString().toPersianDigits()} - ",
                style = MaterialTheme.typography.bodyLarge,
                modifier = dragModifier.padding(end = 4.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        person.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Visible
                    )
                    if (isNonCommittedList && person.isAnonymous) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "ناشناس",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (listType == PersonListType.PAID) {
                    person.lastPaymentTime?.let { time ->
                        Text(
                            text = formatTimestampToPersianDateTime(time),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    person.lastPaymentAmount?.let { amount ->
                        Text(
                            text = "مبلغ: ${formatNumberAsPersian(amount)} تومان",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (com.oqba26.monthlypaymentapp.data.model.PaymentMethod.fromCode(person.lastPaymentMethod) == com.oqba26.monthlypaymentapp.data.model.PaymentMethod.POS) {
                        val receiptBadge = when {
                            person.lastPaymentHasVerifiedReceipt -> "✅ رسید تاییدشده"
                            person.lastPaymentHasReceiptImage -> "📎 دارای تصویر رسید"
                            else -> "⚠️ بدون رسید"
                        }
                        val receiptColor = when {
                            person.lastPaymentHasVerifiedReceipt -> androidx.compose.ui.graphics.Color(0xFF2E7D32)
                            person.lastPaymentHasReceiptImage -> MaterialTheme.colorScheme.primary
                            else -> androidx.compose.ui.graphics.Color(0xFFEF6C00)
                        }
                        Text(
                            text = receiptBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = receiptColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else if (!person.hasPaidThisMonth && person.currentMonthPaidAmount > 0.0 && person.currentMonthRemainingAmount > 0.0) {
                    Text(
                        text = "پرداخت ماه جاری: ${formatNumberAsPersian(person.currentMonthPaidAmount)} ت • باقیمانده: ${formatNumberAsPersian(person.currentMonthRemainingAmount)} ت",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (person.debtCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.clickable { onDebtClick(person) }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${formatNumberAsPersian(person.totalDebtAmount)} تومان",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${person.debtCount.toString().toPersianDigits()} ماه بدهکار",
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            if (person.needsSync) {
                Icon(
                    imageVector = Icons.Default.Sync,
                    contentDescription = "Pending Sync",
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(16.dp).padding(horizontal = 2.dp)
                )
            }

            if (listType != PersonListType.PAID || isNonCommittedList) {
                Spacer(Modifier.width(4.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isNonCommittedList) {
                        IconButton(onClick = { onQuickPayClick(person) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Payments, contentDescription = "Pay", tint = MaterialTheme.colorScheme.primary)
                        }
                    } else if (person.hasPaidThisMonth) {
                        Icon(Icons.Filled.Check, contentDescription = "Paid", tint = MaterialTheme.colorScheme.primary)
                    } else {
                        IconButton(onClick = { onQuickPayClick(person) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Payments, contentDescription = "Pay", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    IconButton(onClick = { onArchiveClick(person) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Archive, contentDescription = "Archive", tint = MaterialTheme.colorScheme.secondary)
                    }
                    if (!isNonCommittedList && person.debtCount > 0) {
                        IconButton(onClick = { onSmsClick(person) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Message,
                                contentDescription = "SMS",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer(scaleX = -1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

