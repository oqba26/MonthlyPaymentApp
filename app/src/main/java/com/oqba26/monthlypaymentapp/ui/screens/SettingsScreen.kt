package com.oqba26.monthlypaymentapp.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.oqba26.monthlypaymentapp.data.model.DeviceRecord
import com.oqba26.monthlypaymentapp.utils.getDeviceHardwareId
import com.oqba26.monthlypaymentapp.utils.getDeviceModelName
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import com.oqba26.monthlypaymentapp.core.manager.BackupManager
import com.oqba26.monthlypaymentapp.core.manager.SnapshotInfo
import com.oqba26.monthlypaymentapp.core.manager.SnapshotStorageLocation
import com.oqba26.monthlypaymentapp.utils.CYCLE_START_DAY
import com.oqba26.monthlypaymentapp.utils.CollectionCycleKey
import com.oqba26.monthlypaymentapp.utils.PersianDigitsTransformation
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.PersianNumberVisualTransformation
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiDay
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiMonth
import com.oqba26.monthlypaymentapp.utils.getCurrentShamsiYear
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import com.oqba26.monthlypaymentapp.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.oqba26.monthlypaymentapp.R
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    onLogout: () -> Unit,
    onOpenBulkSms: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = hiltViewModel()
    val coroutineScope = rememberCoroutineScope()

    val defaultAmount by viewModel.defaultPaymentAmount.collectAsState()
    val selectedFont by viewModel.selectedFont.collectAsState()

    var backupJsonToRestore by remember { mutableStateOf<String?>(null) }
    var showSnapshotDialog by remember { mutableStateOf(false) }
    var snapshotToRestore by remember { mutableStateOf<SnapshotInfo?>(null) }
    val snapshots by viewModel.snapshots.collectAsState()
    val externalBackupFolderLabel by viewModel.externalBackupFolderLabel.collectAsState()
    val isOperatorModeTop by viewModel.isOperatorMode.collectAsState()
    val isMasterDeviceTop by viewModel.isMasterDevice.collectAsState()

    val externalBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.configureExternalBackupFolder(treeUri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri ->
            uri?.let {
                coroutineScope.launch {
                    try {
                        val jsonString = viewModel.createBackupJsonSuspend()
                        context.contentResolver.openOutputStream(it)?.use { outputStream ->
                            OutputStreamWriter(outputStream).use { writer ->
                                writer.write(jsonString)
                            }
                        }
                        Toast.makeText(context, "پشتیبان‌گیری با موفقیت انجام شد", Toast.LENGTH_LONG).show()
                    } catch (_: Exception) {
                        Toast.makeText(context, "خطا در ایجاد فایل پشتیبان", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    )

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            uri?.let {
                try {
                    context.contentResolver.openInputStream(it)?.use { inputStream ->
                        BufferedReader(InputStreamReader(inputStream)).use { reader ->
                            backupJsonToRestore = reader.readText()
                        }
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "خطا در خواندن فایل", Toast.LENGTH_LONG).show()
                }
            }
        }
    )

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            stringResource(R.string.settings),
            style = MaterialTheme.typography.titleMedium
        )

        val isOperatorMode by viewModel.isOperatorMode.collectAsState()
        val isMasterDevice by viewModel.isMasterDevice.collectAsState()
        val isServerAdmin by viewModel.isServerAdmin.collectAsState()
        val isDefaultMasterKeyActive by viewModel.isDefaultMasterKeyActive.collectAsState()
        val allowOperatorBackup by viewModel.allowOperatorBackup.collectAsState()
        val allowOperatorLogout by viewModel.allowOperatorLogout.collectAsState()
        val allDevices by viewModel.allDevices.collectAsState()
        val revokedDeviceIds by viewModel.revokedDeviceIds.collectAsState()
        val deviceId = remember { getDeviceHardwareId(context) }
        val deviceName = remember { getDeviceModelName() }
        val isAdminView = !isOperatorMode || isMasterDevice
        var showActivateMasterDialog by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            viewModel.initDeviceSession(deviceId, deviceName)
        }

        val cardNumbers by viewModel.cardNumbers.collectAsState()
        if (!isAdminView) {
            // در گوشی اپراتور فقط شماره کارت‌های بانکی (فقط کپی، بدون ویرایش/افزودن) نمایش داده می‌شود
            CardNumbersSetting(
                cardNumbers = cardNumbers,
                isOperatorMode = true,
                onAdd = {},
                onRemove = {}
            )
        } else {
            DefaultAmountSetting(
                defaultAmount = defaultAmount,
                onSave = { viewModel.saveDefaultPaymentAmount(it) }
            )

            MasterAdminSetting(
                deviceId = deviceId,
                deviceName = deviceName,
                isMasterDevice = isMasterDevice,
                isDefaultMasterKeyActive = isDefaultMasterKeyActive,
                devicesList = allDevices,
                revokedDeviceIds = revokedDeviceIds,
                onOpenActivateDialog = { showActivateMasterDialog = true },
                onDeactivateMaster = { viewModel.deactivateMasterDevice(deviceId, deviceName) },
                onChangeMasterKey = { old, new -> viewModel.changeMasterKey(old, new) },
                onToggleDeviceAdmin = { viewModel.toggleDeviceAdmin(it) },
                onToggleDeviceBackup = { viewModel.toggleDeviceBackup(it) },
                onToggleDeviceLogout = { viewModel.toggleDeviceLogout(it) },
                onRevokeDevice = { viewModel.revokeDevice(it) },
                onUnrevokeDevice = { viewModel.unrevokeDevice(it) },
                onDeleteDevice = { viewModel.deleteDevice(it) }
            )

            OperatorModeSetting(
                isOperatorMode = isOperatorMode,
                isServerAdmin = isServerAdmin,
                onEnableOperatorMode = { viewModel.enableOperatorMode() },
                onUnlockAdmin = { viewModel.unlockAdminModeWithPin(it) },
                onChangePin = { currentPin, newPin -> viewModel.changeAdminPin(currentPin, newPin) },
                onActivateMasterRequest = { showActivateMasterDialog = true },
            )

            if (showActivateMasterDialog) {
                ActivateMasterKeyDialog(
                    onDismiss = { showActivateMasterDialog = false },
                    onVerifyAndActivate = { enteredKey ->
                        viewModel.verifyAndActivateMasterDevice(enteredKey, deviceId, deviceName)
                    }
                )
            }

            val realtimeNotificationsEnabled by viewModel.realtimeNotificationsEnabled.collectAsState()
            RealtimeNotificationsSetting(
                enabled = realtimeNotificationsEnabled,
                onToggle = { viewModel.toggleRealtimeNotifications(it) }
            )

            val salaryCycleOverrides by viewModel.salaryCycleOverrides.collectAsState()
            val isUpdatingEarlyOpen by viewModel.isUpdatingEarlyOpen.collectAsState()
            EarlyCycleOpenSetting(
                cycleOverrides = salaryCycleOverrides,
                canControl = true,
                isUpdating = isUpdatingEarlyOpen,
                onToggle = { viewModel.setCurrentMonthEarlyOpen(it) }
            )

            val reminderDay by viewModel.reminderDay.collectAsState()
            ReminderDaySetting(
                currentDay = reminderDay,
                onSave = { viewModel.saveReminderDay(it) }
            )

            CardNumbersSetting(
                cardNumbers = cardNumbers,
                isOperatorMode = false,
                onAdd = { viewModel.addCardNumber(it) },
                onRemove = { viewModel.removeCardNumber(it) }
            )
        }

        FontSelectionDropdown(
            selectedFont = selectedFont,
            onFontSelected = { viewModel.onFontSelected(it) }
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "یادآور پیامکی گروهی",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "انتخاب بدهکاران حقوق ماهانه و ارسال یادآور گروهی",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = onOpenBulkSms) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Message,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("انتخاب افراد", fontSize = 12.sp)
                }
            }
        }

        val canShowBackup = !isOperatorMode || allowOperatorBackup
        if (canShowBackup) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                "پشتیبان‌گیری و بازیابی",
                style = MaterialTheme.typography.titleMedium
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val simpleDateFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault())
                        val fileName = "payment_backup_${simpleDateFormat.format(Date())}.json"
                        backupLauncher.launch(fileName)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("تهیه پشتیبان", fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = { restoreLauncher.launch(arrayOf("application/json")) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("بازیابی فایل", fontSize = 13.sp)
                }
            }

            // تور نجات: نسخه‌هایی که خودِ برنامه قبل از عملیات پرخطر گرفته است.
            OutlinedButton(
                onClick = {
                    viewModel.loadSnapshots()
                    showSnapshotDialog = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.auto_backup_button), fontSize = 13.sp)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "پوشه پشتیبان خارجی (Documents)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (externalBackupFolderLabel != null) {
                            "مسیر فعال: $externalBackupFolderLabel — حتی با حذف یا پاک‌کردن داده برنامه باقی می‌ماند."
                        } else {
                            "با انتخاب پوشه Documents، یک نسخه خودکار بیرون از حافظه برنامه ذخیره می‌شود تا در صورت حذف یا Clear Data از بین نرود."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                BackupManager.copyBackupFolderNameToClipboard(context)
                                BackupManager.showFolderPickerGuideToast(context)
                                externalBackupFolderLauncher.launch(BackupManager.buildDocumentsInitialUri())
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (externalBackupFolderLabel != null) "تغییر پوشه" else "انتخاب پوشه Documents",
                                fontSize = 12.sp
                            )
                        }
                        if (externalBackupFolderLabel != null) {
                            TextButton(
                                onClick = { viewModel.clearExternalBackupFolder() }
                            ) {
                                Text("قطع اتصال", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        val canShowLogout = !isOperatorMode || allowOperatorLogout
        if (canShowLogout) {
            Spacer(Modifier.height(8.dp))

            Button(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.logout))
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showSnapshotDialog) {
        SnapshotListDialog(
            snapshots = snapshots,
            showExpenseCount = !isOperatorModeTop || isMasterDeviceTop,
            onSelect = { snapshotToRestore = it },
            onDismiss = { showSnapshotDialog = false }
        )
    }

    snapshotToRestore?.let { snapshot ->
        Dialog(onDismissRequest = { snapshotToRestore = null }) {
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
                            text = stringResource(R.string.restore_warning),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatTimestampToPersianDateTime(snapshot.timestamp),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.auto_backup_restore_confirm),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    viewModel.restoreSnapshot(snapshot)
                                    snapshotToRestore = null
                                    showSnapshotDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) { Text(stringResource(R.string.yes)) }

                            Button(onClick = { snapshotToRestore = null }) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    }
                }
            }
        }
    }

    backupJsonToRestore?.let { json ->
        Dialog(onDismissRequest = { backupJsonToRestore = null }) {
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
                            text = stringResource(R.string.restore_warning),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = stringResource(R.string.restore_warning_text),
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    viewModel.restoreFromBackupJson(json)
                                    backupJsonToRestore = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) { Text(stringResource(R.string.yes)) }

                            Button(onClick = { backupJsonToRestore = null }) { Text(stringResource(R.string.cancel)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * لیست نسخه‌های پشتیبان خودکار.
 *
 * تاریخ‌ها شمسی و اعداد فارسی نمایش داده می‌شوند تا با بقیه‌ی اپ یکدست باشد.
 */
@Composable
private fun SnapshotListDialog(
    snapshots: List<SnapshotInfo>,
    showExpenseCount: Boolean,
    onSelect: (SnapshotInfo) -> Unit,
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.auto_backup_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.auto_backup_description),
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (snapshots.isEmpty()) {
                        Text(
                            text = stringResource(R.string.auto_backup_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        snapshots.forEach { snapshot ->
                            OutlinedButton(
                                onClick = { onSelect(snapshot) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = formatTimestampToPersianDateTime(snapshot.timestamp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val baseSummary = stringResource(
                                        R.string.auto_backup_item_summary,
                                        snapshot.personCount.toString().toPersianDigits(),
                                        snapshot.paymentCount.toString().toPersianDigits()
                                    )
                                    val fullSummary = if (showExpenseCount && snapshot.expenseCount > 0) {
                                        "$baseSummary، ${snapshot.expenseCount.toString().toPersianDigits()} خرج‌کرد"
                                    } else {
                                        baseSummary
                                    }
                                    Text(
                                        text = fullSummary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    val locationLabel = when (snapshot.storageLocation) {
                                        SnapshotStorageLocation.INTERNAL -> "حافظه داخلی برنامه"
                                        SnapshotStorageLocation.EXTERNAL -> "پوشه خارجی (Documents)"
                                        SnapshotStorageLocation.BOTH -> "داخلی + خارجی (Documents)"
                                    }
                                    Text(
                                        text = "${stringResource(snapshotReasonLabel(snapshot.reason))} • $locationLabel",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                    }
                }
            }
        }
    }
}

/** ترجمه‌ی علتِ ذخیره‌شده در نام فایل به متن قابل فهم کاربر. */
private fun snapshotReasonLabel(reason: String): Int = when (reason) {
    BackupManager.REASON_BEFORE_SYNC -> R.string.auto_backup_reason_before_sync
    BackupManager.REASON_BEFORE_RESTORE -> R.string.auto_backup_reason_before_restore
    BackupManager.REASON_APP_UPGRADE -> R.string.auto_backup_reason_app_upgrade
    else -> R.string.auto_backup_reason_unknown
}

@Composable
fun DefaultAmountSetting(defaultAmount: Double, onSave: (String) -> Unit) {
    var isEditing by remember { mutableStateOf(false) }
    var amountText by remember(defaultAmount, isEditing) { mutableStateOf(defaultAmount.toLong().toString()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        AnimatedContent(targetState = isEditing, label = "EditAmount") { editing ->
            if (editing) {
                Column(modifier = Modifier.padding(12.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { value ->
                            val digitsOnly = value.filter { it.isDigit() || it in '\u0660'..'\u0669' || it in '\u06f0'..'\u06f9' }
                            amountText = digitsOnly.map { 
                                when (it) {
                                    in '\u0660'..'\u0669' -> (it.code - '\u0660'.code + '0'.code).toChar()
                                    in '\u06f0'..'\u06f9' -> (it.code - '\u06f0'.code + '0'.code).toChar()
                                    else -> it
                                }
                            }.joinToString("")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("مبلغ پیش‌فرض (تومان)") },
                        visualTransformation = PersianNumberVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { onSave(amountText); isEditing = false }) { Text("ذخیره") }
                        TextButton(onClick = { isEditing = false }) { Text("لغو") }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("مبلغ پیش فرض پرداخت", style = MaterialTheme.typography.bodyLarge)
                        Text("${formatNumberAsPersian(defaultAmount)} تومان", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = { isEditing = true }) { Icon(Icons.Filled.Edit, null) }
                }
            }
        }
    }
}

@Composable
fun ReminderDaySetting(currentDay: Int?, onSave: (String) -> Unit) {
    var isEditing by remember { mutableStateOf(false) }
    var dayText by remember(currentDay, isEditing) { mutableStateOf(currentDay?.toString() ?: "") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        AnimatedContent(targetState = isEditing, label = "EditReminder") { editing ->
            if (editing) {
                Column(modifier = Modifier.padding(12.dp)) {
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { dayText = it.filter { c -> c.isDigit() }.take(2) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("روز یادآور (۱ تا ۳۱)") },
                        visualTransformation = PersianDigitsTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { onSave(dayText); isEditing = false }) { Text("ذخیره") }
                        TextButton(onClick = { isEditing = false }) { Text("لغو") }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("روز یادآور ماهانه", style = MaterialTheme.typography.bodyLarge)
                        Text(if (currentDay != null) "روز ${currentDay.toString().toPersianDigits()} هر ماه" else "غیرفعال", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = { isEditing = true }) { Icon(Icons.Filled.Edit, null) }
                }
            }
        }
    }
}

@Composable
fun CardNumbersSetting(
    cardNumbers: List<String>,
    isOperatorMode: Boolean = false,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    var isAdding by remember { mutableStateOf(false) }
    var newCardText by remember { mutableStateOf("") }
    var cardToRemove by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("شماره کارت‌های بانکی", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (!isOperatorMode) {
                    IconButton(onClick = { isAdding = true }) { Icon(Icons.Default.Add, null) }
                }
            }
            if (isAdding && !isOperatorMode) {
                OutlinedTextField(
                    value = newCardText,
                    onValueChange = { newCardText = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("شماره ۱۶ رقمی") },
                    visualTransformation = PersianDigitsTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = { if (newCardText.length >= 16) { onAdd(newCardText); isAdding = false; newCardText = "" } }) { Text("افزودن") }
                    TextButton(onClick = { isAdding = false; newCardText = "" }) { Text("لغو") }
                }
            }
            cardNumbers.forEach { card ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            clipboardManager.setText(AnnotatedString(card))
                            Toast.makeText(context, "شماره کارت کپی شد", Toast.LENGTH_SHORT).show()
                        }
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        card.toPersianDigits(),
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    IconButton(onClick = {
                        clipboardManager.setText(AnnotatedString(card))
                        Toast.makeText(context, "شماره کارت کپی شد", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "کپی شماره کارت")
                    }
                    if (!isOperatorMode) {
                        IconButton(onClick = { cardToRemove = card }) {
                            Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    cardToRemove?.let { card ->
        ConfirmDeleteDialog(
            title = "حذف شماره کارت",
            message = "آیا از حذف شماره کارت ${card.toPersianDigits()} مطمئن هستید؟",
            onConfirm = {
                onRemove(card)
                cardToRemove = null
            },
            onDismiss = { cardToRemove = null }
        )
    }
}

@Composable
fun OperatorModeSetting(
    isOperatorMode: Boolean,
    isServerAdmin: Boolean,
    onEnableOperatorMode: () -> Unit,
    onUnlockAdmin: suspend (String) -> String?,
    onChangePin: suspend (String, String) -> String?,
    onActivateMasterRequest: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    var showPinDialog by remember { mutableStateOf(false) }
    var pinAction by remember { mutableStateOf<PinAction?>(null) }
    var enteredPin by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOperatorMode) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isOperatorMode) Icons.Default.Lock else Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = if (isOperatorMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "حالت دسترسی برنامه",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    color = if (isOperatorMode) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isOperatorMode) "اپراتور (محدود)" else "مدیریت (کامل)",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOperatorMode) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp)

            if (isOperatorMode) {
                if (isServerAdmin) {
                    Button(
                        onClick = {
                            pinAction = PinAction.UNLOCK_ADMIN
                            enteredPin = ""
                            errorMessage = ""
                            showPinDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("خروج از حالت اپراتور (ورود رمز مدیر)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = "دسترسی این دستگاه توسط مدیر محدود شده است. برای ارتقا به مدیر ارشد از رمز ارشد سرور استفاده کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    OutlinedButton(
                        onClick = onActivateMasterRequest,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تأیید دستگاه به عنوان مدیر ارشد", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onEnableOperatorMode,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("فعال‌سازی حالت اپراتور (محدودسازی)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }

                if (isServerAdmin) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                pinAction = PinAction.CHANGE_PIN
                                enteredPin = ""
                                newPinInput = ""
                                errorMessage = ""
                                showPinDialog = true
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "تغییر رمز عبور مدیریت",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        Dialog(onDismissRequest = { if (!isSubmitting) showPinDialog = false }) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            if (pinAction == PinAction.UNLOCK_ADMIN) "ورود رمز مدیریت" else "تغییر رمز مدیریت",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        if (pinAction == PinAction.UNLOCK_ADMIN || pinAction == PinAction.CHANGE_PIN) {
                            OutlinedTextField(
                                value = enteredPin,
                                onValueChange = { enteredPin = it.filter { c -> c.isDigit() } },
                                label = { Text(if (pinAction == PinAction.CHANGE_PIN) "رمز فعلی" else "رمز عبور مدیر") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                enabled = !isSubmitting,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (pinAction == PinAction.CHANGE_PIN) {
                            OutlinedTextField(
                                value = newPinInput,
                                onValueChange = { newPinInput = it.filter { c -> c.isDigit() } },
                                label = { Text("رمز جدید") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                enabled = !isSubmitting,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (errorMessage.isNotBlank()) {
                            Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }

                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                enabled = !isSubmitting,
                                onClick = {
                                    coroutineScope.launch {
                                        isSubmitting = true
                                        val err = when (pinAction) {
                                            PinAction.UNLOCK_ADMIN -> onUnlockAdmin(enteredPin)
                                            PinAction.CHANGE_PIN -> onChangePin(enteredPin, newPinInput)
                                            null -> null
                                        }
                                        isSubmitting = false
                                        if (err == null) {
                                            showPinDialog = false
                                        } else {
                                            errorMessage = err
                                        }
                                    }
                                }
                            ) { Text("تأیید") }
                            TextButton(
                                onClick = { showPinDialog = false },
                                enabled = !isSubmitting,
                            ) { Text("لغو") }
                        }
                    }
                }
            }
        }
    }
}

private enum class PinAction { UNLOCK_ADMIN, CHANGE_PIN }

@Composable
fun MasterAdminSetting(
    deviceId: String,
    deviceName: String,
    isMasterDevice: Boolean,
    isDefaultMasterKeyActive: Boolean,
    devicesList: List<DeviceRecord>,
    revokedDeviceIds: Set<String> = emptySet(),
    onOpenActivateDialog: () -> Unit,
    onDeactivateMaster: () -> Unit,
    onChangeMasterKey: suspend (String, String) -> String?,
    onToggleDeviceAdmin: (DeviceRecord) -> Unit,
    onToggleDeviceBackup: (DeviceRecord) -> Unit,
    onToggleDeviceLogout: (DeviceRecord) -> Unit,
    onRevokeDevice: (DeviceRecord) -> Unit = {},
    onUnrevokeDevice: (DeviceRecord) -> Unit = {},
    onDeleteDevice: (DeviceRecord) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showChangeKeyDialog by remember { mutableStateOf(false) }
    var oldKeyInput by remember { mutableStateOf("") }
    var newKeyInput by remember { mutableStateOf("") }
    var changeKeyError by remember { mutableStateOf("") }
    var isChangingKey by remember { mutableStateOf(false) }
    var deviceToDelete by remember { mutableStateOf<DeviceRecord?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMasterDevice) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isMasterDevice) Icons.Default.VerifiedUser else Icons.Default.Security,
                        contentDescription = null,
                        tint = if (isMasterDevice) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "مدیریت ارشد و دستگاه‌ها",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    color = if (isMasterDevice) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isMasterDevice) "مدیر کل (تأییدشده)" else "دستگاه عادی",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isMasterDevice) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "این دستگاه: $deviceName",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "شناسه: $deviceId",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(deviceId))
                            Toast.makeText(context, "شناسه دستگاه کپی شد", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "کپی شناسه دستگاه",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp)

            if (isMasterDevice) {
                val otherDevices = devicesList.filter { (_, dId) -> dId != deviceId }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "دستگاه‌های متصل و دسترسی‌ها:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${otherDevices.size.toString().toPersianDigits()} دستگاه",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                if (otherDevices.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ) {
                        Text(
                            text = "هنوز دستگاه دیگری به این حساب متصل نشده است.\nبه محض نصب برنامه روی گوشی دیگر، در این بخش نمایش داده خواهد شد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    otherDevices.forEach { dev ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (dev.isAdmin) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            imageVector = Icons.Default.PhoneAndroid,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                            tint = if (dev.isAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                        )
                                        Text(
                                            text = dev.deviceName.ifBlank { "گوشی متصل" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (dev.deviceId in revokedDeviceIds) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.errorContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "خارج‌شده / مسدود",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = { deviceToDelete = dev },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "حذف دستگاه",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (dev.deviceId.isNotBlank() || dev.lastActive > 0L) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (dev.deviceId.isNotBlank()) {
                                            Text(
                                                text = "شناسه: ${dev.deviceId.take(8)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                        if (dev.lastActive > 0L) {
                                            Text(
                                                text = "آخرین فعالیت: ${formatTimestampToPersianDateTime(dev.lastActive)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(thickness = 0.5.dp)

                                // سوئیچ ۱: دسترسی ادمین
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "دسترسی مدیریت کامل (مدیر)",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Switch(
                                        checked = dev.isAdmin,
                                        onCheckedChange = { onToggleDeviceAdmin(dev) }
                                    )
                                }

                                // سوئیچ ۲: اجازه پشتیبان‌گیری
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "امکان پشتیبان‌گیری و بازیابی",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Switch(
                                        checked = dev.allowBackup,
                                        onCheckedChange = { onToggleDeviceBackup(dev) }
                                    )
                                }

                                // سوئیچ ۳: اجازه خروج از حساب
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "امکان خروج از حساب کاربری",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Switch(
                                        checked = dev.allowLogout,
                                        onCheckedChange = { onToggleDeviceLogout(dev) }
                                    )
                                }

                                // کنترل خروج/اجازه ورود از راه دور
                                val isRevoked = dev.deviceId in revokedDeviceIds
                                if (isRevoked) {
                                    Button(
                                        onClick = { onUnrevokeDevice(dev) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                    ) {
                                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("اجازه ورود مجدد", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onRevokeDevice(dev) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("خروج از حساب و مسدودسازی", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                if (isDefaultMasterKeyActive) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = "هشدار امنیتی: رمز ارشد هنوز روی مقدار پیش‌فرض است. برای جلوگیری از دسترسی غیرمجاز آن را تغییر دهید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        oldKeyInput = ""
                        newKeyInput = ""
                        changeKeyError = ""
                        showChangeKeyDialog = true
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تغییر رمز ارشد (Master Key)", style = MaterialTheme.typography.labelMedium)
                    }

                    TextButton(
                        onClick = onDeactivateMaster,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("لغو تأیید دستگاه", style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Text(
                    text = "برای فعال‌سازی دسترسی مدیریت کامل و تنظیم اختیارات اپراتورها، این دستگاه را با رمز ارشد تأیید کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )

                Button(
                    onClick = onOpenActivateDialog,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("تأیید دستگاه به عنوان مدیر ارشد", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showChangeKeyDialog) {
        Dialog(onDismissRequest = { if (!isChangingKey) showChangeKeyDialog = false }) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "تغییر رمز ارشد (Master Key)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = oldKeyInput,
                            onValueChange = { oldKeyInput = it },
                            label = { Text("رمز ارشد فعلی") },
                            singleLine = true,
                            enabled = !isChangingKey,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newKeyInput,
                            onValueChange = { newKeyInput = it },
                            label = { Text("رمز ارشد جدید (حداقل ۶ کاراکتر)") },
                            singleLine = true,
                            enabled = !isChangingKey,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (changeKeyError.isNotBlank()) {
                            Text(
                                text = changeKeyError,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                enabled = !isChangingKey,
                                onClick = {
                                    coroutineScope.launch {
                                        isChangingKey = true
                                        val err = onChangeMasterKey(oldKeyInput, newKeyInput)
                                        isChangingKey = false
                                        if (err == null) {
                                            showChangeKeyDialog = false
                                        } else {
                                            changeKeyError = err
                                        }
                                    }
                                }
                            ) {
                                Text("ذخیره رمز")
                            }
                            TextButton(
                                onClick = { showChangeKeyDialog = false },
                                enabled = !isChangingKey,
                            ) {
                                Text("انصراف")
                            }
                        }
                    }
                }
            }
        }
    }

    deviceToDelete?.let { dev ->
        val displayName = dev.deviceName.ifBlank { "گوشی متصل" }
        val shortId = dev.deviceId.take(8)
        ConfirmDeleteDialog(
            title = "حذف دستگاه",
            message = "آیا از حذف دستگاه «$displayName» (شناسه: $shortId) از لیست مطمئن هستید؟",
            onConfirm = {
                onDeleteDevice(dev)
                deviceToDelete = null
            },
            onDismiss = { deviceToDelete = null }
        )
    }
}

@Composable
private fun ActivateMasterKeyDialog(
    onDismiss: () -> Unit,
    onVerifyAndActivate: suspend (String) -> String?,
) {
    val coroutineScope = rememberCoroutineScope()
    var enteredKey by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "ورود رمز ارشد مدیر کل",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "رمز ارشد (Master Key) را برای تأیید این دستگاه وارد کنید:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    OutlinedTextField(
                        value = enteredKey,
                        onValueChange = { enteredKey = it },
                        label = { Text("رمز ارشد (Master Key)") },
                        singleLine = true,
                        enabled = !isSubmitting,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorMessage.isNotBlank()) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            enabled = !isSubmitting,
                            onClick = {
                                coroutineScope.launch {
                                    isSubmitting = true
                                    val err = onVerifyAndActivate(enteredKey)
                                    isSubmitting = false
                                    if (err == null) {
                                        onDismiss()
                                    } else {
                                        errorMessage = err
                                    }
                                }
                            }
                        ) {
                            Text("تأیید")
                        }
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isSubmitting,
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
fun FontSelectionDropdown(selectedFont: String, onFontSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val fonts = listOf(
        "Estedad" to "استعداد",
        "Vazirmatn" to "وزیرمتن",
        "BYekan" to "بی یکان",
        "Sahel" to "ساحل",
        "IranianSans" to "ایرانین سنس"
    )
    val selectedFontLabel = fonts.firstOrNull { it.first == selectedFont }?.second ?: selectedFont

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("فونت برنامه", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = selectedFontLabel,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "انتخاب فونت")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                fonts.forEach { (fontKey, fontLabel) ->
                    DropdownMenuItem(
                        text = { Text(fontLabel) },
                        onClick = { onFontSelected(fontKey); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
fun RealtimeNotificationsSetting(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "اعلان لحظه‌ای ثبت پرداخت‌ها",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "ارسال اعلان با صدا و ویبره هنگام ثبت پرداخت توسط اوپراتورها",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggle
            )
        }
    }
}

@Composable
fun EarlyCycleOpenSetting(
    cycleOverrides: Map<CollectionCycleKey, Long>,
    canControl: Boolean,
    isUpdating: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val currentYear = getCurrentShamsiYear()
    val currentMonth = getCurrentShamsiMonth()
    val currentDay = getCurrentShamsiDay()
    val currentKey = CollectionCycleKey(currentYear, currentMonth)
    val openedAtMillis = cycleOverrides[currentKey]
    val isAutoOpen = currentDay >= CYCLE_START_DAY
    val isEarlyOpen = openedAtMillis != null
    val isCurrentlyOpen = isAutoOpen || isEarlyOpen
    val monthTitle = "${getPersianMonthName(currentMonth)} ${currentYear.toString().toPersianDigits()}"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentlyOpen) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventAvailable,
                        contentDescription = null,
                        tint = if (isCurrentlyOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "باز کردن زودهنگام ماه جاری",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    color = if (isCurrentlyOpen) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = when {
                            isAutoOpen -> "باز (خودکار از ۲۸م)"
                            isEarlyOpen -> "باز (دستی)"
                            else -> "بسته (تا ۲۸م)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrentlyOpen) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val description = when {
                    isAutoOpen -> "پرداخت‌های $monthTitle از روز ۲۸م به‌طور خودکار برای همه دستگاه‌ها باز است."
                    openedAtMillis != null -> "از ${formatTimestampToPersianDateTime(openedAtMillis)} برای همه دستگاه‌ها باز شده است. با شروع ماه بعد خودکار بسته می‌شود."
                    canControl -> "در حالت عادی $monthTitle از ۲۸م باز می‌شود. با فعال‌سازی، هم‌اکنون پرداخت و دوره جدید برای شما و اپراتورها باز می‌شود."
                    else -> "در انتظار روز ۲۸م یا باز شدن توسط مدیر برای $monthTitle."
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )

                if (canControl) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = isCurrentlyOpen,
                        onCheckedChange = onToggle,
                        enabled = !isAutoOpen && !isUpdating
                    )
                }
            }
        }
    }
}

