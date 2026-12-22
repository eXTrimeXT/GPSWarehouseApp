package com.gps.warehouse.ui.home

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.gps_dto.AssetsInfoDto
import com.gps.warehouse.data.remote.gps_dto.BmListDto
import com.gps.warehouse.data.remote.gps_dto.PermissionDepartmentDto
import com.gps.warehouse.data.remote.gps_dto.PermissionDto
import com.gps.warehouse.data.remote.gps_dto.UserProfileResponse
import com.gps.warehouse.data.remote.gps_dto.WarehousePermissionDto
import com.gps.warehouse.ui.viewmodels.AssetViewModel
import com.gps.warehouse.ui.viewmodels.MainViewModel
import com.gps.warehouse.utils.AppPreferences
import com.gps.warehouse.utils.Constants.TAB_VISIBLE

// Перечисление вкладок нижней навигации
enum class HomeTab(val title: String, val icon: ImageVector) {
    ORDERS("Заказы", Icons.AutoMirrored.Filled.ListAlt),
    WAREHOUSE("Склад", Icons.Default.Warehouse),
    ASSETS("Активы", Icons.Default.AutoAwesomeMotion),
    SETTINGS("Настройки", Icons.Default.Settings),
}

@Composable
fun HomeScreen(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    assetViewModel: AssetViewModel
) {
    val tabs = HomeTab.entries.toTypedArray()
    val userProfile by mainViewModel.userProfile.collectAsState()
    val gpsPermissions by mainViewModel.gpsPermissions.collectAsState()
    val isUserAssetsAdmin by mainViewModel.userIsAssetsAdmin.collectAsState()
    val bmList by mainViewModel.bmList.collectAsState()
    val uncheckedCount by assetViewModel.notificationUncheckedCount.collectAsState()

    val context = LocalContext.current
    var selectedTabIndex by rememberSaveable {
        mutableIntStateOf(AppPreferences.getDefaultTab(context))
    }

    // Статус сети
    val isOnline by mainViewModel.isOnline.collectAsState()

    LaunchedEffect(Unit, isOnline) {
        mainViewModel.loadUserProfile()
        assetViewModel.getEmployeeMe()
        assetViewModel.loadNotifications()
    }

    // Флаг прав, есть ли хотя бы 1 элемент доступа
    val isPermissions = gpsPermissions.any { it.read } || isUserAssetsAdmin
    // val isPermissions = gpsPermissions.any { it.read }
    Log.d("isPermissions", isPermissions.toString())

    Scaffold(
        modifier = Modifier,
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    if (isTabFilter(bmList, tab)) {
                        NavigationBarItem(
                            icon = { Icon(tab.icon, contentDescription = tab.title) },
                            label = { Text(tab.title) },
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index }
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize()) {
            HomeScreenContent(
                modifier = Modifier
                    .weight(1f) // Занимает всё оставшееся место под баннером
                    .padding(paddingValues),
                selectedTabIndex = selectedTabIndex,
                onNavigate = { route -> navController.navigate(route) },
                userProfile = userProfile,
                permissions = gpsPermissions,
                isUserAssetsAdmin = isUserAssetsAdmin,
                bmList = bmList,
                notificationCount = uncheckedCount
            )
        }
    }
}

@Composable
fun isTabFilter(bmList: List<BmListDto>, tab: HomeTab): Boolean {
    return (
        (tab.title == HomeTab.SETTINGS.title) || // Всегда показываем настройки
        ((tab.title == HomeTab.ASSETS.title && bmList.any { it.name == "Assets" }) && TAB_VISIBLE) ||
        (tab.title == HomeTab.ORDERS.title && bmList.any { it.name == "AfterSales" }) ||
        (tab.title == HomeTab.WAREHOUSE.title && bmList.any { it.name == "Warehouse management" })
    )
    // Чтобы отображать все NavigationBar возвращаем true
    // return true
}

