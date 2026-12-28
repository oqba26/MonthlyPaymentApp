package com.oqba26.monthlypaymentapp.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oqba26.monthlypaymentapp.data.model.ExpenseOcrResponse
import com.oqba26.monthlypaymentapp.data.model.ExpenseReceiptAttachment
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.ExpenseType
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.provider.BankProviderStatus
import com.oqba26.monthlypaymentapp.data.provider.ExpenseReconciliationState
import com.oqba26.monthlypaymentapp.data.provider.PayamHesabReader
import com.oqba26.monthlypaymentapp.utils.PersianNumberVisualTransformation
import com.oqba26.monthlypaymentapp.utils.ReceiptImageHelper
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDate
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianTime
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private fun normalizeDigitsToAscii(input: String): String =
    input.map { ch ->
        when (ch) {
            in '\u0660'..'\u0669' -> (ch.code - '\u0660'.code + '0'.code).toChar()
            in '\u06F0'..'\u06F9' -> (ch.code - '\u06F0'.code + '0'.code).toChar()
            else -> ch
        }
    }.joinToString("")

@Composable
fun MosqueAddChoiceDialog(
    onAddPerson: () -> Unit,
    onAddExpense: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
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
                            text = "چه چیزی می‌خواهید ثبت کنید؟",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    ChoiceTile(
                        icon = Icons.Default.PersonAdd,
                        title = "افزودن شخص (خیر جدید)",
                        subtitle = "ثبت خیر جدید در لیست کمک‌های مسجد",
                        onClick = onAddPerson,
                    )

                    ChoiceTile(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "ثبت خرج‌کرد",
                        subtitle = "ثبت هزینه مسجد یا خرج شخصی از کارت مشترک",
                        onClick = onAddExpense,
                    )
                }
            }
        }
    }
}

