package com.oqba26.monthlypaymentapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.oqba26.monthlypaymentapp.ui.components.AddNewPersonDialog
import com.oqba26.monthlypaymentapp.ui.components.AppSearchBar
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiDay
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.getSalaryTargetYearMonth
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import com.oqba26.monthlypaymentapp.viewmodel.ContactViewModel
import com.oqba26.monthlypaymentapp.viewmodel.PersonListType
import com.oqba26.monthlypaymentapp.viewmodel.PersonScreenEvent
import com.oqba26.monthlypaymentapp.viewmodel.PersonUiModel
import com.oqba26.monthlypaymentapp.viewmodel.PersonViewModel
import org.burnoutcrew.reorderable.ReorderableItem
import org.burnoutcrew.reorderable.detectReorderAfterLongPress
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable

@OptIn(ExperimentalMaterialApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PaidListScreen(
    viewModel: PersonViewModel,
    contactViewModel: ContactViewModel = hiltViewModel(),
    navController: NavController,
    selectedSubTab: Int = 0,
    onSubTabChange: (Int) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val defaultPaymentAmount by viewModel.defaultPaymentAmountFlow.collectAsState(initial = 0.0)
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isAddPersonDialogShown by viewModel.showAddPersonDialog.collectAsState()
    val addPersonAsNonCommitted by viewModel.addPersonAsNonCommitted.collectAsState()
    val personForPaymentDialog by viewModel.personForPaymentDialog.collectAsState()
    val salaryCycleOverrides by viewModel.salaryCycleOverrides.collectAsState()

    val personToArchive = remember { mutableStateOf<PersonUiModel?>(null) }
    val personForBulkPayment = remember { mutableStateOf<PersonUiModel?>(null) }

    val state = rememberReorderableLazyListState(
        onMove = { from, to ->
            if (searchQuery.isBlank()) {
                viewModel.onEvent(PersonScreenEvent.MovePersonNew(from.index, to.index, PersonListType.PAID))
            }
        },
        onDragEnd = { _, _ ->
            if (searchQuery.isBlank()) {
                viewModel.onEvent(PersonScreenEvent.CommitReorder(PersonListType.PAID))
            }
        }
    )

    @OptIn(ExperimentalMaterialApi::class)
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = { viewModel.onEvent(PersonScreenEvent.RefreshData) }
    )

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pullRefresh(pullRefreshState)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                SecondaryTabRow(selectedTabIndex = selectedSubTab) {
                    Tab(
                        selected = selectedSubTab == 0,
                        onClick = { onSubTabChange(0) },
                        text = {
                            Text(
                                text = "متعهدین (${uiState.paidPersons.size.toString().toPersianDigits()})",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = selectedSubTab == 1,
                        onClick = { onSubTabChange(1) },
                        text = {
                            Text(
                                text = "غیرمتعهد (${uiState.nonCommittedPersons.size.toString().toPersianDigits()})",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                }

                AppSearchBar(
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )

                if (selectedSubTab == 0) {
                    LazyColumn(
                        state = state.listState,
                        modifier = Modifier.reorderable(state)
                    ) {
                        itemsIndexed(uiState.paidPersons, key = { _, person -> person.id }) { index, person ->
                            ReorderableItem(state, key = person.id) { _ ->
                                val rowDragModifier = if (searchQuery.isBlank()) Modifier.detectReorderAfterLongPress(state) else Modifier
                                Row(modifier = rowDragModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        PersonListItem(
                                            person = person,
                                            index = index + 1,
                                            listType = PersonListType.PAID,
                                            onPersonClick = { navController.navigate("person_detail/${person.id}") },
                                            onQuickPayClick = { },
                                            onArchiveClick = { personToArchive.value = it },
                                            onSmsClick = { contactViewModel.sendSmsReminder(it) },
                                            onDebtClick = { personForBulkPayment.value = it }
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                            }
                        }
                    }
                } else {
                    if (uiState.nonCommittedPersons.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "هنوز شخص غیرمتعهدی ثبت نشده است.\nبرای افزودن (با نام یا ناشناس) دکمه + بالا را بزنید.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(uiState.nonCommittedPersons, key = { _, person -> person.id }) { index, person ->
                                PersonListItem(
                                    person = person,
                                    index = index + 1,
                                    listType = PersonListType.PAID,
                                    isNonCommittedList = true,
                                    onPersonClick = { navController.navigate("person_detail/${person.id}") },
                                    onQuickPayClick = { viewModel.onQuickPayClicked(it) },
                                    onArchiveClick = { personToArchive.value = it },
                                    onSmsClick = { },
                                    onDebtClick = { }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                            }
                        }
                    }
                }
            }

            PullRefreshIndicator(
                refreshing = isRefreshing,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        personForBulkPayment.value?.let { person: PersonUiModel ->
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
                    personForBulkPayment.value = null
                },
                onDismiss = { personForBulkPayment.value = null }
            )
        }

        if (isAddPersonDialogShown) {
            AddNewPersonDialog(
                isMosqueCategory = false,
                initialIsNonCommitted = addPersonAsNonCommitted || selectedSubTab == 1,
                allowNonCommittedToggle = true,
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
                onSearchContact = { name -> contactViewModel.findSimilarContacts(name) }
            )
        }

        personForPaymentDialog?.let { person ->
            val currentDay = getCurrentShamsiDay()
            val currentMonth = getCurrentShamsiMonth()
            val targetMonth = getSalaryTargetYearMonth(
                cycleOverrides = salaryCycleOverrides,
                currentMonth = currentMonth,
                currentDay = currentDay
            ).second
            val monthName = getPersianMonthName(targetMonth)
            val initialTimestamp = remember(person.id) { System.currentTimeMillis() }
            val currentDateTime = formatTimestampToPersianDateTime(initialTimestamp)
            val initialDesc = if (targetMonth == currentMonth) {
                "پرداخت غیرمتعهد برای ماه جاری در تاریخ $currentDateTime ثبت شد."
            } else {
                "پرداخت غیرمتعهد برای $monthName در تاریخ $currentDateTime ثبت شد."
            }
            AddPaymentDialog(
                personName = person.name,
                defaultAmount = 0.0,
                commitmentAmount = 0.0,
                initialDescription = initialDesc,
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

        personToArchive.value?.let { person ->
            Dialog(onDismissRequest = { personToArchive.value = null }) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(24.dp)) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(text = "انتقال به آرشیو", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(text = "آیا از انتقال ${person.name} به آرشیو مطمئن هستید؟", style = MaterialTheme.typography.bodyMedium)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = {
                                    viewModel.onEvent(PersonScreenEvent.ArchivePerson(person.id))
                                    personToArchive.value = null
                                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) {
                                    Text("آرشیو")
                                }
                                Button(onClick = { personToArchive.value = null }) { Text("لغو") }
                            }
                        }
                    }
                }
            }
        }
    }
}
