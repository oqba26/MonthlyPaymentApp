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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.utils.PersianNumberVisualTransformation
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName

private val SURPLUS_TAG_REGEX = Regex("(?:\\s*[|\\-]\\s*)?[0-9۰-۹٬,]+\\s*تومان مازاد بر تعهد")

internal fun normalizeAmountInputDigits(value: String): String {
    val digitsOnly = value.filter { it.isDigit() || it in '\u0660'..'\u0669' || it in '\u06f0'..'\u06f9' }
    return digitsOnly.map {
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
    val cleaned = baseDescription.replace(SURPLUS_TAG_REGEX, "").trim()
    if (commitmentAmount <= 0.0 || amount <= commitmentAmount) {
        return cleaned
    }
    val surplus = amount - commitmentAmount
    val surplusText = "${formatNumberAsPersian(surplus)} تومان مازاد بر تعهد"
    return if (cleaned.isBlank()) surplusText else "$cleaned - $surplusText"
}

@Composable
fun QuickAmountChipsRow(
    currentAmountText: String,
    commitmentAmount: Double,
    isSurplusMode: Boolean = false,
    onAmountTextChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (isSurplusMode) "افزودن سریع به مازاد:" else "مبالغ سریع:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(50_000L to "+۵۰ هزار", 100_000L to "+۱۰۰ هزار", 200_000L to "+۲۰۰ هزار").forEach { (delta, label) ->
                AssistChip(
                    onClick = {
                        val current = currentAmountText.toLongOrNull() ?: 0L
                        onAmountTextChange((current + delta).toString())
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
            if (isSurplusMode) {
                if ((currentAmountText.toLongOrNull() ?: 0L) > 0L) {
                    AssistChip(
                        onClick = { onAmountTextChange("") },
                        label = { Text("حذف مازاد", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            } else {
                if (commitmentAmount > 0.0) {
                    AssistChip(
                        onClick = { onAmountTextChange(commitmentAmount.toLong().toString()) },
                        label = {
                            Text(
                                "مبلغ تعهد (${formatNumberAsPersian(commitmentAmount)})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
                listOf(100_000L to "۱۰۰ هزار", 200_000L to "۲۰۰ هزار", 500_000L to "۵۰۰ هزار").forEach { (preset, label) ->
                    AssistChip(
                        onClick = { onAmountTextChange(preset.toString()) },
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
    surplusAmount: Double
) {
    val hasSurplus = surplusAmount > 0.0
    Surface(
        color = if (hasSurplus) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val text = if (hasSurplus) {
            "جمع کل قابل ثبت: ${formatNumberAsPersian(totalAmount)} تومان (${formatNumberAsPersian(surplusAmount)} مازاد بر تعهد)"
        } else {
            "جمع کل قابل ثبت: ${formatNumberAsPersian(totalAmount)} تومان"
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (hasSurplus) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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
    onConfirm: (amount: Double, description: String, paymentMethod: String) -> Unit,
    onDelete: () -> Unit,
    onShare: (PaymentRecord) -> Unit,
    onDismiss: () -> Unit
) {
    val hasCommitment = commitmentAmount > 0.0
    val initialBase = if (hasCommitment && paymentRecord.amount > commitmentAmount) {
        commitmentAmount.toLong().toString()
    } else {
        paymentRecord.amount.toLong().toString()
    }
    val initialSurplus = if (hasCommitment && paymentRecord.amount > commitmentAmount) {
        (paymentRecord.amount - commitmentAmount).toLong().toString()
    } else {
        ""
    }

    var amountText by remember { mutableStateOf(initialBase) }
    var surplusText by remember { mutableStateOf(initialSurplus) }
    var description by remember { mutableStateOf(paymentRecord.description ?: "") }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.fromCode(paymentRecord.paymentMethod)) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val baseAmount = amountText.toDoubleOrNull() ?: 0.0
    val surplusAmount = if (hasCommitment) (surplusText.toDoubleOrNull() ?: 0.0) else 0.0
    val totalAmount = baseAmount + surplusAmount

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .heightIn(max = 660.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ویرایش پرداخت",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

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
                        OutlinedTextField(
                            value = surplusText,
                            onValueChange = { value -> surplusText = normalizeAmountInputDigits(value) },
                            label = { Text("مبلغ مازاد (اختیاری - تومان)") },
                            placeholder = { Text("مثلاً ۱۰۰٬۰۰۰") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = PersianNumberVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    QuickAmountChipsRow(
                        currentAmountText = if (hasCommitment) surplusText else amountText,
                        commitmentAmount = commitmentAmount,
                        isSurplusMode = hasCommitment,
                        onAmountTextChange = {
                            if (hasCommitment) surplusText = it else amountText = it
                        }
                    )

                    if (hasCommitment) {
                        PaymentTotalSummaryBadge(
                            totalAmount = totalAmount,
                            surplusAmount = (totalAmount - commitmentAmount).coerceAtLeast(0.0)
                        )
                    }

                    PaymentMethodSelector(
                        selectedMethod = selectedMethod,
                        onMethodSelected = { selectedMethod = it }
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
                                    paymentMethod = selectedMethod.code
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val amount = if (totalAmount > 0.0) totalAmount else paymentRecord.amount
                                val finalDesc = buildDescriptionWithSurplus(description, amount, commitmentAmount)
                                onConfirm(amount, finalDesc, selectedMethod.code)
                            },
                            enabled = totalAmount > 0.0,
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
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text("لغو")
                        }

                        Button(
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("حذف")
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
    onConfirm: (amount: Double, description: String, paymentMethod: String) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val hasCommitment = commitmentAmount > 0.0
    val initialBase = if (hasCommitment && defaultAmount > commitmentAmount) {
        commitmentAmount.toLong().toString()
    } else {
        defaultAmount.toLong().toString()
    }
    val initialSurplus = if (hasCommitment && defaultAmount > commitmentAmount) {
        (defaultAmount - commitmentAmount).toLong().toString()
    } else {
        ""
    }

    var rawAmount by remember { mutableStateOf(initialBase) }
    var surplusAmountText by remember { mutableStateOf(initialSurplus) }
    var description by remember { mutableStateOf(initialDescription) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.POS) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val baseAmount = rawAmount.toDoubleOrNull() ?: 0.0
    val surplusAmount = if (hasCommitment) (surplusAmountText.toDoubleOrNull() ?: 0.0) else 0.0
    val totalAmount = baseAmount + surplusAmount
    val title =
        if (onDelete != null) "ویرایش پرداخت برای $personName" else "ثبت پرداخت برای $personName"

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .heightIn(max = 660.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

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
                        OutlinedTextField(
                            value = surplusAmountText,
                            onValueChange = { value -> surplusAmountText = normalizeAmountInputDigits(value) },
                            label = { Text("مبلغ مازاد (اختیاری - تومان)") },
                            placeholder = { Text("مثلاً ۱۰۰٬۰۰۰") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = PersianNumberVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    QuickAmountChipsRow(
                        currentAmountText = if (hasCommitment) surplusAmountText else rawAmount,
                        commitmentAmount = commitmentAmount,
                        isSurplusMode = hasCommitment,
                        onAmountTextChange = {
                            if (hasCommitment) surplusAmountText = it else rawAmount = it
                        }
                    )

                    if (hasCommitment) {
                        PaymentTotalSummaryBadge(
                            totalAmount = totalAmount,
                            surplusAmount = (totalAmount - commitmentAmount).coerceAtLeast(0.0)
                        )
                    }

                    PaymentMethodSelector(
                        selectedMethod = selectedMethod,
                        onMethodSelected = { selectedMethod = it }
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("توضیحات (اختیاری)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val amountAsDouble = if (totalAmount > 0.0) totalAmount else defaultAmount
                                val finalDesc = buildDescriptionWithSurplus(description, amountAsDouble, commitmentAmount)
                                onConfirm(amountAsDouble, finalDesc, selectedMethod.code)
                            },
                            enabled = totalAmount > 0.0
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
    availableMonths: List<Int>,
    defaultAmount: Double,
    onConfirm: (List<Int>, Double, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedMonths = remember { mutableStateListOf<Int>().apply { addAll(availableMonths) } }
    var amountText by remember { mutableStateOf(defaultAmount.toInt().toString()) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.POS) }

    Dialog(
        onDismissRequest = onDismiss
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "پرداخت دسته جمعی",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text("ماه‌های مورد نظر را انتخاب کنید:")

                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(availableMonths) { month ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (selectedMonths.contains(month)) selectedMonths.remove(month)
                                        else selectedMonths.add(month)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selectedMonths.contains(month),
                                    onCheckedChange = { checked ->
                                        if (checked) selectedMonths.add(month)
                                        else selectedMonths.remove(month)
                                    }
                                )
                                Text(getPersianMonthName(month))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { value -> amountText = normalizeAmountInputDigits(value) },
                        label = { Text("مبلغ برای هر ماه (تومان)") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = PersianNumberVisualTransformation()
                    )

                    PaymentMethodSelector(
                        selectedMethod = selectedMethod,
                        onMethodSelected = { selectedMethod = it }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                val finalAmount = amountText.toDoubleOrNull() ?: defaultAmount
                                onConfirm(selectedMonths.toList(), finalAmount, selectedMethod.code)
                            },
                            enabled = selectedMonths.isNotEmpty()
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