@Composable
fun HomeScreenContent(
    modifier: Modifier = Modifier,
    selectedTabIndex: Int,
    onNavigate: (String) -> Unit,
    userProfile: UserProfileResponse?,
    permissions: List<PermissionDto>,
    isUserAssetsAdmin: Boolean,
    bmList: List<BmListDto>,
    notificationCount: Int?
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        when (selectedTabIndex) {
            // Вкладка "Заказы"
            0 -> {
                MenuButton(
                    title = "Создание заказа",
                    subtitle = "Создание нового заказа на перемещение",
                    icon = Icons.Default.AddShoppingCart,
                    onClick = { onNavigate("packaging") },
                    bmList = bmList,
                    nameRule = "ps_makeorder"
                )

                MenuButton(
                    title = "Список заказов",
                    subtitle = "Активные заказы и приемка",
                    icon = Icons.AutoMirrored.Filled.ListAlt,
                    onClick = { onNavigate("orders") },
                    bmList = bmList,
                    nameRule = "qrcode_pda"
                )

                MenuButton(
                    title = "Архив заказов",
                    subtitle = "История выполненных операций",
                    icon = Icons.Default.Archive,
                    onClick = { onNavigate("archive") },
                    bmList = bmList,
                    nameRule = "qrcode_msk"
                )

                MenuButton(
                    title = "Упаковка на склад",
                    subtitle = "Оприходование и маркировка",
                    icon = Icons.Default.Inventory,
                    onClick = { onNavigate("pack_to_warehouse") },
                    bmList = bmList,
                    nameRule = "ps_pack_materials"
                )

                MenuButton(
                    title = "Склад деталей",
                    subtitle = "Остатки и наличие",
                    icon = Icons.Default.Warehouse,
                    onClick = { onNavigate("warehouse") },
                    bmList = bmList,
                    nameRule = "qrcode_ps"
                )
            }
            // Вкладка "Склад"
            1 -> {
                MenuButton(
                    title = "Склады",
                    subtitle = "Перемещение материалов",
                    icon = Icons.Default.Warehouse,
                    onClick = { onNavigate("wms") },
                    bmList = bmList,
                    nameRule = "wh_read_remains"
                )

                MenuButton(
                    title = "Инвентаризация",
                    subtitle = "Проведение инвентаризации склада",
                    icon = Icons.Default.RequestPage,
                    onClick = { onNavigate("inventory") },
                    bmList = bmList,
                    nameRule = "wh_inv_read"
                )

                MenuButton(
                    title = "Приемка",
                    subtitle = "Приемка материалов по заказу",
                    icon = Icons.Default.AssignmentReturned,
                    onClick = { onNavigate("wms_receive") },
                    bmList = bmList,
                    nameRule = "wh_accept_store"
                )

                MenuButton(
                    title = "Списание",
                    subtitle = "Списание материалов со склада",
                    icon = Icons.Default.DeleteForever,
                    onClick = { onNavigate("wms_write_off") },
                    bmList = bmList,
                    nameRule = "wms_write_off"
                )
            }
            // Вкладка "Активы"
            2 -> {
                val isPermissions = permissions.any { it.read }
                val role = userProfile?.assets?.role ?: "VIEWER" // VIEWER | ADMIN | INVENTORY_COMMISSION | ASSET_RESPONSIBLE | ASSETS_MANAGER

                Log.d("asset_types", isPermissions.toString())
                if (isPermissions || isUserAssetsAdmin)
                    MenuButton(
                        title = "Типы активов",
                        subtitle = "Доступные типы активов",
                        icon = Icons.Default.Category,
                        onClick = { onNavigate("asset_types") },
                        isVisible = TAB_VISIBLE
                    )

                val isReadAndroid = permissions.any { it.nameGroup == "android_data" && it.read }
                if (isReadAndroid || isUserAssetsAdmin)
                    MenuButton(
                        title = "Android устройства",
                        subtitle = "Мобильные устройства Android\nHoneywell, Zebra",
                        icon = Icons.Default.PhoneAndroid,
                        onClick = { onNavigate("mobile_devices") },
                        isVisible = TAB_VISIBLE
                    )

                MenuButton(
                    title = "Мои активы",
                    subtitle = "Список вашего оборудования",
                    icon = Icons.Default.AutoAwesomeMosaic,
                    onClick = { onNavigate("my_assets_list") },
                    isVisible = TAB_VISIBLE
                )

                val isReadComputers = permissions.any { it.nameGroup == "computer" && it.read }
                if (isReadComputers || isUserAssetsAdmin)
                    MenuButton(
                        title = "Мои ПК",
                        subtitle = "Компьютеры и их конфигурация",
                        icon = Icons.Default.Computer,
                        onClick = { onNavigate("my_pcs") },
                        isVisible = TAB_VISIBLE
                    )

                if (role != "VIEWER")
                MenuButton(
                    title = "Инвентаризация",
                    subtitle = "Сессии инвентаризаций",
                    icon = Icons.Default.RequestPage,
                    onClick = { onNavigate("inventorization_sessions") },
                    isVisible = TAB_VISIBLE
                )

//                MenuButton(
//                    title = "Карта активов",
//                    subtitle = "Карта цехов и активов",
//                    icon = Icons.Default.Map,
//                    onClick = { onNavigate("assets_map_web") },
//                    isVisible = TAB_VISIBLE
//                )

                MenuButton(
                    title = "Уведомления",
                    subtitle = "Ваши входящие и исходящие уведомления",
                    icon = Icons.Default.CircleNotifications,
                    onClick = { onNavigate("asset_notifications") },
                    isVisible = TAB_VISIBLE,
                    badgeCount = notificationCount

                )
            }
            // Вкладка "Настройки"
            3 -> {
                MenuButton(
                    title = "Профиль",
                    subtitle = "Информация о пользователе",
                    icon = Icons.Default.Person,
                    onClick = { onNavigate("profile") },
                    isVisible = true
                )
                MenuButton(
                    title = "Настройки",
                    subtitle = "Обновления и параметры",
                    icon = Icons.Default.Settings,
                    onClick = { onNavigate("settings") },
                    isVisible = true
                )
            }
        }
    }
}

