//package com.gps.warehouse.ui.gps_screens.profile
//
//import android.annotation.SuppressLint
//import androidx.compose.animation.AnimatedVisibility
//import androidx.compose.animation.animateContentSize
//import androidx.compose.foundation.layout.*
//import androidx.compose.foundation.rememberScrollState
//import androidx.compose.foundation.verticalScroll
//import androidx.compose.material.icons.Icons
//import androidx.compose.material.icons.automirrored.filled.ExitToApp
//import androidx.compose.material.icons.filled.*
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.graphics.vector.ImageVector
//import androidx.compose.ui.text.font.FontWeight
//import androidx.compose.ui.tooling.preview.Preview
//import androidx.compose.ui.unit.dp
//import androidx.navigation.NavHostController
//import com.gps.warehouse.data.remote.gps_dto.PermissionDepartmentDto
//import com.gps.warehouse.data.remote.gps_dto.PermissionDto
//import com.gps.warehouse.data.remote.gps_dto.UserProfileResponse
//import com.gps.warehouse.data.remote.gps_dto.WarehousePermissionDto
//import com.gps.warehouse.ui.components.ErrorStateView
//import com.gps.warehouse.ui.MainViewModel
//import com.gps.warehouse.ui.components.MyCustomActionBar
//import com.gps.warehouse.ui.components.SplashLoadingScreen
//import kotlinx.coroutines.launch
//
//@Composable
//fun ProfileScreen(
//    navController: NavHostController,
//    viewModel: MainViewModel
//) {
//    val uiState by viewModel.uiState.collectAsState()
//
//    // Состояние для диалога подтверждения выхода
//    var showLogoutDialog by remember { mutableStateOf(false) }
//
//    // Для использования корутин
//    val scope = rememberCoroutineScope()
//
//    LaunchedEffect(Unit) {
//        viewModel.loadUserProfile()
//    }
//
//    fun onClickLogout(){
//        scope.launch {
//            viewModel.logout()
//        }
//    }
//
//    // Диалог подтверждения выхода
//    if (showLogoutDialog) {
//        AlertDialog(
//            onDismissRequest = { showLogoutDialog = false },
//            icon = {
//                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error)
//            },
//            title = { Text("Выход из системы") },
//            text = {
//                Text("Вы уверены, что хотите выйти? Вам потребуется снова ввести логин и пароль.")
//            },
//            confirmButton = {
//                Button(
//                    onClick = {
////                        viewModel.logout()
//                        onClickLogout()
//                        showLogoutDialog = false
//                        // Навигация на экран входа с очисткой стека
//                        navController.navigate("login") {
//                            popUpTo("home") { inclusive = true }
//                        }
//                    },
//                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
//                ) {
//                    Text("Выйти")
//                }
//            },
//            dismissButton = {
//                TextButton(onClick = { showLogoutDialog = false }) {
//                    Text("Отмена")
//                }
//            }
//        )
//    }
//
//    ProfileContent(
//        uiState = uiState,
//        onLogoutClick = {
//            // Вместо немедленного выхода, показываем диалог
//            showLogoutDialog = true
//        },
//        onBackClick = {
//            navController.popBackStack()
//        },
//        onRetryClick = {
//            viewModel.loadUserProfile()
//        }
//    )
//}
//
//@SuppressLint("SuspiciousIndentation")
//@Composable
//fun ProfileContent(
//    uiState: MainViewModel.UiState,
//    onLogoutClick: () -> Unit,
//    onBackClick: () -> Unit,
//    onRetryClick: () -> Unit
//) {
//    Column(modifier = Modifier.fillMaxSize()) {
//        // Заголовок с кнопкой назад через кастомный ActionBar
//        MyCustomActionBar(onBackClick = onBackClick, text = "Профиль")
//
//        when (uiState) {
//            is MainViewModel.UiState.Loading -> {
//                SplashLoadingScreen()
//            }
//            is MainViewModel.UiState.ProfileLoaded -> {
//                val profile = uiState.profile
//
//                // Основной контент с прокруткой
//                Column(
//                    modifier = Modifier
//                        .weight(1f)
//                        .padding(16.dp)
//                        .verticalScroll(rememberScrollState()),
//                    horizontalAlignment = Alignment.CenterHorizontally
//                ) {
//                    Spacer(modifier = Modifier.height(24.dp))
//
//                    // Основная информация в карточке
//                    Card(
//                        modifier = Modifier.fillMaxWidth(),
//                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
//                    ) {
//                        Column(modifier = Modifier.padding(16.dp)) {
//                            // Логин
//                            ProfileItem(
//                                icon = Icons.Default.Person,
//                                label = "Логин",
//                                value = profile.login
//                            )
//                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
//
//                            // Отдел
//                            ProfileItem(
//                                icon = Icons.Default.Business,
//                                label = "Отдел",
//                                value = profile.section ?: "Не указан"
//                            )
//                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
//
//                            // Последний вход
//                            ProfileItem(
//                                icon = Icons.Default.AccessTime,
//                                label = "Последний вход",
//                                value = profile.lastTime ?: "Неизвестно"
//                            )
//                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
//
//                            // IP адрес
//                            ProfileItem(
//                                icon = Icons.Default.Computer,
//                                label = "IP адрес",
//                                value = profile.lastIp ?: "Неизвестно"
//                            )
//                        }
//                    }
//
//                    Spacer(modifier = Modifier.height(16.dp))
//
//                    // Права на склады
//                    if (!profile.warehousePermissions.isNullOrEmpty()) {
//                        CollapsibleWarehouseCard(permissions = profile.warehousePermissions)
//                        Spacer(modifier = Modifier.height(16.dp))
//                    } else {
//                        Card(
//                            modifier = Modifier.fillMaxWidth(),
//                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
//                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
//                        ) {
//                            Column(modifier = Modifier.padding(16.dp)) {
//                                Text(
//                                    "Нет доступных складов",
//                                    style = MaterialTheme.typography.bodyMedium,
//                                    color = MaterialTheme.colorScheme.onSurfaceVariant
//                                )
//                            }
//                        }
//                        Spacer(modifier = Modifier.height(16.dp))
//                    }
//
//                    // Права на типы активов
//                    if (!profile.permissions.isNullOrEmpty())
//                    CollapsiblePermissionCard(
//                        assetsAdmin = profile.assetsIsAdmin,
//                        permissions = profile.permissions
//                    )
//
////                    Spacer(modifier = Modifier.weight(1f))
//                    Spacer(modifier = Modifier.height(16.dp))
//
//                    // Кнопка выхода
//                    Button(
//                        onClick = onLogoutClick,
//                        modifier = Modifier.fillMaxWidth(),
//                        colors = ButtonDefaults.buttonColors(
//                            containerColor = MaterialTheme.colorScheme.errorContainer,
//                            contentColor = MaterialTheme.colorScheme.onErrorContainer
//                        ),
//                        shape = MaterialTheme.shapes.medium
//                    ) {
//                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(20.dp))
//                        Spacer(modifier = Modifier.width(8.dp))
//                        Text("Выйти из системы", fontWeight = FontWeight.SemiBold)
//                    }
//                }
//            }
//            is MainViewModel.UiState.Error -> {
//                ErrorStateView(
//                    message = uiState.message,
//                    onRetry = onRetryClick,
//                    modifier = Modifier.weight(1f)
//                )
//            }
//            else -> { SplashLoadingScreen() }
//        }
//    }
//}
//
//@Composable
//fun AssetsAdminCard() {
//    Card(
//        modifier = Modifier.fillMaxWidth(),
//        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
//        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
//    ) {
//        Row(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(16.dp),
//            verticalAlignment = Alignment.CenterVertically,
//            horizontalArrangement = Arrangement.SpaceBetween
//        ) {
//            Row(verticalAlignment = Alignment.CenterVertically) {
//                Icon(
//                    imageVector = Icons.Default.AdminPanelSettings,
//                    contentDescription = null,
//                    tint = MaterialTheme.colorScheme.primary,
//                    modifier = Modifier.size(24.dp)
//                )
//                Spacer(modifier = Modifier.width(12.dp))
//                Column {
//                    Text(
//                        text = "Администратор активов",
//                        style = MaterialTheme.typography.titleMedium,
//                        fontWeight = FontWeight.SemiBold,
//                        color = MaterialTheme.colorScheme.onSurface
//                    )
//                    Text(
//                        text = "Полный доступ к активам",
//                        style = MaterialTheme.typography.bodySmall,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant
//                    )
//                }
//            }
//        }
//    }
//}
//
//@Composable
//fun ProfileItem(
//    icon: ImageVector,
//    label: String,
//    value: String? = null
//) {
//    Row(
//        verticalAlignment = Alignment.CenterVertically,
//        modifier = Modifier.fillMaxWidth()
//    ) {
//        Icon(
//            imageVector = icon,
//            contentDescription = null,
//            tint = MaterialTheme.colorScheme.primary,
//            modifier = Modifier.size(24.dp)
//        )
//        Spacer(modifier = Modifier.width(16.dp))
//        Column {
//            Text(
//                text = label,
//                style = MaterialTheme.typography.labelSmall,
//                color = MaterialTheme.colorScheme.onSurfaceVariant
//            )
//            Text(
//                text = value ?: "",
//                style = MaterialTheme.typography.bodyLarge,
//                fontWeight = FontWeight.Medium
//            )
//        }
//    }
//}
//
//@Composable
//fun CollapsibleWarehouseCard(permissions: List<WarehousePermissionDto>) {
//    // Состояние: развернута ли карточка
//    var isExpanded by remember { mutableStateOf(false) }
//
//    Card(
//        modifier = Modifier.fillMaxWidth(),
//        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
//        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
//        onClick = {
//            // Переключаем состояние при клике на всю карточку
//            isExpanded = !isExpanded
//        }
//    ) {
//        Column(modifier = Modifier
//            .padding(16.dp)
//            .animateContentSize()) {
//            // Заголовок карточки (всегда виден)
//            Row(
//                modifier = Modifier.fillMaxWidth(),
//                horizontalArrangement = Arrangement.SpaceBetween,
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Row(verticalAlignment = Alignment.CenterVertically) {
//                    Icon(
//                        Icons.Default.Warehouse,
//                        contentDescription = null,
//                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
//                        modifier = Modifier.size(24.dp)
//                    )
//                    Spacer(modifier = Modifier.width(8.dp))
//                    Text(
//                        "Доступные склады (${permissions.size})",
//                        style = MaterialTheme.typography.titleMedium,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant
//                    )
//                }
//
//                // Иконка стрелочки, которая поворачивается
//                Icon(
//                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
//                    contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
//                    tint = MaterialTheme.colorScheme.onSurfaceVariant
//                )
//            }
//
//            // Контент, который показывается только при развернутом состоянии
//            if (isExpanded) {
//                Spacer(modifier = Modifier.height(12.dp))
//                HorizontalDivider()
//                Spacer(modifier = Modifier.height(8.dp))
//
//                // Анимация появления (опционально)
//                AnimatedVisibility(visible = isExpanded) {
//                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
//                        permissions.forEach { permission ->
//                            Row(verticalAlignment = Alignment.CenterVertically) {
//                                Icon(
//                                    Icons.Default.HouseSiding,
//                                    contentDescription = null,
//                                    tint = MaterialTheme.colorScheme.primary,
//                                    modifier = Modifier.size(16.dp)
//                                )
//                                Spacer(modifier = Modifier.width(8.dp))
//                                Column {
//                                    Text(
//                                        text = "Склад: ${permission.name}",
//                                        style = MaterialTheme.typography.bodyMedium,
//                                        fontWeight = FontWeight.Medium
//                                    )
//                                    if (permission.isLeader == "1") {
//                                        Text(
//                                            text = "Полные права",
//                                            style = MaterialTheme.typography.bodySmall,
//                                            color = MaterialTheme.colorScheme.primary
//                                        )
//                                    }
//                                    if (permission.isVirtual == "1") {
//                                        Text(
//                                            text = "Виртуальный склад",
//                                            style = MaterialTheme.typography.bodySmall,
//                                            color = MaterialTheme.colorScheme.primary
//                                        )
//                                    }
//                                }
//                            }
//                        }
//                    }
//                }
//            }
//        }
//    }
//}
//
//@Composable
//fun CollapsiblePermissionCard(assetsAdmin: Boolean?, permissions: List<PermissionDto>?) {
//    var isExpanded by remember { mutableStateOf(false) }
//
//    Card(
//        modifier = Modifier.fillMaxWidth(),
//        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
//        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
//        onClick = { isExpanded = !isExpanded }
//    ) {
//        Column(
//            modifier = Modifier
//                .padding(16.dp)
//                .animateContentSize()
//        ) {
//            // Заголовок карточки (всегда виден)
//            Row(
//                modifier = Modifier.fillMaxWidth(),
//                horizontalArrangement = Arrangement.SpaceBetween,
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Row(verticalAlignment = Alignment.CenterVertically) {
//                    Icon(
//                        Icons.Default.Security,
//                        contentDescription = null,
//                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
//                        modifier = Modifier.size(24.dp)
//                    )
//                    Spacer(modifier = Modifier.width(8.dp))
//                    Text(
//                        "Права доступа",
//                        style = MaterialTheme.typography.titleMedium,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant
//                    )
//                }
//
//                Icon(
//                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
//                    contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
//                    tint = MaterialTheme.colorScheme.onSurfaceVariant
//                )
//            }
//
//            // Контент, который показывается только при развернутом состоянии
//            if (isExpanded) {
//                // Статус администратора активов
//                if (assetsAdmin == true) {
//                    Spacer(modifier = Modifier.height(12.dp))
//                    AssetsAdminCard()
//                    Spacer(modifier = Modifier.height(12.dp))
//                } else {
//                    Spacer(modifier = Modifier.height(8.dp))
//
//                    AnimatedVisibility(visible = isExpanded) {
//                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
//                            permissions?.forEach { (groupName, readPermission, writePermission) ->
//                                PermissionGroupCard(groupName, readPermission, writePermission)
//                            }
//                        }
//                    }
//                }
//            }
//        }
//    }
//}
//
//@Composable
//fun PermissionGroupCard(groupName: String, readPermission: Boolean, writePermission: Boolean) {
//    val displayName = getPermissionDisplayName(groupName)
//    val icon = getPermissionIcon(groupName)
//
//    Card(
//        modifier = Modifier.fillMaxWidth(),
//        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
//        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
//    ) {
//        Column(modifier = Modifier.padding(12.dp)) {
//            // Заголовок группы с иконкой
//            Row(verticalAlignment = Alignment.CenterVertically) {
//                Icon(
//                    imageVector = icon,
//                    contentDescription = null,
//                    tint = MaterialTheme.colorScheme.primary,
//                    modifier = Modifier.size(20.dp)
//                )
//                Spacer(modifier = Modifier.width(8.dp))
//                Text(
//                    text = displayName,
//                    style = MaterialTheme.typography.titleSmall,
//                    fontWeight = FontWeight.SemiBold,
//                    color = MaterialTheme.colorScheme.onSurface
//                )
//            }
//
//            Spacer(modifier = Modifier.height(8.dp))
//
//            // Бейджи прав доступа
//            Row(
//                modifier = Modifier.fillMaxWidth(),
//                horizontalArrangement = Arrangement.SpaceEvenly
//            ) {
//                PermissionBadge("Чтение", readPermission)
//                PermissionBadge("Запись", writePermission)
//            }
//        }
//    }
//}
//
//@Composable
//fun PermissionBadge(label: String, granted: Boolean) {
//    Row(verticalAlignment = Alignment.CenterVertically) {
//        Icon(
//            imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Cancel,
//            contentDescription = null,
//            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
//            modifier = Modifier.size(20.dp)
//        )
//        Spacer(modifier = Modifier.width(4.dp))
//        Text(
//            text = label,
//            style = MaterialTheme.typography.bodySmall,
//            fontWeight = FontWeight.Medium,
//            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
//        )
//        Spacer(modifier = Modifier.height(8.dp))
//    }
//}
//
//fun getPermissionDisplayName(key: String): String {
//    return when (key.lowercase()) {
//        "computer" -> "Компьютеры"
//        "mes_equipment" -> "MES оборудование"
//        "supplies" -> "Расходные материалы"
//        "power_adapter" -> "Блоки питания"
//        "data_collection_equipment" -> "Терминалы сбора данных"
//        "accessories" -> "Комплектующие"
//        "network_equipment" -> "Сетевое оборудование"
//        "printing_equipment" -> "Печатающее оборудование"
//        "server_hardware" -> "Серверное оборудование"
//        "AssetsMU" -> "Активы M&U"
//        "users" -> "Пользователи"
//        else -> key.replace("_", " ").replaceFirstChar { it.uppercase() }
//    }
//}
//
//fun getPermissionIcon(key: String): ImageVector {
//    return when (key.lowercase()) {
//        "computer" -> Icons.Default.Computer
//        "mes_equipment" -> Icons.Default.Memory
//        "supplies" -> Icons.Default.Inventory2
//        "power_adapter" -> Icons.Default.Bolt
//        "data_collection_equipment" -> Icons.Default.QrCodeScanner
//        "accessories" -> Icons.Default.Cable
//        "network_equipment" -> Icons.Default.Wifi
//        "printing_equipment" -> Icons.Default.Print
//        "server_hardware" -> Icons.Default.Dns
//        "AssetsMU" -> Icons.Default.DesignServices
//        "users" -> Icons.Default.People
//        else -> Icons.Default.Category
//    }
//}
//
//
//// --- ПРЕВЬЮ ---
//@Preview(showBackground = true, name = "Profile - Loaded")
//@Composable
//fun ProfilePreviewLoaded() {
//    val testProfile = UserProfileResponse(
//        id = "91",
//        login = "ivanov_aa",
//        section = "Складская логистика",
//        department = "SDG",
//        lastTime = "14:33:23 27.04.2026",
//        lastIp = "192.168.1.105",
//        warehousePermissions = listOf(
//            WarehousePermissionDto(id = "1", name = "3051", isLeader = "1", isVirtual = "0"),
//            WarehousePermissionDto(id = "2", name = "4007", isLeader = "0", isVirtual = "0"),
//            WarehousePermissionDto(id = "3", name = "Архив", isLeader = "0", isVirtual = "1")
//        ),
//        assetsIsAdmin = false,
//        permissions = listOf(
//            PermissionDto(nameGroup = "android_data", read = true, write = false)
//        ),
//        bmList = null,
//        permissionDepartments = listOf(
//            PermissionDepartmentDto(
//                department = "RDC",
//                departmentCode = "RU1050099",
//                nameGroup = "Активы RDC"
//            )
//        )
//    )
//    MaterialTheme {
//        Surface {
//            ProfileContent(
//                uiState = MainViewModel.UiState.ProfileLoaded(testProfile),
//                onLogoutClick = {},
//                onBackClick = {},
//                onRetryClick = {}
//            )
//        }
//    }
//}
//
//@Preview(showBackground = true, name = "Profile - Error")
//@Composable
//fun ProfilePreviewError() {
//    MaterialTheme {
//        Surface {
//            ProfileContent(
//                uiState = MainViewModel.UiState.Error("Сервер недоступен"),
//                onLogoutClick = {},
//                onBackClick = {},
//                onRetryClick = {}
//            )
//        }
//    }
//}


package com.gps.warehouse.ui.gps_screens.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.assets_dto.AssetUserFullResponse
import com.gps.warehouse.data.remote.assets_dto.PositionResponse
import com.gps.warehouse.data.remote.gps_dto.AssetsInfoDto
import com.gps.warehouse.data.remote.gps_dto.PermissionDepartmentDto
import com.gps.warehouse.data.remote.gps_dto.PermissionDto
import com.gps.warehouse.data.remote.gps_dto.UserProfileResponse
import com.gps.warehouse.data.remote.gps_dto.WarehousePermissionDto
import com.gps.warehouse.ui.AssetViewModel
import com.gps.warehouse.ui.MainViewModel
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    navController: NavHostController,
    viewModel: MainViewModel,
    assetViewModel: AssetViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val employeeMeFull by assetViewModel.employeeMe.collectAsState()

    var showLogoutDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.loadUserProfile()
        assetViewModel.getEmployeeMe() // <-- ЗАПУСКАЕМ ЗАГРУЗКУ
    }

    fun onClickLogout() {
        scope.launch {
            viewModel.logout()
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            icon = {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            },
            title = { Text("Выход из системы") },
            text = { Text("Вы уверены, что хотите выйти? Вам потребуется снова ввести логин и пароль.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClickLogout()
                        showLogoutDialog = false
                        navController.navigate("login") {
                            popUpTo("home") { inclusive = true }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Выйти") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Отмена") }
            }
        )
    }

    ProfileContent(
        uiState = uiState,
        employeeMeFull = employeeMeFull, // <-- ПЕРЕДАЕМ ДАННЫЕ
        onLogoutClick = { showLogoutDialog = true },
        onBackClick = { navController.popBackStack() },
        onRetryClick = {
            viewModel.loadUserProfile()
            assetViewModel.getEmployeeMe()
        }
    )
}

