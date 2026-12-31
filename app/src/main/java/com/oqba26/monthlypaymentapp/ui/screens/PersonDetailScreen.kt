package com.oqba26.monthlypaymentapp.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.oqba26.monthlypaymentapp.utils.PersianNumberVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.oqba26.monthlypaymentapp.viewmodel.ContactViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import com.oqba26.monthlypaymentapp.data.model.PaymentCategory
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.ui.components.AttachReceiptToPaymentsDialog
import com.oqba26.monthlypaymentapp.utils.PersianDigitsTransformation
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import com.oqba26.monthlypaymentapp.viewmodel.ContactMatch
import com.oqba26.monthlypaymentapp.viewmodel.MonthStatus
import com.oqba26.monthlypaymentapp.viewmodel.MonthUiModel
import com.oqba26.monthlypaymentapp.viewmodel.PersonKnownCard
import com.oqba26.monthlypaymentapp.viewmodel.PersonScreenEvent
import com.oqba26.monthlypaymentapp.viewmodel.PersonViewModel

@Composable
fun PersonDetailScreen(
    personId: String,
    viewModel: PersonViewModel,
    contactViewModel: ContactViewModel = hiltViewModel(),
    navController: NavController,
) {
    LaunchedEffect(personId) {
        viewModel.onEvent(PersonScreenEvent.SelectPerson(personId))
    }

    val detailState by viewModel.personDetailState.collectAsState()
    val defaultPaymentAmount by viewModel.defaultPaymentAmountFlow.collectAsState(initial = 0.0)
    val isMosque = detailState.person?.category == PaymentCategory.MOSQUE
    val isNonCommitted = detailState.person?.category == PaymentCategory.SALARY_OTHER
    val isFlexible = isMosque || isNonCommitted
    val isSalaryFamily = detailState.person?.let { PaymentCategory.isSalaryFamily(it.category) } == true

    var expandedMonth by remember { mutableStateOf<Int?>(null) }
    var editingPayment by remember { mutableStateOf<PaymentRecord?>(null) }
    var addingPaymentMonth by remember { mutableStateOf<Int?>(null) }
    var editingPerson by remember { mutableStateOf(value = false) }
    var cardToUnlink by remember { mutableStateOf<PersonKnownCard?>(null) }
    var showAttachReceiptDialog by remember { mutableStateOf(false) }
    var pendingCommitmentTarget by remember { mutableStateOf<Boolean?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        val displayName = detailState.person?.let { p ->
            PaymentCategory.formatPersonDisplayName(p)
        } ?: "..."

        PersonDetailHeader(
            name = displayName,
            onBack = { navController.popBackStack() },
        ) { editingPerson = true }

        if (detailState.person == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            YearSelector(
                year = detailState.selectedYear,
            ) { offset ->
                viewModel.onEvent(PersonScreenEvent.ChangeYear(offset))
            }

            if (isSalaryFamily && detailState.person != null) {
                CommitmentStatusBanner(
                    isCommitted = !isNonCommitted,
                    onToggle = { makeCommitted ->
                        pendingCommitmentTarget = makeCommitted
                    }
                )
            }

            if (detailState.knownCards.isNotEmpty()) {
                KnownCardsBanner(
                    cards = detailState.knownCards,
                    onUnlinkClick = { cardToUnlink = it }
                )
            }

            if (detailState.unverifiedPosPayments.isNotEmpty()) {
                UnverifiedPosBanner(
                    count = detailState.unverifiedPosPayments.size,
                    onAttachClick = { showAttachReceiptDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            LazyColumn(modifier = Modifier.fillMaxSize().padding(bottom = 8.dp)) {
                items(detailState.monthStates) { monthModel ->
                    MonthListItem(
                        month = monthModel,
                        startMonth = detailState.person?.startMonth ?: 1,
                        isMosqueCategory = isFlexible,
                        onHeaderClick = {
                            expandedMonth = if (expandedMonth == monthModel.month) null else monthModel.month
                        },
                        onEditClick = {
                            if (monthModel.status == MonthStatus.PAID) {
                                editingPayment = monthModel.payment
                            } else {
                                addingPaymentMonth = monthModel.month
                            }
                        },
                        onPaymentEditClick = { payment ->
                            editingPayment = payment
                        }
                    )
                }
            }
        }
    }

    val personCommitment = if ((detailState.person?.monthlyCommitment ?: 0.0) > 0) {
        detailState.person!!.monthlyCommitment
    } else defaultPaymentAmount
    val isAnonymousPerson = detailState.person?.isAnonymous == true
    val effectiveCommitmentForSurplus = if (isFlexible || isAnonymousPerson) 0.0 else personCommitment

    editingPayment?.let { payment ->
        val monthStateForEdit = detailState.monthStates.find { it.month == payment.shamsiMonth }
        val otherPaidInMonth = ((monthStateForEdit?.paidAmount ?: payment.amount) - payment.amount).coerceAtLeast(0.0)
        val monthCommitment = if (isFlexible || isAnonymousPerson) {
            0.0
        } else {
            monthStateForEdit?.commitmentAmount?.takeIf { it > 0.0 } ?: effectiveCommitmentForSurplus
        }
        val commitmentForThisRecord = if (monthCommitment > 0.0) {
            (monthCommitment - otherPaidInMonth).coerceAtLeast(0.0)
        } else {
            0.0
        }
        EditPaymentDialog(
            paymentRecord = payment,
            commitmentAmount = commitmentForThisRecord,
            onScanReceipt = { file -> viewModel.scanReceipt(file, excludePaymentId = payment.id) },
            onDownloadReceiptImage = { id, fileName, target -> viewModel.downloadReceiptImage(id, fileName, target) },
            onConfirm = { amount, desc, paymentMethod, receiptAttachment, paymentTimestamp ->
                viewModel.onEvent(
                    PersonScreenEvent.UpdatePayment(
                        payment = payment,
                        newAmount = amount,
                        newDescription = desc,
                        newPaymentMethod = paymentMethod,
                        receiptAttachment = receiptAttachment,
                        paymentTimestamp = paymentTimestamp
                    )
                )
                editingPayment = null
            },
            onDelete = {
                viewModel.onEvent(PersonScreenEvent.DeletePayment(payment))
                editingPayment = null
            },
            onShare = { p ->
                viewModel.shareReceipt(p, detailState.person?.name ?: "")
            },
            onDismiss = {
                editingPayment = null
            }
        )
    }

    // دیالوگ افزودن / تکمیل پرداخت
    addingPaymentMonth?.let { month ->
        val monthName = getPersianMonthName(month)
        val initialTimestamp = remember(month, detailState.selectedYear) { System.currentTimeMillis() }
        val currentDateTime = formatTimestampToPersianDateTime(initialTimestamp)
        val monthModel = detailState.monthStates.find { it.month == month }
        val monthCommitment = monthModel?.commitmentAmount?.takeIf { it > 0.0 } ?: personCommitment
        val isPartial = !isFlexible && !isAnonymousPerson && monthModel?.status == MonthStatus.PARTIAL && monthModel.remainingAmount > 0.0
        val targetAmount = if (isPartial) monthModel.remainingAmount else monthCommitment
        val targetCommitment = if (isFlexible || isAnonymousPerson) 0.0 else targetAmount

        val isCurrentMonth = (month == getCurrentShamsiMonth()) && (detailState.selectedYear == getCurrentShamsiYear())
        val initialDesc = when {
            isMosque -> "پرداخت کمک به مسجد در تاریخ $currentDateTime ثبت شد."
            isNonCommitted && isCurrentMonth -> "پرداخت غیرمتعهد برای ماه جاری در تاریخ $currentDateTime ثبت شد."
            isNonCommitted -> "پرداخت غیرمتعهد برای $monthName در تاریخ $currentDateTime ثبت شد."
            isPartial && isCurrentMonth -> "تکمیل پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
            isPartial -> "تکمیل پرداخت برای $monthName در تاریخ $currentDateTime ثبت شد."
            isCurrentMonth -> "پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
            else -> "پرداخت برای $monthName در تاریخ $currentDateTime ثبت شد."
        }

        AddPaymentDialog(
            personName = detailState.person?.name ?: "",
            defaultAmount = targetAmount,
            commitmentAmount = targetCommitment,
            initialDescription = initialDesc,
            initialTimestampMillis = initialTimestamp,
            onScanReceipt = { file -> viewModel.scanReceipt(file) },
            onConfirm = { amount, description, paymentMethod, receiptAttachment, paymentTimestamp ->
                viewModel.onEvent(
                    PersonScreenEvent.AddPaymentForMonth(
                        personId = personId,
                        month = month,
                        year = detailState.selectedYear,
                        amount = amount,
                        description = description,
                        paymentMethod = paymentMethod,
                        receiptAttachment = receiptAttachment,
                        paymentTimestamp = paymentTimestamp
                    )
                )
                addingPaymentMonth = null
            },
            onDismiss = { addingPaymentMonth = null }
        )
    }

    if (editingPerson) {
        UpdatePersonDialog(
            initialName = detailState.person?.name ?: "",
            initialPhone = detailState.person?.phoneNumber,
            initialCommitment = detailState.person?.monthlyCommitment ?: 0.0,
            initialStartMonth = detailState.person?.startMonth ?: 1,
            initialStartYear = detailState.person?.startYear ?: getCurrentShamsiYear(),
            initialIsAnonymous = detailState.person?.isAnonymous ?: false,
            isMosqueCategory = isMosque,
            isNonCommittedCategory = isNonCommitted,
            onConfirm = { name, phone, commitment, month, year, isAnon ->
                viewModel.onEvent(PersonScreenEvent.UpdatePerson(personId, name, phone, commitment, month, year, isAnon))
                editingPerson = false
            },
            onDelete = {
                viewModel.onEvent(PersonScreenEvent.DeletePerson(personId))
                editingPerson = false
                navController.popBackStack()
            },
            onDismiss = { editingPerson = false },
            onSearchContact = { name ->
                contactViewModel.findSimilarContacts(name)
            }
        )
    }

    pendingCommitmentTarget?.let { makeCommitted ->
        val person = detailState.person
        if (person != null) {
            ToggleCommitmentDialog(
                makeCommitted = makeCommitted,
                currentName = person.name,
                isCurrentlyAnonymous = person.isAnonymous,
                onConfirm = { updatedName, startMonth, startYear ->
                    viewModel.onEvent(
                        PersonScreenEvent.TogglePersonCommitment(
                            personId = person.id,
                            makeCommitted = makeCommitted,
                            updatedName = updatedName,
                            startMonth = startMonth,
                            startYear = startYear
                        )
                    )
                    pendingCommitmentTarget = null
                },
                onDismiss = { pendingCommitmentTarget = null }
            )
        }
    }

    if (showAttachReceiptDialog && detailState.person != null) {
        val uiState by viewModel.uiState.collectAsState()
        AttachReceiptToPaymentsDialog(
            personName = detailState.person!!.name,
            candidatePayments = detailState.unverifiedPosPayments,
            allPaymentsForDuplicateCheck = uiState.payments,
            onScanFile = { file, excludeIds ->
                viewModel.scanReceipt(file, excludePaymentIds = excludeIds)
            },
            onConfirm = { payments, attachment ->
                viewModel.onEvent(
                    PersonScreenEvent.AttachReceiptToPayments(
                        payments = payments,
                        receiptAttachment = attachment,
                    )
                )
                showAttachReceiptDialog = false
            },
            onDismiss = { showAttachReceiptDialog = false },
        )
    }

    cardToUnlink?.let { card ->
        Dialog(onDismissRequest = { cardToUnlink = null }) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "حذف اتصال کارت",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "آیا مطمئن هستید که کارت \u2066${card.displayCard.toPersianDigits()}\u2069 از این شخص جدا شود؟ (پرداخت‌ها و تصاویر رسید حذف نمی‌شوند و فقط تشخیص خودکار این کارت متوقف می‌شود.)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.unlinkKnownCard(personId, card.cardKey)
                                    cardToUnlink = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("حذف اتصال")
                            }
                            OutlinedButton(
                                onClick = { cardToUnlink = null },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("لغو")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnverifiedPosBanner(
    count: Int,
    onAttachClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFF3E0),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = Color(0xFFE65100),
                )
                Text(
                    text = "${count.toString().toPersianDigits()} پرداخت کارتخوان بدون رسید تأییدشده",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBF360C),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAttachClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE65100),
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("پیوست رسید", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun KnownCardsBanner(
    cards: List<PersonKnownCard>,
    onUnlinkClick: (PersonKnownCard) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CreditCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "کارت‌های شناخته‌شده (${cards.size.toString().toPersianDigits()})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            cards.forEach { card ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "\u2066${card.displayCard.toPersianDigits()}\u2069 • ${card.usageCount.toString().toPersianDigits()} پرداخت",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onUnlinkClick(card) }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "حذف اتصال کارت",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonDetailHeader(
    name: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.primary, contentColor = Color.White) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
            }
            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onEdit) {
                Icon(imageVector = Icons.Default.Edit, contentDescription = "ویرایش شخص")
            }
        }
    }
}

