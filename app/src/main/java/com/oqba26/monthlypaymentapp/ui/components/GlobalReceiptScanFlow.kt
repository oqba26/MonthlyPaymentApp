package com.oqba26.monthlypaymentapp.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.provider.CardPersonMatch
import com.oqba26.monthlypaymentapp.data.provider.ReceiptBatchAttachHelper
import com.oqba26.monthlypaymentapp.data.provider.ReceiptCardMatcher
import com.oqba26.monthlypaymentapp.ui.screens.AddPaymentDialog
import com.oqba26.monthlypaymentapp.ui.screens.BulkPaymentDialog
import com.oqba26.monthlypaymentapp.utils.ReceiptImageHelper
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDate
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiDay
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.getSalaryTargetYearMonth
import com.oqba26.monthlypaymentapp.utils.matchesPersianSearch
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import com.oqba26.monthlypaymentapp.viewmodel.PersonScreenEvent
import com.oqba26.monthlypaymentapp.viewmodel.PersonUiModel
import com.oqba26.monthlypaymentapp.viewmodel.PersonViewModel
import kotlinx.coroutines.launch
import java.io.File

private sealed interface GlobalScanStep {
    data object SourcePicker : GlobalScanStep
    data object Scanning : GlobalScanStep
    data class BlockingError(
        val scanState: ReceiptScanUiState,
        val errors: List<String>,
    ) : GlobalScanStep
    data class SelectPerson(
        val scanState: ReceiptScanUiState,
        val matches: List<CardPersonMatch>,
        val showAllPersons: Boolean,
    ) : GlobalScanStep
    data class ChooseAction(
        val scanState: ReceiptScanUiState,
        val person: PersonUiModel,
        val unverifiedPayments: List<PaymentRecord>,
        val suggestedIds: Set<String>,
    ) : GlobalScanStep
    data class AttachExisting(
        val scanState: ReceiptScanUiState,
        val person: PersonUiModel,
        val unverifiedPayments: List<PaymentRecord>,
    ) : GlobalScanStep
    data class ConfirmPayment(
        val scanState: ReceiptScanUiState,
        val person: PersonUiModel,
        val openBulk: Boolean,
    ) : GlobalScanStep
}