// Оригинальный компонент кнопки
@Composable
fun MenuButton(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onClick: () -> Unit,
    isDangerous: Boolean = false,
    containerColor: Color? = null,
    bmList: List<BmListDto> = emptyList(),
    nameRule: String = "",
    isVisible: Boolean = TAB_VISIBLE,
    badgeCount: Int? = null
) {
    if (bmList.any { it.nameRule == nameRule || it.name1 == nameRule } || isVisible) {
        Spacer(modifier = Modifier.height(6.dp))
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isDangerous) MaterialTheme.colorScheme.errorContainer
                else containerColor ?: MaterialTheme.colorScheme.surfaceVariant
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Обертка Box для иконки и бейджа
                Box {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = if (isDangerous) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.primary
                    )

                    // Отображаем бейдж только если count > 0
                    if (badgeCount != null && badgeCount > 0) {
                        Badge(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-4).dp),
                            containerColor = MaterialTheme.colorScheme.error
                        ) {
                            Text(
                                text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onError
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDangerous) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDangerous) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = if (isDangerous) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Preview(showBackground = true, showSystemUi = true, device = "spec:width=380dp,height=870dp")
@Composable
private fun HomeScreenPreview() {
    var selectedTabIndex by remember { mutableIntStateOf(0) } // 0 = Заказы (по умолчанию)
    val tabs = HomeTab.entries.toTypedArray()
    val permissions = listOf(
        PermissionDto(nameGroup = "computer", read = false, write = false),
        PermissionDto(nameGroup = "mes_equipment", read = false, write = true),
        PermissionDto(nameGroup = "power_adapter", read = false, write = true),
        PermissionDto(nameGroup = "android_data", read = true, write = true),
    )
    val bmList: List<BmListDto> = emptyList()

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    if (
                        // Всегда показываем настройки
                        (tab.title == HomeTab.SETTINGS.title) ||

                        // Если вкладка Активы и есть права, то показываем
                        (tab.title == HomeTab.ASSETS.title && bmList.any { it.name == "Assets" }) ||

                        // Если вкладка Заказы и есть доступ, то показываем
                        (tab.title == HomeTab.ORDERS.title && bmList.any { it.name == "AfterSales" }) ||

                        // Если вкладка Склад и есть доступ, то показываем
                        (tab.title == HomeTab.WAREHOUSE.title && bmList.any { it.name == "Warehouse management" })
                    ) {
                        NavigationBarItem(
                            icon = { Icon(tab.icon, contentDescription = tab.title) },
                            label = { Text(tab.title) },
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index }
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        HomeScreenContent(
            modifier = Modifier.padding(paddingValues),
            selectedTabIndex = selectedTabIndex,
            onNavigate = { },
            userProfile = UserProfileResponse(
                id = "91",
                login = "ivanov_aa",
                section = "Складская логистика",
                department = "SDG",
                lastTime = "14:33:23 27.04.2026",
                lastIp = "192.168.1.105",
                warehousePermissions = listOf(
                    WarehousePermissionDto(id = "1", name = "3051", isLeader = "1", isVirtual = "0"),
                    WarehousePermissionDto(id = "2", name = "4007", isLeader = "0", isVirtual = "0"),
                    WarehousePermissionDto(id = "3", name = "Архив", isLeader = "0", isVirtual = "1")
                ),
                assetsIsAdmin = false,
                permissions = listOf(
                    PermissionDto(nameGroup = "android_data", read = true, write = false)
                ),
                bmList = null,
                permissionDepartments = listOf(
                    PermissionDepartmentDto(
                        department = "RDC",
                        departmentCode = "RU1050099",
                        nameGroup = "Активы RDC"
                    )
                ),
                gpsPermission = emptyList(),
                assets = AssetsInfoDto(
                    role = "ADMIN",
                    permissions = listOf(),
                    types = listOf(
                        PermissionDto(
                            nameGroup = "RDC",
                            read = true,
                            write = true
                        )
                    ),
                    assetsIsAdmin = true
                )
            ),
            permissions = permissions,
            isUserAssetsAdmin = false,
            bmList = listOf(),
            notificationCount = 1
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, device = "spec:width=380dp,height=870dp")
@Composable
private fun HomeScreenPreview2() {
    var selectedTabIndex by remember { mutableIntStateOf(2) } // 0 = Заказы (по умолчанию)
    val tabs = HomeTab.entries.toTypedArray()
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title) },
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index }
                    )
                }
            }
        }
    ) { paddingValues ->
        HomeScreenContent(
            modifier = Modifier.padding(paddingValues),
            selectedTabIndex = selectedTabIndex,
            onNavigate = { },
            userProfile = UserProfileResponse(
                id = "91",
                login = "ivanov_aa",
                section = "Складская логистика",
                department = "SDG",
                lastTime = "14:33:23 27.04.2026",
                lastIp = "192.168.1.105",
                warehousePermissions = listOf(
                    WarehousePermissionDto(id = "1", name = "3051", isLeader = "1", isVirtual = "0"),
                    WarehousePermissionDto(id = "2", name = "4007", isLeader = "0", isVirtual = "0"),
                    WarehousePermissionDto(id = "3", name = "Архив", isLeader = "0", isVirtual = "1")
                ),
                assetsIsAdmin = false,
                permissions = listOf(
                    PermissionDto(nameGroup = "android_data", read = true, write = false)
                ),
                bmList = null,
                permissionDepartments = listOf(
                    PermissionDepartmentDto(
                        department = "RDC",
                        departmentCode = "RU1050099",
                        nameGroup = "Активы RDC"
                    )
                ),
                gpsPermission = emptyList(),
                assets = AssetsInfoDto(
                    role = "ADMIN",
                    permissions = listOf(),
                    types = listOf(
                        PermissionDto(
                            nameGroup = "RDC",
                            read = true,
                            write = true
                        )
                    ),
                    assetsIsAdmin = true
                )
            ),
            permissions = emptyList(),
            isUserAssetsAdmin = true,
            bmList = emptyList(),
            notificationCount = 1
        )
    }
}