@Composable
fun ProfileContent(
    uiState: MainViewModel.UiState,
    employeeMeFull: AssetUserFullResponse?,
    onLogoutClick: () -> Unit,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MyCustomActionBar(onBackClick = onBackClick, text = "Профиль")

        when (uiState) {
            is MainViewModel.UiState.Loading -> SplashLoadingScreen()

            is MainViewModel.UiState.ProfileLoaded -> {
                val profile = uiState.profile

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // === 1. ГЛАВНАЯ КАРТОЧКА: Имя, Должность, Табельный ===
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = employeeMeFull?.fullNameRu ?: profile.login,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = employeeMeFull?.position?.name ?: "Должность не указана",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                            ProfileItem(
                                icon = Icons.Default.Badge,
                                label = "Табельный номер",
                                value = employeeMeFull?.employeeId ?: profile.login
                            )
                        }
                    }

                    // === 2. КАРТОЧКА: Контакты ===
//                    if (employeeMeFull?.phone != null || employeeMeFull?.email != null) {
//                        Card(modifier = Modifier.fillMaxWidth()) {
//                            Column(modifier = Modifier.padding(16.dp)) {
//                                Text("Контакты", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
//                                Spacer(Modifier.height(8.dp))
//                                if (employeeMeFull.phone != null) {
//                                    ProfileItem(icon = Icons.Default.Phone, label = "Телефон", value = employeeMeFull.phone)
//                                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
//                                }
//                                if (employeeMeFull.email != null) {
//                                    ProfileItem(icon = Icons.Default.Email, label = "Email", value = employeeMeFull.email)
//                                }
//                            }
//                        }
//                    }

                    // === 3. КАРТОЧКА: Организационная структура ===
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Организационная структура", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))

                            if (employeeMeFull?.society != null) {
                                OrgStructureItem(
                                    icon = Icons.Default.Business,
                                    name = employeeMeFull.society.shortName ?: employeeMeFull.society.name,
                                    isTopLevel = true
                                )
                            }
                            if (employeeMeFull?.department != null) {
                                OrgStructureItem(
                                    icon = Icons.Default.Apartment,
                                    name = employeeMeFull.department.shortName ?: employeeMeFull.department.name,
                                    indent = 1
                                )
                            }
                            if (employeeMeFull?.division != null) {
                                OrgStructureItem(
                                    icon = Icons.Default.AccountTree,
                                    name = employeeMeFull.division.shortName ?: employeeMeFull.division.name,
                                    indent = 2
                                )
                            }
                            if (employeeMeFull?.group != null) {
                                OrgStructureItem(
                                    icon = Icons.Default.Groups,
                                    name = employeeMeFull.group.shortName ?: employeeMeFull.group.name,
                                    indent = 3
                                )
                            }
                        }
                    }

                    // === 4. КАРТОЧКА: Даты ===
