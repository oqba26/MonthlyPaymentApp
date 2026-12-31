@file:OptIn(ExperimentalMaterial3Api::class)
package com.oqba26.monthlypaymentapp
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import androidx.activity.ComponentActivity
import com.oqba26.monthlypaymentapp.core.service.RealtimeSyncService
import com.oqba26.monthlypaymentapp.core.worker.PaymentSyncWorker
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import dagger.hilt.android.AndroidEntryPoint
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.oqba26.monthlypaymentapp.data.model.ExpenseOcrResponse
import com.oqba26.monthlypaymentapp.data.model.ExpenseReceiptAttachment
import com.oqba26.monthlypaymentapp.data.model.ExpenseType
import com.oqba26.monthlypaymentapp.ui.components.AddOrEditExpenseDialog
import com.oqba26.monthlypaymentapp.ui.components.BulkSmsProgressDialog
import com.oqba26.monthlypaymentapp.ui.components.BulkSmsSelectionDialog
import com.oqba26.monthlypaymentapp.ui.components.ExpenseReceiptScanDialog
import com.oqba26.monthlypaymentapp.ui.components.GlobalReceiptScanDialog
import com.oqba26.monthlypaymentapp.ui.components.MosqueAddChoiceDialog
import com.oqba26.monthlypaymentapp.ui.components.MosqueScanChoiceDialog
import com.oqba26.monthlypaymentapp.ui.components.PermissionsDialog
import com.oqba26.monthlypaymentapp.ui.components.SelectCardDialog
import com.oqba26.monthlypaymentapp.ui.components.UpdateDialog
import com.oqba26.monthlypaymentapp.ui.screens.ArchiveScreen
import com.oqba26.monthlypaymentapp.ui.screens.AuthScreen
import com.oqba26.monthlypaymentapp.ui.screens.MosqueHubScreen
import com.oqba26.monthlypaymentapp.ui.screens.PaidListScreen
import com.oqba26.monthlypaymentapp.ui.screens.PersonDetailScreen
import com.oqba26.monthlypaymentapp.ui.screens.PersonScreen
import com.oqba26.monthlypaymentapp.ui.screens.SettingsScreen
import com.oqba26.monthlypaymentapp.ui.theme.MonthlyPaymentManagement2Theme
import com.oqba26.monthlypaymentapp.utils.DownloadState
import com.oqba26.monthlypaymentapp.utils.ReceiptImageHelper
import com.oqba26.monthlypaymentapp.utils.UpdateInfo
import com.oqba26.monthlypaymentapp.utils.UpdateManager
import com.oqba26.monthlypaymentapp.viewmodel.ContactViewModel
import com.oqba26.monthlypaymentapp.viewmodel.AuthViewModel
import com.oqba26.monthlypaymentapp.viewmodel.AuthState
import com.oqba26.monthlypaymentapp.viewmodel.MosqueExpenseViewModel
import com.oqba26.monthlypaymentapp.viewmodel.PersonListType
import com.oqba26.monthlypaymentapp.viewmodel.PersonScreenEvent
import com.oqba26.monthlypaymentapp.viewmodel.PersonViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val pendingNotificationPersonId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)
        setContent {
            val personViewModel: PersonViewModel = hiltViewModel()

            MonthlyPaymentManagement2Theme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainAppHost(
                            viewModel = personViewModel,
                            pendingNotificationPersonId = pendingNotificationPersonId,
                            onNotificationPersonConsumed = { pendingNotificationPersonId.value = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val targetId = intent?.getStringExtra("PERSON_ID")
        if (!targetId.isNullOrBlank()) {
            pendingNotificationPersonId.value = targetId
            intent.removeExtra("PERSON_ID")
        }
    }
}

@Composable
fun MainAppHost(
    viewModel: PersonViewModel,
    pendingNotificationPersonId: StateFlow<String?>,
    onNotificationPersonConsumed: () -> Unit,
) {
    val authViewModel: AuthViewModel = hiltViewModel()
    val contactViewModel: ContactViewModel = hiltViewModel()
    val authState by authViewModel.authState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Update and Permission States
    val updateManager = remember { UpdateManager(context) }
    DisposableEffect(updateManager) {
        onDispose { updateManager.close() }
    }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var isDownloading by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }

    val requiredPermissions = mutableListOf<String>().apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
            add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }.toTypedArray()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        if (allGranted) {
            showPermissionsDialog = false
        }
    }

    LaunchedEffect(Unit) {
        if (requiredPermissions.isNotEmpty()) {
            val allGranted = requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
            if (!allGranted) {
                delay(2000.milliseconds)
                showPermissionsDialog = true
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(2000.milliseconds)
        updateInfo = updateManager.checkForUpdate()
    }

    LaunchedEffect(Unit) {
        launch {
            viewModel.toastMessage.collect { message ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
        launch {
            viewModel.infoMessage.collect { message ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
        launch {
            contactViewModel.toastMessage.collect { message ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // UI elements for update and permissions
    if (showPermissionsDialog) {
        PermissionsDialog(
            onRequestPermissions = { permissionLauncher.launch(requiredPermissions) },
            onExitClick = { (context as? ComponentActivity)?.finish() }
        )
    }

    updateInfo?.let { info ->
        UpdateDialog(
            updateInfo = info,
            onDismiss = { updateInfo = null },
            onConfirm = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                    Toast.makeText(context, "لطفاً اجازه نصب برنامه‌های ناشناخته را بدهید", Toast.LENGTH_LONG).show()
                    val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = "package:${context.packageName}".toUri()
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                    return@UpdateDialog
                }

                isDownloading = true
                downloadProgress = 0f
                if (!info.isForceUpdate) {
                    updateInfo = null
                }

                scope.launch {
                    val fileName = "MonthlyPaymentApp_v${info.versionName}.apk"
                    updateManager.downloadApk(info.url, fileName).collect { state ->
                        when (state) {
                            is DownloadState.Progress -> {
                                downloadProgress = state.progress
                            }
                            is DownloadState.Success -> {
                                isDownloading = false
                                updateManager.installApk(state.file)
                            }
                            is DownloadState.Error -> {
                                isDownloading = false
                                Toast.makeText(context, "خطا در دانلود: ${state.message}", Toast.LENGTH_LONG).show()
                                updateManager.openInBrowser(info.url)
                            }
                        }
                    }
                }
            }
        )
    }

    if (isDownloading) {
        Dialog(onDismissRequest = { }) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "در حال دریافت به‌روزرسانی",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                        if (downloadProgress > 0f) {
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (downloadProgress > 0f) "${(downloadProgress * 100).toInt()}%" else "در حال اتصال...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }

    // استفاده از when ساده به جای Crossfade برای جلوگیری از پرش‌های لحظه‌ای
    when (authState) {
        is AuthState.Loading -> LoadingScreen()
        is AuthState.Unauthenticated -> AuthScreen()
        is AuthState.Authenticated -> AuthenticatedContent(
            viewModel = viewModel,
            contactViewModel = contactViewModel,
            pendingNotificationPersonId = pendingNotificationPersonId,
            onNotificationPersonConsumed = onNotificationPersonConsumed,
        )
    }
}


@Composable
fun AuthenticatedContent(
    viewModel: PersonViewModel,
    contactViewModel: ContactViewModel,
    pendingNotificationPersonId: StateFlow<String?>,
    onNotificationPersonConsumed: () -> Unit,
) {
    val navController = rememberNavController()
    val mosqueExpenseViewModel: MosqueExpenseViewModel = hiltViewModel()
    val isOwnerAdmin by mosqueExpenseViewModel.isOwnerAdmin.collectAsState()
    var showExitDialog by remember { mutableStateOf(false) }
    var showGlobalReceiptScan by remember { mutableStateOf(false) }
    var mosqueMainTab by remember { mutableStateOf(0) }
    var mosqueExpenseSubTab by remember { mutableStateOf(0) }
    var paidListSubTab by remember { mutableStateOf(0) }
    var showMosqueAddChoiceDialog by remember { mutableStateOf(false) }
    var showMosqueScanChoiceDialog by remember { mutableStateOf(false) }
    var showExpenseScanDialog by remember { mutableStateOf(false) }
    var pendingExpenseDraft by remember {
        mutableStateOf<Triple<String, ExpenseReceiptAttachment?, ExpenseOcrResponse?>?>(null)
    }
    val context = LocalContext.current
    val targetPersonId by pendingNotificationPersonId.collectAsState()

    LaunchedEffect(Unit) {
        mosqueExpenseViewModel.toastMessage.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        RealtimeSyncService.stop(context)
        PaymentSyncWorker.schedule(context)
    }

    LaunchedEffect(targetPersonId) {
        val personId = targetPersonId
        if (!personId.isNullOrBlank()) {
            navController.navigate("person_detail/$personId") {
                launchSingleTop = true
            }
            onNotificationPersonConsumed()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ""

    LaunchedEffect(currentRoute) {
        if (currentRoute == Screen.Mosque.route) {
            viewModel.onEvent(PersonScreenEvent.SetCategory("mosque"))
        } else if (currentRoute in listOf(Screen.Unpaid.route, Screen.Paid.route)) {
            viewModel.onEvent(PersonScreenEvent.SetCategory("salary"))
        }
    }

    val showBottomBar = currentRoute in listOf(
        Screen.Unpaid.route,
        Screen.Paid.route,
        Screen.Mosque.route,
        Screen.Archive.route,
        Screen.Settings.route
    )

    val isSelectionMode by viewModel.isSelectionMode.collectAsState()

    // هندل کردن دکمه Back:
    // ۱. اگر در حالت انتخاب آیتم‌ها باشد، لغو انتخاب
    // ۲. اگر در صفحه‌ای غیر از تب اصلی «پرداخت نشده» باشد، بازگشت به صفحه قبل / تب پرداخت نشده
    // ۳. فقط در صفحه اصلی «پرداخت نشده»، دیالوگ خروج نمایش داده می‌شود
    BackHandler {
        when {
            isSelectionMode -> {
                viewModel.onEvent(PersonScreenEvent.ClearSelection)
            }
            currentRoute != Screen.Unpaid.route -> {
                val popped = navController.popBackStack()
                if (!popped) {
                    navController.navigate(Screen.Unpaid.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
            else -> {
                showExitDialog = true
            }
        }
    }

    if (showExitDialog) {
        ExitDialog(
            onConfirmExit = { (context as? ComponentActivity)?.finish() },
            onDismiss = {
                showExitDialog = false
            }
        )
    }

    var showConfirmMoveDialog by remember { mutableStateOf(false) }

    if (showConfirmMoveDialog) {
        Dialog(
            onDismissRequest = { showConfirmMoveDialog = false }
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
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "تایید نهایی جابجایی",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "آیا از ثبت تغییرات در ترتیب افراد مطمئن هستید؟",
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    val listType = when (navController.currentBackStackEntry?.destination?.route) {
                                        Screen.Paid.route -> PersonListType.PAID
                                        else -> PersonListType.UNPAID
                                    }
                                    viewModel.onEvent(PersonScreenEvent.CommitReorder(listType))
                                    viewModel.onEvent(PersonScreenEvent.ClearSelection)
                                    showConfirmMoveDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Text("بله، ذخیره کن")
                            }

                            Button(
                                onClick = { showConfirmMoveDialog = false },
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val titleText = when {
                        isSelectionMode -> "انتخاب شده‌ها"
                else -> {
                    val currentRoute = navController.currentBackStackEntry?.destination?.route
                    when (currentRoute) {
                        Screen.Mosque.route -> "مدیریت کمک‌های مسجد"
                        Screen.Settings.route -> "تنظیمات"
                        Screen.Archive.route -> "آرشیو"
                        else -> "مدیریت حقوق ماهانه"
                    }
                }
            }
            Text(titleText)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (isSelectionMode) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary,
                    titleContentColor = if (isSelectionMode) MaterialTheme.colorScheme.onSecondaryContainer else Color.White,
                    actionIconContentColor = if (isSelectionMode) MaterialTheme.colorScheme.onSecondaryContainer else Color.White
                ),
                navigationIcon = {
                    if (isSelectionMode) {
                        IconButton(onClick = { viewModel.onEvent(PersonScreenEvent.ClearSelection) }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection")
                        }
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        val listType = when (currentRoute) {
                            Screen.Paid.route -> PersonListType.PAID
                            else -> PersonListType.UNPAID
                        }
                        IconButton(onClick = { viewModel.onEvent(PersonScreenEvent.MoveSelected(-1, listType)) }) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                        }
                        IconButton(onClick = { viewModel.onEvent(PersonScreenEvent.MoveSelected(1, listType)) }) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                        }
                        IconButton(onClick = { showConfirmMoveDialog = true }) {
                            Icon(Icons.Default.Check, contentDescription = "Confirm Move", tint = Color.Green)
                        }
                    } else if (currentRoute == Screen.Unpaid.route || currentRoute == Screen.Paid.route || currentRoute == Screen.Mosque.route) {
                        if (currentRoute == Screen.Unpaid.route || currentRoute == Screen.Mosque.route || (currentRoute == Screen.Paid.route && paidListSubTab == 1)) {
                            FilledIconButton(
                                onClick = {
                                    when {
                                        currentRoute == Screen.Mosque.route && isOwnerAdmin -> showMosqueAddChoiceDialog = true
                                        currentRoute == Screen.Paid.route && paidListSubTab == 1 -> viewModel.onAddPersonClicked(asNonCommitted = true)
                                        else -> viewModel.onAddPersonClicked(asNonCommitted = false)
                                    }
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "افزودن")
                            }
                        }
                        FilledIconButton(
                            onClick = {
                                if (currentRoute == Screen.Mosque.route && isOwnerAdmin) {
                                    showMosqueScanChoiceDialog = true
                                } else {
                                    showGlobalReceiptScan = true
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "اسکن سراسری رسید کارتخوان"
                            )
                        }
                        FilledIconButton(
                            onClick = { viewModel.onShowFinancialReport() },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Assessment,
                                contentDescription = "گزارشات مالی"
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (showBottomBar) {
                AppBottomNavigationBar(navController = navController)
            }
        },
        /* Floating Action Button removed and moved to TopAppBar actions */
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Unpaid.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Unpaid.route) {
                PersonScreen(
                    viewModel = viewModel,
                    contactViewModel = contactViewModel,
                    navController = navController,
                    onOpenNonCommitted = {
                        paidListSubTab = 1
                        navController.navigate(Screen.Paid.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(Screen.Mosque.route) {
                MosqueHubScreen(
                    personViewModel = viewModel,
                    contactViewModel = contactViewModel,
                    expenseViewModel = mosqueExpenseViewModel,
                    navController = navController,
                    selectedMainTab = mosqueMainTab,
                    onMainTabChange = { mosqueMainTab = it },
                    selectedExpenseTab = mosqueExpenseSubTab,
                    onExpenseTabChange = { mosqueExpenseSubTab = it },
                )
            }
            composable(Screen.Paid.route) {
                PaidListScreen(
                    viewModel = viewModel,
                    contactViewModel = contactViewModel,
                    navController = navController,
                    selectedSubTab = paidListSubTab,
                    onSubTabChange = { paidListSubTab = it }
                )
            }
            composable(Screen.Archive.route) {
                ArchiveScreen(viewModel = viewModel, navController = navController)
            }
            composable(Screen.Settings.route) {
                val authViewModel: AuthViewModel = hiltViewModel()
                SettingsScreen(
                    onLogout = { authViewModel.logout() },
                    onOpenBulkSms = {
                        viewModel.onEvent(PersonScreenEvent.SetCategory("salary"))
                        contactViewModel.onBulkSmsClicked()
                    }
                )
            }
            composable(
                route = "person_detail/{personId}",
                arguments = listOf(navArgument("personId") { type = NavType.StringType })
            ) { backStackEntry ->
                val personId = backStackEntry.arguments?.getString("personId")
                if (personId != null) {
                    PersonDetailScreen(
                        personId = personId,
                        viewModel = viewModel,
                        contactViewModel = contactViewModel,
                        navController = navController
                    )
                }
            }
        }
    }

    if (showGlobalReceiptScan) {
        val scanCategory = when {
            currentRoute == Screen.Mosque.route -> "mosque"
            currentRoute == Screen.Paid.route && paidListSubTab == 1 -> "salary_other"
            else -> "salary"
        }
        GlobalReceiptScanDialog(
            category = scanCategory,
            viewModel = viewModel,
            onDismiss = { showGlobalReceiptScan = false },
        )
    }

    if (showMosqueAddChoiceDialog && isOwnerAdmin) {
        MosqueAddChoiceDialog(
            onAddPerson = {
                showMosqueAddChoiceDialog = false
                mosqueMainTab = 0
                viewModel.onAddPersonClicked()
            },
            onAddExpense = {
                showMosqueAddChoiceDialog = false
                val defaultType = if (mosqueExpenseSubTab == 1) ExpenseType.PERSONAL else ExpenseType.MOSQUE
                pendingExpenseDraft = Triple(defaultType, null, null)
            },
            onDismiss = { showMosqueAddChoiceDialog = false },
        )
    }

    if (showMosqueScanChoiceDialog && isOwnerAdmin) {
        MosqueScanChoiceDialog(
            onScanExpense = {
                showMosqueScanChoiceDialog = false
                showExpenseScanDialog = true
            },
            onScanDonation = {
                showMosqueScanChoiceDialog = false
                showGlobalReceiptScan = true
            },
            onDismiss = { showMosqueScanChoiceDialog = false },
        )
    }

    if (showExpenseScanDialog && isOwnerAdmin) {
        ExpenseReceiptScanDialog(
            onScan = { file -> mosqueExpenseViewModel.scanExpenseReceipt(file) },
            onResultReady = { targetType, attachment, ocrResp ->
                showExpenseScanDialog = false
                mosqueMainTab = 1
                mosqueExpenseSubTab = if (targetType == ExpenseType.PERSONAL) 1 else 0
                pendingExpenseDraft = Triple(targetType, attachment, ocrResp)
            },
            onDismiss = { showExpenseScanDialog = false },
        )
    }

    pendingExpenseDraft?.let { (initialType, initialAttachment, initialOcr) ->
        if (isOwnerAdmin) {
            AddOrEditExpenseDialog(
                initialExpenseType = initialType,
                initialAttachment = initialAttachment,
                initialOcrResponse = initialOcr,
                onScanReceipt = { file -> mosqueExpenseViewModel.scanExpenseReceipt(file) },
                onConfirm = { title, amount, type, method, year, month, desc, attachment ->
                    mosqueExpenseViewModel.addExpense(
                        title = title,
                        amount = amount,
                        expenseType = type,
                        paymentMethod = method,
                        shamsiYear = year,
                        shamsiMonth = month,
                        description = desc,
                        receiptAttachment = attachment,
                    )
                    mosqueMainTab = 1
                    mosqueExpenseSubTab = if (type == ExpenseType.PERSONAL) 1 else 0
                    pendingExpenseDraft = null
                },
                onDismiss = {
                    ReceiptImageHelper.deleteTempScanSafely(initialAttachment?.localImagePath)
                    pendingExpenseDraft = null
                },
            )
        } else {
            pendingExpenseDraft = null
        }
    }

    val contactState by contactViewModel.uiState.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val cardNumbers by viewModel.cardNumbersFlow.collectAsState(initial = emptyList())

    if (contactState.showBulkSmsDialog) {
        val debtors = if (uiState.activeCategory == "salary") {
            uiState.allActivePersons.filter { it.debtCount > 0 }
        } else {
            emptyList()
        }
        BulkSmsSelectionDialog(
            debtors = debtors,
            onStart = { selected ->
                contactViewModel.onBulkSelectionConfirmed(selected)
            },
            onDismiss = { contactViewModel.onDismissBulkSmsDialog() }
        )
    }

    if (contactState.bulkSmsQueueForDialog.isNotEmpty()) {
        SelectCardDialog(
            cardNumbers = cardNumbers,
            onCardSelected = { card ->
                contactViewModel.startBulkSms(contactState.bulkSmsQueueForDialog, card)
                contactViewModel.onDismissSmsDialog()
            },
            onDismiss = { contactViewModel.onDismissSmsDialog() }
        )
    }

    if (contactState.currentBulkIndex != -1) {
        val person = contactState.bulkSmsQueue.getOrNull(contactState.currentBulkIndex)
        if (person != null) {
            BulkSmsProgressDialog(
                currentName = person.name,
                currentIndex = contactState.currentBulkIndex,
                total = contactState.bulkSmsQueue.size,
                onSend = { contactViewModel.processNextBulkSms() },
                onSkip = { contactViewModel.skipBulkSms() },
                onCancel = { contactViewModel.cancelBulkSms() }
            )
        }
    }
}

@Composable
fun AppBottomNavigationBar(navController: NavController) {
    val items = listOf(
        Screen.Unpaid,
        Screen.Paid,
        Screen.Archive,
        Screen.Mosque,
        Screen.Settings
    )

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.primary
    ) {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination

        items.forEach { screen ->
            NavigationBarItem(
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedTextColor = Color.White,
                    selectedIconColor = Color.White,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedTextColor = Color.White.copy(alpha = 0.7f),
                    unselectedIconColor = Color.White.copy(alpha = 0.7f)
                ),
                icon = { Icon(screen.icon, contentDescription = screen.title) },
                label = { 
                    Text(
                        text = screen.title,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall
                    ) 
                },
                selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true,
                onClick = {
                    navController.navigate(screen.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    }
}

sealed class Screen(
    val route: String,
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    data object Unpaid : Screen("unpaid_list", "پرداخت نشده", Icons.AutoMirrored.Filled.List)
    data object Paid : Screen("paid_list", "پرداخت شده", Icons.Default.Paid)
    data object Mosque : Screen("mosque_list", "مسجد", Icons.Default.AccountBalance)
    data object Archive : Screen("archive", "آرشیو", Icons.Default.Archive)
    data object Settings : Screen("settings", "تنظیمات", Icons.Default.Settings)
}

@Composable
fun ExitDialog(onConfirmExit: () -> Unit, onDismiss: () -> Unit) {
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
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.exit_app),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = stringResource(R.string.exit_app_confirm),
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onConfirmExit,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text(stringResource(R.string.yes))
                        }
                        Button(onClick = onDismiss) {
                            Text(stringResource(R.string.no))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text("در حال بررسی وضعیت...", modifier = Modifier.padding(top = 16.dp))
        }
    }
}