@Composable
fun GlobalReceiptScanDialog(
    category: String,
    viewModel: PersonViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val defaultPaymentAmount by viewModel.defaultPaymentAmountFlow.collectAsState(initial = 0.0)
    val salaryCycleOverrides by viewModel.salaryCycleOverrides.collectAsState()

    val isMosque = category == "mosque"
    val isNonCommitted = category == "salary_other"
    val categoryTitle = when {
        isMosque -> "کمک‌های مسجد"
        isNonCommitted -> "افراد غیرمتعهد"
        else -> "حقوق ماهانه"
    }

    var step by remember { mutableStateOf<GlobalScanStep>(GlobalScanStep.SourcePicker) }
    var activeTempImagePath by remember { mutableStateOf<String?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    fun dismissAndCleanup() {
        ReceiptImageHelper.deleteTempScanSafely(activeTempImagePath)
        activeTempImagePath = null
        onDismiss()
    }

    fun proceedToNewPayment(person: PersonUiModel, scanState: ReceiptScanUiState) {
        val receiptToman = scanState.response?.receipt?.amountToman?.toDouble()
        val openBulk = if (isNonCommitted) {
            false
        } else {
            ReceiptCardMatcher.shouldOpenBulkDialog(
                person = person,
                category = category,
                receiptAmountToman = receiptToman,
                defaultPaymentAmount = defaultPaymentAmount,
            )
        }
        if (!isMosque && !isNonCommitted && person.hasPaidThisMonth && person.debtCount == 0 && !openBulk) {
            Toast.makeText(
                context,
                "توجه: ماه جاری قبلاً برای ${person.name} ثبت شده است.",
                Toast.LENGTH_LONG
            ).show()
        }
        step = GlobalScanStep.ConfirmPayment(
            scanState = scanState,
            person = person,
            openBulk = openBulk,
        )
    }

    fun openPaymentForPerson(person: PersonUiModel, scanState: ReceiptScanUiState) {
        val unverified = ReceiptBatchAttachHelper.findUnverifiedPosPayments(
            payments = uiState.payments,
            personId = person.id,
            category = category,
        )
        if (unverified.isNotEmpty()) {
            val suggested = ReceiptBatchAttachHelper.findSuggestedSelection(
                candidates = unverified,
                receiptAmountToman = scanState.response?.receipt?.amountToman?.toDouble(),
            )
            step = GlobalScanStep.ChooseAction(
                scanState = scanState,
                person = person,
                unverifiedPayments = unverified,
                suggestedIds = suggested,
            )
        } else {
            proceedToNewPayment(person, scanState)
        }
    }

    fun processImageUri(uri: Uri) {
        scope.launch {
            step = GlobalScanStep.Scanning
            val compressed = ReceiptImageHelper.compressUriToTempJpeg(context, uri)
            val file = compressed.getOrNull()
            if (file == null) {
                val detail = compressed.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                Toast.makeText(
                    context,
                    detail ?: "آماده‌سازی تصویر رسید ناموفق بود.",
                    Toast.LENGTH_LONG
                ).show()
                step = GlobalScanStep.SourcePicker
                return@launch
            }

            ReceiptImageHelper.deleteTempScanSafely(activeTempImagePath)
            activeTempImagePath = file.absolutePath

            val ocrResult = viewModel.scanReceipt(file)
            ocrResult.onSuccess { resp ->
                val scanState = ReceiptScanUiState(
                    isScanning = false,
                    localImagePath = file.absolutePath,
                    response = resp,
                    scanError = null,
                )
                val blocking = mutableListOf<String>()
                if (resp.receipt?.isSuccessful == false) {
                    blocking.add("تراکنش ناموفق بوده است؛ ثبت این رسید مجاز نیست.")
                }
                if (resp.isDuplicate) {
                    blocking.add("این شماره مرجع قبلاً ثبت شده است (جلوگیری از ثبت تکراری).")
                }
                if (blocking.isNotEmpty()) {
                    step = GlobalScanStep.BlockingError(scanState, blocking)
                    return@onSuccess
                }

                val matches = viewModel.matchPersonsByReceiptCard(
                    maskedCard = resp.receipt?.maskedCard,
                    category = category,
                )
                val activeList = when {
                    isNonCommitted -> uiState.nonCommittedPersons
                    uiState.activeCategory == category -> uiState.allActivePersons
                    else -> emptyList()
                }
                if (matches.size == 1) {
                    val matchedPerson = activeList.find { it.id == matches.first().personId }
                    if (matchedPerson != null) {
                        openPaymentForPerson(matchedPerson, scanState)
                        return@onSuccess
                    }
                }
                step = GlobalScanStep.SelectPerson(
                    scanState = scanState,
                    matches = matches,
                    showAllPersons = matches.isEmpty(),
                )
            }.onFailure { err ->
                val scanState = ReceiptScanUiState(
                    isScanning = false,
                    localImagePath = file.absolutePath,
                    response = null,
                    scanError = "عکس رسید ذخیره شد ولی خواندن خودکار انجام نشد (${err.message ?: "آفلاین"}). می‌توانید شخص را دستی انتخاب کنید.",
                )
                step = GlobalScanStep.SelectPerson(
                    scanState = scanState,
                    matches = emptyList(),
                    showAllPersons = true,
                )
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists() && file.length() > 0L) {
            processImageUri(ReceiptImageHelper.getUriForCaptureFile(context, file))
        }
        pendingCameraFile = null
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            processImageUri(uri)
        }
    }

    when (val current = step) {
        is GlobalScanStep.SourcePicker -> {
            Dialog(onDismissRequest = { dismissAndCleanup() }) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "اسکن سراسری رسید کارتخوان",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { dismissAndCleanup() }) {
                                    Icon(Icons.Default.Close, contentDescription = "بستن")
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = "دسته فعلی: $categoryTitle (جدا از دسته دیگر)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }

                            Text(
                                text = "رسید کارتخوان را اسکن کنید تا شخص از روی شماره کارت شناسایی و فرم پرداخت برای او باز شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = {
                                        val file = ReceiptImageHelper.createCameraCaptureFile(context)
                                        pendingCameraFile = file
                                        val uri = ReceiptImageHelper.getUriForCaptureFile(context, file)
                                        cameraLauncher.launch(uri)
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("دوربین")
                                }

                                OutlinedButton(
                                    onClick = { galleryLauncher.launch("image/*") },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("گالری")
                                }
                            }
                        }
                    }
                }
            }
        }

        is GlobalScanStep.Scanning -> {
            Dialog(onDismissRequest = { }) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "در حال خواندن اطلاعات رسید و تطبیق شماره کارت...",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }

        is GlobalScanStep.BlockingError -> {
            Dialog(onDismissRequest = { dismissAndCleanup() }) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.Error,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = "ثبت این رسید مجاز نیست",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            GlobalReceiptSummaryCard(current.scanState)

                            current.errors.forEach { err ->
                                Text(
                                    text = "• $err",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        ReceiptImageHelper.deleteTempScanSafely(activeTempImagePath)
                                        activeTempImagePath = null
                                        step = GlobalScanStep.SourcePicker
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("اسکن مجدد")
                                }
                                OutlinedButton(
                                    onClick = { dismissAndCleanup() },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("بستن")
                                }
                            }
                        }
                    }
                }
            }
        }

        is GlobalScanStep.SelectPerson -> {
            val activePersons = when {
                isNonCommitted -> uiState.nonCommittedPersons
                uiState.activeCategory == category -> uiState.allActivePersons
                else -> emptyList()
            }
            val personById = remember(activePersons) { activePersons.associateBy { it.id } }
            var query by remember { mutableStateOf("") }

            val candidateMatches = remember(current.matches, personById) {
                current.matches.mapNotNull { match ->
                    personById[match.personId]?.let { person -> person to match }
                }
            }
            val filteredAll = remember(activePersons, query) {
                if (query.isBlank()) activePersons
                else activePersons.filter { matchesPersianSearch(it.name, query) }
            }

            Dialog(
                onDismissRequest = { dismissAndCleanup() },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (!current.showAllPersons && candidateMatches.isNotEmpty()) {
                                        "انتخاب صاحب کارت ($categoryTitle)"
                                    } else {
                                        "انتخاب شخص برای این رسید ($categoryTitle)"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { dismissAndCleanup() }) {
                                    Icon(Icons.Default.Close, contentDescription = "بستن")
                                }
                            }

                            GlobalReceiptSummaryCard(current.scanState)

                            if (!current.showAllPersons && candidateMatches.isNotEmpty()) {
                                Text(
                                    text = "این کارت قبلاً برای افراد زیر ثبت شده است:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyColumn(
                                    modifier = Modifier.heightIn(max = 280.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(candidateMatches, key = { it.first.id }) { (person, match) ->
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { openPaymentForPerson(person, current.scanState) },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    Icons.Default.CreditCard,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = person.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                    val lastDate = if (match.lastTimestamp > 0L) {
                                                        " • آخرین بار: ${formatTimestampToPersianDate(match.lastTimestamp)}"
                                                    } else ""
                                                    Text(
                                                        text = "${match.matchCount.toString().toPersianDigits()} بار پرداخت با این کارت$lastDate",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = personStatusSubtitle(person, isMosque),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (person.debtCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { step = current.copy(showAllPersons = true) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("شخص دیگری را انتخاب کن")
                                }
                            } else {
                                if (current.scanState.scanError != null) {
                                    Text(
                                        text = current.scanState.scanError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFEF6C00),
                                    )
                                } else if (current.scanState.response?.receipt?.maskedCard.isNullOrBlank()) {
                                    Text(
                                        text = "شماره کارت از روی رسید خوانده نشد؛ لطفاً شخص را انتخاب کنید.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFEF6C00),
                                    )
                                } else {
                                    Text(
                                        text = "این کارت جدید است. با ثبت پرداخت، برای دفعات بعد به نام شخص انتخابی شناخته می‌شود.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    label = { Text("جست‌وجوی نام شخص") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                LazyColumn(
                                    modifier = Modifier.heightIn(max = 280.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    items(filteredAll, key = { it.id }) { person ->
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { openPaymentForPerson(person, current.scanState) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = person.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = personStatusSubtitle(person, isMosque),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (person.debtCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (filteredAll.isEmpty()) {
                                        item {
                                            Text(
                                                text = "شخصی با این نام پیدا نشد.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(12.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                TextButton(
                                    onClick = {
                                        ReceiptImageHelper.deleteTempScanSafely(activeTempImagePath)
                                        activeTempImagePath = null
                                        step = GlobalScanStep.SourcePicker
                                    }
                                ) {
                                    Text("اسکن مجدد")
                                }
                                TextButton(onClick = { dismissAndCleanup() }) {
                                    Text("انصراف")
                                }
                            }
                        }
                    }
                }
            }
        }

        is GlobalScanStep.ChooseAction -> {
            val person = current.person
            val matchedPayments = current.unverifiedPayments.filter { it.id in current.suggestedIds }
            Dialog(onDismissRequest = { dismissAndCleanup() }) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "انتخاب نوع عملیات",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = person.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { dismissAndCleanup() }) {
                                    Icon(Icons.Default.Close, contentDescription = "بستن")
                                }
                            }

                            GlobalReceiptSummaryCard(current.scanState)

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (matchedPayments.isNotEmpty()) {
                                    Color(0xFFE8F5E9)
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (matchedPayments.isNotEmpty()) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        step = GlobalScanStep.AttachExisting(
                                            scanState = current.scanState,
                                            person = person,
                                            unverifiedPayments = current.unverifiedPayments,
                                        )
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = null,
                                        tint = if (matchedPayments.isNotEmpty()) Color(0xFF1B5E20) else MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "پیوست به پرداخت‌های قبلی بدون رسید",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (matchedPayments.isNotEmpty()) Color(0xFF1B5E20) else MaterialTheme.colorScheme.onSurface,
                                        )
                                        val sub = if (matchedPayments.isNotEmpty()) {
                                            "تطابق مبلغ با ${matchedPayments.size.toString().toPersianDigits()} پرداخت (${formatNumberAsPersian(matchedPayments.sumOf { it.amount })} تومان)"
                                        } else {
                                            "${current.unverifiedPayments.size.toString().toPersianDigits()} پرداخت کارتخوان بدون رسید"
                                        }
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (matchedPayments.isNotEmpty()) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        proceedToNewPayment(person, current.scanState)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ثبت پرداخت جدید",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "ثبت این رسید برای ماه‌های پرداخت‌نشده یا جدید",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            TextButton(
                                onClick = { dismissAndCleanup() },
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text("انصراف")
                            }
                        }
                    }
                }
            }
        }

        is GlobalScanStep.AttachExisting -> {
            AttachReceiptToPaymentsDialog(
                personName = current.person.name,
                candidatePayments = current.unverifiedPayments,
                allPaymentsForDuplicateCheck = uiState.payments,
                initialScanState = current.scanState,
                cleanupTempOnDismiss = false,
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
                    activeTempImagePath = null
                    onDismiss()
                },
                onDismiss = { dismissAndCleanup() },
            )
        }

        is GlobalScanStep.ConfirmPayment -> {
            val person = current.person
            val commitment = if (person.monthlyCommitment > 0) person.monthlyCommitment else defaultPaymentAmount
            if (current.openBulk && !isMosque) {
                BulkPaymentDialog(
                    availablePeriods = person.unpaidPeriods,
                    defaultAmount = commitment,
                    commitmentAmount = commitment,
                    periodRemainingAmounts = person.unpaidPeriodRemainingAmounts,
                    periodCommitmentAmounts = person.unpaidPeriodCommitmentAmounts,
                    personName = person.name,
                    initialReceiptScanState = current.scanState,
                    onScanReceipt = { file -> viewModel.scanReceipt(file) },
                    onConfirm = { periodAmounts, paymentMethod, receiptAttachment ->
                        viewModel.onEvent(
                            PersonScreenEvent.AddBulkPayments(
                                personId = person.id,
                                months = emptyList(),
                                year = 0,
                                amount = commitment,
                                paymentMethod = paymentMethod,
                                periodAmounts = periodAmounts,
                                receiptAttachment = receiptAttachment,
                            )
                        )
                        Toast.makeText(
                            context,
                            "پرداخت برای ${person.name} ثبت شد.",
                            Toast.LENGTH_SHORT
                        ).show()
                        activeTempImagePath = null
                        onDismiss()
                    },
                    onDismiss = { dismissAndCleanup() },
                )
            } else {
                val currentDay = getCurrentShamsiDay()
                val currentMonth = getCurrentShamsiMonth()
                val targetMonth = if (isMosque) {
                    currentMonth
                } else {
                    getSalaryTargetYearMonth(
                        cycleOverrides = salaryCycleOverrides,
                        currentMonth = currentMonth,
                        currentDay = currentDay,
                    ).second
                }
                val monthName = getPersianMonthName(targetMonth)
                val initialTimestamp = remember(person.id) { System.currentTimeMillis() }
                val currentDateTime = formatTimestampToPersianDateTime(initialTimestamp)
                val isCurrentMonth = targetMonth == currentMonth
                val initialDesc = when {
                    isMosque -> "پرداخت کمک به مسجد در تاریخ $currentDateTime ثبت شد."
                    person.currentMonthPaidAmount > 0.0 && person.currentMonthRemainingAmount > 0.0 && isCurrentMonth ->
                        "تکمیل پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
                    person.currentMonthPaidAmount > 0.0 && person.currentMonthRemainingAmount > 0.0 ->
                        "تکمیل پرداخت برای $monthName در تاریخ $currentDateTime ثبت شد."
                    isCurrentMonth -> "پرداخت برای ماه جاری در تاریخ $currentDateTime ثبت شد."
                    else -> "پرداخت برای $monthName در تاریخ $currentDateTime ثبت شد."
                }
                val receiptToman = current.scanState.response?.receipt?.amountToman?.toDouble()
                val targetAmount = when {
                    isMosque -> receiptToman ?: commitment
                    person.currentMonthRemainingAmount > 0.0 -> person.currentMonthRemainingAmount
                    else -> commitment
                }
                AddPaymentDialog(
                    personName = person.name,
                    defaultAmount = targetAmount,
                    commitmentAmount = if (isMosque) 0.0 else targetAmount,
                    initialDescription = initialDesc,
                    initialTimestampMillis = initialTimestamp,
                    initialReceiptScanState = current.scanState,
                    onScanReceipt = { file -> viewModel.scanReceipt(file) },
                    onConfirm = { amount, description, paymentMethod, receiptAttachment, paymentTimestamp ->
                        viewModel.onEvent(
                            PersonScreenEvent.AddQuickPayment(
                                personId = person.id,
                                amount = amount,
                                description = description,
                                paymentMethod = paymentMethod,
                                receiptAttachment = receiptAttachment,
                                paymentTimestamp = paymentTimestamp,
                            )
                        )
                        Toast.makeText(
                            context,
                            "پرداخت برای ${person.name} ثبت شد.",
                            Toast.LENGTH_SHORT
                        ).show()
                        activeTempImagePath = null
                        onDismiss()
                    },
                    onDismiss = { dismissAndCleanup() },
                )
            }
        }
    }
}