@Composable
fun MosqueScanChoiceDialog(
    onScanExpense: () -> Unit,
    onScanDonation: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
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
                            text = "نوع رسید برای اسکن",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    ChoiceTile(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "اسکن رسید خرج‌کرد",
                        subtitle = "کارتخوان، کارت‌به‌کارت، انتقال همراه‌بانک / اینترنت‌بانک یا فاکتور",
                        onClick = onScanExpense,
                    )

                    ChoiceTile(
                        icon = Icons.Default.CameraAlt,
                        title = "اسکن رسید کمک خیر",
                        subtitle = "ثبت دریافتی کمک برای خیرین مسجد",
                        onClick = onScanDonation,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private sealed interface ExpenseScanStep {
    data object SourcePicker : ExpenseScanStep
    data object Scanning : ExpenseScanStep
    data class PickTargetType(
        val attachment: ExpenseReceiptAttachment,
        val response: ExpenseOcrResponse?,
        val scanError: String?,
    ) : ExpenseScanStep
}

/**
 * جریان اسکن سراسری رسید خرج‌کرد (کارتخوان، کارت‌به‌کارت، انتقال اینترنتی/همراه‌بانک، فاکتور)
 * که پس از خواندن رسید از کاربر می‌پرسد در «خرج مسجد» ثبت شود یا «خرج شخصی».
 */
@Composable
fun ExpenseReceiptScanDialog(
    onScan: suspend (File) -> Result<ExpenseOcrResponse>,
    onResultReady: (expenseType: String, attachment: ExpenseReceiptAttachment, response: ExpenseOcrResponse?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<ExpenseScanStep>(ExpenseScanStep.SourcePicker) }
    var activeTempPath by remember { mutableStateOf<String?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    fun dismissAndCleanup() {
        ReceiptImageHelper.deleteTempScanSafely(activeTempPath)
        activeTempPath = null
        onDismiss()
    }

    fun processImage(uri: Uri) {
        scope.launch {
            step = ExpenseScanStep.Scanning
            val compressed = ReceiptImageHelper.compressUriToTempJpeg(context, uri)
            val file = compressed.getOrNull()
            if (file == null) {
                Toast.makeText(context, "آماده‌سازی تصویر رسید ناموفق بود.", Toast.LENGTH_LONG).show()
                step = ExpenseScanStep.SourcePicker
                return@launch
            }
            ReceiptImageHelper.deleteTempScanSafely(activeTempPath)
            activeTempPath = file.absolutePath

            val ocrRes = onScan(file)
            ocrRes.onSuccess { resp ->
                val ok = resp.receipt?.isSuccessful != false && !resp.isDuplicate
                step = ExpenseScanStep.PickTargetType(
                    attachment = ExpenseReceiptAttachment(
                        localImagePath = file.absolutePath,
                        ocr = resp.receipt,
                        isVerified = ok && (resp.receipt?.amountToman ?: 0L) > 0L,
                    ),
                    response = resp,
                    scanError = null,
                )
            }.onFailure { err ->
                step = ExpenseScanStep.PickTargetType(
                    attachment = ExpenseReceiptAttachment(
                        localImagePath = file.absolutePath,
                        ocr = null,
                        isVerified = false,
                    ),
                    response = null,
                    scanError = "تصویر ذخیره شد ولی خواندن خودکار انجام نشد (${err.message ?: "آفلاین"}). می‌توانید مبلغ را دستی وارد کنید.",
                )
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingCameraFile
        if (ok && file != null && file.exists() && file.length() > 0L) {
            processImage(ReceiptImageHelper.getUriForCaptureFile(context, file))
        }
        pendingCameraFile = null
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) processImage(uri)
    }

    when (val current = step) {
        is ExpenseScanStep.SourcePicker -> {
            Dialog(onDismissRequest = ::dismissAndCleanup) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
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
                                    text = "اسکن رسید خرج‌کرد",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = ::dismissAndCleanup) {
                                    Icon(Icons.Default.Close, contentDescription = "بستن")
                                }
                            }
                            Text(
                                text = "رسید کارتخوان، کارت‌به‌کارت، انتقال همراه‌بانک/اینترنت‌بانک یا فاکتور را انتخاب کنید. پس از خواندن، محل ثبت (مسجد یا شخصی) پرسیده می‌شود.",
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
                                        cameraLauncher.launch(ReceiptImageHelper.getUriForCaptureFile(context, file))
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

        is ExpenseScanStep.Scanning -> {
            Dialog(onDismissRequest = { }) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text("در حال خواندن رسید...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        is ExpenseScanStep.PickTargetType -> {
            Dialog(onDismissRequest = ::dismissAndCleanup) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier
                                .padding(20.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "این خرج‌کرد کجا ثبت شود؟",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = ::dismissAndCleanup) {
                                    Icon(Icons.Default.Close, contentDescription = "بستن")
                                }
                            }

                            val ocr = current.response?.receipt
                            if (ocr != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = ocr.kindPersianTitle(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        ocr.amountToman?.let { amt ->
                                            Text(
                                                text = "مبلغ: ${formatNumberAsPersian(amt.toDouble())} تومان",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        ocr.suggestedTitle?.takeIf { it.isNotBlank() }?.let { t ->
                                            Text("پیشنهاد عنوان: $t", style = MaterialTheme.typography.bodySmall)
                                        }
                                        val meta = listOfNotNull(
                                            ocr.bankName?.takeIf { it.isNotBlank() },
                                            ocr.dateTime?.takeIf { it.isNotBlank() }?.let { it.toPersianDigits() },
                                        )
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta.joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        ocr.rrn?.takeIf { it.isNotBlank() }?.let {
                                            Text(
                                                text = "مرجع: ${it.toPersianDigits()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        ocr.traceNumber?.takeIf { it.isNotBlank() }?.let {
                                            Text(
                                                text = "پیگیری: ${it.toPersianDigits()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            if (current.scanError != null) {
                                Text(
                                    text = current.scanError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFEF6C00),
                                )
                            }
                            current.response?.warnings?.forEach { w ->
                                Text(
                                    text = "• $w",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            ChoiceTile(
                                icon = Icons.Default.AccountBalance,
                                title = "ثبت در خرج‌های مسجد",
                                subtitle = "از مانده صندوق مسجد کسر می‌شود",
                                onClick = {
                                    activeTempPath = null
                                    onResultReady(ExpenseType.MOSQUE, current.attachment, current.response)
                                },
                            )

                            ChoiceTile(
                                icon = Icons.Default.Wallet,
                                title = "ثبت در خرج‌های شخصی",
                                subtitle = "جدا از حساب مسجد و برای کنترل کارت مشترک",
                                onClick = {
                                    activeTempPath = null
                                    onResultReady(ExpenseType.PERSONAL, current.attachment, current.response)
                                },
                            )

                            TextButton(
                                onClick = {
                                    ReceiptImageHelper.deleteTempScanSafely(activeTempPath)
                                    activeTempPath = null
                                    step = ExpenseScanStep.SourcePicker
                                },
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text("اسکن مجدد")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddOrEditExpenseDialog(
    initialExpenseType: String,
    editingExpense: ExpenseRecord? = null,
    initialAttachment: ExpenseReceiptAttachment? = null,
    initialOcrResponse: ExpenseOcrResponse? = null,
    onScanReceipt: suspend (File) -> Result<ExpenseOcrResponse>,
    onConfirm: (
        title: String,
        amount: Double,
        expenseType: String,
        paymentMethod: String,
        shamsiYear: Int,
        shamsiMonth: Int,
        description: String,
        attachment: ExpenseReceiptAttachment?,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ocr = initialOcrResponse?.receipt ?: initialAttachment?.ocr

    var expenseType by remember {
        mutableStateOf(editingExpense?.expenseType ?: initialExpenseType)
    }
    var title by remember {
        mutableStateOf(
            editingExpense?.title
                ?: ocr?.suggestedTitle
                ?: ocr?.counterparty
                ?: ""
        )
    }
    var amountText by remember {
        mutableStateOf(
            when {
                editingExpense != null -> editingExpense.amount.toLong().toString()
                (ocr?.amountToman ?: 0L) > 0L -> ocr!!.amountToman.toString()
                else -> ""
            }
        )
    }
    var paymentMethod by remember {
        mutableStateOf(
            editingExpense?.paymentMethod
                ?: ocr?.suggestedPaymentMethod
                ?: PaymentMethod.CARD_POSTBANK.code
        )
    }
    var shamsiYear by remember {
        mutableIntStateOf(
            editingExpense?.shamsiYear
                ?: ocr?.shamsiYear
                ?: getCurrentShamsiYear()
        )
    }
    var shamsiMonth by remember {
        mutableIntStateOf(
            editingExpense?.shamsiMonth
                ?: ocr?.shamsiMonth
                ?: getCurrentShamsiMonth()
        )
    }
    var description by remember {
        mutableStateOf(
            editingExpense?.description.orEmpty().ifBlank {
                listOfNotNull(
                    ocr?.description?.takeIf { it.isNotBlank() },
                    ocr?.counterparty?.takeIf { it.isNotBlank() }?.let { "طرف حساب: $it" },
                    ocr?.bankName?.takeIf { it.isNotBlank() }?.let { "بانک: $it" },
                    ocr?.rrn?.takeIf { it.isNotBlank() }?.let { "مرجع: $it" },
                    ocr?.traceNumber?.takeIf { it.isNotBlank() }?.let { "پیگیری: $it" },
                ).joinToString(" | ")
            }
        )
    }
    var attachment by remember { mutableStateOf(initialAttachment) }
    var isScanning by remember { mutableStateOf(false) }
    var scanNotice by remember { mutableStateOf<String?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            isScanning = true
            scanNotice = null
            val compressed = ReceiptImageHelper.compressUriToTempJpeg(context, uri)
            val file = compressed.getOrNull()
            if (file == null) {
                isScanning = false
                scanNotice = "آماده‌سازی تصویر ناموفق بود."
                return@launch
            }
            val ocrRes = onScanReceipt(file)
            isScanning = false
            ocrRes.onSuccess { resp ->
                val data = resp.receipt
                attachment = ExpenseReceiptAttachment(
                    localImagePath = file.absolutePath,
                    ocr = data,
                    isVerified = (data?.isSuccessful != false) && !resp.isDuplicate && ((data?.amountToman ?: 0L) > 0L),
                )
                if (data != null) {
                    if ((data.amountToman ?: 0L) > 0L) amountText = data.amountToman.toString()
                    if (title.isBlank() && !data.suggestedTitle.isNullOrBlank()) title = data.suggestedTitle
                    if (!data.suggestedPaymentMethod.isNullOrBlank()) paymentMethod = data.suggestedPaymentMethod
                    if (data.shamsiYear != null && data.shamsiMonth != null) {
                        shamsiYear = data.shamsiYear
                        shamsiMonth = data.shamsiMonth
                    }
                    scanNotice = if (resp.isDuplicate) {
                        "⚠️ هشدار: این شماره مرجع/پیگیری قبلاً ثبت شده است!"
                    } else {
                        "✅ ${data.kindPersianTitle()} خوانده و پیوست شد."
                    }
                }
            }.onFailure {
                attachment = ExpenseReceiptAttachment(localImagePath = file.absolutePath, ocr = null, isVerified = false)
                scanNotice = "تصویر پیوست شد (خواندن خودکار انجام نشد)."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingCameraFile
        if (ok && file != null && file.exists() && file.length() > 0L) {
            handlePickedUri(ReceiptImageHelper.getUriForCaptureFile(context, file))
        }
        pendingCameraFile = null
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (editingExpense == null) "ثبت خرج‌کرد جدید" else "ویرایش خرج‌کرد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    // انتخاب دسته: خرج مسجد یا خرج شخصی
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = expenseType == ExpenseType.MOSQUE,
                            onClick = { expenseType = ExpenseType.MOSQUE },
                            label = { Text("خرج مسجد", fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = expenseType == ExpenseType.PERSONAL,
                            onClick = { expenseType = ExpenseType.PERSONAL },
                            label = { Text("خرج شخصی", fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.Wallet, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // بخش پیوست و اسکن رسید
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val file = ReceiptImageHelper.createCameraCaptureFile(context)
                                        pendingCameraFile = file
                                        cameraLauncher.launch(ReceiptImageHelper.getUriForCaptureFile(context, file))
                                    },
                                    enabled = !isScanning,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("اسکن / عکس")
                                }
                                OutlinedButton(
                                    onClick = { galleryLauncher.launch("image/*") },
                                    enabled = !isScanning,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("گالری")
                                }
                            }
                            if (isScanning) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            val statusMsg = scanNotice ?: when {
                                attachment?.localImagePath != null -> "📎 تصویر رسید پیوست شده است."
                                !editingExpense?.receiptImage.isNullOrBlank() -> "📎 تصویر رسید روی سرور ذخیره شده است."
                                else -> null
                            }
                            if (statusMsg != null) {
                                Text(statusMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; formError = null },
                        label = { Text("عنوان / بابت") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { v ->
                            amountText = normalizeDigitsToAscii(v).filter { it.isDigit() }.take(12)
                            formError = null
                        },
                        label = { Text("مبلغ (تومان)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = PersianNumberVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text("روش پرداخت", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PaymentMethod.entries.forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method.code,
                                onClick = { paymentMethod = method.code },
                                label = { Text(method.shortTitle, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    // انتخاب ماه و سال شمسی
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = {
                                if (shamsiMonth == 1) { shamsiMonth = 12; shamsiYear -= 1 } else shamsiMonth -= 1
                            }) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "ماه قبل")
                            }
                            Text(
                                text = "ماه: ${getPersianMonthName(shamsiMonth)} ${shamsiYear.toString().toPersianDigits()}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(onClick = {
                                if (shamsiMonth == 12) { shamsiMonth = 1; shamsiYear += 1 } else shamsiMonth += 1
                            }) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "ماه بعد")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("توضیحات (اختیاری)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (formError != null) {
                        Text(formError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
                                if (parsedAmount <= 0.0) {
                                    formError = "لطفاً مبلغ معتبر وارد کنید."
                                    return@Button
                                }
                                if (title.isBlank()) {
                                    formError = "لطفاً عنوان خرج‌کرد را وارد کنید."
                                    return@Button
                                }
                                onConfirm(
                                    title,
                                    parsedAmount,
                                    expenseType,
                                    paymentMethod,
                                    shamsiYear,
                                    shamsiMonth,
                                    description,
                                    attachment,
                                )
                            },
                            enabled = !isScanning,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("ذخیره")
                        }
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("انصراف")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExpenseReconciliationDialog(
    state: ExpenseReconciliationState,
    onRefreshBank: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = "تراز برداشت کارت مشترک",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "امروز ${formatTimestampToPersianDate(System.currentTimeMillis())} • مقایسه با پیام‌حساب",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = onRefreshBank, enabled = state.providerStatus != BankProviderStatus.LOADING) {
                            Icon(Icons.Default.Refresh, contentDescription = "بروزرسانی")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    if (state.providerStatus == BankProviderStatus.LOADING) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    } else {
                        Spacer(Modifier.height(8.dp))
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("خرج‌کردهای ثبت‌شده امروز در اپ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                ReconRow("خرج مسجد (${state.appMosqueTodayCount.toString().toPersianDigits()} مورد):", state.mosqueTodayTotal)
                                ReconRow("خرج شخصی (${state.appPersonalTodayCount.toString().toPersianDigits()} مورد):", state.personalTodayTotal)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                ReconRow("جمع برداشت از کارت مشترک (پوز + پست‌بانک):", state.appSharedCardTodayTotal, bold = true)
                            }
                        }

                        when (state.providerStatus) {
                            BankProviderStatus.NOT_INSTALLED -> {
                                ReconBanner("برنامه «پیام‌حساب» (PayamHesab) روی این دستگاه نصب نیست.")
                            }
                            BankProviderStatus.PERMISSION_DENIED -> {
                                ReconBanner("دسترسی امن به پیام‌حساب تأیید نشد (امضای دو برنامه باید یکسان باشد).")
                            }
                            BankProviderStatus.ERROR -> {
                                ReconBanner(state.providerError ?: "خطا در خواندن برداشت‌های پیام‌حساب")
                            }
                            BankProviderStatus.AVAILABLE, BankProviderStatus.LOADING, BankProviderStatus.IDLE -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text("برداشت‌های امروز پست‌بانک (پیام‌حساب)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        ReconRow("خرید با کارت:", state.bankPosPurchaseTotal)
                                        ReconRow("برداشت از کارت:", state.bankCardWithdrawTotal)
                                        ReconRow("برداشت از حساب:", state.bankAccountWithdrawTotal)
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                        ReconRow("جمع کل برداشت بانک:", state.bankTodayTotal, bold = true)

                                        val diff = state.bankVsAppDiff
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (state.isBalanced) Color(0xFF2E7D32).copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (state.isBalanced) Icons.Default.CheckCircle else Icons.Default.Warning,
                                                    contentDescription = null,
                                                    tint = if (state.isBalanced) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                                )
                                                Text(
                                                    text = if (state.isBalanced) {
                                                        "تراز دقیق — تمام برداشت‌های امروز ثبت شده‌اند."
                                                    } else if (diff > 0) {
                                                        "اختلاف ${formatNumberAsPersian(abs(diff))} تومان (برداشت بانک بیشتر از ثبت‌شده در اپ است)"
                                                    } else {
                                                        "اختلاف ${formatNumberAsPersian(abs(diff))} تومان (ثبت‌شده در اپ بیشتر از برداشت بانک است)"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (state.isBalanced) Color(0xFF1B5E20) else MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (state.bankWithdrawals.isNotEmpty()) {
                                    Text("ریز برداشت‌های امروز پیام‌حساب", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    state.bankWithdrawals.forEach { rec ->
                                        val label = when (rec.subtype) {
                                            PayamHesabReader.SUBTYPE_POS_PURCHASE -> "خرید با کارت"
                                            PayamHesabReader.SUBTYPE_CARD_WITHDRAW -> "برداشت از کارت"
                                            PayamHesabReader.SUBTYPE_ACCOUNT_WITHDRAW -> "برداشت از حساب"
                                            else -> "برداشت"
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(rec.title.ifBlank { label }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        text = "$label • ${formatTimestampToPersianTime(rec.timestamp)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Text("${formatNumberAsPersian(rec.amountToman)} ت", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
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
}

@Composable
private fun ReconRow(label: String, amount: Double, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text("${formatNumberAsPersian(amount)} تومان", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ReconBanner(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
    }
}

@Composable
fun ExpenseReceiptImageDialog(
    expense: ExpenseRecord,
    loadImage: suspend (ExpenseRecord) -> File?,
    onDismiss: () -> Unit,
) {
    var file by remember { mutableStateOf<File?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(expense.id) {
        loading = true
        file = loadImage(expense)
        loading = false
    }

    val bitmap = remember(file) {
        file?.let { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(modifier = Modifier.fillMaxSize().padding(12.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(expense.title.ifBlank { "تصویر رسید" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "بستن") }
                    }
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when {
                            loading -> CircularProgressIndicator()
                            bitmap != null -> Image(
                                bitmap = bitmap,
                                contentDescription = "تصویر رسید خرج‌کرد",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                            )
                            else -> Text("تصویر رسید در دسترس نیست.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SharedBankAccountConfigDialog(
    currentPersonalShareInitial: Double,
    currentSalaryHeldInBank: Double,
    isAlreadyConfigured: Boolean,
    latestPostBankBalanceToman: Double?,
    excludedNetToman: Double,
    personalNetFromBankToman: Double = 0.0,
    onConfirm: (personalShare: Double, salaryHeld: Double, resetStartToNow: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val defaultPersonal = if (isAlreadyConfigured) currentPersonalShareInitial else 300_000.0
    var personalText by remember {
        mutableStateOf(if (defaultPersonal > 0.0) defaultPersonal.toLong().toString() else "")
    }
    var salaryText by remember {
        mutableStateOf(if (currentSalaryHeldInBank > 0.0) currentSalaryHeldInBank.toLong().toString() else "")
    }
    var resetStart by remember { mutableStateOf(!isAlreadyConfigured) }

    val parsedPersonal = personalText.toDoubleOrNull() ?: 0.0
    val parsedSalary = salaryText.toDoubleOrNull() ?: 0.0

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "تفکیک موجودی پست‌بانک",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    Text(
                        text = "موجودی کل همیشه مستقیم از آخرین پیامک پست‌بانک در پیام‌حساب خوانده می‌شود. اگر تراکنش‌های شخصی را در پیام‌حساب با برچسب «شخصی» علامت می‌زنید، سهم شخصی اولیه را ۰ بگذارید تا دو بار کسر نشود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = personalText,
                        onValueChange = { raw ->
                            val clean = normalizeDigitsToAscii(raw).filter { it.isDigit() }
                            if (clean.length <= 12) personalText = clean
                        },
                        label = { Text("سهم شخصی شما در حساب (تومان)") },
                        placeholder = { Text("مثلاً 300000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = PersianNumberVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = salaryText,
                        onValueChange = { raw ->
                            val clean = normalizeDigitsToAscii(raw).filter { it.isDigit() }
                            if (clean.length <= 12) salaryText = clean
                        },
                        label = { Text("حقوق ماهانه مانده در حساب - اختیاری (تومان)") },
                        placeholder = { Text("اگر خارج/تسویه می‌شود خالی بگذارید") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = PersianNumberVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (isAlreadyConfigured) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { resetStart = !resetStart }
                                .padding(vertical = 2.dp),
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = resetStart,
                                onCheckedChange = { resetStart = it },
                            )
                            Text(
                                text = "محاسبه خرج‌های شخصی از همین لحظه به بعد ریست شود",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    if (latestPostBankBalanceToman != null) {
                        val previewMosque = latestPostBankBalanceToman - (parsedPersonal + personalNetFromBankToman) - excludedNetToman - parsedSalary
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ReconRow("آخرین موجودی پست‌بانک:", latestPostBankBalanceToman)
                                if (personalNetFromBankToman != 0.0) {
                                    ReconRow("کسر تراکنش‌های شخصی (پیام‌حساب):", personalNetFromBankToman)
                                }
                                if (excludedNetToman != 0.0) {
                                    ReconRow("کسر امانی / مساجد دیگر:", excludedNetToman)
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                ReconRow("مانده واقعی متعلق به مسجد:", previewMosque, bold = true)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("انصراف")
                        }
                        Button(
                            onClick = { onConfirm(parsedPersonal, parsedSalary, resetStart) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("ذخیره")
                        }
                    }
                }
            }
        }
    }
}
