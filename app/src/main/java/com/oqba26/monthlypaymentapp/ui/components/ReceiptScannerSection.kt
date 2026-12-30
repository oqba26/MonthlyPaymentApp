package com.oqba26.monthlypaymentapp.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.ReceiptAttachment
import com.oqba26.monthlypaymentapp.data.model.ReceiptOcrResponse
import com.oqba26.monthlypaymentapp.utils.ReceiptImageHelper
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class ReceiptScanUiState(
    val isScanning: Boolean = false,
    val localImagePath: String? = null,
    val response: ReceiptOcrResponse? = null,
    val scanError: String? = null,
)

data class ReceiptValidationSummary(
    val blockingErrors: List<String>,
    val warnings: List<String>,
    val isVerifiedMatch: Boolean,
) {
    val hasBlockingError: Boolean get() = blockingErrors.isNotEmpty()
}

fun evaluateReceiptValidation(
    state: ReceiptScanUiState,
    enteredTotalToman: Double,
): ReceiptValidationSummary {
    val resp = state.response ?: return ReceiptValidationSummary(
        blockingErrors = emptyList(),
        warnings = if (state.scanError != null) listOf(state.scanError) else emptyList(),
        isVerifiedMatch = false,
    )
    val receipt = resp.receipt ?: return ReceiptValidationSummary(
        blockingErrors = emptyList(),
        warnings = resp.warnings,
        isVerifiedMatch = false,
    )

    val blocking = mutableListOf<String>()
    val warns = resp.warnings.toMutableList()

    if (receipt.isSuccessful == false) {
        blocking.add("تراکنش ناموفق بوده است؛ ثبت این رسید مجاز نیست.")
    }
    if (resp.isDuplicate) {
        blocking.add("این شماره مرجع قبلاً ثبت شده است (جلوگیری از ثبت تکراری).")
    }
    val receiptToman = receipt.amountToman
    if (receiptToman != null && enteredTotalToman > 0.0 && abs(receiptToman.toDouble() - enteredTotalToman) > 0.5) {
        blocking.add(
            "مبلغ رسید (${formatNumberAsPersian(receiptToman.toDouble())} تومان) با مبلغ انتخابی (${formatNumberAsPersian(enteredTotalToman)} تومان) برابر نیست."
        )
    }

    val isVerified = blocking.isEmpty() &&
        receipt.isSuccessful == true &&
        receiptToman != null &&
        abs(receiptToman.toDouble() - enteredTotalToman) <= 0.5

    return ReceiptValidationSummary(
        blockingErrors = blocking,
        warnings = warns.distinct(),
        isVerifiedMatch = isVerified,
    )
}

fun ReceiptScanUiState.toAttachment(validation: ReceiptValidationSummary): ReceiptAttachment? {
    if (localImagePath == null && response?.receipt == null) return null
    return ReceiptAttachment(
        localImagePath = localImagePath,
        receipt = response?.receipt,
        isVerified = validation.isVerifiedMatch,
    )
}

