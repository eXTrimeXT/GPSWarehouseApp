package com.gps.warehouse.ui

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gps.warehouse.ui.assets_screens.assets.AssetDetailsScreen
import com.gps.warehouse.ui.assets_screens.assets.AssetTypeListScreen
import com.gps.warehouse.ui.assets_screens.assets.AssetsByTypeScreen
import com.gps.warehouse.ui.assets_screens.mobile.MobileDeviceDetailScreen
import com.gps.warehouse.ui.assets_screens.mobile.MobileDevicesScreen
import com.gps.warehouse.ui.assets_screens.pc.MyPcDetailsScreen
import com.gps.warehouse.ui.assets_screens.pc.MyPcsScreen
import com.gps.warehouse.ui.assets_screens.notifications.NotificationsScreen
import com.gps.warehouse.ui.assets_screens.inventory.InventorizationSessionsScreen
import com.gps.warehouse.ui.assets_screens.inventory.InventorizationItemsScreen
import com.gps.warehouse.ui.assets_screens.map.AssetMapWebViewScreen
import com.gps.warehouse.ui.components.OfflineBannerOverlay
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.ui.components.UpdateDialog
import com.gps.warehouse.ui.gps_screens.archive.ArchiveScreen
import com.gps.warehouse.ui.home.HomeScreen
import com.gps.warehouse.ui.gps_screens.inventory.InventoryCheckScreen
import com.gps.warehouse.ui.gps_screens.inventory.InventoryListScreen
import com.gps.warehouse.ui.login.LoginScreen
import com.gps.warehouse.ui.gps_screens.archive.OrderDetailsScreen
import com.gps.warehouse.ui.gps_screens.orders.OrdersScreen
import com.gps.warehouse.ui.gps_screens.packaging.PackagingScreen
import com.gps.warehouse.ui.gps_screens.packtowarehouse.PackToWarehouseScreen
import com.gps.warehouse.ui.gps_screens.profile.ProfileScreen
import com.gps.warehouse.ui.gps_screens.orders.ReceiveMaterialsScreen
import com.gps.warehouse.ui.settings.SettingsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WarehouseMaterialsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsItemDetailsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsReceiveScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsRequestsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsWriteOffScreen
import com.gps.warehouse.ui.themes.NewYearThemeWrapper
import com.gps.warehouse.ui.viewmodels.MobileDevicesViewModel
import com.gps.warehouse.utils.AppThemeMode
import com.gps.warehouse.utils.Constants
import com.gps.warehouse.utils.DataWedgeProfileManager
import com.gps.warehouse.utils.NetworkMonitor
import com.gps.warehouse.utils.NotificationHelper
import com.gps.warehouse.utils.UpdateManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // Инжектим NetworkMonitor через Hilt (один экземпляр на всё приложение)
    @Inject
    lateinit var networkMonitor: NetworkMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Автоматическая настройка DataWedge для Zebra-устройств
        DataWedgeProfileManager.ensureProfileExists(this)

        NotificationHelper.createNotificationChannel(this)
        // Обработка Intent при холодном старте
        handleIncomingIntent(intent)

        setContent {
            // MainViewModel
            val mainViewModel: MainViewModel = hiltViewModel()
            val uiState by mainViewModel.uiState.collectAsState()

            // Наблюдаем за темой из MainViewModel
            val themeMode by mainViewModel.themeMode.collectAsState()

            // AssetViewModel
            // val assetViewModel: AssetViewModel = hiltViewModel()

            // MobileViewModel
            val mobileViewModel: MobileDevicesViewModel = hiltViewModel()

            var showUpdateDialog by remember { mutableStateOf<UpdateManager.VersionInfo?>(null) }
            var currentVersionName by remember { mutableStateOf("1.0.0") }
            val updateManager = remember { UpdateManager(this) }
            val scope = rememberCoroutineScope()

            val pendingHighlightId by mainViewModel.pendingHighlightNotificationId.collectAsState()

            // Собираем состояние сети глобально
            val isOnline by networkMonitor.isOnline.collectAsState(initial = networkMonitor.isCurrentlyConnected())

            // Определяем DarkTheme на основе выбранного режима
            val isDarkTheme = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> {
                    // Используем системную настройку
                    val config = LocalConfiguration.current
                    config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                }
                AppThemeMode.NEW_YEAR -> true
            }

            val isNewYearTheme = when (themeMode){
                AppThemeMode.DARK -> false
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> false
                AppThemeMode.NEW_YEAR -> true
            }