@Composable
private fun CommitmentStatusBanner(
    isCommitted: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (isCommitted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isCommitted) "عضو متعهد ماهانه" else "عضو غیرمتعهد (خارج از لیست تعهد)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isCommitted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = if (isCommitted) {
                        "در لیست پرداخت‌نشده‌ها و بدهی ماهانه محاسبه می‌شود"
                    } else {
                        "برای افزودن به لیست متعهدها، این کلید را روشن کنید"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = isCommitted,
                onCheckedChange = onToggle,
            )
        }
    }
}

@Composable
private fun ToggleCommitmentDialog(
    makeCommitted: Boolean,
    currentName: String,
    isCurrentlyAnonymous: Boolean,
    onConfirm: (String?, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentShamsiYear = getCurrentShamsiYear()
    val currentShamsiMonth = getCurrentShamsiMonth()
    var nameInput by remember(currentName, isCurrentlyAnonymous) {
        mutableStateOf(if (isCurrentlyAnonymous && currentName.trim() == "ناشناس") "" else currentName)
    }
    var startYear by remember { mutableIntStateOf(currentShamsiYear) }
    var startMonth by remember { mutableIntStateOf(currentShamsiMonth) }

    val needsRealName = makeCommitted && (isCurrentlyAnonymous || currentName.trim() == "ناشناس")
    val canConfirm = !needsRealName || (nameInput.isNotBlank() && nameInput.trim() != "ناشناس")

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (makeCommitted) "افزودن به لیست متعهدها" else "تغییر به حالت غیرمتعهد",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (makeCommitted) {
                            "این شخص به همراه تمام پرداخت‌ها و رسیدهایش به لیست متعهدها منتقل می‌شود و از تاریخ شروع انتخابی در محاسبه ماهانه قرار می‌گیرد."
                        } else {
                            "این شخص به همراه تمام پرداخت‌ها و رسیدهایش به لیست غیرمتعهد منتقل می‌شود و دیگر به عنوان بدهکار ماهانه نمایش داده نمی‌شود."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (needsRealName) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("نام شخص (برای لیست متعهدها الزامی است)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (makeCommitted) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("تاریخ شروع تعهد:", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    var expandedYear by remember { mutableStateOf(false) }
                                    OutlinedButton(
                                        onClick = { expandedYear = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("سال ${startYear.toString().toPersianDigits()}")
                                    }
                                    DropdownMenu(expanded = expandedYear, onDismissRequest = { expandedYear = false }) {
                                        (currentShamsiYear - 1..currentShamsiYear + 1).forEach { y ->
                                            DropdownMenuItem(
                                                text = { Text(y.toString().toPersianDigits()) },
                                                onClick = { startYear = y; expandedYear = false }
                                            )
                                        }
                                    }
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    var expandedMonth by remember { mutableStateOf(false) }
                                    OutlinedButton(
                                        onClick = { expandedMonth = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(getPersianMonthName(startMonth))
                                    }
                                    DropdownMenu(expanded = expandedMonth, onDismissRequest = { expandedMonth = false }) {
                                        (1..12).forEach { m ->
                                            DropdownMenuItem(
                                                text = { Text(getPersianMonthName(m)) },
                                                onClick = { startMonth = m; expandedMonth = false }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onConfirm(
                                    if (needsRealName) nameInput.trim() else null,
                                    startMonth,
                                    startYear
                                )
                            },
                            enabled = canConfirm,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (makeCommitted) "افزودن به متعهدها" else "تأیید انتقال")
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("لغو")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UpdatePersonDialog(
    initialName: String,
    initialPhone: String?,
    initialCommitment: Double = 0.0,
    initialStartMonth: Int = 1,
    initialStartYear: Int = 1403,
    initialIsAnonymous: Boolean = false,
    isMosqueCategory: Boolean = false,
    isNonCommittedCategory: Boolean = false,
    onConfirm: (String, String, Double, Int, Int, Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onSearchContact: (String) -> List<ContactMatch>,
) {
    var name by remember { mutableStateOf(initialName) }
    var phoneNumber by remember { mutableStateOf(initialPhone ?: "") }
    var monthlyCommitment by remember { mutableStateOf(if (initialCommitment > 0) initialCommitment.toInt().toString() else "") }
    var isAnonymous by remember { mutableStateOf(initialIsAnonymous) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    
    val currentShamsiYear = getCurrentShamsiYear()
    var startMonth by remember { mutableIntStateOf(initialStartMonth) }
    var startYear by remember { mutableIntStateOf(initialStartYear) }
    
    var similarContacts by remember { mutableStateOf<List<ContactMatch>>(emptyList()) }
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val matches = onSearchContact(name)
            if (matches.isNotEmpty()) {
                similarContacts = matches
            } else {
                Toast.makeText(context, "مخاطبی با این نام پیدا نشد", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "دسترسی به مخاطبین داده نشد", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ویرایش اطلاعات شخص",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

                    if (isMosqueCategory || isNonCommittedCategory) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isAnonymous = !isAnonymous },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isAnonymous,
                                onCheckedChange = { isAnonymous = it }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isMosqueCategory) "ثبت به صورت خیر ناشناس" else "ثبت به صورت ناشناس")
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("نام شخص") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides LayoutDirection.Ltr
                        ) {
                            OutlinedTextField(
                                value = phoneNumber,
                                onValueChange = { phoneNumber = it },
                                label = { Text("شماره موبایل") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                visualTransformation = PersianDigitsTransformation(),
                                placeholder = { Text("۰۹---------", textAlign = androidx.compose.ui.text.style.TextAlign.Right) }
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = {
                                if (name.isBlank()) {
                                    Toast.makeText(context, "ابتدا نام را وارد کنید", Toast.LENGTH_SHORT).show()
                                    return@IconButton
                                }
                                when (PackageManager.PERMISSION_GRANTED) {
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) -> {
                                        val matches = onSearchContact(name)
                                        if (matches.isNotEmpty()) {
                                            similarContacts = matches
                                        } else {
                                            Toast.makeText(context, "مخاطبی با این نام پیدا نشد", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    else -> {
                                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "جستجو در مخاطبین")
                        }
                    }

                    if (similarContacts.isNotEmpty()) {
                        Text(
                            "موارد مشابه پیدا شده:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 200.dp)
                        ) {
                            items(similarContacts) { match ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            phoneNumber = match.phoneNumber
                                            similarContacts = emptyList()
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = phoneNumber == match.phoneNumber,
                                        onClick = {
                                            phoneNumber = match.phoneNumber
                                            similarContacts = emptyList()
                                        }
                                    )
                                    Column {
                                        Text(match.nameInContacts, style = MaterialTheme.typography.bodySmall)
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                match.phoneNumber.toPersianDigits(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.Gray
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!isMosqueCategory && !isNonCommittedCategory) {
                        // انتخاب ماه و سال شروع
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("تاریخ شروع تعهد:", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // سال
                                Box(modifier = Modifier.weight(1f)) {
                                    var expandedYear by remember { mutableStateOf(false) }
                                    OutlinedButton(
                                        onClick = { expandedYear = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("سال ${startYear.toString().toPersianDigits()}")
                                    }
                                    DropdownMenu(expanded = expandedYear, onDismissRequest = { expandedYear = false }) {
                                        (currentShamsiYear - 1..currentShamsiYear + 1).forEach { y ->
                                            DropdownMenuItem(
                                                text = { Text(y.toString().toPersianDigits()) },
                                                onClick = { startYear = y; expandedYear = false }
                                            )
                                        }
                                    }
                                }

                                // ماه
                                Box(modifier = Modifier.weight(1f)) {
                                    var expandedMonth by remember { mutableStateOf(false) }
                                    OutlinedButton(
                                        onClick = { expandedMonth = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(getPersianMonthName(startMonth))
                                    }
                                    DropdownMenu(expanded = expandedMonth, onDismissRequest = { expandedMonth = false }) {
                                        (1..12).forEach { m ->
                                            DropdownMenuItem(
                                                text = { Text(getPersianMonthName(m)) },
                                                onClick = { startMonth = m; expandedMonth = false }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                if (isAnonymous || name.isNotBlank()) {
                                    val commitment = if (isMosqueCategory || isNonCommittedCategory) initialCommitment else (monthlyCommitment.toDoubleOrNull() ?: 0.0)
                                    onConfirm(name, phoneNumber, commitment, startMonth, startYear, isAnonymous)
                                }
                            },
                            enabled = isAnonymous || name.isNotBlank()
                        ) {
                            Text("ذخیره تغییرات")
                        }

                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("لغو")
                        }
                    }

                    Button(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("حذف این شخص")
                    }

                    if (showDeleteConfirm) {
                        Dialog(onDismissRequest = { showDeleteConfirm = false }) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Text(text = "حذف شخص", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        Text(text = "آیا از حذف این شخص و تمام پرداخت‌های او مطمئن هستید؟", style = MaterialTheme.typography.bodyMedium)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Button(
                                                onClick = {
                                                    showDeleteConfirm = false
                                                    onDelete()
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                            ) {
                                                Text("حذف")
                                            }
                                            Button(onClick = { showDeleteConfirm = false }) { Text("لغو") }
                                        }
                                    }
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
fun YearSelector(year: Int, onYearChange: (Int) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IconButton(onClick = { onYearChange(-1) }) {
                Icon(imageVector = Icons.Default.ChevronRight, contentDescription = "سال قبل")
            }
            Text(
                text = "سال ${year.toString().toPersianDigits()}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            IconButton(onClick = { onYearChange(1) }) {
                Icon(imageVector = Icons.Default.ChevronLeft, contentDescription = "سال بعد")
            }
        }
    }
}

@Composable
fun MonthListItem(
    month: MonthUiModel,
    startMonth: Int,
    isMosqueCategory: Boolean = false,
    onHeaderClick: () -> Unit,
    onEditClick: () -> Unit,
    onPaymentEditClick: (PaymentRecord) -> Unit = {},
) {
    val context = LocalContext.current
    val containerColor = when (month.status) {
        MonthStatus.PAID -> MaterialTheme.colorScheme.primaryContainer
        MonthStatus.PARTIAL -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
        MonthStatus.AVAILABLE -> MaterialTheme.colorScheme.surface
        MonthStatus.NOT_COMMITTED -> if (isMosqueCategory) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clickable {
                when (month.status) {
                    MonthStatus.PAID -> onHeaderClick()
                    MonthStatus.PARTIAL, MonthStatus.AVAILABLE -> onEditClick()
                    MonthStatus.NOT_COMMITTED -> {
                        if (isMosqueCategory) {
                            onEditClick()
                        } else {
                            val monthName = getPersianMonthName(startMonth)
                            Toast.makeText(
                                context,
                                "ماه‌های قبل از $monthName ماه جزو تعهدات این فرد نیست",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    else -> onHeaderClick()
                }
            },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (month.status == MonthStatus.NOT_COMMITTED && !isMosqueCategory) 0.dp else 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = getPersianMonthName(month.month),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (month.status == MonthStatus.NOT_COMMITTED && !isMosqueCategory) Color.Gray else Color.Unspecified
                        )
                        if (month.status == MonthStatus.PAID && month.payments.size == 1 && month.payment != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val methodShort = PaymentMethod.fromCode(month.payment.paymentMethod).shortTitle
                            Text(
                                text = "${formatNumberAsPersian(month.payment.amount)} ت • $methodShort",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else if (month.status == MonthStatus.PAID && month.payments.size > 1) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${formatNumberAsPersian(month.paidAmount)} ت (${month.payments.size.toPersianDigits()} پرداخت)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    if (month.status == MonthStatus.PARTIAL) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "پرداخت‌شده: ${formatNumberAsPersian(month.paidAmount)} ت • باقیمانده: ${formatNumberAsPersian(month.remainingAmount)} ت",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                when {
                    month.status == MonthStatus.PAID && month.payments.size <= 1 -> {
                        Button(
                            onClick = onEditClick,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("ویرایش")
                        }
                    }
                    month.status == MonthStatus.PARTIAL -> {
                        Button(
                            onClick = onEditClick,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                        ) {
                            Text("تکمیل")
                        }
                    }
                    month.status == MonthStatus.AVAILABLE -> {
                        Button(
                            onClick = onEditClick,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Text("پرداخت")
                        }
                    }
                }
            }
            if (month.status == MonthStatus.PAID && month.payments.size == 1 && month.payment != null) {
                val desc = month.payment.description ?: ""
                if (desc.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (PaymentMethod.fromCode(month.payment.paymentMethod) == PaymentMethod.POS) {
                    val hasImg = !month.payment.receiptImage.isNullOrBlank() || !month.payment.localReceiptImagePath.isNullOrBlank()
                    Spacer(modifier = Modifier.height(6.dp))
                    ReceiptStatusPill(
                        isVerified = month.payment.receiptVerified,
                        hasImage = hasImg,
                    )
                }
            } else if (month.payments.isNotEmpty() && (month.status == MonthStatus.PARTIAL || month.payments.size > 1)) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    month.payments.forEach { p ->
                        val methodShort = PaymentMethod.fromCode(p.paymentMethod).shortTitle
                        val isPos = PaymentMethod.fromCode(p.paymentMethod) == PaymentMethod.POS
                        val hasImg = !p.receiptImage.isNullOrBlank() || !p.localReceiptImagePath.isNullOrBlank()
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPaymentEditClick(p) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${formatNumberAsPersian(p.amount)} ت • $methodShort",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val desc = p.description ?: ""
                                    if (desc.isNotBlank()) {
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isPos) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        ReceiptStatusPill(
                                            isVerified = p.receiptVerified,
                                            hasImage = hasImg,
                                        )
                                    }
                                }
                                IconButton(onClick = { onPaymentEditClick(p) }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "ویرایش پرداخت"
                                    )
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
private fun ReceiptStatusPill(
    isVerified: Boolean,
    hasImage: Boolean,
) {
    val (label, bgColor, fgColor) = when {
        isVerified -> Triple("✅ رسید تاییدشده", Color(0xFFE8F5E9), Color(0xFF1B5E20))
        hasImage -> Triple("📎 دارای تصویر رسید", Color(0xFFE3F2FD), Color(0xFF0D47A1))
        else -> Triple("⚠️ بدون رسید", Color(0xFFFFF3E0), Color(0xFFE65100))
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fgColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
