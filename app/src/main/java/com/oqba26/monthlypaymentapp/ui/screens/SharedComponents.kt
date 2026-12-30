@file:Suppress("unused")

package com.oqba26.monthlypaymentapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.ReceiptAttachment
import com.oqba26.monthlypaymentapp.data.model.ReceiptOcrResponse
import com.oqba26.monthlypaymentapp.data.provider.PaymentCommitmentHelper
import com.oqba26.monthlypaymentapp.ui.components.PaymentDateTimeField
import com.oqba26.monthlypaymentapp.ui.components.ReceiptDetailsBannerForExistingPayment
import com.oqba26.monthlypaymentapp.ui.components.ReceiptScanUiState
import com.oqba26.monthlypaymentapp.ui.components.ReceiptScannerSection
import com.oqba26.monthlypaymentapp.ui.components.evaluateReceiptValidation
import com.oqba26.monthlypaymentapp.ui.components.toAttachment
import java.io.File
import com.oqba26.monthlypaymentapp.utils.PersianNumberVisualTransformation
import com.oqba26.monthlypaymentapp.utils.YearMonthPeriod
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.normalizeEpochMillis
import com.oqba26.monthlypaymentapp.utils.replaceDateTimeInDescription
import com.oqba26.monthlypaymentapp.utils.toPersianDigits

enum class PaymentAdjustmentMode {
    SURPLUS,
    DEFICIT
}

internal fun normalizeAmountInputDigits(value: String): String {
    val digitsOnly = value.filter { it.isDigit() || it in '\u0660'..'\u0669' || it in '\u06f0'..'\u06f9' }
    return digitsOnly.take(12).map {
        when (it) {
            in '\u0660'..'\u0669' -> (it.code - '\u0660'.code + '0'.code).toChar()
            in '\u06f0'..'\u06f9' -> (it.code - '\u06f0'.code + '0'.code).toChar()
            else -> it
        }
    }.joinToString("")
}

fun buildDescriptionWithSurplus(
    baseDescription: String,
    amount: Double,
    commitmentAmount: Double
): String {
    return PaymentCommitmentHelper.buildDescriptionWithAdjustment(
        baseDescription = baseDescription,
        amount = amount,
        commitmentAmount = commitmentAmount
    )
}

