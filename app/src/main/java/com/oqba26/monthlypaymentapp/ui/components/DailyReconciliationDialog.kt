package com.oqba26.monthlypaymentapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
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
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oqba26.monthlypaymentapp.data.provider.BankProviderStatus
import com.oqba26.monthlypaymentapp.data.provider.DailyBalanceAndReconciliation
import com.oqba26.monthlypaymentapp.data.provider.DailyPaymentEntry
import com.oqba26.monthlypaymentapp.utils.PersianNumberVisualTransformation
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDate
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianTime
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyReconciliationDialog(
    data: DailyBalanceAndReconciliation,
    onRefreshBank: () -> Unit,
    onDismiss: () -> Unit
) {
    var manualPosInput by remember { mutableStateOf("") }
    var showYesterdayPosList by remember { mutableStateOf(false) }
    var showShaparakItems by remember { mutableStateOf(false) }
    var showCardToCardItems by remember { mutableStateOf(false) }
    var showAccountDepositItems by remember { mutableStateOf(false) }

    val manualPosAmount = manualPosInput.toDoubleOrNull()
    val manualDiff = data.manualPosDiff(manualPosAmount)
    val todayPersonGroups = remember(data.todayPayments) { groupDailyPaymentsByPerson(data.todayPayments) }
    val yesterdayPosPersonGroups = remember(data.yesterdayPosPayments) { groupDailyPaymentsByPerson(data.yesterdayPosPayments) }
    val yesterdayOtherPosPersonGroups = remember(data.yesterdaySalaryOtherPosPayments) { groupDailyPaymentsByPerson(data.yesterdaySalaryOtherPosPayments) }
    val yesterdayMosquePosPersonGroups = remember(data.yesterdayMosquePosPayments) { groupDailyPaymentsByPerson(data.yesterdayMosquePosPayments) }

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
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "تراز روزانه و مغایرت‌گیری",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "امروز ${formatTimestampToPersianDate(System.currentTimeMillis())} • فقط حقوق ماهانه",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshBank,
                            enabled = data.providerStatus != BankProviderStatus.LOADING
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "بروزرسانی از پیام‌حساب")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }

                    if (data.providerStatus == BankProviderStatus.LOADING) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. خلاصه امروز اپ به تفکیک روش پرداخت
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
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
                                        text = "جمع پرداختی‌های امروز (${data.todayCount.toString().toPersianDigits()} مورد)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${formatNumberAsPersian(data.todayTotal)} تومان",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    maxItemsInEachRow = 2
                                ) {
                                    MethodStatChip(
                                        title = "کارتخوان",
                                        amount = data.todayPosTotal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MethodStatChip(
                                        title = "کارت پست‌بانک",
                                        amount = data.todayCardPostBankTotal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MethodStatChip(
                                        title = "کارت سایر",
                                        amount = data.todayCardOtherTotal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MethodStatChip(
                                        title = "نقدی",
                                        amount = data.todayCashTotal,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // 2. وضعیت اتصال و مغایرت‌گیری با پیام‌حساب
                        when (data.providerStatus) {
                            BankProviderStatus.NOT_INSTALLED -> {
                                StatusBanner(
                                    text = "برنامه «حسابداری پیامک بانکی» (PayamHesab) روی این دستگاه نصب نیست؛ امکان مغایرت‌گیری خودکار با بانک وجود ندارد."
                                )
                            }
                            BankProviderStatus.PERMISSION_DENIED -> {
                                StatusBanner(
                                    text = "دسترسی امن به اطلاعات پیام‌حساب تأیید نشد (امضای دو برنامه باید یکسان باشد)."
                                )
                            }
                            BankProviderStatus.ERROR -> {
                                StatusBanner(
                                    text = data.providerError ?: "خطا در خواندن اطلاعات پیام‌حساب"
                                )
                            }
                            BankProviderStatus.AVAILABLE, BankProviderStatus.LOADING, BankProviderStatus.IDLE -> {
                                // الف) شاپرک امروز در برابر کارتخوان دیروز
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "مغایرت‌گیری شاپرک (تسویه پوز دیروز)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        ComparisonRow("واریز پایا/ساتنا شاپرک امروز (پست‌بانک):", data.todayShaparakTotal)
                                        ComparisonRow("کارتخوان دیروز حقوق در برنامه:", data.yesterdayPosTotal)
                                        if (data.yesterdaySalaryOtherPosTotal > 0) {
                                            ComparisonRow("کارتخوان دیروز غیرمتعهد در برنامه:", data.yesterdaySalaryOtherPosTotal)
                                        }
                                        if (data.yesterdayMosquePosTotal > 0) {
                                            ComparisonRow("کارتخوان دیروز مسجد در برنامه:", data.yesterdayMosquePosTotal)
                                        }
                                        if (data.yesterdaySalaryOtherPosTotal > 0 || data.yesterdayMosquePosTotal > 0) {
                                            ComparisonRow("جمع کل کارتخوان دیروز (مشترک):", data.yesterdayCombinedPosTotal)
                                        }

                                        ReconciliationStatusBadge(
                                            isBalanced = data.isShaparakBalanced,
                                            diff = data.shaparakVsYesterdayPosDiff,
                                            balancedText = "تراز دقیق",
                                            positiveDiffHint = "واریز شاپرک بانک بیشتر است",
                                            negativeDiffHint = "کارتخوان دیروز برنامه بیشتر است"
                                        )

                                        if (data.todayShaparakItems.isNotEmpty()) {
                                            TextButton(
                                                onClick = { showShaparakItems = !showShaparakItems },
                                                modifier = Modifier.align(Alignment.Start)
                                            ) {
                                                Text(
                                                    if (showShaparakItems) "بستن ریز واریز شاپرک بانک"
                                                    else "مشاهده ریز واریز شاپرک بانک (${data.todayShaparakItems.size.toString().toPersianDigits()})"
                                                )
                                            }
                                            if (showShaparakItems) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    data.todayShaparakItems.forEach { rec ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = "• ${rec.title.ifBlank { "واریز شاپرک" }} (${formatTimestampToPersianTime(rec.timestamp)})",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Text(
                                                                text = "${formatNumberAsPersian(rec.amountToman)} ت",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (data.yesterdayPosPayments.isNotEmpty() || data.yesterdaySalaryOtherPosPayments.isNotEmpty() || data.yesterdayMosquePosPayments.isNotEmpty()) {
                                            val totalYestCount = data.yesterdayPosPayments.size + data.yesterdaySalaryOtherPosPayments.size + data.yesterdayMosquePosPayments.size
                                            TextButton(
                                                onClick = { showYesterdayPosList = !showYesterdayPosList },
                                                modifier = Modifier.align(Alignment.Start)
                                            ) {
                                                Text(
                                                    if (showYesterdayPosList) "بستن لیست کارتخوان دیروز"
                                                    else "مشاهده ریز کارتخوان دیروز (${totalYestCount.toString().toPersianDigits()})"
                                                )
                                            }
                                            if (showYesterdayPosList) {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    yesterdayPosPersonGroups.forEach { group ->
                                                        DailyCompactGroupRow(
                                                            group = group,
                                                            prefix = "",
                                                            accentColor = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                    yesterdayOtherPosPersonGroups.forEach { group ->
                                                        DailyCompactGroupRow(
                                                            group = group,
                                                            prefix = "[غیرمتعهد] ",
                                                            accentColor = MaterialTheme.colorScheme.tertiary
                                                        )
                                                    }
                                                    yesterdayMosquePosPersonGroups.forEach { group ->
                                                        DailyCompactGroupRow(
                                                            group = group,
                                                            prefix = "[مسجد] ",
                                                            accentColor = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // ب) کارت‌به‌کارت امروز پست‌بانک
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "مغایرت‌گیری کارت‌به‌کارت امروز",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        ComparisonRow("واریز به کارت امروز (پست‌بانک):", data.todayCardToCardBankTotal)
                                        ComparisonRow("کارت‌به‌کارت پست‌بانک حقوق (اپ):", data.todayCardPostBankTotal)
                                        if (data.todaySalaryOtherCardPostBankTotal > 0) {
                                            ComparisonRow("کارت‌به‌کارت پست‌بانک غیرمتعهد (اپ):", data.todaySalaryOtherCardPostBankTotal)
                                        }
                                        if (data.todayMosqueCardPostBankTotal > 0) {
                                            ComparisonRow("کارت‌به‌کارت پست‌بانک مسجد (اپ):", data.todayMosqueCardPostBankTotal)
                                        }
                                        if (data.todaySalaryOtherCardPostBankTotal > 0 || data.todayMosqueCardPostBankTotal > 0) {
                                            ComparisonRow("جمع کل کارت‌به‌کارت پست‌بانک (مشترک):", data.todayCombinedCardPostBankTotal)
                                        }
                                        if (data.todayCardOtherTotal > 0) {
                                            ComparisonRow("کارت‌به‌کارت سایر (محض اطلاع):", data.todayCardOtherTotal)
                                        }
                                        if (data.todayAccountDepositTotal > 0) {
                                            ComparisonRow("سایر واریزی‌های حساب امروز پست‌بانک:", data.todayAccountDepositTotal)
                                        }

                                        ReconciliationStatusBadge(
                                            isBalanced = data.isCardToCardBalanced,
                                            diff = data.cardToCardBankVsAppDiff,
                                            balancedText = "تراز دقیق",
                                            positiveDiffHint = "واریز کارت بانکی بیشتر است",
                                            negativeDiffHint = "ثبت‌شده در برنامه بیشتر است"
                                        )

                                        if (data.todayPersonalBankIncomeCount > 0 || data.todayPersonalBankIncomeTotal > 0.0) {
                                            Text(
                                                text = "واریز شخصی امروز (خارج از تراز حقوق/مسجد، ${data.todayPersonalBankIncomeCount.toString().toPersianDigits()} مورد): ${formatNumberAsPersian(data.todayPersonalBankIncomeTotal)} تومان",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF00695C),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }

                                        if (data.todayCardToCardBankItems.isNotEmpty()) {
                                            TextButton(
                                                onClick = { showCardToCardItems = !showCardToCardItems },
                                                modifier = Modifier.align(Alignment.Start)
                                            ) {
                                                Text(
                                                    if (showCardToCardItems) "بستن ریز کارت‌به‌کارت بانک"
                                                    else "مشاهده ریز کارت‌به‌کارت بانک (${data.todayCardToCardBankItems.size.toString().toPersianDigits()})"
                                                )
                                            }
                                            if (showCardToCardItems) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    data.todayCardToCardBankItems.forEach { rec ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = "• ${rec.title.ifBlank { "واریز به کارت" }} (${formatTimestampToPersianTime(rec.timestamp)})",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Text(
                                                                text = "${formatNumberAsPersian(rec.amountToman)} ت",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (data.todayAccountDepositItems.isNotEmpty()) {
                                            TextButton(
                                                onClick = { showAccountDepositItems = !showAccountDepositItems },
                                                modifier = Modifier.align(Alignment.Start)
                                            ) {
                                                Text(
                                                    if (showAccountDepositItems) "بستن ریز واریز به حساب"
                                                    else "مشاهده ریز واریز به حساب (${data.todayAccountDepositItems.size.toString().toPersianDigits()})"
                                                )
                                            }
                                            if (showAccountDepositItems) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    data.todayAccountDepositItems.forEach { rec ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = "• ${rec.title.ifBlank { "واریز به حساب" }} (${formatTimestampToPersianTime(rec.timestamp)})",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Text(
                                                                text = "${formatNumberAsPersian(rec.amountToman)} ت",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.Bold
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

                        // 3. کنترل شبانه جمع دستگاه کارتخوان
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "کنترل شبانه دستگاه کارتخوان",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedTextField(
                                    value = manualPosInput,
                                    onValueChange = { value ->
                                        val digits = value.filter { it.isDigit() || it in '\u0660'..'\u0669' || it in '\u06f0'..'\u06f9' }
                                        manualPosInput = digits.take(12).map {
                                            when (it) {
                                                in '\u0660'..'\u0669' -> (it.code - '\u0660'.code + '0'.code).toChar()
                                                in '\u06f0'..'\u06f9' -> (it.code - '\u06f0'.code + '0'.code).toChar()
                                                else -> it
                                            }
                                        }.joinToString("")
                                    },
                                    label = { Text("جمع تسویه دستگاه کارتخوان امروز (تومان)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    visualTransformation = PersianNumberVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (manualDiff != null) {
                                    ReconciliationStatusBadge(
                                        isBalanced = abs(manualDiff) < 0.5,
                                        diff = manualDiff,
                                        balancedText = "کارتخوان امروز تراز دقیق دارد",
                                        positiveDiffHint = "جمع دستگاه پوز بیشتر است",
                                        negativeDiffHint = "جمع کارتخوان برنامه بیشتر است"
                                    )
                                } else {
                                    val posLabel = if (data.todayMosquePosTotal > 0 || data.todaySalaryOtherPosTotal > 0) {
                                        val parts = buildList {
                                            add("${formatNumberAsPersian(data.todayPosTotal)} متعهد")
                                            if (data.todaySalaryOtherPosTotal > 0) add("${formatNumberAsPersian(data.todaySalaryOtherPosTotal)} غیرمتعهد")
                                            if (data.todayMosquePosTotal > 0) add("${formatNumberAsPersian(data.todayMosquePosTotal)} مسجد")
                                        }
                                        "جمع کارتخوان امروز: ${parts.joinToString(" + ")} = ${formatNumberAsPersian(data.todayCombinedPosTotal)} تومان"
                                    } else {
                                        "جمع کارتخوان ثبت‌شده امروز در برنامه: ${formatNumberAsPersian(data.todayPosTotal)} تومان"
                                    }
                                    Text(
                                        text = posLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // 4. لیست پرداختی‌های امروز
                        if (todayPersonGroups.isNotEmpty()) {
                            HorizontalDivider()
                            val headerSuffix = if (todayPersonGroups.size != data.todayPayments.size) {
                                " (${data.todayPayments.size.toString().toPersianDigits()} مورد • ${todayPersonGroups.size.toString().toPersianDigits()} نفر)"
                            } else {
                                ""
                            }
                            Text(
                                text = "پرداختی‌های ثبت‌شده امروز$headerSuffix",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                todayPersonGroups.forEach { group ->
                                    DailyPersonGroupCard(group = group)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("بستن")
                    }
                }
            }
        }
    }
}

private data class DailyPersonGroup(
    val personKey: String,
    val personName: String,
    val totalAmount: Double,
    val latestTimestamp: Long,
    val payments: List<DailyPaymentEntry>
)

private fun groupDailyPaymentsByPerson(entries: List<DailyPaymentEntry>): List<DailyPersonGroup> {
    return entries
        .groupBy { it.personId.ifBlank { it.personName } }
        .entries
        .map { (key, personPayments) ->
            val sorted = personPayments.sortedWith(
                compareByDescending<DailyPaymentEntry> { it.timestamp }
                    .thenByDescending { it.shamsiYear }
                    .thenByDescending { it.shamsiMonth }
            )
            DailyPersonGroup(
                personKey = key,
                personName = sorted.first().personName,
                totalAmount = sorted.sumOf { it.amount },
                latestTimestamp = sorted.maxOf { it.timestamp },
                payments = sorted
            )
        }
        .sortedByDescending { it.latestTimestamp }
}

private fun formatDailyGroupSummary(payments: List<DailyPaymentEntry>): String {
    val distinctYears = payments.map { it.shamsiYear }.distinct()
    val monthsPart = if (distinctYears.size == 1) {
        val monthNames = payments.map { getPersianMonthName(it.shamsiMonth) }.distinct()
        "بابت ${monthNames.joinToString("، ")} ${distinctYears.first().toString().toPersianDigits()}"
    } else {
        val monthYearLabels = payments.map {
            "${getPersianMonthName(it.shamsiMonth)} ${it.shamsiYear.toString().toPersianDigits()}"
        }.distinct()
        "بابت ${monthYearLabels.joinToString("، ")}"
    }
    val methodsPart = payments.map { it.paymentMethod.shortTitle }.distinct().joinToString("، ")
    val distinctTimes = payments.map { formatTimestampToPersianTime(it.timestamp) }.distinct()
    val timePart = distinctTimes.firstOrNull().orEmpty()
    return listOf(monthsPart, methodsPart, timePart).filter { it.isNotBlank() }.joinToString(" • ")
}

@Composable
private fun DailyPersonGroupCard(group: DailyPersonGroup) {
    if (group.payments.size <= 1) {
        val entry = group.payments.firstOrNull() ?: return
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entry.personName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (entry.isNonCommitted) {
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
                        text = "بابت ${getPersianMonthName(entry.shamsiMonth)} ${entry.shamsiYear.toString().toPersianDigits()} • ${entry.paymentMethod.shortTitle} • ${formatTimestampToPersianTime(entry.timestamp)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (entry.paymentMethod == PaymentMethod.POS) {
                        val badgeText = when {
                            entry.receiptVerified -> "✅ رسید تاییدشده"
                            entry.hasReceiptImage -> "📎 دارای تصویر رسید"
                            else -> "⚠️ بدون رسید"
                        }
                        val badgeColor = when {
                            entry.receiptVerified -> Color(0xFF2E7D32)
                            entry.hasReceiptImage -> MaterialTheme.colorScheme.primary
                            else -> Color(0xFFEF6C00)
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Text(
                    text = "${formatNumberAsPersian(entry.amount)} ت",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }

    var expanded by remember(group.personKey) { mutableStateOf(false) }
    val summaryText = remember(group.payments) { formatDailyGroupSummary(group.payments) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (group.payments.all { it.isNonCommitted }) {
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
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "بستن جزئیات" else "نمایش جزئیات",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        group.payments.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append("بابت ${getPersianMonthName(entry.shamsiMonth)} ${entry.shamsiYear.toString().toPersianDigits()} • ${entry.paymentMethod.shortTitle} • ${formatTimestampToPersianTime(entry.timestamp)}")
                                        if (entry.paymentMethod == PaymentMethod.POS) {
                                            append(
                                                when {
                                                    entry.receiptVerified -> " • ✅ رسید"
                                                    entry.hasReceiptImage -> " • 📎 تصویر"
                                                    else -> " • ⚠️ بدون رسید"
                                                }
                                            )
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${formatNumberAsPersian(entry.amount)} ت",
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
}

@Composable
private fun DailyCompactGroupRow(
    group: DailyPersonGroup,
    prefix: String,
    accentColor: Color
) {
    if (group.payments.size <= 1) {
        val entry = group.payments.firstOrNull() ?: return
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "• $prefix${entry.personName} (${formatTimestampToPersianTime(entry.timestamp)})",
                style = MaterialTheme.typography.bodySmall,
                color = accentColor,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${formatNumberAsPersian(entry.amount)} ت",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
        return
    }

    var expanded by remember(prefix, group.personKey) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "• $prefix${group.personName} (${group.payments.size.toString().toPersianDigits()} مورد)",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${formatNumberAsPersian(group.totalAmount)} ت",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = accentColor.copy(alpha = 0.75f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                group.payments.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "بابت ${getPersianMonthName(entry.shamsiMonth)} ${entry.shamsiYear.toString().toPersianDigits()} • ${formatTimestampToPersianTime(entry.timestamp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatNumberAsPersian(entry.amount)} ت",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MethodStatChip(
    title: String,
    amount: Double,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${formatNumberAsPersian(amount)} ت",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ComparisonRow(label: String, amount: Double) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${formatNumberAsPersian(amount)} تومان",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ReconciliationStatusBadge(
    isBalanced: Boolean,
    diff: Double,
    balancedText: String,
    positiveDiffHint: String,
    negativeDiffHint: String
) {
    val bgColor = if (isBalanced) {
        Color(0xFF1B5E20).copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val fgColor = if (isBalanced) {
        Color(0xFF1B5E20)
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val message = if (isBalanced) {
        balancedText
    } else {
        val absDiffText = formatNumberAsPersian(abs(diff))
        val hint = if (diff > 0) positiveDiffHint else negativeDiffHint
        "$absDiffText تومان مغایرت ($hint)"
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isBalanced) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fgColor
            )
        }
    }
}

@Composable
private fun StatusBanner(
    text: String
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
