package com.oqba26.monthlypaymentapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.oqba26.monthlypaymentapp.utils.PersianDigitsTransformation
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.getShamsiMonthLength
import com.oqba26.monthlypaymentapp.utils.shamsiDateTimeToEpochMillis
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import saman.zamani.persiandate.PersianDate
import java.util.Date

private fun normalizeTimeDigits(input: String): String =
    input
        .filter { it.isDigit() || it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' }
        .take(2)
        .map {
            when (it) {
                in '\u0660'..'\u0669' -> (it.code - '\u0660'.code + '0'.code).toChar()
                in '\u06F0'..'\u06F9' -> (it.code - '\u06F0'.code + '0'.code).toChar()
                else -> it
            }
        }
        .joinToString("")

@Composable
fun PaymentDateTimeField(
    timestampMillis: Long,
    onTimestampChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "تاریخ و ساعت پرداخت",
    helperText: String = "این زمان در تب پرداخت‌شده‌ها، تراز روزانه و دوره‌ها استفاده می‌شود."
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showPicker = true },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatTimestampToPersianDateTime(timestampMillis),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "تغییر تاریخ و ساعت",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = "تغییر",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        if (helperText.isNotBlank()) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    if (showPicker) {
        ShamsiDateTimePickerDialog(
            initialTimestampMillis = timestampMillis,
            onConfirm = { newTs ->
                onTimestampChange(newTs)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
fun ShamsiDateTimePickerDialog(
    initialTimestampMillis: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialDate = remember(initialTimestampMillis) {
        PersianDate(Date(initialTimestampMillis))
    }
    val currentYear = remember { getCurrentShamsiYear() }

    var selectedYear by remember(initialTimestampMillis) { mutableIntStateOf(initialDate.shYear) }
    var selectedMonth by remember(initialTimestampMillis) { mutableIntStateOf(initialDate.shMonth) }
    var selectedDay by remember(initialTimestampMillis) { mutableIntStateOf(initialDate.shDay) }
    var hourText by remember(initialTimestampMillis) {
        mutableStateOf(initialDate.hour.toString().padStart(2, '0'))
    }
    var minuteText by remember(initialTimestampMillis) {
        mutableStateOf(initialDate.minute.toString().padStart(2, '0'))
    }

    val maxDay = remember(selectedYear, selectedMonth) {
        getShamsiMonthLength(selectedYear, selectedMonth)
    }
    if (selectedDay > maxDay) {
        selectedDay = maxDay
    }

    val yearOptions = remember(currentYear, initialDate.shYear) {
        val minYear = minOf(currentYear - 2, initialDate.shYear)
        val maxYear = maxOf(currentYear + 1, initialDate.shYear)
        (minYear..maxYear).toList().reversed()
    }

    val parsedHour = hourText.toIntOrNull()
    val parsedMinute = minuteText.toIntOrNull()
    val isHourValid = parsedHour != null && parsedHour in 0..23
    val isMinuteValid = parsedMinute != null && parsedMinute in 0..59
    val isValid = isHourValid && isMinuteValid

    val previewMillis = remember(selectedYear, selectedMonth, selectedDay, parsedHour, parsedMinute, isValid) {
        if (isValid) {
            shamsiDateTimeToEpochMillis(
                year = selectedYear,
                month = selectedMonth,
                day = selectedDay,
                hour = parsedHour!!,
                minute = parsedMinute!!
            )
        } else null
    }

    fun applyPersianDate(date: PersianDate, keepTime: Boolean = false) {
        selectedYear = date.shYear
        selectedMonth = date.shMonth
        selectedDay = date.shDay
        if (!keepTime) {
            hourText = date.hour.toString().padStart(2, '0')
            minuteText = date.minute.toString().padStart(2, '0')
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "انتخاب تاریخ و ساعت پرداخت",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { applyPersianDate(PersianDate(), keepTime = false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("اکنون", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                val yesterday = PersianDate(Date(System.currentTimeMillis() - 86_400_000L))
                                applyPersianDate(yesterday, keepTime = true)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("دیروز", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Text(
                        text = "تاریخ (شمسی):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Day selector
                        Box(modifier = Modifier.weight(0.9f)) {
                            var expandedDay by remember { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { expandedDay = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = selectedDay.toString().padStart(2, '0').toPersianDigits(),
                                    maxLines = 1
                                )
                            }
                            DropdownMenu(
                                expanded = expandedDay,
                                onDismissRequest = { expandedDay = false },
                                modifier = Modifier.heightIn(max = 260.dp)
                            ) {
                                (1..maxDay).forEach { day ->
                                    DropdownMenuItem(
                                        text = { Text(day.toString().padStart(2, '0').toPersianDigits()) },
                                        onClick = {
                                            selectedDay = day
                                            expandedDay = false
                                        }
                                    )
                                }
                            }
                        }

                        // Month selector
                        Box(modifier = Modifier.weight(1.35f)) {
                            var expandedMonth by remember { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { expandedMonth = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = getPersianMonthName(selectedMonth),
                                    maxLines = 1
                                )
                            }
                            DropdownMenu(
                                expanded = expandedMonth,
                                onDismissRequest = { expandedMonth = false },
                                modifier = Modifier.heightIn(max = 280.dp)
                            ) {
                                (1..12).forEach { month ->
                                    DropdownMenuItem(
                                        text = { Text(getPersianMonthName(month)) },
                                        onClick = {
                                            selectedMonth = month
                                            val newMax = getShamsiMonthLength(selectedYear, month)
                                            if (selectedDay > newMax) selectedDay = newMax
                                            expandedMonth = false
                                        }
                                    )
                                }
                            }
                        }

                        // Year selector
                        Box(modifier = Modifier.weight(1.1f)) {
                            var expandedYear by remember { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { expandedYear = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = selectedYear.toString().toPersianDigits(),
                                    maxLines = 1
                                )
                            }
                            DropdownMenu(
                                expanded = expandedYear,
                                onDismissRequest = { expandedYear = false },
                                modifier = Modifier.heightIn(max = 240.dp)
                            ) {
                                yearOptions.forEach { year ->
                                    DropdownMenuItem(
                                        text = { Text(year.toString().toPersianDigits()) },
                                        onClick = {
                                            selectedYear = year
                                            val newMax = getShamsiMonthLength(year, selectedMonth)
                                            if (selectedDay > newMax) selectedDay = newMax
                                            expandedYear = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Text(
                        text = "ساعت (۲۴ ساعته):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TimeUnitInput(
                                label = "ساعت",
                                value = hourText,
                                isError = hourText.isNotEmpty() && !isHourValid,
                                onValueChange = { hourText = normalizeTimeDigits(it) },
                                onStep = { delta ->
                                    val base = parsedHour?.coerceIn(0, 23) ?: initialDate.hour
                                    val next = (base + delta + 24) % 24
                                    hourText = next.toString().padStart(2, '0')
                                }
                            )
                            Text(
                                text = ":",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            TimeUnitInput(
                                label = "دقیقه",
                                value = minuteText,
                                isError = minuteText.isNotEmpty() && !isMinuteValid,
                                onValueChange = { minuteText = normalizeTimeDigits(it) },
                                onStep = { delta ->
                                    val base = parsedMinute?.coerceIn(0, 59) ?: initialDate.minute
                                    val next = (base + delta + 60) % 60
                                    minuteText = next.toString().padStart(2, '0')
                                }
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isValid) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                        }
                    ) {
                        Text(
                            text = if (previewMillis != null) {
                                "پیش‌نمایش: ${formatTimestampToPersianDateTime(previewMillis)}"
                            } else {
                                "ساعت باید بین ۰ تا ۲۳ و دقیقه بین ۰ تا ۵۹ باشد."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isValid) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (previewMillis != null) {
                                    onConfirm(previewMillis)
                                }
                            },
                            enabled = previewMillis != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تأیید")
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("انصراف")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeUnitInput(
    label: String,
    value: String,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    onStep: (Int) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(onClick = { onStep(1) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Add, contentDescription = "افزایش $label")
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            isError = isError,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = PersianDigitsTransformation(),
            textStyle = MaterialTheme.typography.titleLarge.copy(
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.width(86.dp)
        )
        IconButton(onClick = { onStep(-1) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Remove, contentDescription = "کاهش $label")
        }
    }
}