@Composable
fun PaymentAdjustmentModeRow(
    mode: PaymentAdjustmentMode,
    onModeChange: (PaymentAdjustmentMode) -> Unit,
    surplusLabel: String = "+ مازاد بر تعهد",
    deficitLabel: String = "- کسری از تعهد",
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = mode == PaymentAdjustmentMode.SURPLUS,
            onClick = { onModeChange(PaymentAdjustmentMode.SURPLUS) },
            label = {
                Text(
                    text = surplusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium
                )
            },
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = mode == PaymentAdjustmentMode.DEFICIT,
            onClick = { onModeChange(PaymentAdjustmentMode.DEFICIT) },
            label = {
                Text(
                    text = deficitLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium
                )
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun QuickAmountChipsRow(
    currentAmountText: String,
    commitmentAmount: Double,
    isSurplusMode: Boolean = false,
    isDeficitMode: Boolean = false,
    maxDeficitAmount: Double = 0.0,
    onAmountTextChange: (String) -> Unit
) {
    val currentVal = currentAmountText.toLongOrNull() ?: 0L
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = when {
                isDeficitMode -> "مبالغ سریع کسری:"
                isSurplusMode -> "مبالغ سریع مازاد:"
                else -> "مبالغ سریع:"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isDeficitMode) {
                val maxLimit = maxDeficitAmount.toLong()
                val deficitPresets = listOf(
                    50_000L to "۵۰ هزار",
                    100_000L to "۱۰۰ هزار",
                    150_000L to "۱۵۰ هزار",
                    200_000L to "۲۰۰ هزار",
                    500_000L to "۵۰۰ هزار"
                )
                val visibleDeficitPresets = if (maxLimit > 0L) {
                    deficitPresets.filter { (preset, _) -> preset < maxLimit }
                } else {
                    deficitPresets
                }
                visibleDeficitPresets.forEach { (preset, label) ->
                        FilterChip(
                            selected = currentVal == preset,
                            onClick = {
                                onAmountTextChange(if (currentVal == preset) "" else preset.toString())
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                if (currentVal > 0L) {
                    AssistChip(
                        onClick = { onAmountTextChange("") },
                        label = { Text("حذف کسری", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            } else if (isSurplusMode) {
                listOf(
                    50_000L to "۵۰ هزار",
                    100_000L to "۱۰۰ هزار",
                    200_000L to "۲۰۰ هزار",
                    500_000L to "۵۰۰ هزار"
                ).forEach { (preset, label) ->
                    FilterChip(
                        selected = currentVal == preset,
                        onClick = {
                            onAmountTextChange(if (currentVal == preset) "" else preset.toString())
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
                if (currentVal > 0L) {
                    AssistChip(
                        onClick = { onAmountTextChange("") },
                        label = { Text("حذف مازاد", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            } else {
                if (commitmentAmount > 0.0) {
                    val commitmentLong = commitmentAmount.toLong()
                    FilterChip(
                        selected = currentVal == commitmentLong,
                        onClick = { onAmountTextChange(commitmentLong.toString()) },
                        label = {
                            Text(
                                "مبلغ تعهد (${formatNumberAsPersian(commitmentAmount)})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
                listOf(
                    50_000L to "۵۰ هزار",
                    100_000L to "۱۰۰ هزار",
                    200_000L to "۲۰۰ هزار",
                    500_000L to "۵۰۰ هزار"
                ).forEach { (preset, label) ->
                    FilterChip(
                        selected = currentVal == preset,
                        onClick = {
                            onAmountTextChange(if (currentVal == preset) "" else preset.toString())
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }
    }
}

@Composable
fun PaymentTotalSummaryBadge(
    totalAmount: Double,
    surplusAmount: Double,
    deficitAmount: Double = 0.0,
    monthsCount: Int? = null
) {
    val hasSurplus = surplusAmount > 0.5
    val hasDeficit = !hasSurplus && deficitAmount > 0.5
    val containerColor = when {
        hasSurplus -> MaterialTheme.colorScheme.tertiaryContainer
        hasDeficit -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    }
    val contentColor = when {
        hasSurplus -> MaterialTheme.colorScheme.onTertiaryContainer
        hasDeficit -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val countPrefix = if (monthsCount != null && monthsCount > 1) {
            " (${monthsCount.toString().toPersianDigits()} ماه)"
        } else {
            ""
        }
        val text = when {
            totalAmount <= 0.0 -> "مبلغ قابل ثبت باید بیشتر از صفر باشد"
            hasSurplus -> "جمع کل قابل ثبت$countPrefix: ${formatNumberAsPersian(totalAmount)} تومان (${formatNumberAsPersian(surplusAmount)} مازاد بر تعهد)"
            hasDeficit -> "جمع کل قابل ثبت$countPrefix: ${formatNumberAsPersian(totalAmount)} تومان (${formatNumberAsPersian(deficitAmount)} کسری / باقیمانده تعهد)"
            else -> "جمع کل قابل ثبت$countPrefix: ${formatNumberAsPersian(totalAmount)} تومان"
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentMethodSelector(
    selectedMethod: PaymentMethod,
    onMethodSelected: (PaymentMethod) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "روش پرداخت:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            PaymentMethod.entries.forEach { method ->
                FilterChip(
                    selected = selectedMethod == method,
                    onClick = { onMethodSelected(method) },
                    label = {
                        Text(
                            text = method.persianTitle,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun EditPaymentDialog(
    paymentRecord: PaymentRecord,
    commitmentAmount: Double = 0.0,
    onScanReceipt: (suspend (File) -> Result<ReceiptOcrResponse>)? = null,
    onDownloadReceiptImage: (suspend (paymentId: String, serverFileName: String, target: File) -> Result<File>)? = null,
    onConfirm: (amount: Double, description: String, paymentMethod: String, receiptAttachment: ReceiptAttachment?, paymentTimestamp: Long) -> Unit,
    onDelete: () -> Unit,
    onShare: (PaymentRecord) -> Unit,
    onDismiss: () -> Unit
) {
    val hasCommitment = commitmentAmount > 0.0
    val isInitiallySurplus = hasCommitment && paymentRecord.amount > commitmentAmount + 0.5
    val isInitiallyDeficit = hasCommitment && paymentRecord.amount + 0.5 < commitmentAmount
    val initialMode = if (isInitiallyDeficit) PaymentAdjustmentMode.DEFICIT else PaymentAdjustmentMode.SURPLUS
    val initialBase = if (isInitiallySurplus || isInitiallyDeficit) {
        commitmentAmount.toLong().toString()
    } else {
        paymentRecord.amount.toLong().toString()
    }
    val initialAdjustment = when {
        isInitiallySurplus -> (paymentRecord.amount - commitmentAmount).toLong().toString()
        isInitiallyDeficit -> (commitmentAmount - paymentRecord.amount).toLong().toString()
        else -> ""
    }

    val initialPaymentTimestamp = remember(paymentRecord.id) {
        val raw = paymentRecord.createdAt?.takeIf { it > 0L } ?: paymentRecord.timestamp
        normalizeEpochMillis(raw).takeIf { it > 0L } ?: System.currentTimeMillis()
    }

    var amountText by remember { mutableStateOf(initialBase) }
    var adjustmentMode by remember { mutableStateOf(initialMode) }
    var adjustmentText by remember { mutableStateOf(initialAdjustment) }
    var description by remember { mutableStateOf(paymentRecord.description ?: "") }
    var selectedPaymentTimestamp by remember(paymentRecord.id) { mutableStateOf(initialPaymentTimestamp) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.fromCode(paymentRecord.paymentMethod)) }
    var receiptScanState by remember { mutableStateOf(ReceiptScanUiState()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val baseAmount = amountText.toDoubleOrNull() ?: 0.0
    val adjustmentAmount = if (hasCommitment) (adjustmentText.toDoubleOrNull() ?: 0.0) else 0.0
    val totalAmount = if (!hasCommitment || adjustmentMode == PaymentAdjustmentMode.SURPLUS) {
        baseAmount + adjustmentAmount
    } else {
        (baseAmount - adjustmentAmount).coerceAtLeast(0.0)
    }
    val receiptValidation = remember(receiptScanState, totalAmount, selectedMethod) {
        if (selectedMethod == PaymentMethod.POS) {
            evaluateReceiptValidation(receiptScanState, totalAmount)
        } else {
            evaluateReceiptValidation(ReceiptScanUiState(), totalAmount)
        }
    }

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
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ویرایش پرداخت",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { value -> amountText = normalizeAmountInputDigits(value) },
                            label = { Text(if (hasCommitment) "مبلغ تعهد (تومان)" else "مبلغ (به تومان)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = PersianNumberVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (hasCommitment) {
                            PaymentAdjustmentModeRow(
                                mode = adjustmentMode,
                                onModeChange = { newMode ->
                                    if (newMode != adjustmentMode) {
                                        adjustmentMode = newMode
                                        adjustmentText = ""
                                    }
                                }
                            )

                            OutlinedTextField(
                                value = adjustmentText,
                                onValueChange = { value -> adjustmentText = normalizeAmountInputDigits(value) },
                                label = {
                                    Text(
                                        if (adjustmentMode == PaymentAdjustmentMode.DEFICIT) {
                                            "مبلغ کسری (اختیاری - تومان)"
                                        } else {
                                            "مبلغ مازاد (اختیاری - تومان)"
                                        }
                                    )
                                },
                                placeholder = { Text("مثلاً ۱۰۰٬۰۰۰") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                visualTransformation = PersianNumberVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        QuickAmountChipsRow(
                            currentAmountText = if (hasCommitment) adjustmentText else amountText,
                            commitmentAmount = commitmentAmount,
                            isSurplusMode = hasCommitment && adjustmentMode == PaymentAdjustmentMode.SURPLUS,
                            isDeficitMode = hasCommitment && adjustmentMode == PaymentAdjustmentMode.DEFICIT,
                            maxDeficitAmount = baseAmount,
                            onAmountTextChange = {
                                if (hasCommitment) adjustmentText = it else amountText = it
                            }
                        )

                        if (hasCommitment) {
                            PaymentTotalSummaryBadge(
                                totalAmount = totalAmount,
                                surplusAmount = (totalAmount - commitmentAmount).coerceAtLeast(0.0),
                                deficitAmount = (commitmentAmount - totalAmount).coerceAtLeast(0.0)
                            )
                        }

                        PaymentMethodSelector(
                            selectedMethod = selectedMethod,
                            onMethodSelected = { selectedMethod = it }
                        )

                        if (onDownloadReceiptImage != null) {
                            ReceiptDetailsBannerForExistingPayment(
                                payment = paymentRecord,
                                onDownloadServerImage = onDownloadReceiptImage
                            )
                        }

                        if (selectedMethod == PaymentMethod.POS && onScanReceipt != null) {
                            ReceiptScannerSection(
                                enteredTotalToman = totalAmount,
                                scanState = receiptScanState,
                                onScanStateChange = { receiptScanState = it },
                                onScanFile = onScanReceipt,
                                onApplyReceiptAmount = { receiptToman ->
                                    if (hasCommitment) {
                                        if (receiptToman >= baseAmount) {
                                            adjustmentMode = PaymentAdjustmentMode.SURPLUS
                                            val diff = receiptToman - baseAmount
                                            adjustmentText = if (diff > 0.5) diff.toLong().toString() else ""
                                        } else {
                                            adjustmentMode = PaymentAdjustmentMode.DEFICIT
                                            adjustmentText = (baseAmount - receiptToman).toLong().toString()
                                        }
                                    } else {
                                        amountText = receiptToman.toLong().toString()
                                    }
                                }
                            )
                        }

                        PaymentDateTimeField(
                            timestampMillis = selectedPaymentTimestamp,
                            onTimestampChange = { newTs ->
                                selectedPaymentTimestamp = newTs
                                description = replaceDateTimeInDescription(description, newTs)
                            }
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("توضیحات (اختیاری)") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                val amountForReceipt = if (totalAmount > 0.0) totalAmount else paymentRecord.amount
                                val descForReceipt = buildDescriptionWithSurplus(description, amountForReceipt, commitmentAmount)
                                onShare(
                                    paymentRecord.copy(
                                        amount = amountForReceipt,
                                        description = descForReceipt,
                                        paymentMethod = selectedMethod.code,
                                        createdAt = selectedPaymentTimestamp
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("اشتراک‌گذاری رسید")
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
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text("حذف این پرداخت")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (!isSubmitting && totalAmount > 0.0 && !receiptValidation.hasBlockingError) {
                                    isSubmitting = true
                                    val amount = totalAmount
                                    val finalDesc = buildDescriptionWithSurplus(description, amount, commitmentAmount)
                                    val attachment = if (selectedMethod == PaymentMethod.POS) {
                                        receiptScanState.toAttachment(receiptValidation)
                                    } else null
                                    onConfirm(amount, finalDesc, selectedMethod.code, attachment, selectedPaymentTimestamp)
                                }
                            },
                            enabled = !isSubmitting && totalAmount > 0.0 && !receiptValidation.hasBlockingError && !receiptScanState.isScanning,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ذخیره")
                        }

                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text("لغو")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "حذف پرداخت",
            message = "آیا از حذف این رکورد پرداخت مطمئن هستید؟",
            onConfirm = {
                onDelete()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )

                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("حذف")
                        }

                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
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
fun AddPaymentDialog(
    personName: String,
    defaultAmount: Double,
    commitmentAmount: Double = defaultAmount,
    initialDescription: String = "",
    initialTimestampMillis: Long = remember { System.currentTimeMillis() },
    initialReceiptScanState: ReceiptScanUiState = ReceiptScanUiState(),
    onScanReceipt: (suspend (File) -> Result<ReceiptOcrResponse>)? = null,
    onConfirm: (amount: Double, description: String, paymentMethod: String, receiptAttachment: ReceiptAttachment?, paymentTimestamp: Long) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val hasCommitment = commitmentAmount > 0.0
    val isInitiallySurplus = hasCommitment && defaultAmount > commitmentAmount + 0.5
    val isInitiallyDeficit = hasCommitment && defaultAmount > 0.0 && defaultAmount + 0.5 < commitmentAmount
    val initialMode = if (isInitiallyDeficit) PaymentAdjustmentMode.DEFICIT else PaymentAdjustmentMode.SURPLUS
    val initialBase = if (isInitiallySurplus || isInitiallyDeficit) {
        commitmentAmount.toLong().toString()
    } else {
        defaultAmount.toLong().toString()
    }
    val initialAdjustment = when {
        isInitiallySurplus -> (defaultAmount - commitmentAmount).toLong().toString()
        isInitiallyDeficit -> (commitmentAmount - defaultAmount).toLong().toString()
        else -> ""
    }

    var rawAmount by remember { mutableStateOf(initialBase) }
    var adjustmentMode by remember { mutableStateOf(initialMode) }
    var adjustmentText by remember { mutableStateOf(initialAdjustment) }
    var description by remember { mutableStateOf(initialDescription) }
    var selectedPaymentTimestamp by remember { mutableStateOf(initialTimestampMillis) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.POS) }
    var receiptScanState by remember { mutableStateOf(initialReceiptScanState) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val baseAmount = rawAmount.toDoubleOrNull() ?: 0.0
    val adjustmentAmount = if (hasCommitment) (adjustmentText.toDoubleOrNull() ?: 0.0) else 0.0
    val totalAmount = if (!hasCommitment || adjustmentMode == PaymentAdjustmentMode.SURPLUS) {
        baseAmount + adjustmentAmount
    } else {
        (baseAmount - adjustmentAmount).coerceAtLeast(0.0)
    }
    val receiptValidation = remember(receiptScanState, totalAmount, selectedMethod) {
        if (selectedMethod == PaymentMethod.POS) {
            evaluateReceiptValidation(receiptScanState, totalAmount)
        } else {
            evaluateReceiptValidation(ReceiptScanUiState(), totalAmount)
        }
    }
    val title =
        if (onDelete != null) "ویرایش پرداخت برای $personName" else "ثبت پرداخت برای $personName"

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
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {

                        OutlinedTextField(
                            value = rawAmount,
                            onValueChange = { value -> rawAmount = normalizeAmountInputDigits(value) },
                            label = { Text(if (hasCommitment) "مبلغ تعهد (تومان)" else "مبلغ (به تومان)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = PersianNumberVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (hasCommitment) {
                            PaymentAdjustmentModeRow(
                                mode = adjustmentMode,
                                onModeChange = { newMode ->
                                    if (newMode != adjustmentMode) {
                                        adjustmentMode = newMode
                                        adjustmentText = ""
                                    }
                                }
                            )

                            OutlinedTextField(
                                value = adjustmentText,
                                onValueChange = { value -> adjustmentText = normalizeAmountInputDigits(value) },
                                label = {
                                    Text(
                                        if (adjustmentMode == PaymentAdjustmentMode.DEFICIT) {
                                            "مبلغ کسری (اختیاری - تومان)"
                                        } else {
                                            "مبلغ مازاد (اختیاری - تومان)"
                                        }
                                    )
                                },
                                placeholder = { Text("مثلاً ۱۰۰٬۰۰۰") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                visualTransformation = PersianNumberVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        QuickAmountChipsRow(
                            currentAmountText = if (hasCommitment) adjustmentText else rawAmount,
                            commitmentAmount = commitmentAmount,
                            isSurplusMode = hasCommitment && adjustmentMode == PaymentAdjustmentMode.SURPLUS,
                            isDeficitMode = hasCommitment && adjustmentMode == PaymentAdjustmentMode.DEFICIT,
                            maxDeficitAmount = baseAmount,
                            onAmountTextChange = {
                                if (hasCommitment) adjustmentText = it else rawAmount = it
                            }
                        )

                        if (hasCommitment) {
                            PaymentTotalSummaryBadge(
                                totalAmount = totalAmount,
                                surplusAmount = (totalAmount - commitmentAmount).coerceAtLeast(0.0),
                                deficitAmount = (commitmentAmount - totalAmount).coerceAtLeast(0.0)
                            )
                        }

                        PaymentMethodSelector(
                            selectedMethod = selectedMethod,
                            onMethodSelected = { selectedMethod = it }
                        )

                        if (selectedMethod == PaymentMethod.POS && onScanReceipt != null) {
                            ReceiptScannerSection(
                                enteredTotalToman = totalAmount,
                                scanState = receiptScanState,
                                onScanStateChange = { receiptScanState = it },
                                onScanFile = onScanReceipt,
                                onApplyReceiptAmount = { receiptToman ->
                                    if (hasCommitment) {
                                        if (receiptToman >= baseAmount) {
                                            adjustmentMode = PaymentAdjustmentMode.SURPLUS
                                            val diff = receiptToman - baseAmount
                                            adjustmentText = if (diff > 0.5) diff.toLong().toString() else ""
                                        } else {
                                            adjustmentMode = PaymentAdjustmentMode.DEFICIT
                                            adjustmentText = (baseAmount - receiptToman).toLong().toString()
                                        }
                                    } else {
                                        rawAmount = receiptToman.toLong().toString()
                                    }
                                }
                            )
                        }

                        PaymentDateTimeField(
                            timestampMillis = selectedPaymentTimestamp,
                            onTimestampChange = { newTs ->
                                selectedPaymentTimestamp = newTs
                                description = replaceDateTimeInDescription(description, newTs)
                            }
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("توضیحات (اختیاری)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (!isSubmitting && totalAmount > 0.0 && !receiptValidation.hasBlockingError) {
                                    isSubmitting = true
                                    val amountAsDouble = totalAmount
                                    val finalDesc = buildDescriptionWithSurplus(description, amountAsDouble, commitmentAmount)
                                    val attachment = if (selectedMethod == PaymentMethod.POS) {
                                        receiptScanState.toAttachment(receiptValidation)
                                    } else null
                                    onConfirm(amountAsDouble, finalDesc, selectedMethod.code, attachment, selectedPaymentTimestamp)
                                }
                            },
                            enabled = !isSubmitting && totalAmount > 0.0 && !receiptValidation.hasBlockingError && !receiptScanState.isScanning
                        ) {
                            val label = if (onDelete != null) "ویرایش" else "ثبت"
                            Text(label)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onDelete != null) {
                                Button(
                                    onClick = { showDeleteConfirm = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text("حذف")
                                }
                            }
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                Text("لغو")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        ConfirmDeleteDialog(
            title = "حذف پرداخت",
            message = "آیا از حذف این رکورد پرداخت برای $personName مطمئن هستید؟",
            onConfirm = {
                onDelete()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
fun BulkPaymentDialog(
    availablePeriods: List<YearMonthPeriod>,
    defaultAmount: Double,
    commitmentAmount: Double = defaultAmount,
    periodRemainingAmounts: Map<Int, Double> = emptyMap(),
    periodCommitmentAmounts: Map<Int, Double> = emptyMap(),
    personName: String? = null,
    initialReceiptScanState: ReceiptScanUiState = ReceiptScanUiState(),
    onScanReceipt: (suspend (File) -> Result<ReceiptOcrResponse>)? = null,
    onConfirm: (periodAmounts: Map<Int, Double>, paymentMethod: String, receiptAttachment: ReceiptAttachment?) -> Unit,
    onDismiss: () -> Unit,
) {
    val hasCommitment = commitmentAmount > 0.0
    val selectedPeriods = remember { mutableStateListOf<YearMonthPeriod>().apply { addAll(availablePeriods) } }
    var amountText by remember { mutableStateOf(defaultAmount.toLong().toString()) }
    var adjustmentMode by remember { mutableStateOf(PaymentAdjustmentMode.SURPLUS) }
    var adjustmentText by remember { mutableStateOf("") }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.POS) }
    var receiptScanState by remember { mutableStateOf(initialReceiptScanState) }
    var isSubmitting by remember { mutableStateOf(false) }

    val baseAmountPerMonth = amountText.toDoubleOrNull() ?: 0.0
    val adjustmentAmount = if (hasCommitment) (adjustmentText.toDoubleOrNull() ?: 0.0) else 0.0
    val selectedCount = selectedPeriods.size
    val hasMultipleYears = remember(availablePeriods) {
        availablePeriods.map { it.year }.distinct().size > 1
    }

    val (allocatedAmounts, expectedSelectedTotal) = PaymentCommitmentHelper.allocateBulkPeriodAmounts(
        selectedPeriods = selectedPeriods.toList(),
        baseAmountPerMonth = baseAmountPerMonth,
        defaultCommitment = defaultAmount,
        periodRemainingAmounts = periodRemainingAmounts,
        periodCommitmentAmounts = periodCommitmentAmounts,
        isDeficitMode = hasCommitment && adjustmentMode == PaymentAdjustmentMode.DEFICIT,
        adjustmentAmount = adjustmentAmount
    )
    val totalAmount = allocatedAmounts.values.sum()
    val totalSurplus = if (hasCommitment) (totalAmount - expectedSelectedTotal).coerceAtLeast(0.0) else 0.0
    val totalDeficit = if (hasCommitment) (expectedSelectedTotal - totalAmount).coerceAtLeast(0.0) else 0.0
    val receiptValidation = remember(receiptScanState, totalAmount, selectedMethod) {
        if (selectedMethod == PaymentMethod.POS) {
            evaluateReceiptValidation(receiptScanState, totalAmount)
        } else {
            evaluateReceiptValidation(ReceiptScanUiState(), totalAmount)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (personName.isNullOrBlank()) "پرداخت دسته جمعی" else "پرداخت دسته جمعی برای $personName",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("ماه‌های مورد نظر را انتخاب کنید:")

                        LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                            items(availablePeriods, key = { it.periodKey }) { period ->
                                    val periodRemaining = periodRemainingAmounts[period.periodKey]
                                    val periodCommitment = periodCommitmentAmounts[period.periodKey] ?: commitmentAmount
                                    val showPartialRemaining = hasCommitment &&
                                        periodRemaining != null &&
                                        periodRemaining > 0.0 &&
                                        periodRemaining + 0.5 < periodCommitment
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (selectedPeriods.contains(period)) selectedPeriods.remove(period)
                                                else selectedPeriods.add(period)
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = selectedPeriods.contains(period),
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    if (!selectedPeriods.contains(period)) selectedPeriods.add(period)
                                                } else {
                                                    selectedPeriods.remove(period)
                                                }
                                            }
                                        )
                                        Text(period.formatLabel(includeYear = hasMultipleYears))
                                        if (showPartialRemaining) {
                                            Text(
                                                text = " (باقیمانده: ${formatNumberAsPersian(periodRemaining)} ت)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                            }
                        }

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { value -> amountText = normalizeAmountInputDigits(value) },
                            label = {
                                Text(
                                    if (hasCommitment) "مبلغ تعهد هر ماه (تومان)" else "مبلغ برای هر ماه (تومان)"
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = PersianNumberVisualTransformation(),
                            singleLine = true
                        )

                        if (hasCommitment) {
                            PaymentAdjustmentModeRow(
                                mode = adjustmentMode,
                                onModeChange = { newMode ->
                                    if (newMode != adjustmentMode) {
                                        adjustmentMode = newMode
                                        adjustmentText = ""
                                    }
                                },
                                surplusLabel = "+ مازاد کل",
                                deficitLabel = "- کسری کل"
                            )

                            OutlinedTextField(
                                value = adjustmentText,
                                onValueChange = { value -> adjustmentText = normalizeAmountInputDigits(value) },
                                label = {
                                    Text(
                                        if (adjustmentMode == PaymentAdjustmentMode.DEFICIT) {
                                            "مبلغ کسری کل (اختیاری - تومان)"
                                        } else {
                                            "مبلغ مازاد کل (اختیاری - تومان)"
                                        }
                                    )
                                },
                                placeholder = { Text("مثلاً ۱۰۰٬۰۰۰") },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                visualTransformation = PersianNumberVisualTransformation(),
                                singleLine = true
                            )
                        }

                        QuickAmountChipsRow(
                            currentAmountText = if (hasCommitment) adjustmentText else amountText,
                            commitmentAmount = commitmentAmount,
                            isSurplusMode = hasCommitment && adjustmentMode == PaymentAdjustmentMode.SURPLUS,
                            isDeficitMode = hasCommitment && adjustmentMode == PaymentAdjustmentMode.DEFICIT,
                            maxDeficitAmount = expectedSelectedTotal,
                            onAmountTextChange = {
                                if (hasCommitment) adjustmentText = it else amountText = it
                            }
                        )

                        if (selectedCount > 0) {
                            PaymentTotalSummaryBadge(
                                totalAmount = totalAmount,
                                surplusAmount = totalSurplus,
                                deficitAmount = totalDeficit,
                                monthsCount = selectedCount
                            )
                        }

                        PaymentMethodSelector(
                            selectedMethod = selectedMethod,
                            onMethodSelected = { selectedMethod = it }
                        )

                        if (selectedMethod == PaymentMethod.POS && onScanReceipt != null) {
                            ReceiptScannerSection(
                                enteredTotalToman = totalAmount,
                                scanState = receiptScanState,
                                onScanStateChange = { receiptScanState = it },
                                onScanFile = onScanReceipt,
                                onApplyReceiptAmount = { receiptToman ->
                                    if (hasCommitment && selectedCount > 0) {
                                        if (receiptToman >= expectedSelectedTotal) {
                                            adjustmentMode = PaymentAdjustmentMode.SURPLUS
                                            val diff = receiptToman - expectedSelectedTotal
                                            adjustmentText = if (diff > 0.5) diff.toLong().toString() else ""
                                        } else {
                                            adjustmentMode = PaymentAdjustmentMode.DEFICIT
                                            adjustmentText = (expectedSelectedTotal - receiptToman).toLong().toString()
                                        }
                                    } else if (selectedCount > 0) {
                                        amountText = (receiptToman / selectedCount).toLong().toString()
                                    }
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                if (!isSubmitting && selectedPeriods.isNotEmpty() && totalAmount > 0.0 && !receiptValidation.hasBlockingError) {
                                    isSubmitting = true
                                    val attachment = if (selectedMethod == PaymentMethod.POS) {
                                        receiptScanState.toAttachment(receiptValidation)
                                    } else null
                                    onConfirm(allocatedAmounts, selectedMethod.code, attachment)
                                }
                            },
                            enabled = !isSubmitting && selectedPeriods.isNotEmpty() && totalAmount > 0.0 && !receiptValidation.hasBlockingError && !receiptScanState.isScanning
                        ) {
                            Text("ثبت پرداخت‌ها")
                        }

                        TextButton(onClick = onDismiss) {
                            Text("لغو")
                        }
                    }
                }
            }
        }
    }
}