@Composable
private fun GlobalReceiptSummaryCard(scanState: ReceiptScanUiState) {
    val receipt = scanState.response?.receipt ?: return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            receipt.amountToman?.let { amt ->
                Text(
                    text = "مبلغ رسید: ${formatNumberAsPersian(amt.toDouble())} تومان",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            val meta = listOfNotNull(
                receipt.maskedCard?.takeIf { it.isNotBlank() }?.let { "کارت: \u2066${it.toPersianDigits()}\u2069" },
                receipt.bankName?.takeIf { it.isNotBlank() },
                receipt.dateTime?.takeIf { it.isNotBlank() }?.let { "\u2066${it.toPersianDigits()}\u2069" },
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta.joinToString(" | "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            receipt.rrn?.takeIf { it.isNotBlank() }?.let { rrn ->
                Text(
                    text = "شماره مرجع: \u2066${rrn.toPersianDigits()}\u2069",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun personStatusSubtitle(person: PersonUiModel, isMosque: Boolean): String = when {
    isMosque -> if (person.hasPaidThisMonth) "دارای کمک ثبت‌شده در ماه جاری" else "بدون کمک در ماه جاری"
    person.debtCount > 0 -> "${person.debtCount.toString().toPersianDigits()} ماه بدهی معوقه"
    person.hasPaidThisMonth -> "ماه جاری پرداخت شده"
    else -> "ماه جاری پرداخت نشده"
}
