package com.gps.warehouse.ui

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.navigation.compose.currentBackStackEntryAsState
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
import com.gps.warehouse.ui.components.VersionBannerOverlay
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
import com.gps.warehouse.ui.gps_screens.warehouse_materials.WarehouseMaterialsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsItemDetailsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsReceiveScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsRequestsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsScreen
import com.gps.warehouse.ui.gps_screens.warehouse.WmsWriteOffScreen
import com.gps.warehouse.ui.themes.NewYearThemeWrapper
import com.gps.warehouse.ui.viewmodels.AssetViewModel
import com.gps.warehouse.ui.viewmodels.MainViewModel
import com.gps.warehouse.ui.viewmodels.MobileDevicesViewModel
import com.gps.warehouse.utils.AppPreferences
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
    @Inject
    lateinit var networkMonitor: NetworkMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DataWedgeProfileManager.ensureProfileExists(this)
        NotificationHelper.createNotificationChannel(this)
        handleIncomingIntent(intent)

        Constants.currentEnvironment = AppPreferences.getEnvironment(this)

        setContent {
            val mainViewModel: MainViewModel = hiltViewModel()
            val assetViewModel: AssetViewModel = hiltViewModel()

            val sessionState by mainViewModel.sessionState.collectAsState()

            val themeMode by mainViewModel.themeMode.collectAsState()
            val mobileViewModel: MobileDevicesViewModel = hiltViewModel()

            var showUpdateDialog by remember { mutableStateOf<UpdateManager.VersionInfo?>(null) }
            var currentVersionName by remember { mutableStateOf("1.0.0") }
            val updateManager = remember { UpdateManager(this) }
            val scope = rememberCoroutineScope()

            val pendingHighlightId by mainViewModel.pendingHighlightNotificationId.collectAsState()

            val isOnline by networkMonitor.isOnline.collectAsState(initial = networkMonitor.isCurrentlyConnected())

            val isDarkTheme = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> {
                    val config = LocalConfiguration.current
                    config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                }
                AppThemeMode.NEW_YEAR -> true
            }

            val isNewYearTheme = when (themeMode) {
                AppThemeMode.DARK -> false
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> false
                AppThemeMode.NEW_YEAR -> true
            }

            LaunchedEffect(Unit) {
                try {
                    val info = packageManager.getPackageInfo(packageName, 0)
                    currentVersionName = info.versionName ?: "1.0.0"
                } catch (e: Exception) { /* ignore */ }
            }

            fun checkForAppUpdate() {
                scope.launch {
                    val remote = updateManager.checkForUpdates(Constants.BASE_URL_UPDATE)
                    val currentCode = try {
                        packageManager.getPackageInfo(packageName, 0).versionCode
                    } catch (e: Exception) {
                        0
                    }
                    if (remote != null && remote.versionCode > currentCode) {
                        showUpdateDialog = remote
                    }
                }
            }

            MaterialTheme(
                colorScheme = if (isDarkTheme) darkColorScheme() else lightColorScheme(),
                typography = Typography()
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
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

                                // ─── Отслеживаем смену экранов (без clearGlobalError — его нет) ───
                                launch {
                                    navController.currentBackStackEntryFlow.collect { entry ->
                                        val newRoute = entry.destination.route
                                        if (newRoute != lastRoute) {
                                            // clearGlobalError() удалён — в новом MainViewModel его нет
                                            lastRoute = newRoute
                                        }
                                    }
                                }

                                // ─── Отслеживаем состояние авторизации ───
                                launch {
                                    mainViewModel.sessionState.collect { state ->
                                        when (state) {
                                            is MainViewModel.SessionState.Valid -> {
                                                val currentRoute = navController.currentDestination?.route
                                                if (currentRoute == "login") {
                                                    navController.navigate("home") {
                                                        popUpTo("login") { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            }
                                            is MainViewModel.SessionState.Expired -> {
                                                val currentRoute = navController.currentBackStackEntry?.destination?.route
                                                if (currentRoute != "login" && currentRoute != null) {
                                                    navController.navigate("login") {
                                                        popUpTo(0) { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            }
                                            else -> Unit
                                        }
                                    }
                                }
                            }

                            // Оверлей отсутствия сети
                            OfflineBannerOverlay(isOnline = isOnline)

                            // Оверлей версии приложения
                            val currentBackStackEntry by navController.currentBackStackEntryAsState()
                            val currentRoute by remember {
                                derivedStateOf { currentBackStackEntry?.destination?.route }
                            }

                            // Список экранов, где баннер НЕ показывается
                            val hiddenRoutes = setOf("login", "splash", "settings")
                            val showVersionBanner = currentRoute !in hiddenRoutes
                            AnimatedVisibility(
                                visible = showVersionBanner,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                VersionBannerOverlay(environment = Constants.currentEnvironment.name)
                            }

                            NewYearThemeWrapper(isEnabled = isNewYearTheme, isDarkTheme = isDarkTheme) {
                                NavHost(
                                    modifier = Modifier.weight(1f),
                                    navController = navController,
                                    startDestination = "splash"
                                ) {
                                    // === SPLASH ===
                                    composable("splash") {
                                        SplashLoadingScreen(message = "Проверка авторизации...")

                                        // ─── ИЗМЕНЕНИЕ: when (sessionState) ───
                                        LaunchedEffect(sessionState) {
                                            when (sessionState) {
                                                is MainViewModel.SessionState.Valid -> {
                                                    navController.navigate("home") {
                                                        popUpTo("splash") { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                                is MainViewModel.SessionState.Expired,
                                                is MainViewModel.SessionState.Unknown,
                                                is MainViewModel.SessionState.Loading -> {
                                                    // Остаёмся на splash — ждём проверку токена
                                                }
                                            }
                                        }
                                    }

                                    // === LOGIN ===
                                    composable("login") {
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

                                    // === HOME ===
                                    composable("home") {
                                        HomeScreen(
                                            navController = navController,
                                            mainViewModel = mainViewModel,
                                            assetViewModel = assetViewModel
                                        )
                                    }
                                    composable("orders") {
                                        OrdersScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable("archive") {
                                        ArchiveScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable("order_details/{orderNumber}") { backStackEntry ->
                                        val orderNumber = backStackEntry.arguments?.getString("orderNumber") ?: ""
                                        OrderDetailsScreen(
                                            orderNumber = orderNumber,
                                            navController = navController,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("receive/{orderNumber}") { backStackEntry ->
                                        val orderNumber = backStackEntry.arguments?.getString("orderNumber") ?: ""
                                        ReceiveMaterialsScreen(
                                            orderNumber = orderNumber,
                                            navController = navController,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("packaging") {
                                        PackagingScreen(navController = navController, viewModel = mainViewModel)
                                    }
                                    composable("pack_to_warehouse") {
                                        PackToWarehouseScreen(navController = navController, viewModel = mainViewModel)
                                    }
                                    composable("inventory") {
                                        InventoryListScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable("inventory_check/{orderNumber}") { backStackEntry ->
                                        val orderNumber = backStackEntry.arguments?.getString("orderNumber") ?: ""
                                        InventoryCheckScreen(
                                            orderNumber = orderNumber,
                                            navController = navController,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("wms") {
                                        WmsScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable(
                                        route = "wms_item_details/{material}/{storageId}",
                                        arguments = listOf(
                                            navArgument("material") { type = NavType.StringType },
                                            navArgument("storageId") { type = NavType.StringType }
                                        )
                                    ) { backStackEntry ->
                                        val material = backStackEntry.arguments?.getString("material").orEmpty()
                                        val storageId = backStackEntry.arguments?.getString("storageId").orEmpty()
                                        WmsItemDetailsScreen(
                                            material = material,
                                            storageId = storageId,
                                            navController = navController,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("wms_requests") {
                                        WmsRequestsScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable("warehouse") {
                                        WarehouseMaterialsScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable("wms_receive") {
                                        WmsReceiveScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable("wms_write_off") {
                                        WmsWriteOffScreen(navController = navController, mainViewModel = mainViewModel)
                                    }
                                    composable("profile") {
                                        ProfileScreen(
                                            navController = navController,
                                            viewModel = mainViewModel,
                                            mainViewModel = mainViewModel,
                                            assetViewModel = assetViewModel
                                        )
                                    }
                                    composable("settings") {
                                        SettingsScreen(navController = navController, viewModel = mainViewModel)
                                    }

                                    // === АКТИВЫ ===
                                    composable("asset_types") {
                                        AssetTypeListScreen(
                                            navController = navController,
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel
                                        )
                                    }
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
                                        val assetTypeId = backStackEntry.arguments?.getString("assetTypeId")?.toIntOrNull()
                                        val assetTypeName = backStackEntry.arguments?.getString("assetTypeName")
                                        val serialNumber = backStackEntry.arguments?.getString("serialNumber").orEmpty()
                                        val inventoryId = backStackEntry.arguments?.getString("inventoryId").orEmpty()
                                        val materialId = backStackEntry.arguments?.getString("materialId").orEmpty()
                                        AssetsByTypeScreen(
                                            assetTypeId = assetTypeId,
                                            assetTypeName = assetTypeName?.replace('+', ' ') ?: "Все активы",
                                            navController = navController,
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel,
                                            serialNumber = serialNumber,
                                            inventoryId = inventoryId,
                                            materialId = materialId
                                        )
                                    }
                                    composable("my_assets_list") {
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
                                            mainViewModel = mainViewModel,
                                            onDeviceClick = { serialNumber ->
                                                navController.navigate("mobile_device_detail/$serialNumber")
                                            },
                                            onNavigateBack = {
                                                if (navController.previousBackStackEntry != null) {
                                                    navController.popBackStack()
                                                }
                                            },
                                        )
                                    }
                                    composable(
                                        route = "mobile_device_detail/{serialNumber}",
                                        arguments = listOf(navArgument("serialNumber") {
                                            type = NavType.StringType
                                        })
                                    ) { backStackEntry ->
                                        val serialNumber = backStackEntry.arguments?.getString("serialNumber")
                                            ?: return@composable
                                        MobileDeviceDetailScreen(
                                            mobileViewModel = mobileViewModel,
                                            mainViewModel = mainViewModel,
                                            serialNumber = serialNumber,
                                            onNavigateBack = {
                                                if (navController.previousBackStackEntry != null) {
                                                    navController.popBackStack()
                                                }
                                            },
                                        )
                                    }
                                    composable("asset_details/{assetId}") { backStackEntry ->
                                        val assetId = backStackEntry.arguments?.getString("assetId")?.toIntOrNull()
                                            ?: return@composable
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
                                        val assetIdStr = backStackEntry.arguments?.getString("assetId")
                                        val assetId = assetIdStr?.toIntOrNull()
                                        val materialId = backStackEntry.arguments?.getString("materialId")
                                        if (assetId == null && materialId == null) {
                                            if (navController.previousBackStackEntry != null) {
                                                navController.popBackStack()
                                            }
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
                                        MyPcsScreen(
                                            navController = navController,
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("my_pc_details/{pcId}") { backStackEntry ->
                                        val pcId = backStackEntry.arguments?.getString("pcId")?.toIntOrNull() ?: 0
                                        MyPcDetailsScreen(
                                            pcId = pcId,
                                            navController = navController,
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("inventorization_sessions") {
                                        InventorizationSessionsScreen(
                                            navController = navController,
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable(
                                        route = "inventorization_items/{sessionId}/{isCompleted}",
                                        arguments = listOf(
                                            navArgument("sessionId") { type = NavType.IntType },
                                            navArgument("isCompleted") { type = NavType.BoolType }
                                        )
                                    ) { backStackEntry ->
                                        val sessionId = backStackEntry.arguments?.getInt("sessionId") ?: 0
                                        val isCompleted = backStackEntry.arguments?.getBoolean("isCompleted") ?: false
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
                                                type = NavType.StringType
                                                nullable = true
                                                defaultValue = null
                                            }
                                        )
                                    ) { backStackEntry ->
                                        val sessionId = backStackEntry.arguments?.getInt("sessionId") ?: 0
                                        val isCompleted = backStackEntry.arguments?.getBoolean("isCompleted") ?: false
                                        val highlightIdStr = backStackEntry.arguments?.getString("highlightId")
                                        val highlightId = highlightIdStr?.toIntOrNull()
                                        InventorizationItemsScreen(
                                            sessionId = sessionId,
                                            isCompleted = isCompleted,
                                            highlightInventorizationId = highlightId,
                                            navController = navController,
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("assets_map_web") {
                                        AssetMapWebViewScreen(navController = navController)
                                    }
                                    composable("asset_notifications") {
                                        val highlightId by mainViewModel.pendingHighlightNotificationId.collectAsState()
                                        NotificationsScreen(
                                            navController = navController,
                                            highlightNotificationId = highlightId,
                                            onHighlightHandled = { mainViewModel.setPendingHighlightId(null) },
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                    composable("asset_notifications/asset/{assetId}") { backStackEntry ->
                                        val assetId = backStackEntry.arguments?.getString("assetId")?.toIntOrNull()
                                        val highlightId by mainViewModel.pendingHighlightNotificationId.collectAsState()
                                        NotificationsScreen(
                                            navController = navController,
                                            highlightNotificationId = highlightId,
                                            onHighlightHandled = { mainViewModel.setPendingHighlightId(null) },
                                            assetId = assetId,
                                            assetViewModel = assetViewModel,
                                            mainViewModel = mainViewModel
                                        )
                                    }
                                }
                            }
                        }

                        // UpdateDialog поверх всего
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getIntExtra("highlight_notification_id", -1).takeIf { it != -1 }?.let { id ->
            val vm: MainViewModel by viewModels()
            vm.setPendingHighlightId(id)
        }
        handleIncomingIntent(intent)
    }

    fun handleIncomingIntent(intent: Intent?) {
        val highlightId = intent?.getIntExtra(NotificationHelper.EXTRA_HIGHLIGHT_NOTIFICATION_ID, -1)
        val navigateTo = intent?.getStringExtra(NotificationHelper.EXTRA_NAVIGATE_TO)

        if (highlightId != null && highlightId != -1 && navigateTo != null) {
            val viewModel: MainViewModel by viewModels()
            viewModel.setPendingHighlightId(highlightId)
            intent.removeExtra(NotificationHelper.EXTRA_HIGHLIGHT_NOTIFICATION_ID)
            intent.removeExtra(NotificationHelper.EXTRA_NAVIGATE_TO)
        }
    }
}