@Composable
fun ReceiptScannerSection(
    enteredTotalToman: Double,
    scanState: ReceiptScanUiState,
    onScanStateChange: (ReceiptScanUiState) -> Unit,
    onScanFile: suspend (File) -> Result<ReceiptOcrResponse>,
    onApplyReceiptAmount: ((Double) -> Unit)? = null,
    modifier: Modifier = Modifier,
    title: String = "اسکن رسید کارتخوان (اختیاری - ضدخطا)",
    customValidation: ReceiptValidationSummary? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showPreview by remember { mutableStateOf(false) }

    val validation = customValidation ?: remember(scanState, enteredTotalToman) {
        evaluateReceiptValidation(scanState, enteredTotalToman)
    }

    fun processImageUri(uri: Uri) {
        scope.launch {
            onScanStateChange(scanState.copy(isScanning = true, scanError = null))
            val compressed = ReceiptImageHelper.compressUriToTempJpeg(context, uri)
            val file = compressed.getOrNull()
            if (file == null) {
                val detail = compressed.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                onScanStateChange(
                    scanState.copy(
                        isScanning = false,
                        scanError = detail ?: "آماده‌سازی تصویر رسید ناموفق بود."
                    )
                )
                return@launch
            }

            // پاک‌کردن فایل موقت قبلی در صورت اسکن مجدد
            ReceiptImageHelper.deleteTempScanSafely(scanState.localImagePath)

            val ocrResult = onScanFile(file)
            ocrResult.onSuccess { resp ->
                onScanStateChange(
                    ReceiptScanUiState(
                        isScanning = false,
                        localImagePath = file.absolutePath,
                        response = resp,
                        scanError = null,
                    )
                )
            }.onFailure { err ->
                onScanStateChange(
                    ReceiptScanUiState(
                        isScanning = false,
                        localImagePath = file.absolutePath,
                        response = null,
                        scanError = "عکس رسید ذخیره شد ولی خواندن خودکار انجام نشد (${err.message ?: "آفلاین"}). هنگام اتصال به اینترنت روی سرور ذخیره می‌شود.",
                    )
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

    val borderColor = when {
        validation.hasBlockingError -> MaterialTheme.colorScheme.error
        validation.isVerifiedMatch -> Color(0xFF2E7D32)
        validation.warnings.isNotEmpty() -> Color(0xFFEF6C00)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val bgColor = when {
        validation.hasBlockingError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        validation.isVerifiedMatch -> Color(0xFF2E7D32).copy(alpha = 0.08f)
        validation.warnings.isNotEmpty() -> Color(0xFFEF6C00).copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        color = bgColor,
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (scanState.localImagePath != null) {
                    IconButton(
                        onClick = {
                            ReceiptImageHelper.deleteTempScanSafely(scanState.localImagePath)
                            onScanStateChange(ReceiptScanUiState())
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "حذف رسید",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val file = ReceiptImageHelper.createCameraCaptureFile(context)
                        pendingCameraFile = file
                        val uri = ReceiptImageHelper.getUriForCaptureFile(context, file)
                        cameraLauncher.launch(uri)
                    },
                    enabled = !scanState.isScanning,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("دوربین")
                }

                OutlinedButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    enabled = !scanState.isScanning,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("گالری")
                }
            }

            if (scanState.isScanning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = "در حال خواندن اطلاعات رسید...",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            val receipt = scanState.response?.receipt
            if (receipt != null) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val statusColor = when {
                        validation.hasBlockingError -> MaterialTheme.colorScheme.error
                        validation.isVerifiedMatch -> Color(0xFF2E7D32)
                        else -> Color(0xFFEF6C00)
                    }
                    val statusIcon = when {
                        validation.hasBlockingError -> Icons.Default.Error
                        validation.isVerifiedMatch -> Icons.Default.CheckCircle
                        else -> Icons.Default.Warning
                    }
                    val statusText = when {
                        validation.hasBlockingError -> "مغایرت یا خطای رسید — ثبت قفل شد"
                        validation.isVerifiedMatch -> "رسید با مبلغ انتخابی مطابقت دارد"
                        else -> "نیاز به بررسی جزئیات رسید"
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }

                    receipt.amountToman?.let { amt ->
                        Text(
                            text = "مبلغ رسید: ${formatNumberAsPersian(amt.toDouble())} تومان (${formatNumberAsPersian((receipt.amountRial ?: amt * 10).toDouble())} ریال)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    receipt.dateTime?.takeIf { it.isNotBlank() }?.let { dt ->
                        Text(
                            text = "تاریخ/ساعت: \u2066${dt.toPersianDigits()}\u2069",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    receipt.rrn?.takeIf { it.isNotBlank() }?.let { rrn ->
                        Text(
                            text = "شماره مرجع: \u2066${rrn.toPersianDigits()}\u2069",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val metaParts = listOfNotNull(
                        receipt.terminalId?.takeIf { it.isNotBlank() }?.let { "پایانه: \u2066${it.toPersianDigits()}\u2069" },
                        receipt.bankName?.takeIf { it.isNotBlank() },
                        receipt.maskedCard?.takeIf { it.isNotBlank() }?.let { "\u2066${it.toPersianDigits()}\u2069" },
                    )
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" | "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            validation.blockingErrors.forEach { err ->
                Text(
                    text = "• $err",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            validation.warnings.forEach { warn ->
                Text(
                    text = "• $warn",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFEF6C00),
                )
            }

            if (receipt?.amountToman != null &&
                onApplyReceiptAmount != null &&
                enteredTotalToman > 0.0 &&
                abs(receipt.amountToman.toDouble() - enteredTotalToman) > 0.5 &&
                receipt.isSuccessful != false &&
                scanState.response?.isDuplicate != true
            ) {
                TextButton(
                    onClick = { onApplyReceiptAmount(receipt.amountToman.toDouble()) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("اعمال مبلغ رسید (${formatNumberAsPersian(receipt.amountToman.toDouble())} تومان)")
                }
            }

            if (scanState.localImagePath != null) {
                TextButton(onClick = { showPreview = true }) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("مشاهده عکس رسید")
                }
            }
        }
    }

    if (showPreview && scanState.localImagePath != null) {
        ReceiptImagePreviewDialog(
            localPath = scanState.localImagePath,
            paymentId = null,
            serverFileName = null,
            onDownloadServerImage = null,
            onDismiss = { showPreview = false }
        )
    }
}

@Composable
fun ReceiptDetailsBannerForExistingPayment(
    payment: PaymentRecord,
    onDownloadServerImage: suspend (paymentId: String, serverFileName: String, target: File) -> Result<File>,
) {
    val hasAnyReceipt = !payment.receiptImage.isNullOrBlank() ||
        !payment.localReceiptImagePath.isNullOrBlank() ||
        !payment.receiptRrn.isNullOrBlank()
    if (!hasAnyReceipt) return

    var showPreview by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (payment.receiptVerified) Icons.Default.CheckCircle else Icons.Default.Image,
                    contentDescription = null,
                    tint = if (payment.receiptVerified) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (payment.receiptVerified) "دارای رسید تأییدشده کارتخوان" else "تصویر رسید ضمیمه‌شده",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            payment.receiptDateTime?.takeIf { it.isNotBlank() }?.let {
                Text("تاریخ/ساعت رسید: \u2066${it.toPersianDigits()}\u2069", style = MaterialTheme.typography.bodySmall)
            }
            payment.receiptRrn?.takeIf { it.isNotBlank() }?.let {
                Text("شماره مرجع: \u2066${it.toPersianDigits()}\u2069", style = MaterialTheme.typography.bodySmall)
            }
            payment.receiptCard?.takeIf { it.isNotBlank() }?.let {
                Text("کارت: \u2066${it.toPersianDigits()}\u2069", style = MaterialTheme.typography.bodySmall)
            }
            if (!payment.receiptImage.isNullOrBlank() || !payment.localReceiptImagePath.isNullOrBlank()) {
                TextButton(onClick = { showPreview = true }) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("مشاهده تصویر رسید")
                }
            }
        }
    }

    if (showPreview) {
        ReceiptImagePreviewDialog(
            localPath = payment.localReceiptImagePath,
            paymentId = payment.id,
            serverFileName = payment.receiptImage,
            onDownloadServerImage = onDownloadServerImage,
            onDismiss = { showPreview = false }
        )
    }
}

@Composable
fun ReceiptImagePreviewDialog(
    localPath: String?,
    paymentId: String?,
    serverFileName: String?,
    onDownloadServerImage: (suspend (paymentId: String, serverFileName: String, target: File) -> Result<File>)?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(localPath, paymentId, serverFileName) {
        isLoading = true
        errorMsg = null
        val loaded = withContext(Dispatchers.IO) {
            val localFile = localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
            if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                return@withContext BitmapFactory.decodeFile(localFile.absolutePath)
            }
            if (!paymentId.isNullOrBlank() && !serverFileName.isNullOrBlank()) {
                val cached = ReceiptImageHelper.getCachedReceiptFile(context, paymentId)
                if (cached.exists() && cached.length() > 0L) {
                    BitmapFactory.decodeFile(cached.absolutePath)?.let { return@withContext it }
                }
                if (onDownloadServerImage != null) {
                    val dl = onDownloadServerImage(paymentId, serverFileName, cached).getOrNull()
                    if (dl != null && dl.exists()) {
                        return@withContext BitmapFactory.decodeFile(dl.absolutePath)
                    }
                }
            }
            null
        }
        bitmap = loaded
        if (loaded == null) {
            errorMsg = "تصویر رسید در دسترس نیست (اینترنت را بررسی کنید)."
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
                }

                when {
                    isLoading -> CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    bitmap != null -> Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "تصویر رسید کارتخوان",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 56.dp)
                    )
                    else -> Text(
                        text = errorMsg ?: "خطا در بارگذاری تصویر",
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
    }
}
