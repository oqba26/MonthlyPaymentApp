package com.oqba26.monthlypaymentapp.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.ExpenseType
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.provider.BankProviderStatus
import com.oqba26.monthlypaymentapp.ui.components.AddOrEditExpenseDialog
import com.oqba26.monthlypaymentapp.ui.components.ExpenseReceiptImageDialog
import com.oqba26.monthlypaymentapp.ui.components.ExpenseReconciliationDialog
import com.oqba26.monthlypaymentapp.ui.components.SharedBankAccountConfigDialog
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import com.oqba26.monthlypaymentapp.viewmodel.ContactViewModel
import com.oqba26.monthlypaymentapp.viewmodel.ExpensePeriodFilter
import com.oqba26.monthlypaymentapp.viewmodel.MosqueExpenseViewModel
import com.oqba26.monthlypaymentapp.viewmodel.MosqueExpensesUiState
import com.oqba26.monthlypaymentapp.viewmodel.PersonViewModel
import com.oqba26.monthlypaymentapp.viewmodel.SharedPostBankLiveState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MosqueHubScreen(
    personViewModel: PersonViewModel,
    contactViewModel: ContactViewModel,
    expenseViewModel: MosqueExpenseViewModel,
    navController: NavController,
    selectedMainTab: Int,
    onMainTabChange: (Int) -> Unit,
    selectedExpenseTab: Int,
    onExpenseTabChange: (Int) -> Unit,
) {
    val isOwnerAdmin by expenseViewModel.isOwnerAdmin.collectAsState()

    // اپراتورها فقط لیست دریافتی‌های مسجد را می‌بینند و هیچ دسترسی به بخش خرج‌کردها ندارند.
    if (!isOwnerAdmin) {
        PersonScreen(
            viewModel = personViewModel,
            contactViewModel = contactViewModel,
            navController = navController,
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedMainTab) {
            Tab(
                selected = selectedMainTab == 0,
                onClick = { onMainTabChange(0) },
                text = { Text("دریافتی‌ها (کمک‌ها)", fontWeight = FontWeight.Bold, maxLines = 1) },
            )
            Tab(
                selected = selectedMainTab == 1,
                onClick = { onMainTabChange(1) },
                text = { Text("خرج‌کردها", fontWeight = FontWeight.Bold, maxLines = 1) },
            )
        }

        if (selectedMainTab == 0) {
            PersonScreen(
                viewModel = personViewModel,
                contactViewModel = contactViewModel,
                navController = navController,
            )
        } else {
            MosqueExpensesContent(
                expenseViewModel = expenseViewModel,
                selectedSubTab = selectedExpenseTab,
                onSubTabChange = onExpenseTabChange,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MosqueExpensesContent(
    expenseViewModel: MosqueExpenseViewModel,
    selectedSubTab: Int,
    onSubTabChange: (Int) -> Unit,
) {
    val uiState by expenseViewModel.uiState.collectAsState()
    val reconciliationState by expenseViewModel.reconciliationState.collectAsState()
    val liveBankState by expenseViewModel.sharedPostBankLiveState.collectAsState()
    val isMasterDevice by expenseViewModel.isMasterDevice.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    // بررسی خودکار و فقط‌خواندنی موجودی پست‌بانک و مغایرت، فقط روی دستگاه مدیر ارشد
    LaunchedEffect(isMasterDevice) {
        if (isMasterDevice) {
            expenseViewModel.refreshBankWithdrawals()
        }
    }
    DisposableEffect(lifecycleOwner, isMasterDevice) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isMasterDevice) {
                expenseViewModel.refreshBankWithdrawals()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isMosqueTab = selectedSubTab == 0
    val activeType = if (isMosqueTab) ExpenseType.MOSQUE else ExpenseType.PERSONAL
    val activeList = if (isMosqueTab) uiState.mosqueExpenses else uiState.personalExpenses

    var editingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }
    var deletingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }
    var viewingReceiptExpense by remember { mutableStateOf<ExpenseRecord?>(null) }
    var showReconciliation by remember { mutableStateOf(false) }
    var showSharedBankConfig by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedSubTab) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { onSubTabChange(0) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("خرج مسجد", fontWeight = FontWeight.Bold)
                    }
                },
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { onSubTabChange(1) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Wallet, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("خرج شخصی", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExpenseSummaryCard(
                uiState = uiState,
                isMosqueTab = isMosqueTab,
                showReconciliation = isMasterDevice,
                liveBankState = liveBankState,
                hasBankMismatch = isMasterDevice && reconciliationState.hasMismatch,
                onSelectPeriod = { expenseViewModel.setPeriodFilter(it) },
                onShiftMonth = { expenseViewModel.shiftMonth(it) },
                onRefreshBank = { if (isMasterDevice) expenseViewModel.refreshBankWithdrawals() },
                onEditSharedConfig = { if (isMasterDevice) showSharedBankConfig = true },
                onOpenReconciliation = {
                    if (isMasterDevice) {
                        showReconciliation = true
                        expenseViewModel.refreshBankWithdrawals()
                    }
                },
                onExportCsv = { expenseViewModel.exportCsv(activeType) },
            )

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { expenseViewModel.onSearchQueryChange(it) },
                placeholder = {
                    Text(
                        text = "جست‌وجو در عنوان، بانک یا مرجع...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotBlank()) {
                        IconButton(onClick = { expenseViewModel.onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "پاک کردن")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
        }

        if (activeList.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = if (isMosqueTab) "هنوز خرج‌کردی برای مسجد ثبت نشده است." else "هنوز خرج‌کرد شخصی ثبت نشده است.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(activeList, key = { it.id }) { expense ->
                    ExpenseListItem(
                        expense = expense,
                        onEdit = { editingExpense = expense },
                        onDelete = { deletingExpense = expense },
                        onViewReceipt = { viewingReceiptExpense = expense },
                    )
                }
            }
        }
    }

    editingExpense?.let { exp ->
        AddOrEditExpenseDialog(
            initialExpenseType = exp.expenseType,
            editingExpense = exp,
            onScanReceipt = { file -> expenseViewModel.scanExpenseReceipt(file) },
            onConfirm = { title, amount, type, method, year, month, desc, attachment ->
                expenseViewModel.updateExpense(
                    existing = exp,
                    title = title,
                    amount = amount,
                    expenseType = type,
                    paymentMethod = method,
                    shamsiYear = year,
                    shamsiMonth = month,
                    description = desc,
                    receiptAttachment = attachment,
                )
                editingExpense = null
            },
            onDismiss = { editingExpense = null },
        )
    }

    deletingExpense?.let { exp ->
        ConfirmDeleteDialog(
            title = "حذف خرج‌کرد",
            message = "آیا از حذف «${exp.title}» به مبلغ ${formatNumberAsPersian(exp.amount)} تومان مطمئن هستید؟",
            onConfirm = {
                expenseViewModel.deleteExpense(exp.id)
                deletingExpense = null
            },
            onDismiss = { deletingExpense = null },
        )
    }

    viewingReceiptExpense?.let { exp ->
        ExpenseReceiptImageDialog(
            expense = exp,
            loadImage = { expenseViewModel.ensureLocalReceiptImage(it) },
            onDismiss = { viewingReceiptExpense = null },
        )
    }

    if (showReconciliation && isMasterDevice) {
        ExpenseReconciliationDialog(
            state = reconciliationState,
            onRefreshBank = { expenseViewModel.refreshBankWithdrawals() },
            onDismiss = { showReconciliation = false },
        )
    }

    if (showSharedBankConfig && isMasterDevice) {
        SharedBankAccountConfigDialog(
            currentPersonalShareInitial = liveBankState.config.personalShareInitial,
            currentSalaryHeldInBank = liveBankState.config.salaryHeldInBank,
            isAlreadyConfigured = liveBankState.config.isConfigured,
            latestPostBankBalanceToman = liveBankState.latestBalance?.balanceToman,
            excludedNetToman = liveBankState.excludedNetToman,
            personalNetFromBankToman = liveBankState.personalNetFromBankToman,
            onConfirm = { personal, salary, resetStart ->
                expenseViewModel.saveSharedAccountConfig(personal, salary, resetStart)
                showSharedBankConfig = false
            },
            onDismiss = { showSharedBankConfig = false },
        )
    }
}

@Composable
private fun ExpenseSummaryCard(
    uiState: MosqueExpensesUiState,
    isMosqueTab: Boolean,
    showReconciliation: Boolean,
    liveBankState: SharedPostBankLiveState,
    hasBankMismatch: Boolean,
    onSelectPeriod: (ExpensePeriodFilter) -> Unit,
    onShiftMonth: (Int) -> Unit,
    onRefreshBank: () -> Unit,
    onEditSharedConfig: () -> Unit,
    onOpenReconciliation: () -> Unit,
    onExportCsv: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = uiState.periodFilter == ExpensePeriodFilter.MONTH,
                    onClick = { onSelectPeriod(ExpensePeriodFilter.MONTH) },
                    label = { Text("ماه انتخابی", style = MaterialTheme.typography.labelSmall) },
                )
                FilterChip(
                    selected = uiState.periodFilter == ExpensePeriodFilter.ALL,
                    onClick = { onSelectPeriod(ExpensePeriodFilter.ALL) },
                    label = { Text("همه زمان‌ها", style = MaterialTheme.typography.labelSmall) },
                )
                Spacer(Modifier.weight(1f))
                if (uiState.periodFilter == ExpensePeriodFilter.MONTH) {
                    IconButton(onClick = { onShiftMonth(-1) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "ماه قبل")
                    }
                    Text(
                        text = "${getPersianMonthName(uiState.selectedMonth)} ${uiState.selectedYear.toString().toPersianDigits()}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = { onShiftMonth(1) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "ماه بعد")
                    }
                }
            }

            if (isMosqueTab) {
                SummaryMoneyRow("کمک‌های جمع‌آوری شده مسجد:", uiState.mosqueIncomeTotal, color = Color(0xFF1B5E20))
                SummaryMoneyRow("جمع خرج‌کردهای مسجد:", uiState.mosqueExpenseTotal, color = MaterialTheme.colorScheme.error)
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                val netColor = if (uiState.mosqueNetBalance >= 0) Color(0xFF1B5E20) else MaterialTheme.colorScheme.error
                SummaryMoneyRow("مانده واقعی صندوق مسجد:", uiState.mosqueNetBalance, color = netColor, bold = true)
            } else {
                SummaryMoneyRow("جمع خرج‌کردهای شخصی:", uiState.personalExpenseTotal, color = MaterialTheme.colorScheme.primary, bold = true)
                SummaryMoneyRow("خرج مسجد (جداگانه):", uiState.mosqueExpenseTotal)
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                SummaryMoneyRow("کل خرج از کارت مشترک:", uiState.combinedExpenseTotal, bold = true)
            }

            if (showReconciliation) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "موجودی زنده پست‌بانک (پیام‌حساب)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onEditSharedConfig, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Tune, contentDescription = "تنظیم سهم حساب", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = onRefreshBank, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = "بروزرسانی موجودی", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        val bal = liveBankState.latestBalance
                        if (bal != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "آخرین موجودی پست‌بانک:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = formatTimestampToPersianDateTime(bal.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${formatNumberAsPersian(bal.balanceToman)} تومان",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            SummaryMoneyRow(
                                label = if (liveBankState.config.isConfigured) "سهم شخصی باقی‌مانده:" else "سهم شخصی (تنظیم نشده):",
                                amount = liveBankState.personalShareRemaining,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (liveBankState.personalFromBankCount > 0 || liveBankState.personalNetFromBankToman != 0.0) {
                                SummaryMoneyRow(
                                    label = "شامل تراکنش شخصی در پیام‌حساب (${liveBankState.personalFromBankCount.toString().toPersianDigits()} مورد):",
                                    amount = liveBankState.personalNetFromBankToman,
                                    color = Color(0xFF00695C),
                                )
                            }
                            if (liveBankState.excludedCount > 0 || liveBankState.excludedNetToman != 0.0) {
                                SummaryMoneyRow(
                                    label = "امانی / مساجد دیگر (${liveBankState.excludedCount.toString().toPersianDigits()} مورد):",
                                    amount = liveBankState.excludedNetToman,
                                    color = Color(0xFFE65100),
                                )
                            }
                            if (liveBankState.config.salaryHeldInBank > 0.0) {
                                SummaryMoneyRow(
                                    label = "حقوق مانده در حساب:",
                                    amount = liveBankState.config.salaryHeldInBank,
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                            liveBankState.mosqueRealBankBalance?.let { realMosque ->
                                SummaryMoneyRow(
                                    label = "مانده واقعی متعلق به مسجد:",
                                    amount = realMosque,
                                    color = if (realMosque >= 0) Color(0xFF1B5E20) else MaterialTheme.colorScheme.error,
                                    bold = true,
                                )
                            }
                        } else {
                            val statusMsg = when (liveBankState.balanceStatus) {
                                BankProviderStatus.LOADING -> "در حال خواندن آخرین موجودی پست‌بانک..."
                                BankProviderStatus.NOT_INSTALLED -> "برنامه پیام‌حساب نصب نیست."
                                BankProviderStatus.PERMISSION_DENIED -> "دسترسی امن به پیام‌حساب تأیید نشد."
                                BankProviderStatus.ERROR -> liveBankState.balanceError ?: "خطا در خواندن موجودی پست‌بانک."
                                else -> "برای مشاهده موجودی، دکمه بروزرسانی را بزنید."
                            }
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (liveBankState.todayCombinedPosTotal > 0.0) {
                            Text(
                                text = "در انتظار تسویه شاپرک فردا — حقوق: ${formatNumberAsPersian(liveBankState.todaySalaryPosTotal)} ت • مسجد: ${formatNumberAsPersian(liveBankState.todayMosquePosTotal)} ت",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (showReconciliation) Arrangement.SpaceBetween else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showReconciliation) {
                    TextButton(onClick = onOpenReconciliation) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (hasBankMismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (hasBankMismatch) "تراز کارت (مغایرت!)" else "تراز برداشت کارت",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (hasBankMismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                TextButton(onClick = onExportCsv) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("خروجی CSV", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SummaryMoneyRow(
    label: String,
    amount: Double,
    color: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text("${formatNumberAsPersian(amount)} تومان", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun ExpenseListItem(
    expense: ExpenseRecord,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onViewReceipt: () -> Unit,
) {
    val hasReceiptImage = !expense.receiptImage.isNullOrBlank() || !expense.localReceiptImagePath.isNullOrBlank()
    val methodTitle = PaymentMethod.fromCode(expense.paymentMethod).shortTitle
    val dateText = expense.receiptDateTime?.takeIf { it.isNotBlank() }?.toPersianDigits()
        ?: formatTimestampToPersianDateTime(expense.timestamp)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = expense.title.ifBlank { "خرج‌کرد" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (expense.receiptVerified) {
                        Icon(Icons.Default.Verified, contentDescription = "رسید تأییدشده", tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = "${formatNumberAsPersian(expense.amount)} ت",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$methodTitle • $dateText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasReceiptImage) {
                        IconButton(onClick = onViewReceipt, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Image, contentDescription = "مشاهده رسید", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "ویرایش", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (!expense.description.isNullOrBlank()) {
                Text(
                    text = expense.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