//                    if (employeeMeFull?.employmentDate != null || employeeMeFull?.birthDate != null) {
//                        Card(modifier = Modifier.fillMaxWidth()) {
//                            Column(modifier = Modifier.padding(16.dp)) {
//                                Text("Кадровая информация", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
//                                Spacer(Modifier.height(8.dp))
//                                if (employeeMeFull.employmentDate != null) {
//                                    ProfileItem(icon = Icons.Default.Work, label = "Дата приема", value = employeeMeFull.employmentDate)
//                                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
//                                }
//                                if (employeeMeFull.birthDate != null) {
//                                    ProfileItem(icon = Icons.Default.Cake, label = "Дата рождения", value = employeeMeFull.birthDate)
//                                }
//                            }
//                        }
//                    }

                    // === 5. СУЩЕСТВУЮЩИЕ КАРТОЧКИ: Склады и Права ===
                    if (!profile.warehousePermissions.isNullOrEmpty()) {
                        CollapsibleWarehouseCard(permissions = profile.warehousePermissions)
                    }

//                    if (!profile.assets?.role.isNullOrEmpty()) {
                        CollapsiblePermissionCard(
                            role = profile.assets?.role ?: "ERROR",
                            permissions = profile.assets?.types
                        )
//                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // === КНОПКА ВЫХОДА ===
                    Button(
                        onClick = onLogoutClick,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Выйти из системы", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            is MainViewModel.UiState.Error -> {
                ErrorStateView(
                    message = uiState.message,
                    onRetry = onRetryClick,
                    modifier = Modifier.weight(1f)
                )
            }
            else -> SplashLoadingScreen()
        }
    }
}


