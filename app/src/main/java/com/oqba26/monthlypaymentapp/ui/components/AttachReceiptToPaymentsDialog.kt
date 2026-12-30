package com.oqba26.monthlypaymentapp.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.ReceiptAttachment
import com.oqba26.monthlypaymentapp.data.model.ReceiptOcrResponse
import com.oqba26.monthlypaymentapp.data.provider.DailyReconciliationCalculator
import com.oqba26.monthlypaymentapp.data.provider.ReceiptBatchAttachHelper
import com.oqba26.monthlypaymentapp.utils.ReceiptImageHelper
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import java.io.File
import kotlin.math.abs

@Composable
fun AttachReceiptToPaymentsDialog(
    personName: String,
    candidatePayments: List<PaymentRecord>,
    allPaymentsForDuplicateCheck: List<PaymentRecord> = emptyList(),
    initialScanState: ReceiptScanUiState = ReceiptScanUiState(),
    cleanupTempOnDismiss: Boolean = true,
    onScanFile: suspend (File, Set<String>) -> Result<ReceiptOcrResponse>,
    onConfirm: (List<PaymentRecord>, ReceiptAttachment) -> Unit,
    onDismiss: () -> Unit,
) {
    var scanState by remember { mutableStateOf(initialScanState) }
    var selectedIds by remember {
        mutableStateOf(
            ReceiptBatchAttachHelper.findSuggestedSelection(
                candidates = candidatePayments,
                receiptAmountToman = initialScanState.response?.receipt?.amountToman?.toDouble(),
            )
        )
    }
    var usedAutoSuggestion by remember { mutableStateOf(selectedIds.isNotEmpty()) }
    var lastSuggestedRrnKey by remember {
        mutableStateOf(
            initialScanState.response?.receipt?.let { "${it.rrn}-${it.amountToman}" }
        )
    }

    LaunchedEffect(scanState.response?.receipt?.amountToman, scanState.response?.receipt?.rrn) {
        val receipt = scanState.response?.receipt ?: return@LaunchedEffect
        val key = "${receipt.rrn}-${receipt.amountToman}"
        if (key != lastSuggestedRrnKey) {
            lastSuggestedRrnKey = key
            val suggested = ReceiptBatchAttachHelper.findSuggestedSelection(
                candidates = candidatePayments,
                receiptAmountToman = receipt.amountToman?.toDouble(),
            )
            if (suggested.isNotEmpty()) {
                selectedIds = suggested
                usedAutoSuggestion = true
            }
        }
    }

    val selectedPayments = remember(candidatePayments, selectedIds) {
        candidatePayments.filter { it.id in selectedIds }
    }
    val selectedTotal = remember(selectedPayments) {
        selectedPayments.sumOf { it.amount }
    }
    val validation = remember(scanState, selectedPayments, allPaymentsForDuplicateCheck) {
        ReceiptBatchAttachHelper.evaluateBatchReceiptValidation(
            scanState = scanState,
            selectedPayments = selectedPayments,
            allPaymentsForDuplicateCheck = allPaymentsForDuplicateCheck,
        )
    }

    val hasAnyReceiptData = scanState.localImagePath != null || scanState.response?.receipt != null
    val canConfirm = hasAnyReceiptData &&
        !scanState.isScanning &&
        selectedPayments.isNotEmpty() &&
        !validation.hasBlockingError

    val receiptToman = scanState.response?.receipt?.amountToman?.toDouble()
    val amountsMatch = receiptToman != null &&
        selectedPayments.isNotEmpty() &&
        abs(receiptToman - selectedTotal) <= 0.5

    fun handleDismiss() {
        if (cleanupTempOnDismiss) {
            ReceiptImageHelper.deleteTempScanSafely(scanState.localImagePath)
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = { handleDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "پیوست رسید به پرداخت‌های ثبت‌شده",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = personName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { handleDismiss() }) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    ReceiptScannerSection(
                        enteredTotalToman = selectedTotal,
                        scanState = scanState,
                        onScanStateChange = { newState ->
                            scanState = newState
                        },
                        onScanFile = { file -> onScanFile(file, selectedIds) },
                        title = "۱. اسکن یا انتخاب عکس رسید",
                        customValidation = validation,
                    )

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "۲. پرداخت‌های کارتخوان بدون رسید (${candidatePayments.size.toString().toPersianDigits()})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (usedAutoSuggestion && selectedPayments.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFE8F5E9),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "پیشنهاد خودکار بر اساس مبلغ رسید انتخاب شد (قابل تغییر).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF1B5E20),
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (candidatePayments.isEmpty()) {
                        Text(
                            text = "همه پرداخت‌های کارتخوان این شخص دارای رسید تأییدشده هستند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(candidatePayments, key = { it.id }) { payment ->
                                val isChecked = payment.id in selectedIds
                                val hasUnverifiedImage = !payment.receiptImage.isNullOrBlank() ||
                                    !payment.localReceiptImagePath.isNullOrBlank()
                                val timeMillis = DailyReconciliationCalculator.effectivePaymentTimeMillis(payment)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isChecked) 1.5.dp else 1.dp,
                                        color = if (isChecked) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    color = if (isChecked) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            usedAutoSuggestion = false
                                            selectedIds = if (isChecked) {
                                                selectedIds - payment.id
                                            } else {
                                                selectedIds + payment.id
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                usedAutoSuggestion = false
                                                selectedIds = if (checked) {
                                                    selectedIds + payment.id
                                                } else {
                                                    selectedIds - payment.id
                                                }
                                            },
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "${getPersianMonthName(payment.shamsiMonth)} ${payment.shamsiYear.toString().toPersianDigits()}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                Text(
                                                    text = "${formatNumberAsPersian(payment.amount)} تومان",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                            Text(
                                                text = formatTimestampToPersianDateTime(timeMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (hasUnverifiedImage) {
                                                Text(
                                                    text = "📎 دارای تصویر تأییدنشده (جایگزین می‌شود)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // خلاصه تطابق مبلغ
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            amountsMatch -> Color(0xFFE8F5E9)
                            validation.hasBlockingError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "جمع انتخاب‌شده (${selectedPayments.size.toString().toPersianDigits()} پرداخت): ${formatNumberAsPersian(selectedTotal)} تومان",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = if (amountsMatch) Color(0xFF1B5E20) else MaterialTheme.colorScheme.onSurface,
                            )
                            if (receiptToman != null) {
                                Text(
                                    text = if (amountsMatch) {
                                        "✅ با مبلغ کل رسید (${formatNumberAsPersian(receiptToman)} تومان) دقیقاً برابر است."
                                    } else {
                                        "مبلغ رسید: ${formatNumberAsPersian(receiptToman)} تومان"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        amountsMatch -> Color(0xFF2E7D32)
                                        selectedPayments.isNotEmpty() -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            } else if (hasAnyReceiptData) {
                                Text(
                                    text = "تصویر رسید ذخیره می‌شود و با وصل شدن اینترنت روی سرور همگام‌سازی خواهد شد.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selectedPayments.size > 1) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "مبلغ هر ماه بدون تغییر باقی می‌ماند و این رسید روی همه موارد انتخاب‌شده ثبت می‌شود.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (amountsMatch) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val attachment = scanState.toAttachment(validation) ?: return@Button
                                onConfirm(selectedPayments, attachment)
                            },
                            enabled = canConfirm,
                            modifier = Modifier.weight(1.4f),
                        ) {
                            val label = when {
                                selectedPayments.isEmpty() -> "پرداختی انتخاب نشده"
                                validation.isVerifiedMatch -> "تأیید و پیوست (${selectedPayments.size.toString().toPersianDigits()})"
                                else -> "پیوست تصویر (${selectedPayments.size.toString().toPersianDigits()})"
                            }
                            Text(label)
                        }
                        OutlinedButton(
                            onClick = { handleDismiss() },
                            modifier = Modifier.weight(0.8f),
                        ) {
                            Text("انصراف")
                        }
                    }
                }
            }
        }
    }
}