//            LaunchedEffect(uiState) {
//                if (uiState is MainViewModel.UiState.LoggedIn) {
//                    mainViewModel.startGlobalNotifications()
//                } else if (uiState is MainViewModel.UiState.Idle || uiState is MainViewModel.UiState.SessionExpired) {
//                    mainViewModel.stopGlobalNotifications()
//                }
//            }

            // Получение текущей версии
            LaunchedEffect(Unit) {
                try {
                    val info = packageManager.getPackageInfo(packageName, 0)
                    currentVersionName = info.versionName ?: "1.0.0"
                } catch (e: Exception) { /* ignore */
                }
            }

            // Проверка обновлений после успешного логина
            fun checkForAppUpdate() {
                scope.launch {
                    val remote = updateManager.checkForUpdates(Constants.BASE_URL_UPDATE)
                    val currentCode = try {
                        packageManager.getPackageInfo(packageName, 0).versionCode
                    } catch (e: Exception) {
                        0
                    }

                    if (remote != null && remote.versionCode > currentCode) {
                        showUpdateDialog = remote // Показываем диалог через Compose
                    }
                }
            }

            MaterialTheme(
                colorScheme = if (isDarkTheme) darkColorScheme() else lightColorScheme(),
                typography = Typography()
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // Внешний Box нужен только для того, чтобы UpdateDialog был поверх ВСЕГО (и баннера, и контента)
                    Box(modifier = Modifier.fillMaxSize()) {

                        // === Column выстраивает баннер и NavHost друг под другом ===
                        Column(modifier = Modifier.fillMaxSize()) {

                            val navController = rememberNavController()

                            LaunchedEffect(pendingHighlightId) {
                                if (pendingHighlightId != null) {
                                    val currentRoute = navController.currentDestination?.route
                                    if (currentRoute != "asset_notifications") {
                                        navController.navigate("asset_notifications") {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            }

                            LaunchedEffect(Unit) {
                                var lastRoute = navController.currentDestination?.route

                                // 1. Отслеживаем смену экранов для очистки глобальных ошибок
                                launch {
                                    navController.currentBackStackEntryFlow.collect { entry ->
                                        val newRoute = entry.destination.route
                                        if (newRoute != lastRoute) {
                                            mainViewModel.clearGlobalError()
                                            lastRoute = newRoute
                                        }
                                    }
                                }

                                // 2. Отслеживаем состояние авторизации для мгновенной навигации
                                launch {
                                    mainViewModel.uiState.collect { state ->
                                        when (state) {
                                            is MainViewModel.UiState.LoggedIn -> {
                                                val currentRoute =
                                                    navController.currentDestination?.route
                                                if (currentRoute == "login") {
                                                    navController.navigate("home") {
                                                        popUpTo("login") { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            }

                                            is MainViewModel.UiState.SessionExpired -> {
                                                val currentRoute =
                                                    navController.currentBackStackEntry?.destination?.route
                                                if (currentRoute != "login" && currentRoute != null) {
                                                    navController.navigate("login") {
                                                        popUpTo(0) { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            }

                                            else -> {
                                                // Log.e("onCreate", "Error UiState: LoggedIn and SessionExpired is do not work!")
                                            }
                                        }
                                    }
                                }
                            }

                            // Баннер идет ПЕРВЫМ элементом в Column.
                            // Когда он скрыт (AnimatedVisibility), его высота = 0.
                            OfflineBannerOverlay(isOnline = isOnline)

                            // startDestination теперь "splash"
                            NewYearThemeWrapper(isEnabled = isNewYearTheme, isDarkTheme = isDarkTheme) {
                            NavHost(
                                modifier = Modifier.weight(1f),
                                navController = navController,
                                startDestination = "splash"
                            ) {
                                // === НОВЫЙ ЭКРАН ЗАГРУЗКИ (SPLASH) ===
                                composable("splash") {
                                    // Используем компонент
                                    SplashLoadingScreen(message = "Проверка авторизации...")

                                    // Маршрутизация сразу после того, как ViewModel проверил токен
                                    LaunchedEffect(uiState) {
                                        when (uiState) {
                                            is MainViewModel.UiState.LoggedIn -> {
                                                navController.navigate("home") {
                                                    popUpTo("splash") { inclusive = true }
                                                    launchSingleTop = true
                                                }
                                            }

                                            is MainViewModel.UiState.Idle,
                                            is MainViewModel.UiState.Error,
                                            is MainViewModel.UiState.SessionExpired -> {
                                                navController.navigate("login") {
                                                    popUpTo("splash") { inclusive = true }
                                                    launchSingleTop = true
                                                }
                                            }

                                            else -> {} // Остаемся на splash, пока состояние Loading
                                        }
                                    }
                                }
                                composable("login") {
                                    // ЗАПУСК ПРОВЕРКИ ОБНОВЛЕНИЙ ПЕРЕД ВХОДОМ, на случай если сломалась авторизация
                                    checkForAppUpdate()

                                    LoginScreen(
                                        onLoginSuccess = {
                                            navController.navigate("home") {
                                                popUpTo("login") { inclusive = true }
                                            }
                                            checkForAppUpdate()
                                        },
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("home") {
                                    val assetViewModel: AssetViewModel = hiltViewModel()
                                    HomeScreen(
                                        navController = navController,
                                        mainViewModel = mainViewModel,
                                        assetViewModel = assetViewModel
                                    )
                                }
                                composable("orders") {
                                    OrdersScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("archive") {
                                    ArchiveScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("order_details/{orderNumber}") { backStackEntry ->
                                    val orderNumber =
                                        backStackEntry.arguments?.getString("orderNumber") ?: ""
                                    OrderDetailsScreen(
                                        orderNumber = orderNumber,
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("receive/{orderNumber}") { backStackEntry ->
                                    val orderNumber =
                                        backStackEntry.arguments?.getString("orderNumber") ?: ""
                                    ReceiveMaterialsScreen(
                                        orderNumber = orderNumber,
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("packaging") {
                                    PackagingScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("pack_to_warehouse") {
                                    PackToWarehouseScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("inventory") {
                                    InventoryListScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("inventory_check/{orderNumber}") { backStackEntry ->
                                    val orderNumber =
                                        backStackEntry.arguments?.getString("orderNumber") ?: ""
                                    InventoryCheckScreen(
                                        orderNumber = orderNumber,
                                        navController = navController,
                                        mainViewModel = mainViewModel
                                    )
                                }
                                composable("wms") {
                                    WmsScreen(
                                        navController = navController,
                                        mainViewModel = mainViewModel
                                    )
                                }
                                composable(
                                    route = "wms_item_details/{material}/{storageId}",
                                    arguments = listOf(
                                        navArgument("material") { type = NavType.StringType },
                                        navArgument("storageId") { type = NavType.StringType }
                                    )
                                ) { backStackEntry ->
                                    val material =
                                        backStackEntry.arguments?.getString("material").orEmpty()
                                    val storageId =
                                        backStackEntry.arguments?.getString("storageId").orEmpty()
                                    WmsItemDetailsScreen(
                                        material = material,
                                        storageId = storageId,
                                        navController = navController,
                                        mainViewModel = mainViewModel
                                    )
                                }

                                composable("wms_requests") {
                                    WmsRequestsScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("warehouse") {
                                    WarehouseMaterialsScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("wms_receive") {
                                    WmsReceiveScreen(
                                        navController = navController,
                                        mainViewModel = mainViewModel
                                    )
                                }
                                composable("wms_write_off") {
                                    WmsWriteOffScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }
                                composable("profile") {
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    ProfileScreen(
                                        navController = navController,
                                        viewModel = mainViewModel,
                                        assetViewModel = assetViewModel
                                    )
                                }
                                composable("settings") {
                                    SettingsScreen(
                                        navController = navController,
                                        viewModel = mainViewModel
                                    )
                                }

                                // АКТИВЫ
                                composable("asset_types") {
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    AssetTypeListScreen(
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel
                                    )
                                }

                                // Переход к типу актива с параметрами (через Query Parameters)
                                composable(
                                    route = "assets_list?assetTypeId={assetTypeId}&assetTypeName={assetTypeName}&serialNumber={serialNumber}&inventoryId={inventoryId}&materialId={materialId}",
                                    arguments = listOf(
                                        navArgument("assetTypeId") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        },
                                        navArgument("assetTypeName") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        },
                                        navArgument("serialNumber") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        },
                                        navArgument("inventoryId") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        },
                                        navArgument("materialId") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        }
                                    )
                                ) { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    val assetTypeId =
                                        backStackEntry.arguments?.getString("assetTypeId")
                                            ?.toIntOrNull()
                                    val assetTypeName =
                                        backStackEntry.arguments?.getString("assetTypeName")
                                    val serialNumber =
                                        backStackEntry.arguments?.getString("serialNumber")
                                            .orEmpty()
                                    val inventoryId =
                                        backStackEntry.arguments?.getString("inventoryId").orEmpty()
                                    val materialId =
                                        backStackEntry.arguments?.getString("materialId").orEmpty()

                                    AssetsByTypeScreen(
                                        assetTypeId = assetTypeId,
                                        assetTypeName = assetTypeName?.replace('+', ' ')
                                            ?: "Все активы",
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel,
                                        serialNumber = serialNumber,
                                        inventoryId = inventoryId,
                                        materialId = materialId
                                    )
                                }

                                // Переход на экран списка активов текущего пользователя
                                composable("my_assets_list") { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    AssetsByTypeScreen(
                                        assetTypeName = "Мои активы",
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel,
                                        onlyMy = true
                                    )
                                }

                                composable("mobile_devices") {
                                    MobileDevicesScreen(
                                        mobileViewModel = mobileViewModel,
                                        onDeviceClick = { serialNumber ->
                                            navController.navigate("mobile_device_detail/$serialNumber")
                                        },
                                        onNavigateBack = { navController.popBackStack() },
                                    )
                                }

                                composable(
                                    route = "mobile_device_detail/{serialNumber}",
                                    arguments = listOf(navArgument("serialNumber") {
                                        type = NavType.StringType
                                    })
                                ) { backStackEntry ->
                                    val serialNumber =
                                        backStackEntry.arguments?.getString("serialNumber")
                                            ?: return@composable
                                    MobileDeviceDetailScreen(
                                        mobileViewModel = mobileViewModel,
                                        serialNumber = serialNumber,
                                        onNavigateBack = { navController.popBackStack() }
                                    )
                                }

                                // Перейти на экран актива по assetId (необходимо для уведомлений)
                                composable("asset_details/{assetId}") { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    val assetId = backStackEntry.arguments?.getString("assetId")
                                        ?.toIntOrNull() ?: return@composable

                                    AssetDetailsScreen(
                                        assetId = assetId,
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel
                                    )
                                }

                                composable(
                                    route = "asset_details?assetId={assetId}&materialId={materialId}",
                                    arguments = listOf(
                                        navArgument("assetId") {
                                            // ИЗМЕНЕНО: IntType не поддерживает nullable. Используем StringType.
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        },
                                        navArgument("materialId") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        }
                                    )
                                ) { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    // Безопасно получаем строку и парсим её в Int?
                                    val assetIdStr = backStackEntry.arguments?.getString("assetId")
                                    val assetId = assetIdStr?.toIntOrNull()
                                    val materialId =
                                        backStackEntry.arguments?.getString("materialId")

                                    // Защита: если не передан ни один идентификатор, возвращаемся назад
                                    if (assetId == null && materialId == null) {
                                        navController.popBackStack()
                                        return@composable
                                    }
                                    AssetDetailsScreen(
                                        assetId = assetId,
                                        materialId = materialId,
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel
                                    )
                                }

                                composable("my_pcs") {
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    MyPcsScreen(
                                        navController = navController,
                                        assetViewModel = assetViewModel
                                    )
                                }

                                composable("my_pc_details/{pcId}") { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    val pcId =
                                        backStackEntry.arguments?.getString("pcId")?.toIntOrNull()
                                            ?: 0
                                    MyPcDetailsScreen(
                                        pcId = pcId,
                                        navController = navController,
                                        assetViewModel = assetViewModel
                                    )
                                }

                                // Инвентаризация активов
                                composable("inventorization_sessions") {
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    InventorizationSessionsScreen(
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel
                                    )
                                }

                                composable("inventorization_items/{sessionId}/{isCompleted}") { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    val sessionId = backStackEntry.arguments?.getString("sessionId")
                                        ?.toIntOrNull() ?: 0
                                    val isCompleted =
                                        backStackEntry.arguments?.getString("isCompleted")
                                            ?.toBoolean() ?: false

                                    InventorizationItemsScreen(
                                        sessionId = sessionId,
                                        isCompleted = isCompleted,
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel
                                    )
                                }

                                composable(
                                    route = "inventorization_items/{sessionId}/{isCompleted}?highlightId={highlightId}",
                                    arguments = listOf(
                                        navArgument("sessionId") { type = NavType.IntType },
                                        navArgument("isCompleted") { type = NavType.BoolType },
                                        navArgument("highlightId") {
                                            // 1. ИСПРАВЛЕНИЕ: Используем StringType, так как IntType не поддерживает nullable = true
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        }
                                    )
                                ) { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()
                                    val sessionId = backStackEntry.arguments?.getInt("sessionId") ?: 0
                                    val isCompleted = backStackEntry.arguments?.getBoolean("isCompleted") ?: false

                                    // 2. ИСПРАВЛЕНИЕ: Получаем как String и конвертируем в Int?
                                    val highlightIdStr = backStackEntry.arguments?.getString("highlightId")
                                    val highlightId = highlightIdStr?.toIntOrNull()

                                    InventorizationItemsScreen(
                                        sessionId = sessionId,
                                        isCompleted = isCompleted,
                                        highlightInventorizationId = highlightId, // <-- Передаем Int?
                                        navController = navController,
                                        assetViewModel = assetViewModel,
                                        mainViewModel = mainViewModel
                                    )
                                }

                                composable("assets_map_web") {
                                    AssetMapWebViewScreen(navController = navController)
                                }

                                composable("asset_notifications") {
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    val highlightId by mainViewModel.pendingHighlightNotificationId.collectAsState()

                                    NotificationsScreen(
                                        navController = navController,
                                        highlightNotificationId = highlightId,
                                        onHighlightHandled = {
                                            mainViewModel.setPendingHighlightId(
                                                null
                                            )
                                        },
                                        assetViewModel = assetViewModel
                                    )
                                }

                                composable("asset_notifications/asset/{assetId}") { backStackEntry ->
                                    val assetViewModel: AssetViewModel = hiltViewModel()

                                    val assetId = backStackEntry.arguments?.getString("assetId")
                                        ?.toIntOrNull()
                                    val highlightId by mainViewModel.pendingHighlightNotificationId.collectAsState()

                                    NotificationsScreen(
                                        navController = navController,
                                        highlightNotificationId = highlightId,
                                        onHighlightHandled = {
                                            mainViewModel.setPendingHighlightId(
                                                null
                                            )
                                        },
                                        assetId = assetId,
                                        assetViewModel = assetViewModel
                                    )
                                }
//
//                        composable("asset_notifications/session/{sessionId}"){ backStackEntry ->
//                            val sessionId = backStackEntry.arguments?.getString("sessionId")?.toIntOrNull()
//                            val highlightId by mainViewModel.pendingHighlightNotificationId.collectAsState()
//
//                            NotificationsScreen(
//                                navController = navController,
//                                highlightNotificationId = highlightId,
//                                onHighlightHandled = { mainViewModel.setPendingHighlightId(null) },
//                                sessionId = sessionId,
//                            )
//                        }
                            }
                        }
                        }

                        // Диалог обновления оставляем во внешнем Box, чтобы он был поверх Column
                        if (showUpdateDialog != null) {
                            UpdateDialog(
                                currentVersionName = currentVersionName,
                                remoteVersion = showUpdateDialog!!,
                                onDownload = {
                                    scope.launch {
                                        val success = updateManager.downloadUpdate(
                                            baseUrl = Constants.BASE_URL_UPDATE,
                                            onProgress = { /* ... */ }
                                        )
                                        if (success) {
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                "Обновление загружено! Запуск установки...",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                "Ошибка загрузки",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onDismiss = { showUpdateDialog = null }
                            )
                        }
                    }
                }
            }
        }
    }

    // Обработка Intent при теплом старте (когда приложение уже запущено)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent) // Обновляем intent
        intent.getIntExtra("highlight_notification_id", -1).takeIf { it != -1 }?.let { id ->
            val vm: MainViewModel by viewModels()
            vm.setPendingHighlightId(id)
        }
        handleIncomingIntent(intent)
    }

    fun handleIncomingIntent(intent: Intent?) {
        val highlightId =
            intent?.getIntExtra(NotificationHelper.EXTRA_HIGHLIGHT_NOTIFICATION_ID, -1)
        val navigateTo = intent?.getStringExtra(NotificationHelper.EXTRA_NAVIGATE_TO)

        if (highlightId != null && highlightId != -1 && navigateTo != null) {
            // Получаем ViewModel через Hilt
            val viewModel: MainViewModel by viewModels()
            viewModel.setPendingHighlightId(highlightId)

            // Очищаем intent, чтобы не сработало повторно при повороте экрана
            intent.removeExtra(NotificationHelper.EXTRA_HIGHLIGHT_NOTIFICATION_ID)
            intent.removeExtra(NotificationHelper.EXTRA_NAVIGATE_TO)
        }
    }
}