@Composable
fun CollapsiblePermissionCard(role: String?, permissions: List<PermissionDto>?) {
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        onClick = { isExpanded = !isExpanded }
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .animateContentSize()
        ) {
            // Заголовок карточки (всегда виден)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Права доступа",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Контент, который показывается только при развернутом состоянии
            if (isExpanded) {
                // Статус администратора активов
                Spacer(modifier = Modifier.height(12.dp))
                AssetsAdminCard(role = role)
                Spacer(modifier = Modifier.height(12.dp))
                AnimatedVisibility(visible = isExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        permissions?.forEach { (groupName, readPermission, writePermission) ->
                            PermissionGroupCard(groupName, readPermission, writePermission)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CollapsibleWarehouseCard(permissions: List<WarehousePermissionDto>) {
    // Состояние: развернута ли карточка
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        onClick = {
            // Переключаем состояние при клике на всю карточку
            isExpanded = !isExpanded
        }
    ) {
        Column(modifier = Modifier
            .padding(16.dp)
            .animateContentSize()) {
            // Заголовок карточки (всегда виден)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Warehouse,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Доступные склады (${permissions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Иконка стрелочки, которая поворачивается
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Контент, который показывается только при развернутом состоянии
            if (isExpanded) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                // Анимация появления (опционально)
                AnimatedVisibility(visible = isExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        permissions.forEach { permission ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.HouseSiding,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Склад: ${permission.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (permission.isLeader == "1") {
                                        Text(
                                            text = "Полные права",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (permission.isVirtual == "1") {
                                        Text(
                                            text = "Виртуальный склад",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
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
}

@Composable
fun AssetsAdminCard(role: String?) {
    data class RoleData(
        val title: String,
        val subtitle: String,
        val icon: ImageVector,
        val containerColor: Color,
        val onContainerColor: Color,
        val canDo: List<String>,
        val cannotDo: List<String>,
        val visibility: String
    )

    val roleData = when (role?.uppercase()) {
        "VIEWER" -> RoleData(
            title = "Наблюдатель",
            subtitle = "Просмотр активов в рамках своего подразделения",
            icon = Icons.Default.Visibility,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            onContainerColor = MaterialTheme.colorScheme.onTertiaryContainer,
            canDo = listOf(
                "Смотреть активы по своему департаменту/отделу/группе",
                "Смотреть свои активы"
            ),
            cannotDo = listOf(
                "Редактировать/создавать/удалять активы",
                "Создавать/завершать инвентаризации"
            ),
            visibility = "Свой департамент, отдел, группа"
        )
        "INVENTORY_COMMISSION" -> RoleData(
            title = "Член инвентаризационной комиссии",
            subtitle = "Полный доступ к инвентаризациям, просмотр всех активов",
            icon = Icons.Default.AssignmentInd,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            onContainerColor = MaterialTheme.colorScheme.onSecondaryContainer,
            canDo = listOf(
                "Создавать/завершать/проводить инвентаризации",
                "Смотреть активы всех департаментов"
            ),
            cannotDo = listOf("Создавать/редактировать активы"),
            visibility = "Все департаменты, отделы и группы"
        )
        "ASSET_RESPONSIBLE" -> RoleData(
            title = "Ответственный за активы",
            subtitle = "Полный доступ к активам, просмотр инвентаризаций",
            icon = Icons.Default.Engineering,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            onContainerColor = MaterialTheme.colorScheme.onPrimaryContainer,
            canDo = listOf(
                "Любые действия с активами",
                "Просмотр инвентаризаций"
            ),
            cannotDo = listOf("Создавать/проводить/завершать инвентаризации"),
            visibility = "Свой департамент, отдел, группа"
        )
        "ASSETS_MANAGER" -> RoleData(
            title = "Менеджер активов",
            subtitle = "Полный доступ к активам и инвентаризациям",
            icon = Icons.Default.AdminPanelSettings,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            onContainerColor = MaterialTheme.colorScheme.onPrimaryContainer,
            canDo = listOf(
                "Любые действия с активами",
                "Любые действия с инвентаризациями"
            ),
            cannotDo = emptyList(),
            visibility = "Свой департамент, отдел, группа"
        )
        "ASSETS_ADMIN", "ADMIN" -> RoleData(
            title = "Администратор активов",
            subtitle = "Полный доступ ко всем функциям системы",
            icon = Icons.Default.Shield,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            onContainerColor = MaterialTheme.colorScheme.onErrorContainer,
            canDo = listOf(
                "Любые действия с активами",
                "Любые действия с инвентаризациями",
                "Доступ ко всем департаментам и данным"
            ),
            cannotDo = emptyList(),
            visibility = "Все департаменты, отделы и группы (без ограничений)"
        )
        else -> RoleData(
            title = "Роль не определена",
            subtitle = "Доступ к модулю активов ограничен",
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            onContainerColor = MaterialTheme.colorScheme.onSurfaceVariant,
            canDo = emptyList(),
            cannotDo = emptyList(),
            visibility = "—"
        )
    }

    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = roleData.containerColor),
//        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        onClick = { if (role != null) isExpanded = !isExpanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .animateContentSize()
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
                        imageVector = roleData.icon,
                        contentDescription = null,
                        tint = roleData.onContainerColor,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = roleData.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = roleData.onContainerColor
                        )
                        Text(
                            text = roleData.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = roleData.onContainerColor.copy(alpha = 0.8f)
                        )
                    }
                }
                if (role != null) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = roleData.onContainerColor
                    )
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = roleData.onContainerColor.copy(alpha = 0.3f))
                Spacer(modifier = Modifier.height(12.dp))

                if (roleData.canDo.isNotEmpty()) {
                    RoleBlock(
                        title = "Разрешено",
                        icon = Icons.Default.CheckCircle,
                        iconTint = Color(0xFF2E7D32),
                        items = roleData.canDo,
                        textColor = roleData.onContainerColor
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (roleData.cannotDo.isNotEmpty()) {
                    RoleBlock(
                        title = "Запрещено",
                        icon = Icons.Default.Cancel,
                        iconTint = MaterialTheme.colorScheme.error,
                        items = roleData.cannotDo,
                        textColor = roleData.onContainerColor
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = roleData.onContainerColor.copy(alpha = 0.15f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Visibility,
                            null,
                            Modifier.size(18.dp),
                            tint = roleData.onContainerColor
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Видимость: ${roleData.visibility}",
                            style = MaterialTheme.typography.bodySmall,
                            color = roleData.onContainerColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleBlock(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    items: List<String>,
    textColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp), tint = iconTint)
            Spacer(Modifier.width(6.dp))
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
        items.forEach { item ->
            Text(
                text = "• $item",
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.9f),
                modifier = Modifier.padding(start = 22.dp)
            )
        }
    }
}

@Composable
fun PermissionGroupCard(groupName: String, readPermission: Boolean, writePermission: Boolean) {
    val displayName = getPermissionDisplayName(groupName)
    val icon = getPermissionIcon(groupName)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Заголовок группы с иконкой
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Бейджи прав доступа
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PermissionBadge("Чтение", readPermission)
                PermissionBadge("Запись", writePermission)
            }
        }
    }
}

@Composable
fun PermissionBadge(label: String, granted: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Cancel,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

fun getPermissionDisplayName(key: String): String {
    return when (key.lowercase()) {
        "computer" -> "Компьютеры"
        "mes_equipment" -> "MES оборудование"
        "supplies" -> "Расходные материалы"
        "power_adapter" -> "Блоки питания"
        "data_collection_equipment" -> "Терминалы сбора данных"
        "accessories" -> "Комплектующие"
        "network_equipment" -> "Сетевое оборудование"
        "printing_equipment" -> "Печатающее оборудование"
        "server_hardware" -> "Серверное оборудование"
        "AssetsMU" -> "Активы M&U"
        "users" -> "Пользователи"
        else -> key.replace("_", " ").replaceFirstChar { it.uppercase() }
    }
}

fun getPermissionIcon(key: String): ImageVector {
    return when (key.lowercase()) {
        "computer" -> Icons.Default.Computer
        "mes_equipment" -> Icons.Default.Memory
        "supplies" -> Icons.Default.Inventory2
        "power_adapter" -> Icons.Default.Bolt
        "data_collection_equipment" -> Icons.Default.QrCodeScanner
        "accessories" -> Icons.Default.Cable
        "network_equipment" -> Icons.Default.Wifi
        "printing_equipment" -> Icons.Default.Print
        "server_hardware" -> Icons.Default.Dns
        "AssetsMU" -> Icons.Default.DesignServices
        "users" -> Icons.Default.People
        else -> Icons.Default.Category
    }
}

// ==================== НОВЫЕ ВСПОМОГАТЕЛЬНЫЕ COMPOSABLES ====================

@Composable
fun OrgStructureItem(icon: ImageVector, name: String, indent: Int = 0, isTopLevel: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (indent * 16).dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isTopLevel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(if (isTopLevel) 24.dp else 20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isTopLevel) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isTopLevel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ProfileItem(icon: ImageVector, label: String, value: String?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value ?: "Не указано",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
    }
}


// --- ПРЕВЬЮ ---
@Preview(showBackground = true, name = "Profile - Loaded", device = "spec:width=1080px,height=2540px,dpi=440")
@Composable
fun ProfilePreviewLoaded() {
    val testProfile = UserProfileResponse(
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
                    nameGroup = "computer",
                    read = true,
                    write = true
                )
            ),
            assetsIsAdmin = true
        )
    )
    MaterialTheme {
        Surface {
            ProfileContent(
                uiState = MainViewModel.UiState.ProfileLoaded(testProfile),
                employeeMeFull =
                    AssetUserFullResponse(
                        guid = "14ba77ab-2d91-11f1-a3cb-000c290ca5c4",
                        employeeId = "0000015370",
                        birthDate = "2002-09-06",
                        employmentDate = "2026-04-01",
                        dismissalDate = null,
                        phone = "+79190809746",
                        email = "Timur.Malyshev@hmmr.ru",
                        comment = "Проверка",
                        positionGuid = "f508e032-1c57-11f1-a3ca-000c290ca5c4",
                        departmentGuid = "6334328f-f69a-11f0-a3c7-000c290ca5c4",
                        createdAt = "2026-07-08T14:17:44.545594",
                        updatedAt = "2026-09-03T02:00:11.229864",
                        fullNameRu = "Малышев Тимур Максимович",
                        fullNameEn = "Malyshev Timur Maksimovich",
                        society = null,
                        department = null,
                        division = null,
                        group = null,
                        position = PositionResponse(
                            name = "Разработчик Программного Обеспечения",
                            nameEn = null
                        ),
                        startDate = "2026-08-26",
                        endDate = null,
                        assignmentType = "responsible"
                    ),
                onLogoutClick = {},
                onBackClick = {},
                onRetryClick = {}
            )
        }
    }
}

@Preview(showBackground = true, name = "Profile - Error")
@Composable
fun ProfilePreviewError() {
    MaterialTheme {
        Surface {
            ProfileContent(
                uiState = MainViewModel.UiState.Error("Сервер недоступен"),
                employeeMeFull =
                    AssetUserFullResponse(
                        guid = "14ba77ab-2d91-11f1-a3cb-000c290ca5c4",
                        employeeId = "0000015370",
                        birthDate = "2002-09-06",
                        employmentDate = "2026-04-01",
                        dismissalDate = null,
                        phone = "+79190809746",
                        email = "Timur.Malyshev@hmmr.ru",
                        comment = "Проверка",
                        positionGuid = "f508e032-1c57-11f1-a3ca-000c290ca5c4",
                        departmentGuid = "6334328f-f69a-11f0-a3c7-000c290ca5c4",
                        createdAt = "2026-07-08T14:17:44.545594",
                        updatedAt = "2026-09-03T02:00:11.229864",
                        fullNameRu = "Малышев Тимур Максимович",
                        fullNameEn = "Malyshev Timur Maksimovich",
                        society = null,
                        department = null,
                        division = null,
                        group = null,
                        position = PositionResponse(
                            name = "Разработчик Программного Обеспечения",
                            nameEn = null
                        ),
                        startDate = "2026-08-26",
                        endDate = null,
                        assignmentType = "responsible"
                    ),
                onLogoutClick = {},
                onBackClick = {},
                onRetryClick = {}
            )
        }
    }
}

@Preview
@Composable
private fun AssetsAdminCardPreview_AllRoles() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Все роли (свёрнутые)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                AssetsAdminCard(role = "VIEWER")
                AssetsAdminCard(role = "INVENTORY_COMMISSION")
                AssetsAdminCard(role = "ASSET_RESPONSIBLE")
                AssetsAdminCard(role = "ASSETS_MANAGER")
                AssetsAdminCard(role = "ASSETS_ADMIN")
                AssetsAdminCard(role = null) // fallback
                AssetsAdminCard(role = "UNKNOWN_ROLE") // неизвестная роль
            }
        }
    }
}