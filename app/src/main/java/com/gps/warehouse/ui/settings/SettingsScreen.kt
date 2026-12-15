package com.gps.warehouse.ui.settings

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.gps_dto.BmListDto
import com.gps.warehouse.ui.viewmodels.MainViewModel
import com.gps.warehouse.ui.components.AppIconCow
import com.gps.warehouse.ui.components.AppIconProd
import com.gps.warehouse.ui.components.AppIconTest
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.ui.components.UpdateDialog
import com.gps.warehouse.ui.home.HomeTab
import com.gps.warehouse.ui.home.isTabFilter
import com.gps.warehouse.utils.AppPreferences
import com.gps.warehouse.utils.AppThemeMode
import com.gps.warehouse.utils.Constants
import com.gps.warehouse.utils.UpdateManager
import kotlinx.coroutines.launch

// ====================== 1. SCREEN (Логика + ViewModel) ======================
@Composable
fun SettingsScreen(
    navController: NavHostController,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateManager = remember { UpdateManager(context) }

    // Состояния UI
    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var remoteVersion by remember { mutableStateOf<UpdateManager.VersionInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    // Данные из ViewModel
    val gpsPermissions by viewModel.gpsPermissions.collectAsState()
    val isUserAssetsAdmin by viewModel.userIsAssetsAdmin.collectAsState()
    val bmList by viewModel.bmList.collectAsState()

    // Для камеры
    val cameraScanEnabled by viewModel.cameraScanEnabled.collectAsState()

    // Флаг: есть ли права доступа
    val hasPermissions = gpsPermissions.any { it.read } || isUserAssetsAdmin

    // Текущая версия приложения
    val (currentVersionCode, currentVersionName) = remember {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionCode to (info.versionName ?: "1.0.0")
    }

    // Сохранённый индекс вкладки
    var savedTabIndex by remember { mutableIntStateOf(AppPreferences.getDefaultTab(context)) }

    // состояние среды по умолчанию
    var currentEnv by remember { mutableStateOf(AppPreferences.getEnvironment(context)) }
    var selectedEnvForNextLogin by remember { mutableStateOf(AppPreferences.getEnvironment(context)) }

    // Собираем текущую тему
    val themeMode by viewModel.themeMode.collectAsState()

    // Пасхалка
    var showCowIcon by remember { mutableStateOf(false) }
    val isProd = Constants.currentEnvironment == Constants.Environment.PROD

    // Корректировка вкладки если нет прав на Assets
    LaunchedEffect(hasPermissions, savedTabIndex) {
        if (savedTabIndex == 2 && !hasPermissions) {
            AppPreferences.setDefaultTab(context, 1)
            savedTabIndex = 1
        }
    }

    SettingsContent(
        cameraScanEnabled = cameraScanEnabled,
        onCameraScanToggle = { viewModel.setCameraScanEnabled(it) },
        currentVersionName = currentVersionName,
        currentVersionCode = currentVersionCode,
        savedTabIndex = savedTabIndex,
        currentEnv = selectedEnvForNextLogin,
        themeMode = themeMode,
        onThemeModeSelected = { newMode ->
            viewModel.setThemeMode(newMode)
        },
        isProd = isProd,
        showCowIcon = showCowIcon,
        onToggleCow = {
            if (!isProd) {
                showCowIcon = !showCowIcon
            }
        },
//        onEnvSelected = { newEnv ->
//            // Сохраняем выбор в настройки, но НЕ применяем к текущей сессии!
//            selectedEnvForNextLogin = newEnv
//            AppPreferences.setEnvironment(context, newEnv)
//
//            Toast.makeText(
//                context,
//                "Среда сохранена. Изменения вступят в силу при следующем входе!",
//                Toast.LENGTH_LONG
//            ).show()
//        },
        onEnvSelected = { newEnv ->
            if (newEnv == AppPreferences.getEnvironment(context)) return@SettingsContent // уже выбрано
            selectedEnvForNextLogin = newEnv
            AppPreferences.setEnvironment(context, newEnv)

            Toast.makeText(
                context,
                "Среда изменена на ${if (newEnv == Constants.Environment.PROD) "PROD" else "TEST"}. Выполняется выход...",
                Toast.LENGTH_LONG
            ).show()

            // Принудительный выход: очищаем токен и возвращаемся на логин
            scope.launch {
                viewModel.logout()
//            }
//                viewModel.logout {
                    navController.navigate("login") { popUpTo(0) { inclusive = true }}
            }
        },
        bmList = bmList,
        isChecking = isChecking,
        isDownloading = isDownloading,
        downloadProgress = downloadProgress,
        errorMessage = errorMessage,
        remoteVersion = remoteVersion,
        showUpdateDialog = showUpdateDialog,
        onBackClick = {
            if (navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
        },
        onTabSelected = { index ->
            savedTabIndex = index
            AppPreferences.setDefaultTab(context, index)
        },
        onCheckUpdates = {
            isChecking = true
            errorMessage = null
            scope.launch {
                val remote = updateManager.checkForUpdates(Constants.BASE_URL_UPDATE)
                isChecking = false
                if (remote != null) {
                    remoteVersion = remote
                    if (remote.versionCode > currentVersionCode) {
                        showUpdateDialog = true
                    } else {
                        Toast.makeText(context, "Установлена последняя версия", Toast.LENGTH_SHORT)
                            .show()
                    }
                } else {
                    errorMessage = "Ошибка подключения к серверу обновлений."
                }
            }
        },
        onDownloadUpdate = {
            showUpdateDialog = false
            isDownloading = true
            downloadProgress = 0
            errorMessage = null
            scope.launch {
                val success = updateManager.downloadUpdate(
                    baseUrl = Constants.BASE_URL_UPDATE,
                    onProgress = { progress -> downloadProgress = progress }
                )
                isDownloading = false
                if (!success) {
                    errorMessage = "Ошибка загрузки APK. Попробуйте позже."
                }
            }
        },
        onDismissUpdateDialog = { showUpdateDialog = false }
    )
}

// ====================== 2. CONTENT (Чистый UI) ======================
@Composable
fun SettingsContent(
    cameraScanEnabled: Boolean,
    onCameraScanToggle: (Boolean) -> Unit,
    currentVersionName: String,
    currentVersionCode: Int,
    savedTabIndex: Int,
    currentEnv: Constants.Environment,
    themeMode: AppThemeMode,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    isProd: Boolean,
    showCowIcon: Boolean,
    onToggleCow: () -> Unit,
    onEnvSelected: (Constants.Environment) -> Unit,
    bmList: List<BmListDto>,
    isChecking: Boolean,
    isDownloading: Boolean,
    downloadProgress: Int,
    errorMessage: String?,
    remoteVersion: UpdateManager.VersionInfo?,
    showUpdateDialog: Boolean,
    onBackClick: () -> Unit,
    onTabSelected: (Int) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onDismissUpdateDialog: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MyCustomActionBar(onBackClick = onBackClick, text = "Настройки")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ===== ИКОНКА С ПАСХАЛКОЙ =====
            Crossfade(
                targetState = showCowIcon,
                animationSpec = tween(400),
                label = "SettingsIconSwitch"
            ) { isCow ->
                if (isCow) {
                    // Корова (занимает всю ширину, чтобы влезла целиком)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { onToggleCow() }, // Клик по корове скрывает её
                                    onLongPress = { onToggleCow() }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AppIconCow(modifier = Modifier.fillMaxSize())
                    }
                } else {
                    // Обычная иконка (Prod или Test)
                    Box(
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onLongPress = { onToggleCow() } // Долгое нажатие вызывает корову
                                )
                            }
                    ) {
                        if (isProd) {
                            AppIconProd()
                        } else {
                            AppIconTest()
                        }
                    }
                }
            }

            // Тема оформления
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Тема оформления", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    var themeExpanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(
                            onClick = { themeExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = when (themeMode) {
                                    AppThemeMode.LIGHT -> "Светлая"
                                    AppThemeMode.DARK -> "Темная"
                                    AppThemeMode.SYSTEM -> "Системная"
                                    AppThemeMode.NEW_YEAR -> "Новогодняя"
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = themeExpanded,
                            onDismissRequest = { themeExpanded = false }
                        ) {
                            // Светлая
                            DropdownMenuItem(
                                text = { Text("Светлая") },
                                onClick = {
                                    onThemeModeSelected(AppThemeMode.LIGHT)
                                    themeExpanded = false
                                },
                                leadingIcon = {
                                    if (themeMode == AppThemeMode.LIGHT) {
                                        Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                            // Темная
                            DropdownMenuItem(
                                text = { Text("Темная") },
                                onClick = {
                                    onThemeModeSelected(AppThemeMode.DARK)
                                    themeExpanded = false
                                },
                                leadingIcon = {
                                    if (themeMode == AppThemeMode.DARK) {
                                        Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                            // Системная
                            DropdownMenuItem(
                                text = { Text("Системная") },
                                onClick = {
                                    onThemeModeSelected(AppThemeMode.SYSTEM)
                                    themeExpanded = false
                                },
                                leadingIcon = {
                                    if (themeMode == AppThemeMode.SYSTEM) {
                                        Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                            // Новогодняя
                            DropdownMenuItem(
                                text = { Text("Новогодняя") },
                                onClick = {
                                    onThemeModeSelected(AppThemeMode.NEW_YEAR)
                                    themeExpanded = false
                                },
                                leadingIcon = {
                                    if (themeMode == AppThemeMode.NEW_YEAR) {
                                        Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Вкладки по умолчанию
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Интерфейс", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Вкладка, открываемая при запуске",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))

                    var expanded by remember { mutableStateOf(false) }

                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = HomeTab.entries[savedTabIndex].title,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }

                        DropdownMenu(
                            expanded = expanded, onDismissRequest = { expanded = false }) {
                            HomeTab.entries.forEachIndexed { index, tab ->
                                if (isTabFilter(bmList, tab)) {
                                    DropdownMenuItem(text = { Text(tab.title) }, onClick = {
                                        onTabSelected(index)
                                        expanded = false
                                    }, leadingIcon = {
                                        if (savedTabIndex == index) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
            }

            // Выбор среды по умолчанию
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Выбор сервера для подключения", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    var envExpanded by remember { mutableStateOf(false) }

                    Box {
                        OutlinedButton(
                            onClick = { envExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                // Отображаем выбранную среду
                                text = if (currentEnv == Constants.Environment.PROD) "Продуктивный" else "Тестовый",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }

                        DropdownMenu(
                            expanded = envExpanded,
                            onDismissRequest = { envExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Продуктивный") },
                                onClick = {
                                    onEnvSelected(Constants.Environment.PROD)
                                    envExpanded = false
                                },
                                leadingIcon = {
                                    if (currentEnv == Constants.Environment.PROD) {
                                        Icon(
                                            Icons.Default.Check,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Тестовый") },
                                onClick = {
                                    onEnvSelected(Constants.Environment.TEST)
                                    envExpanded = false
                                },
                                leadingIcon = {
                                    if (currentEnv == Constants.Environment.TEST) {
                                        Icon(
                                            Icons.Default.Check,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            )
                        }
                    }

                    // Перенесли подсказку сюда, чтобы она всегда была видна
                    Spacer(Modifier.height(8.dp))
                    Text(
//                        text = " Изменения вступят в силу при следующем входе! ",
                        text = " Требуется выход из приложения ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // === Блок сканирование камерой ===
            Card(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Сканирование камерой", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Использовать камеру телефона для сканирования",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = cameraScanEnabled,
                        onCheckedChange = onCameraScanToggle
                    )
                }
            }

            // Кнопка проверки обновлений
            Button(
                onClick = onCheckUpdates,
                enabled = !isChecking && !isDownloading,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isChecking) {
                    // Для кнопок лучше оставить CircularProgressIndicator, а не SplashLoadingScreen
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Default.Update, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Проверить обновления")
                }
            }

            // Прогресс загрузки
            if (isDownloading) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Загрузка: $downloadProgress%",
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Ошибка
            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // Карточка с информацией
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("О приложении", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Версия: $currentVersionName")
                    Text("Версия кода: $currentVersionCode")

                    remoteVersion?.let { remote ->
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            thickness = DividerDefaults.Thickness,
                            color = DividerDefaults.color
                        )
                        Text("Доступна:", color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Версия: ${remote.versionName}",
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Версия кода: ${remote.versionCode}",
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Диалог обновления
        if (showUpdateDialog && remoteVersion != null) {
            UpdateDialog(
                currentVersionName = currentVersionName,
                remoteVersion = remoteVersion,
                onDownload = onDownloadUpdate,
                onDismiss = onDismissUpdateDialog
            )
        }
    }
}

// ====================== 3. ПРЕВЬЮ ======================
@Preview(showBackground = true, name = "Settings - Downloading",
    device = "spec:width=1080px,height=3000px,dpi=440"
)
@Composable
fun SettingsContentPreview_Downloading() {
    MaterialTheme {
        Surface {
            SettingsContent(
                cameraScanEnabled = false,
                onCameraScanToggle = {},
                currentVersionName = "1.2.3",
                currentVersionCode = 42,
                savedTabIndex = 1,
                currentEnv = Constants.Environment.TEST,
                themeMode = AppThemeMode.NEW_YEAR,
                onThemeModeSelected = {},
                isProd = false,
                showCowIcon = true,
                onToggleCow = {},
                onEnvSelected = {},
                bmList = emptyList(),
                isChecking = false,
                isDownloading = true,
                downloadProgress = 67,
                errorMessage = null,
                remoteVersion = null,
                showUpdateDialog = false,
                onBackClick = {},
                onTabSelected = {},
                onCheckUpdates = {},
                onDownloadUpdate = {},
                onDismissUpdateDialog = {}
            )
        }
    }
}

@Preview(showBackground = true, name = "Settings - Update Available",
    device = "spec:width=1080px,height=3200px,dpi=440"
)
@Composable
fun SettingsContentPreview_UpdateAvailable() {
    MaterialTheme {
        Surface {
            SettingsContent(
                cameraScanEnabled = true,
                onCameraScanToggle = {},
                currentVersionName = "1.2.3",
                currentVersionCode = 42,
                savedTabIndex = 1,
                currentEnv = Constants.Environment.TEST,
                themeMode = AppThemeMode.LIGHT,
                onThemeModeSelected = {},
                isProd = false,
                showCowIcon = true,
                onToggleCow = {},
                onEnvSelected = {},
                bmList = emptyList(),
                isChecking = false,
                isDownloading = false,
                downloadProgress = 0,
                errorMessage = null,
                remoteVersion = UpdateManager.VersionInfo(
                    jobId = 123,
                    version = 1,
                    versionCode = 43,
                    versionName = "1.3.0"
                ),
                showUpdateDialog = false,
                onBackClick = {},
                onTabSelected = {},
                onCheckUpdates = {},
                onDownloadUpdate = {},
                onDismissUpdateDialog = {}
            )
        }
    }
}
