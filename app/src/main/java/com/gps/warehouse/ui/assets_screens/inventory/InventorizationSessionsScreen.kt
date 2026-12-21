package com.gps.warehouse.ui.assets_screens.inventory

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.assets_dto.AssetTypeDto
import com.gps.warehouse.data.remote.assets_dto.Departments
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskParametersDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskStatusDto
import com.gps.warehouse.data.remote.assets_dto.SapAssetClassDto
import com.gps.warehouse.ui.AssetViewModel
import com.gps.warehouse.ui.AssetViewModel.ScanMatchType
import com.gps.warehouse.ui.viewmodels.MainViewModel
import com.gps.warehouse.ui.components.CameraScanButton
import com.gps.warehouse.ui.components.CameraScannerDialog
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.InventoryQrParser
import com.gps.warehouse.utils.ScannerManager
import com.gps.warehouse.utils.formatIsoToReadable
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gps.warehouse.data.remote.assets_dto.AssetTypeItemDto
import com.gps.warehouse.data.remote.assets_dto.DepartmentItemDto
import com.gps.warehouse.data.remote.assets_dto.MaterialClassItemDto
import com.gps.warehouse.ui.assets_screens.assets.getIconForType

// ==================== SCREEN: Логика + Навигация ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventorizationSessionsScreen(
    navController: NavHostController,
    assetViewModel: AssetViewModel,
    mainViewModel: MainViewModel
) {
    val TAG = "InventorizationSessionsScreen"
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val inventorizationSessions by assetViewModel.inventorizationSessions.collectAsState()
    val sessionPendingCounts by assetViewModel.sessionPendingCounts.collectAsState()
    // Получаем ОБЩЕЕ количество
    val totalPendingActionsCount by assetViewModel.totalPendingActionsCount.collectAsStateWithLifecycle()

    val assetTypes by assetViewModel.assetTypes.collectAsState()
    val assetClasses by assetViewModel.assetClasses.collectAsState()
    val assetClassesUiState by assetViewModel.assetClassesUiState.collectAsState()
    val inventorizationUiState by assetViewModel.inventorizationUiState.collectAsState()
    val departments by assetViewModel.permissionDepartments.collectAsState()
    val taskStatus by assetViewModel.creationTaskStatus.collectAsState()

    val hasNext by assetViewModel.sessionsHasNext.collectAsState()
    val isAppending by assetViewModel.isAppendingSessions.collectAsState()
    val currentPage by assetViewModel.sessionsCurrentPage.collectAsState()

    var showProgressDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var isCreating by remember { mutableStateOf(false) }

    // === СОСТОЯНИЯ ДЛЯ СКАНИРОВАНИЯ ===
    val cameraScanEnabled by mainViewModel.cameraScanEnabled.collectAsState()
    var showCameraDialog by remember { mutableStateOf(false) }
    val scannerManager = remember { ScannerManager(context) }

    // Флаг: ждём ли автопереход после сканирования
    var pendingAutoNavigation by remember { mutableStateOf(false) }
    // Храним отсканированное значение для поиска актива
    var lastScannedValue by remember { mutableStateOf<String?>(null) }

    var isSearching by remember { mutableStateOf(false) }

    // Статус сети
    val isOnline by mainViewModel.isOnline.collectAsState()

    // === ФИЛЬТРЫ ПОИСКА ===
    var searchQuery by remember { mutableStateOf("") }
    var inventoryId by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf("") }
    var materialId by remember { mutableStateOf("") }
    var isFiltersExpanded by remember { mutableStateOf(false) }

    var selectedAssetTypeIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedDepartmentCodes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedMaterialClasses by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(taskStatus) {
        if (taskStatus != null && taskStatus?.status != "completed" && taskStatus?.status != "failed") {
            showProgressDialog = true
        }
    }

    LaunchedEffect(Unit) {
        assetViewModel.loadInventorizationSessionsFromCacheAndNetwork()
//        assetViewModel.loadInventorizationSessions()
        assetViewModel.loadAssetTypes()
        assetViewModel.loadAssetClasses()
        assetViewModel.loadPermissionsDepartments()
        scannerManager.init()
    }

    DisposableEffect(Unit) {
        onDispose { scannerManager.release() }
    }

    // === ОБРАБОТКА ОТСКАНИРОВАННЫХ ДАННЫХ ===
    fun processScannedData(scannedData: String) {
        if (scannedData.isBlank()) return
        val parsedValue = InventoryQrParser.parseAny(scannedData)?.trim() ?: scannedData.trim()
        if (parsedValue.isBlank()) return

        Log.d(TAG, "processScannedData (Sessions): raw=$scannedData, parsed=$parsedValue")

        scope.launch {
            isSearching = true
            try {
                val parsedValue = InventoryQrParser.parseAny(scannedData)?.trim() ?: scannedData.trim()
                if (parsedValue.isBlank()) return@launch

                // === ВЫЗЫВАЕМ НОВЫЙ МЕТОД ПОИСКА ===
                val foundSession = assetViewModel.findSessionByScanValue(parsedValue)

                if (foundSession != null) {
                    Log.d(TAG, "Сессия найдена: #${foundSession.sessionId}")

                    // Если найдена ровно одна сессия — переходим в нее
                    // (Логика автоперехода уже есть в LaunchedEffect, но можно вызвать и явно)
                    pendingAutoNavigation = true
                    lastScannedValue = parsedValue

                    // Принудительно обновляем список сессий, чтобы триггернуть LaunchedEffect
                    // Или можем сразу перейти, если хотим мгновенной реакции:
                    val isCompleted = foundSession.status == "completed"
                    navController.navigate("inventorization_items/${foundSession.sessionId}/${isCompleted}")

                    Toast.makeText(context, "Переход в сессию #${foundSession.sessionId}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Сессия с активом '$parsedValue' не найдена", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Log.e(TAG, "processScannedData: ошибка", e)
                Toast.makeText(context, "Ошибка поиска: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isSearching = false
            }
        }
    }

    // === АВТОПЕРЕХОД ПРИ НАХОЖДЕНИИ 1 СЕССИИ ===
    LaunchedEffect(inventorizationUiState, pendingAutoNavigation) {
        if (!pendingAutoNavigation) return@LaunchedEffect

        // Ждём завершения загрузки
        if (inventorizationUiState !is AssetViewModel.InventorizationUiState.SessionsLoaded) {
            return@LaunchedEffect
        }

        val sessions = inventorizationSessions ?: return@LaunchedEffect
        val scannedValue = lastScannedValue ?: return@LaunchedEffect

        Log.d("SCAN_DEBUG", "Auto-navigation check: sessions=${sessions.size}, scannedValue=$scannedValue")

        if (sessions.size == 1) {
            val session = sessions[0]
            Log.d("SCAN_DEBUG", "Found 1 session: #${session.sessionId}, searching for asset...")
            val isCompleted = session.status == "completed"

            try {
                // Ищем актив по отсканированному значению
                val (foundAsset, usedValue, matchType) = assetViewModel.findAssetByScanValue(scannedValue)
                Log.d("SCAN_DEBUG", "Asset search result: found=${foundAsset != null}, matchType=$matchType")

                if (foundAsset != null) {
                    // Ищем элемент инвентаризации в этой сессии
                    val foundItem = assetViewModel.findInventorizationItemByAsset(
                        sessionId = session.sessionId,
                        asset = foundAsset,
                        usedValue = usedValue
                    )
                    Log.d("SCAN_DEBUG", "Item search result: found=${foundItem != null}, inventorizationId=${foundItem?.inventorizationId}")

                    val highlightId = foundItem?.inventorizationId

                    // Переходим в сессию с подсветкой
                    val route = if (highlightId != null) {
                        "inventorization_items/${session.sessionId}/${isCompleted}?highlightId=$highlightId"
                    } else {
                        "inventorization_items/${session.sessionId}/${isCompleted}"
                    }

                    Log.d("SCAN_DEBUG", "Navigating to: $route")
                    navController.navigate(route)
                    Toast.makeText(context, "Переход в сессию #${session.sessionId}", Toast.LENGTH_SHORT).show()
                } else {
                    // Актив не найден — переходим без подсветки
                    Log.d("SCAN_DEBUG", "Asset not found, navigating without highlight")
                    navController.navigate("inventorization_items/${session.sessionId}/${isCompleted}")
                    Toast.makeText(context, "Актив не найден в базе", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Log.e("SCAN_DEBUG", "Error during auto-navigation", e)
                // Ошибка — просто переходим в сессию
                navController.navigate("inventorization_items/${session.sessionId}/${isCompleted}")
            }

            // Сбрасываем состояние
            pendingAutoNavigation = false
            lastScannedValue = null
            // Сбрасываем фильтры
            searchQuery = ""
            inventoryId = ""
            serialNumber = ""
            materialId = ""

        } else if (sessions.isEmpty()) {
            // Ничего не найдено
            Log.d("SCAN_DEBUG", "No sessions found")
            Toast.makeText(context, "Сессии с этим активом не найдены", Toast.LENGTH_LONG).show()
            pendingAutoNavigation = false
            lastScannedValue = null
            // Сбрасываем фильтры
            searchQuery = ""
            inventoryId = ""
            serialNumber = ""
            materialId = ""

        } else {
            // Найдено несколько сессий — оставляем фильтры, пользователь выберет вручную
            Log.d("SCAN_DEBUG", "Found ${sessions.size} sessions, waiting for user selection")
//            Toast.makeText(context, "Найдено сессий: ${sessions.size}", Toast.LENGTH_SHORT).show()
            pendingAutoNavigation = false
            lastScannedValue = null
        }
    }

    // Слушаем аппаратный сканер
    LaunchedEffect(Unit) {
        scannerManager.barcodeFlow.collect { scannedData ->
            processScannedData(scannedData)
        }
    }

    // === ЗАПРОС ПРИ ИЗМЕНЕНИИ ФИЛЬТРОВ ===
    LaunchedEffect(searchQuery, inventoryId, serialNumber, materialId) {
        assetViewModel.loadInventorizationSessions(
            page = 1,
            append = false,
            serialNumber = serialNumber.takeIf { it.isNotBlank() },
            inventoryId = inventoryId.takeIf { it.isNotBlank() },
            materialId = materialId.takeIf { it.isNotBlank() }
        )
    }

    // Проверяем состояние сети и выполняем фоновую синхронизацию
    LaunchedEffect(isOnline) {
        if (isOnline) {
            assetViewModel.syncWithServer()
            Log.d(TAG, "LaunchedEffect isOnline=$isOnline RUN syncWithServer()")
        }
        else Log.d(TAG, "LaunchedEffect isOnline=$isOnline NO RUN syncWithServer()")
    }

    fun resetAllFilters() {
        searchQuery = ""
        inventoryId = ""
        serialNumber = ""
        materialId = ""
        pendingAutoNavigation = false
        lastScannedValue = null
    }

    // Диалог сканирования камерой
    if (showCameraDialog) {
        CameraScannerDialog(
            onDismiss = { showCameraDialog = false },
            onBarcodeDetected = { scannedCode ->
                processScannedData(scannedCode)
                showCameraDialog = false
            }
        )
    }

    // === ВЫЗОВ CONTENT ===
    InventorizationSessionsContent(
        sessions = inventorizationSessions,
        assetTypes = assetTypes,
        assetClasses = assetClasses,
        assetClassesUiState = assetClassesUiState,
        permissionDepartments = departments,
        uiState = inventorizationUiState,
        showCreateDialog = showCreateDialog,
        selectedAssetTypeIds = selectedAssetTypeIds,
        selectedDepartmentCodes = selectedDepartmentCodes,
        selectedMaterialClasses = selectedMaterialClasses,
        isCreating = isCreating,
        hasNext = hasNext,
        isAppending = isAppending,
        taskStatus = taskStatus,
        showProgressDialog = showProgressDialog,
        onRefreshCheckLastStatus = { assetViewModel.checkLatestTaskStatus() },
        onShowProgressDialog = { showProgressDialog = true },
        onHideProgressDialog = { showProgressDialog = false },
        onSessionClick = { sessionId, isCompleted ->
            navController.navigate("inventorization_items/$sessionId/$isCompleted")
        },
        onShowCreateDialogChange = { showCreateDialog = it },
        onSelectedAssetTypeIdsChange = { selectedAssetTypeIds = it },
        onSelectedDepartmentCodesChange = { selectedDepartmentCodes = it },
        onSelectedMaterialClassesChange = { selectedMaterialClasses = it },
        onCreateSession = { assetTypeIds, departmentCodes, materialClasses, startDate, endDate, subjectToInventory ->
            isCreating = true
            assetViewModel.startInventorizationSession(
                assetTypeIds = assetTypeIds,
                departmentCodes = departmentCodes,
                materialClasses = materialClasses,
                startDate = startDate,
                endDate = endDate,
                subjectToInventory = subjectToInventory,
                onSuccess = { message ->
                    isCreating = false
                    showCreateDialog = false
                    selectedAssetTypeIds = emptySet()
                    selectedDepartmentCodes = emptySet()
                    selectedMaterialClasses = emptySet()
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                },
                onError = { error ->
                    isCreating = false
                    Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                }
            )
        },
        onLoadMore = {
            if (!isAppending && hasNext) {
                assetViewModel.loadInventorizationSessions(
                    page = currentPage + 1,
                    append = true,
                    serialNumber = serialNumber.takeIf { it.isNotBlank() },
                    inventoryId = inventoryId.takeIf { it.isNotBlank() },
                    materialId = materialId.takeIf { it.isNotBlank() }
                )
            }
        },
        onRetry = {
            assetViewModel.loadInventorizationSessions(
                serialNumber = serialNumber.takeIf { it.isNotBlank() },
                inventoryId = inventoryId.takeIf { it.isNotBlank() },
                materialId = materialId.takeIf { it.isNotBlank() }
            )
            assetViewModel.loadAssetClasses()
        },
        onBackClick = {
            if (navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
        },
        // Фильтры
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        inventoryId = inventoryId,
        onInventoryIdChange = { inventoryId = it },
        serialNumber = serialNumber,
        onSerialNumberChange = { serialNumber = it },
        materialId = materialId,
        onMaterialIdChange = { materialId = it },
        isFiltersExpanded = isFiltersExpanded,
        onToggleFilters = { isFiltersExpanded = !isFiltersExpanded },
        onResetFilters = { resetAllFilters() },
        // Статус синхронизации
        pendingActionsCount = totalPendingActionsCount,
        isOnline = isOnline,
        onSyncClick = {
            if (isOnline) {
                assetViewModel.syncWithServer()
            }
        },
        pendingCount = sessionPendingCounts,
        // Сканер
        onCameraScanClick = { showCameraDialog = true },
        cameraScanEnabled = cameraScanEnabled
    )
}

// ==================== CONTENT: UI ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventorizationSessionsContent(
    sessions: List<InventorizationSessionDto>?,
    assetTypes: List<AssetTypeDto>,
    assetClasses: List<SapAssetClassDto>,
    assetClassesUiState: AssetViewModel.AssetClassesUiState,
    permissionDepartments: List<Departments?>,
    uiState: AssetViewModel.InventorizationUiState,
    showCreateDialog: Boolean,
    selectedAssetTypeIds: Set<Int>,
    selectedDepartmentCodes: Set<String>,
    selectedMaterialClasses: Set<String>,
    isCreating: Boolean,
    hasNext: Boolean,
    isAppending: Boolean,
    taskStatus: InventorizationTaskStatusDto?,
    showProgressDialog: Boolean,
    onRefreshCheckLastStatus: () -> Unit,
    onShowProgressDialog: () -> Unit,
    onHideProgressDialog: () -> Unit,
    onSessionClick: (Int, Boolean) -> Unit,
    onShowCreateDialogChange: (Boolean) -> Unit,
    onSelectedAssetTypeIdsChange: (Set<Int>) -> Unit,
    onSelectedDepartmentCodesChange: (Set<String>) -> Unit,
    onSelectedMaterialClassesChange: (Set<String>) -> Unit,
    onCreateSession: (List<Int>?, List<String>?, List<String>?, String?, String?, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onBackClick: () -> Unit,
    // Фильтры
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    inventoryId: String,
    onInventoryIdChange: (String) -> Unit,
    serialNumber: String,
    onSerialNumberChange: (String) -> Unit,
    materialId: String,
    onMaterialIdChange: (String) -> Unit,
    isFiltersExpanded: Boolean,
    onToggleFilters: () -> Unit,
    onResetFilters: () -> Unit,
    // Статус синхронизации
    pendingActionsCount: Int,
    isOnline: Boolean,
    onSyncClick: () -> Unit,
    pendingCount: Map<String, Int>,
    // Сканер
    onCameraScanClick: () -> Unit,
    cameraScanEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(listState, hasNext, isAppending) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) return@snapshotFlow false
            val lastVisibleItem = visibleItems.last()
            val totalItems = layoutInfo.totalItemsCount
            lastVisibleItem.index >= totalItems - 3
        }.collect { isNearEnd ->
            if (isNearEnd && hasNext && !isAppending) {
                onLoadMore()
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            MyCustomActionBar(
                text = "Инвентаризация",
                onBackClick = onBackClick,
                actionButton = {
                    Row {
                        IconButton(onClick = { onShowCreateDialogChange(true) }) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Новая сессия",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        // Кнопка статуса создания задач
                        IconButton(onClick = {
                            // 1. Сначала запрашиваем актуальный статус с сервера
                            onRefreshCheckLastStatus()
                            // 2. Затем открываем диалог
                            onShowProgressDialog()
                        }) {
                            val currentStatus = taskStatus?.status
                            val icon = when (currentStatus) {
                                "completed" -> Icons.Default.CheckCircle
                                "failed" -> Icons.Default.Error
                                else -> Icons.Default.Sync
                            }
                            val tint = when (currentStatus) {
                                "completed" -> Color(0xFF009600)
                                "failed" -> Color.Red
                                else -> MaterialTheme.colorScheme.primary
                            }

                            Box(modifier = Modifier.size(24.dp)) {
                                Icon(
                                    icon,
                                    contentDescription = "Статус создания",
                                    tint = tint,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                                if (currentStatus == "processing" || currentStatus == "pending") {
                                    Badge(modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.TopEnd))
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                SyncStatusBar(
                    pendingCount = pendingActionsCount,
                    isOnline = isOnline,
                    isSessionCompleted = false,
                    modifier = Modifier.clickable { onSyncClick() },
                    onSyncClick = onSyncClick
                )

                // === Поле поиска + иконка фильтров ===
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text("Поиск активов внутри сессий...") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            "Поиск",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = onToggleFilters) {
                            BadgedBox(
                                badge = {
                                    if (inventoryId.isNotBlank() || serialNumber.isNotBlank() || materialId.isNotBlank()) {
                                        Badge(modifier = Modifier.size(8.dp))
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isFiltersExpanded) Icons.Default.ExpandLess else Icons.Default.FilterList,
                                    contentDescription = "Фильтры"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )

                // === Раскрывающиеся фильтры ===
                AnimatedVisibility(
                    visible = isFiltersExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = inventoryId,
                                onValueChange = onInventoryIdChange,
                                label = { Text("Инвентарный номер") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                            OutlinedTextField(
                                value = serialNumber,
                                onValueChange = onSerialNumberChange,
                                label = { Text("Серийный номер") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                            OutlinedTextField(
                                value = materialId,
                                onValueChange = onMaterialIdChange,
                                label = { Text("Номер основного средства") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }

                // === Кнопка "Сбросить" ===
                val hasActiveFilters = inventoryId.isNotBlank() || serialNumber.isNotBlank() || materialId.isNotBlank()
                AnimatedVisibility(
                    visible = hasActiveFilters,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = onResetFilters,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Default.Close, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Сбросить фильтры", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                when (uiState) {
                    is AssetViewModel.InventorizationUiState.Loading -> {
                        SplashLoadingScreen()
                    }

                    is AssetViewModel.InventorizationUiState.SessionsLoaded -> {
                        val items = sessions.orEmpty().sortedByDescending { it.sessionId }
                        if (items.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(), contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.Inventory2,
                                        null,
                                        Modifier.size(64.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        "Сессии не найдены",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (hasActiveFilters) {
                                        TextButton(onClick = onResetFilters) { Text("Сбросить фильтры") }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(items, key = { it.sessionId }) { session ->
                                    // Безопасно получаем количество pending действий
                                    val countForSession = pendingCount[session.sessionId.toString()] ?: 0

                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        SessionCard(
                                            session = session,
                                            onClick = {
                                                onSessionClick(session.sessionId, session.status == "completed")
                                            }
                                        )

                                        // Показываем статус-бар только если есть несохраненные действия
                                        if (countForSession > 0) {
                                            SyncStatusBar(
                                                pendingCount = countForSession,
                                                isOnline = isOnline,
                                                isSessionCompleted = session.status == "completed",
                                                context = SessionSyncContext.SESSION_LIST_ITEM,
                                                onSyncClick = onSyncClick,
                                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is AssetViewModel.InventorizationUiState.Error -> {
                        ErrorStateView(
                            message = uiState.message,
                            onRetry = onRetry,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    else -> {
                        SplashLoadingScreen()
                    }

                }
            }
            // Плавающая кнопка сканирования (только если включено в настройках)
            CameraScanButton(
                onClick = onCameraScanClick,
                cameraScanEnabled = cameraScanEnabled,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        if (showProgressDialog && taskStatus != null) {
            InventorizationProgressDialog(
                taskStatus = taskStatus,
                onDismiss = { onHideProgressDialog() },
                onRefresh = { onRefreshCheckLastStatus() },
                onSessionClick = { sessionId ->
                    onHideProgressDialog() // Закрываем диалог
                    onSessionClick(sessionId, false) // Переходим к сессии (используем ваш существующий колбэк)
                }
            )
        }
    }

    if (showCreateDialog) {
        CreateInventorySessionDialog(
            assetTypes = assetTypes,
            selectedAssetTypeIds = selectedAssetTypeIds,
            assetClasses = assetClasses,
            assetClassesUiState = assetClassesUiState,
            permissionDepartments = permissionDepartments,
            selectedDepartmentCodes = selectedDepartmentCodes,
            selectedMaterialClasses = selectedMaterialClasses,
            isCreating = isCreating,
            onDismiss = { if (!isCreating) onShowCreateDialogChange(false) },
            onSelectedAssetTypeIdsChange = onSelectedAssetTypeIdsChange,
            onSelectedDepartmentCodesChange = onSelectedDepartmentCodesChange,
            onSelectedMaterialClassesChange = onSelectedMaterialClassesChange,
            onCreateSession = { assetTypeIds, departmentCodes, materialClasses, start, end, subjectToInventory ->
                onCreateSession(assetTypeIds, departmentCodes, materialClasses, start, end, subjectToInventory)
            },
            onRetry = { onRetry() }
        )
    }
}

// ==================== КАРТОЧКА СЕССИИ ====================
@Composable
fun SessionCard(
    session: InventorizationSessionDto,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // === Статус ===
    val (statusContainer, statusContent, statusIcon) = when (session.status) {
        "pending" -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.outline,
            Icons.Default.Pending,
        )
        "in_progress" -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Default.Sync,
        )
        "completed" -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Default.CheckCircle,
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Inventory2,
        )
    }

    val isCompleted = session.status == "completed"

    // === Департаменты ===
    val departments: List<DepartmentItemDto> = when {
        session.departments.isNotEmpty() -> session.departments
        // fallback: если departments пуст, но есть старые поля — построим хотя бы один
        !session.departmentCodes.isNullOrBlank() && !session.departmentShortname.isNullOrBlank() ->
            listOf(
                DepartmentItemDto(
                    code = session.departmentCodes,
                    name = session.departmentName,
                    shortname = session.departmentShortname,
                )
            )
        !session.departmentCodes.isNullOrBlank() ->
            listOf(
                DepartmentItemDto(
                    code = session.departmentCodes,
                    name = session.departmentName,
                    shortname = session.departmentShortname,
                )
            )
        else -> emptyList()
    }

    val departmentsCount = if (departments.isNotEmpty()) departments.size
    else session.departmentsCount.takeIf { it > 0 }
        ?: 0

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {

            // ШАПКА: статус + #ID + подзаголовок + бейджи
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusContainer,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = statusContent,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Сессия #${session.sessionId}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // Подзаголовок: asset_type_display_name (если есть)
                    val subtitle = session.assetTypeDisplayName?.takeIf { it.isNotBlank() }
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (session.subjectToInventory == true) {
                        SubjectBadge()
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusContainer,
                    ) {
                        Text(
                            text = session.statusRu,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusContent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
            Spacer(Modifier.height(10.dp))

            // ДЕПАРТАМЕНТЫ
            if (departments.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.Outlined.AccountTree,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (departmentsCount == 1)
                            "Департамент"
                        else
                            "Департаменты ($departmentsCount)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))

                if (departmentsCount == 1) {
                    DepartmentCard(departments.first())
                } else {
                    CollapsibleChipsList(
                        items = departments,
                        threshold = 5,
                        chipContent = { dept -> DepartmentChip(dept) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
                Spacer(Modifier.height(10.dp))
            }

            // === КЛАССЫ SAP ===
            val materialClasses = session.materialClasses
            val materialClassesCount = if (materialClasses.isNotEmpty()) materialClasses.size
            else session.materialClassesCount.takeIf { it > 0 } ?: 0

            if (materialClasses.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Label,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (materialClassesCount == 1)
                            "Класс SAP"
                        else
                            "Классы SAP ($materialClassesCount)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))

                if (materialClassesCount == 1) {
                    // Один — крупно
                    MaterialClassCard(materialClasses.first())
                } else {
                    CollapsibleChipsList(
                        items = materialClasses,
                        threshold = 5,
                        chipContent = { mc -> MaterialClassChip(mc) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
                Spacer(Modifier.height(10.dp))
            }

            // === ТИПЫ АКТИВОВ ===
            val assetTypes = session.assetTypes
            val assetTypesCount = if (assetTypes.isNotEmpty()) assetTypes.size
            else session.assetTypesCount.takeIf { it > 0 } ?: 0

            if (assetTypes.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.Outlined.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (assetTypesCount == 1)
                            "Тип актива"
                        else
                            "Типы активов ($assetTypesCount)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))

                if (assetTypesCount == 1) {
                    // Один — крупно
                    AssetTypeIdCard(assetTypes.first())
                } else {
                    CollapsibleChipsList(
                        items = assetTypes,
                        threshold = 5,
                        chipContent = { at -> AssetTypeChip(at) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
                Spacer(Modifier.height(10.dp))
            }

            // СОЗДАЛ / ЗАКРЫЛ
            val hasCreator = !session.createdByFullName.isNullOrBlank()
            val hasCloser = isCompleted && (
                    session.closedBy == "SCHEDULER" ||
                            !session.closedByFullName.isNullOrBlank() ||
                            !session.closedBy.isNullOrBlank()
                    )
            if (hasCreator || hasCloser) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (hasCreator) {
                        AuditRow(
                            icon = Icons.Default.PersonAdd,
                            text = "Создал: ${session.createdByFullName}",
                        )
                    }
                    if (hasCloser) {
                        val closerText = when {
                            session.closedBy == "SCHEDULER" -> "Закрыл: Планировщик (автоматически)"
                            !session.closedByFullName.isNullOrBlank() -> "Закрыл: ${session.closedByFullName}"
                            else -> "Закрыл: ${session.closedBy}"
                        }
                        AuditRow(
                            icon = Icons.Default.TaskAlt,
                            text = closerText,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
                Spacer(Modifier.height(10.dp))
            }

            // ДАТЫ + СТРЕЛКА
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    DateRow(
                        icon = Icons.Outlined.CalendarToday,
                        label = "Начало",
                        date = session.startDate,
                    )
                    Spacer(Modifier.height(2.dp))
                    DateRow(
                        icon = Icons.Outlined.Event,
                        label = "Окончание",
                        date = session.endDate,
                    )
                }
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = "Открыть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
        }
    }
}

@Composable
fun SessionCardWithSyncStatus(
    session: InventorizationSessionDto,
    pendingCount: Int,
    isOnline: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Оригинальная карточка сессии
        SessionCard(
            session = session,
            onClick = onClick
        )

        // Статус бар синхронизации, если есть несохраненные данные
        if (pendingCount > 0) {
            SyncStatusBar(
                pendingCount = pendingCount,
                isOnline = isOnline,
                context = SessionSyncContext.SESSION_LIST_ITEM, // Используем наш новый контекст
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            )
        }
    }
}

// =============================================================
// Вспомогательные composables
// =============================================================
@Composable
private fun SubjectBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Checklist,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = "В описи",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun DepartmentCard(dept: DepartmentItemDto) {
    val code = dept.code
    val shortname = dept.shortname?.takeIf { it.isNotBlank() }
    val name = dept.name?.takeIf { it.isNotBlank() }
    // display — поле DTO (бэкенд пока не возвращает → null → fallback)
    val display = dept.display?.takeIf { it.isNotBlank() }

    val title = display ?: shortname ?: name ?: code

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (name != null && name != title) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (code.isNotBlank() && code != title) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = code,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
fun DepartmentChip(dept: DepartmentItemDto) {
    val code = dept.code
    val shortname = dept.shortname?.takeIf { it.isNotBlank() }
    val name = dept.name?.takeIf { it.isNotBlank() }
    val display = dept.display?.takeIf { it.isNotBlank() }

    // Приоритет для чипа: display (готовая строка) → shortname → name → code.
    // В чипе длинное name — плохо; поэтому name обрезаем.
    val label = display ?: shortname ?: name ?: code

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.AccountTree,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MaterialClassCard(mc: MaterialClassItemDto) {
    val code = mc.code
    val name = mc.name?.takeIf { it.isNotBlank() }
    val shortname = mc.shortname?.takeIf { it.isNotBlank() }
    val display = mc.display?.takeIf { it.isNotBlank() }

    val title = display ?: name ?: shortname ?: code

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (name != null && name != title) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (code != title) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Код: $code",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun MaterialClassChip(mc: MaterialClassItemDto) {
    val code = mc.code
    val name = mc.name?.takeIf { it.isNotBlank() }
    val shortname = mc.shortname?.takeIf { it.isNotBlank() }
    val display = mc.display?.takeIf { it.isNotBlank() }

    val label = display ?: name ?: shortname ?: code

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Label,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AssetTypeIdCard(at: AssetTypeItemDto) {
    val code = at.code
    val name = at.name?.takeIf { it.isNotBlank() }
    val nameEn = at.nameEn?.takeIf { it.isNotBlank() }
    val display = at.display?.takeIf { it.isNotBlank() }

    val title = display ?: name ?: nameEn ?: code

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AssetTypeChip(at: AssetTypeItemDto) {
    val code = at.code
    val name = at.name?.takeIf { it.isNotBlank() }
    val nameEn = at.nameEn?.takeIf { it.isNotBlank() }
    val display = at.display?.takeIf { it.isNotBlank() }

    val label = display ?: name ?: nameEn ?: code

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (nameEn != null) {
                Icon(
                    imageVector = getIconForType(nameEn),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                Icon(
                    Icons.Outlined.Category,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AuditRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DateRow(icon: ImageVector, label: String, date: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$label: ${date?.formatIsoToReadable() ?: "—"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}


// ==================== ИЕРАРХИЯ ДЕПАРТАМЕНТОВ (исправленная) ====================
data class DepartmentTreeNode(
    val node: Departments,
    val children: List<DepartmentTreeNode> = emptyList(),
    val allDescendantCodes: Set<String> = emptySet()
)

@Composable
fun CompactDepartmentTreeNodeItem(
    node: DepartmentTreeNode,
    selectedDepartmentCodes: Set<String>,
    onToggleSubtree: (Set<String>, Boolean) -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    val hasChildren = node.children.isNotEmpty()

    // ВСЕ коды поддерева: сам узел (если есть код) + все потомки
    val nodeCode = node.node.departmentCode?.takeIf { it.isNotBlank() }
    val allCodesOfSubtree = remember(node) {
        buildSet {
            nodeCode?.let { add(it) }
            addAll(node.allDescendantCodes)
        }
    }

    // Чекбокс выбран, если выбраны ВСЕ коды поддерева
    val allSelected = allCodesOfSubtree.isNotEmpty() &&
            allCodesOfSubtree.all { selectedDepartmentCodes.contains(it) }

    // Частично выбран
    val someSelected = !allSelected && allCodesOfSubtree.any { selectedDepartmentCodes.contains(it) }

    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            // Стрелочка раскрытия
            if (hasChildren) {
                IconButton(onClick = { isExpanded = !isExpanded }, modifier = Modifier.size(20.dp)) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(20.dp))
            }

            // TriStateCheckbox для отображения частичного выбора
            TriStateCheckbox(
                state = when {
                    allSelected -> ToggleableState.On
                    someSelected -> ToggleableState.Indeterminate
                    else -> ToggleableState.Off
                },
                onClick = {
                    if (allCodesOfSubtree.isNotEmpty()) {
                        onToggleSubtree(allCodesOfSubtree, !allSelected)
                    }
                },
                modifier = Modifier.size(20.dp)
            )

            // Название и код
            Column(modifier = Modifier
                .weight(1f)
                .padding(start = 2.dp)) {
                Text(
                    text = "${node.node.nameGroup?.ifBlank { node.node.departmentCode ?: "?" } ?: node.node.departmentCode ?: "?"} — ${node.node.department ?: "—"}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Код: ${node.node.departmentCode ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Кнопка "Выбрать всё / снять всё" (только если есть дети)
            if (hasChildren) {
                IconButton(
                    onClick = { onToggleSubtree(allCodesOfSubtree, !allSelected) },
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        imageVector = if (allSelected) Icons.Default.RemoveDone else Icons.Default.DoneAll,
                        contentDescription = null,
                        tint = if (allSelected) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Дети
        if (isExpanded && hasChildren) {
            Column(modifier = Modifier.padding(start = 16.dp)) {
                node.children.forEach { child ->
                    CompactDepartmentTreeNodeItem(
                        node = child,
                        selectedDepartmentCodes = selectedDepartmentCodes,
                        onToggleSubtree = onToggleSubtree
                    )
                }
            }
        }
    }
}


// ==================== PREVIEWS ====================
@Preview(device = "spec:width=1080px,height=4340px,dpi=440")
@Composable
private fun InventorizationSessionsContentPreview_Loaded() {
    val mockSessions = listOf(
        // === Сессия 1: 1 департамент + 1 класс + 1 тип (subject_to_inventory=true) ===
        InventorizationSessionDto(
            sessionId = 613,
            assetTypeId = 0,

            // Старые (deprecated) поля
            departmentCodes = "RU01050024",
            departmentName = "Группа поддержки платформы 1С",
            departmentShortname = "1CSG",

            // Новые: департаменты
            departments = listOf(
                DepartmentItemDto(
                    code = "RU01050024",
                    name = "Группа поддержки платформы 1С",
                    shortname = "1CSG",
                    display = "1CSG",
                )
            ),
            departmentsCount = 1,
            departmentDisplay = "1CSG",

            // Новые: классы материалов
            materialClasses = listOf(
                MaterialClassItemDto(
                    code = "R0805020",
                    name = "Приобретение объектов нематериальных активов",
                    shortname = "НМА",
                    display = "Приобретение объектов нематериальных активов",
                )
            ),
            materialClassesCount = 1,
            materialClassDisplay = "Приобретение объектов нематериальных активов",

            // Новые: типы активов
            assetTypes = listOf(
                AssetTypeItemDto(
                    id = 0,
                    code = "0",
                    name = "Без типа",
                    nameEn = "without_type",
                    display = "Без типа",
                )
            ),
            assetTypesCount = 1,
            assetTypeDisplay = "Без типа",

            materialClassName = "Приобретение объектов нематериальных активов",
            materialClassCode = "R0805020",
            assetTypeDisplayName = "Без типа",
            assetTypeName = "Департамент: Группа поддержки платформы 1С | Код департамента: RU01050024 | Класс: Приобретение объектов нематериальных активов | Код класса: R0805020 | Тип: Без типа",
            assetTypeEnName = "without_type",
            status = "in_progress",
            statusRu = "В работе",
            createdAt = "2026-12-03T12:09:49.918365Z",
            startDate = "2026-12-01T00:00:00",
            endDate = "2026-12-31T00:00:00",
            createdBy = "0000015370",
            createdByFullName = "Малышев Тимур Максимович",
            closedBy = "0000010680",
            closedByFullName = "Малых Андрей Владимирович",
            subjectToInventory = true,
        ),

        // === Сессия 2: без департаментов/классов, 1 тип (completed) ===
        InventorizationSessionDto(
            sessionId = 686,
            assetTypeId = 1,

            departmentCodes = null,
            departmentName = null,
            departmentShortname = null,
            departments = emptyList(),
            departmentsCount = 0,
            departmentDisplay = null,

            materialClasses = emptyList(),
            materialClassesCount = 0,
            materialClassDisplay = null,

            assetTypes = listOf(
                AssetTypeItemDto(
                    id = 1,
                    code = "1",
                    name = "Компьютер",
                    nameEn = "computer",
                    display = "Компьютер",
                )
            ),
            assetTypesCount = 1,
            assetTypeDisplay = "Компьютер",

            materialClassName = null,
            materialClassCode = null,
            assetTypeDisplayName = "Компьютер",
            assetTypeName = "Тип: Компьютер",
            assetTypeEnName = "computer",
            status = "completed",
            statusRu = "Завершена",
            createdAt = "2026-12-05T05:54:47.823482Z",
            startDate = "2026-12-04T08:54:00",
            endDate = "2026-12-06T08:54:00",
            createdBy = "0000012657",
            createdByFullName = "Евсиков Константин Александрович",
            closedBy = "SCHEDULER",
            closedByFullName = "Планировщик (автоматически)",
            subjectToInventory = false,
        ),

        // === Сессия 3: 1 департамент, много классов и типов (in_progress) ===
        InventorizationSessionDto(
            sessionId = 1046,
            assetTypeId = null,

            departmentCodes = "RU01050099",
            departmentName = "Департамент информационных технологий",
            departmentShortname = "RDC",
            departments = listOf(
                DepartmentItemDto(
                    code = "RU01050099",
                    name = "Департамент информационных технологий",
                    shortname = "RDC",
                    display = "RDC",
                )
            ),
            departmentsCount = 1,
            departmentDisplay = "RDC",

            materialClasses = listOf(
                MaterialClassItemDto(
                    code = "R1001000",
                    name = "МБП: Оргтехника в эксплуатации ОХР",
                    shortname = "МБП:Оргтех. экс ОХР",
                    display = "МБП: Оргтехника в эксплуатации ОХР",
                ),
                MaterialClassItemDto(
                    code = "R1004000",
                    name = "МБП: Расходные материалы",
                    shortname = "МБП:Расх. мат.",
                    display = "МБП: Расходные материалы",
                ),
                MaterialClassItemDto(
                    code = "R0103000",
                    name = "Производственные машины и оборудование",
                    shortname = "ПроизвМашОборуд",
                    display = "Производственные машины и оборудование",
                ),
            ),
            materialClassesCount = 3,
            materialClassDisplay = "МБП: Оргтехника в эксплуатации ОХР, МБП: Расходные материалы, Производственные машины и оборудование",

            assetTypes = listOf(
                AssetTypeItemDto(id = 1, code = "1", name = "Компьютеры", nameEn = "computer"),
                AssetTypeItemDto(id = 2, code = "2", name = "Оборудование MES", nameEn = "mes_equipment"),
                AssetTypeItemDto(id = 3, code = "3", name = "Ноутбуки", nameEn = "computer", display = "Ноутбуки"),
                AssetTypeItemDto(id = 4, code = "4", name = "Принтеры", nameEn = "printers", display = "Принтеры"),
                AssetTypeItemDto(id = 5, code = "5", name = "Терминалы сбора данных", nameEn = "data_collection_equipment", display = "Терминалы сбора данных"),
                AssetTypeItemDto(id = 6, code = "6", name = "Сетевое оборудование", nameEn = "network", display = "Сетевое оборудование"),
                AssetTypeItemDto(id = 7, code = "7", name = "Серверы", nameEn = "servers", display = "Серверы"),
                AssetTypeItemDto(id = 8, code = "8", name = "Аксессуары", nameEn = "accessories", display = "Аксессуары"),
                AssetTypeItemDto(id = 10, code = "10", name = "Блоки питания", nameEn = "power_adapter", display = "Блоки питания"),
            ),
            assetTypesCount = 10,
            assetTypeDisplay = "Компьютеры, Мониторы, Ноутбуки, Принтеры, Терминалы сбора данных, Сетевое оборудование, Серверы, Аксессуары, Офисная техника, Блоки питания",

            materialClassName = null,
            materialClassCode = "R1001000,R1004000,R0103000",
            assetTypeDisplayName = "Типов: 10",
            assetTypeName = "Департамент: RDC | Классов: 3 | Типов: 10",
            assetTypeEnName = "combined",
            status = "in_progress",
            statusRu = "В работе",
            createdAt = "2026-12-10T06:12:10.050322Z",
            startDate = "2026-12-10T09:15:00",
            endDate = "2026-12-20T17:35:00",
            createdBy = "0000015370",
            createdByFullName = "Малышев Тимур Максимович",
            closedBy = null,
            closedByFullName = "",
            subjectToInventory = false,
        ),

        // === Сессия 4: Excel-импорт, 9 департаментов, без классов/типов (in_progress) ===
        InventorizationSessionDto(
            sessionId = 1045,
            assetTypeId = null,

            departmentCodes = "RU01450099,RU01450002,RU01450009,RU01550098,RU01150002,RU01450004,RU01450001,RU01250099,RU01400001",
            departmentName = "Департамент технического обслуживания об",
            departmentShortname = "M&U",
            departments = listOf(
                DepartmentItemDto(code = "RU01450099", name = "Департамент технического обслуживания об", shortname = "M&U", display = "M&U"),
                DepartmentItemDto(code = "RU01450002", name = "Служба главного энергетика", shortname = "UTL", display = "UTL"),
                DepartmentItemDto(code = "RU01450009", name = "Отдел по эксплуатации зданий и сооружений", shortname = "FAC", display = "FAC"),
                DepartmentItemDto(code = "RU01550098", name = "Цех штамповки", shortname = "STAMP", display = "STAMP"),
                DepartmentItemDto(code = "RU01150002", name = "Административный отдел", shortname = "GA", display = "GA"),
                DepartmentItemDto(code = "RU01450004", name = "Отдел охраны труда и экологии", shortname = "HSE", display = "HSE"),
                // Без справочника → shortname/name = null, показываем code
                DepartmentItemDto(code = "RU01450001", name = null, shortname = null, display = "RU01450001"),
                DepartmentItemDto(code = "RU01250099", name = null, shortname = null, display = "RU01250099"),
                DepartmentItemDto(code = "RU01400001", name = "Отдел обеспечения качества", shortname = "QA", display = "QA"),
            ),
            departmentsCount = 9,
            departmentDisplay = "M&U, UTL, FAC, STAMP, GA, HSE, RU01450001, RU01250099, QA",

            materialClasses = emptyList(),
            materialClassesCount = 0,
            materialClassDisplay = null,

            assetTypes = emptyList(),
            assetTypesCount = 0,
            assetTypeDisplay = null,

            materialClassName = null,
            materialClassCode = null,
            assetTypeDisplayName = "Excel: МЮ",
            assetTypeName = "Excel: МЮ | МВЗ: 9 | Активов: 3283",
            assetTypeEnName = "excel_мю",
            status = "in_progress",
            statusRu = "В работе",
            createdAt = "2026-12-10T11:01:29.569071Z",
            startDate = "2026-12-10T10:14:12",
            endDate = "2026-12-31T23:14:12",
            createdBy = "0000015370",
            createdByFullName = "Малышев Тимур Максимович",
            closedBy = null,
            closedByFullName = "",
            subjectToInventory = false,
        ),
    )

    MaterialTheme {
        Surface {
            InventorizationSessionsContent(
                sessions = mockSessions,
                assetTypes = listOf(
                    AssetTypeDto(
                        0,
                        "Без типа",
                        "without_type",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    ),
                    AssetTypeDto(
                        1,
                        "Компьютеры",
                        "computers",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    ),
                    AssetTypeDto(
                        2,
                        "Мониторы",
                        "monitors",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    ),
                ),
                assetClasses = emptyList(),
                assetClassesUiState = AssetViewModel.AssetClassesUiState.Idle,
                permissionDepartments = listOf(
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050099",
                        nameGroup = "RDC",
                        departmentName = "RDC",
                        parentDepartment = "H"
                    ),
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050098",
                        nameGroup = "ISS",
                        departmentName = "ISS",
                        parentDepartment = "RDC"
                    ),
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050097",
                        nameGroup = "ISSS",
                        departmentName = "ISSS",
                        parentDepartment = "ISS"
                    ),
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050096",
                        nameGroup = "SDG",
                        departmentName = "SDG",
                        parentDepartment = "RDC"
                    ),
                    Departments(
                        department = "RSB",
                        departmentCode = "RU01050012",
                        nameGroup = null,
                        departmentName = null,
                        parentDepartment = null
                    ),
                    Departments(
                        department = "TEST",
                        departmentCode = "RU01050013",
                        nameGroup = "",
                        departmentName = "",
                        parentDepartment = ""
                    ),
                ),
                uiState = AssetViewModel.InventorizationUiState.SessionsLoaded(mockSessions),
                showCreateDialog = false,
                selectedAssetTypeIds = emptySet(),
                selectedDepartmentCodes = emptySet(),
                selectedMaterialClasses = emptySet(),
                isCreating = false,
                hasNext = false,
                isAppending = false,
                taskStatus = null,
                showProgressDialog = false,
                onRefreshCheckLastStatus = {},
                onShowProgressDialog = {},
                onHideProgressDialog = {},
                onSessionClick = { _, _ -> },
                onShowCreateDialogChange = {},
                onSelectedAssetTypeIdsChange = {},
                onSelectedDepartmentCodesChange = {},
                onSelectedMaterialClassesChange = {},
                onCreateSession = { _, _, _, _, _, _ -> },
                onLoadMore = {},
                onRetry = {},
                onBackClick = {},
                onCameraScanClick = {},
                cameraScanEnabled = true,
                searchQuery = "",
                onSearchQueryChange = { _ -> },
                inventoryId = "",
                onInventoryIdChange = { _ -> },
                serialNumber = "",
                onSerialNumberChange = { _ -> },
                materialId = "",
                onMaterialIdChange = { _ -> },
                isFiltersExpanded = false,
                onToggleFilters = {},
                onResetFilters = {},
                // Статус синхронизации
                pendingActionsCount = 12,
                isOnline = true,
                onSyncClick = {},
                pendingCount = mapOf(
                    Pair("1046", 6),
                    Pair("1045", 4),
                    Pair("686", 2),
                )
            )
        }
    }
}

@Preview
@Composable
private fun InventorizationSessionsContentPreview_Empty() {
    MaterialTheme {
        Surface {
            InventorizationSessionsContent(
                sessions = emptyList(),
                assetTypes = emptyList(),
                assetClasses = emptyList(),
                assetClassesUiState = AssetViewModel.AssetClassesUiState.Idle,
                permissionDepartments = emptyList(),
                uiState = AssetViewModel.InventorizationUiState.SessionsLoaded(emptyList()),
                showCreateDialog = false,
                selectedAssetTypeIds = emptySet(),
                selectedDepartmentCodes = emptySet(),
                selectedMaterialClasses = emptySet(),
                isCreating = false,
                hasNext = false,
                isAppending = false,
                taskStatus = null,
                showProgressDialog = false,
                onRefreshCheckLastStatus = {},
                onShowProgressDialog = {},
                onHideProgressDialog = {},
                onSessionClick = { _, _ -> },
                onShowCreateDialogChange = {},
                onSelectedAssetTypeIdsChange = {},
                onSelectedDepartmentCodesChange = {},
                onSelectedMaterialClassesChange = {},
                onCreateSession = { _, _, _, _, _, _ -> },
                onLoadMore = {},
                onRetry = {},
                onBackClick = {},
                onCameraScanClick = {},
                cameraScanEnabled = true,
                searchQuery = "",
                onSearchQueryChange = { _ -> },
                inventoryId = "",
                onInventoryIdChange = { _ -> },
                serialNumber = "",
                onSerialNumberChange = { _ ->  },
                materialId = "",
                onMaterialIdChange = { _ ->  },
                isFiltersExpanded = true,
                onToggleFilters = {},
                onResetFilters = {},
                // Статус синхронизации
                pendingActionsCount = 12,
                isOnline = true,
                onSyncClick = {},
                pendingCount = mapOf()
            )
        }
    }
}

@Preview
@Composable
private fun InventorizationSessionsContentPreview_Loading() {
    MaterialTheme {
        Surface {
            InventorizationSessionsContent(
                sessions = null,
                assetTypes = emptyList(),
                assetClasses = emptyList(),
                assetClassesUiState = AssetViewModel.AssetClassesUiState.Loading,
                permissionDepartments = emptyList(),
                uiState = AssetViewModel.InventorizationUiState.Loading,
                showCreateDialog = false,
                selectedAssetTypeIds = emptySet(),
                selectedDepartmentCodes = emptySet(),
                selectedMaterialClasses = emptySet(),
                isCreating = false,
                hasNext = false,
                isAppending = false,
                taskStatus = null,
                showProgressDialog = false,
                onRefreshCheckLastStatus = {},
                onShowProgressDialog = {},
                onHideProgressDialog = {},
                onSessionClick = { _, _ -> },
                onShowCreateDialogChange = {},
                onSelectedAssetTypeIdsChange = {},
                onSelectedDepartmentCodesChange = {},
                onSelectedMaterialClassesChange = {},
                onCreateSession = { _, _, _, _, _, _ -> },
                onLoadMore = {},
                onRetry = {},
                onBackClick = {},
                onCameraScanClick = {},
                cameraScanEnabled = true,
                searchQuery = "",
                onSearchQueryChange = { _ -> },
                inventoryId = "",
                onInventoryIdChange = { _ -> },
                serialNumber = "",
                onSerialNumberChange = { _ ->  },
                materialId = "",
                onMaterialIdChange = { _ ->  },
                isFiltersExpanded = true,
                onToggleFilters = {},
                onResetFilters = {},
                // Статус синхронизации
                pendingActionsCount = 12,
                isOnline = true,
                onSyncClick = {},
                pendingCount = mapOf()
            )
        }
    }
}

@Preview
@Composable
private fun InventorizationSessionsContentPreview_Error() {
    MaterialTheme {
        Surface {
            InventorizationSessionsContent(
                sessions = null,
                assetTypes = emptyList(),
                assetClasses = emptyList(),
                assetClassesUiState = AssetViewModel.AssetClassesUiState.Error("Ошибка загрузки классов"),
                permissionDepartments = emptyList(),
                uiState = AssetViewModel.InventorizationUiState.Error("Не удалось загрузить сессии инвентаризации"),
                showCreateDialog = false,
                selectedAssetTypeIds = emptySet(),
                selectedDepartmentCodes = emptySet(),
                selectedMaterialClasses = emptySet(),
                isCreating = false,
                hasNext = false,
                isAppending = false,
                taskStatus = null,
                showProgressDialog = false,
                onRefreshCheckLastStatus = {},
                onShowProgressDialog = {},
                onHideProgressDialog = {},
                onSessionClick = { _, _ -> },
                onShowCreateDialogChange = {},
                onSelectedAssetTypeIdsChange = {},
                onSelectedDepartmentCodesChange = {},
                onSelectedMaterialClassesChange = {},
                onCreateSession = { _, _, _, _, _, _ -> },
                onLoadMore = {},
                onRetry = {},
                onBackClick = {},
                onCameraScanClick = {},
                cameraScanEnabled = true,
                searchQuery = "",
                onSearchQueryChange = { _ -> },
                inventoryId = "",
                onInventoryIdChange = { _ -> },
                serialNumber = "",
                onSerialNumberChange = { _ ->  },
                materialId = "",
                onMaterialIdChange = { _ ->  },
                isFiltersExpanded = true,
                onToggleFilters = {},
                onResetFilters = {},
                // Статус синхронизации
                pendingActionsCount = 12,
                isOnline = true,
                onSyncClick = {},
                pendingCount = mapOf()
            )
        }
    }
}

@Preview
@Composable
private fun InventorizationSessionsContentPreview_WithTaskStatus() {
    MaterialTheme {
        Surface {
            InventorizationSessionsContent(
                sessions = emptyList(),
                assetTypes = listOf(
                    AssetTypeDto(
                        0,
                        "Без типа",
                        "without_type",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    ),
                    AssetTypeDto(
                        1,
                        "Компьютеры",
                        "computers",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    ),
                    AssetTypeDto(
                        2,
                        "Мониторы",
                        "monitors",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    ),
                ),
                assetClasses = emptyList(),
                assetClassesUiState = AssetViewModel.AssetClassesUiState.Idle,
                permissionDepartments = emptyList(),
                uiState = AssetViewModel.InventorizationUiState.SessionsLoaded(emptyList()),
                showCreateDialog = false,
                selectedAssetTypeIds = emptySet(),
                selectedDepartmentCodes = emptySet(),
                selectedMaterialClasses = emptySet(),
                isCreating = false,
                hasNext = false,
                isAppending = true,
                taskStatus = InventorizationTaskStatusDto(
                    taskId = "ab0556bf-be2a-4db4-8494-ace0d219ad82",
                    employeeId = "0000015370",
                    status = "completed",
                    totalSessionsToCreate = 10,
                    createdSessionsCount = 5,
                    emptySessionsCount = 1,
                    progressPercent = 50,
                    createdSessionIds = listOf(572, 573, 574, 575, 576, 577, 578, 579, 580),
                    errorMessage = null,
                    parameters = InventorizationTaskParametersDto(
                        assetTypeIds = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
                        departmentCodes = listOf("RU01050099", "RU01050020", "RU1111", "RU00001", "RU123124"),
                        departments = listOf(
                            DepartmentItemDto(
                                code = "RU01450099",
                                name = "Департамент технического обслуживания об",
                                shortname = "M&U",
                                display = "M&U"
                            ),
                            DepartmentItemDto(
                                code = "RU01450002",
                                name = "Служба главного энергетика",
                                shortname = "UTL",
                                display = "UTL"
                            ),
                            DepartmentItemDto(
                                code = "RU01450009",
                                name = "Отдел по эксплуатации зданий и сооружений",
                                shortname = "FAC",
                                display = "FAC"
                            ),
                            DepartmentItemDto(
                                code = "RU01550098",
                                name = "Цех штамповки",
                                shortname = "STAMP",
                                display = "STAMP"
                            ),
                            DepartmentItemDto(
                                code = "RU01150002",
                                name = "Административный отдел",
                                shortname = "GA",
                                display = "GA"
                            ),
                            DepartmentItemDto(
                                code = "RU01450004",
                                name = "Отдел охраны труда и экологии",
                                shortname = "HSE",
                                display = "HSE"
                            ),
                            // Без справочника → shortname/name = null, показываем code
                            DepartmentItemDto(
                                code = "RU01450001",
                                name = null,
                                shortname = null,
                                display = "RU01450001"
                            ),
                            DepartmentItemDto(
                                code = "RU01250099",
                                name = null,
                                shortname = null,
                                display = "RU01250099"
                            ),
                            DepartmentItemDto(
                                code = "RU01400001",
                                name = "Отдел обеспечения качества",
                                shortname = "QA",
                                display = "QA"
                            ),
                        ),
                        materialClasses = emptyList(),
                        startDate = "2026-12-01T00:00:00",
                        endDate = "2026-12-31T00:00:00"
                    ),
                    createdAt = "2026-12-03T13:44:09.356213",
                    updatedAt = "2026-12-03T13:44:09.698288"
                ),
                showProgressDialog = true,
                onRefreshCheckLastStatus = {},
                onShowProgressDialog = {},
                onHideProgressDialog = {},
                onSessionClick = { _, _ -> },
                onShowCreateDialogChange = {},
                onSelectedAssetTypeIdsChange = {},
                onSelectedDepartmentCodesChange = {},
                onSelectedMaterialClassesChange = {},
                onCreateSession = { _, _, _, _, _, _ -> },
                onLoadMore = {},
                onRetry = {},
                onBackClick = {},
                onCameraScanClick = {},
                cameraScanEnabled = true,
                searchQuery = "",
                onSearchQueryChange = { _ -> },
                inventoryId = "",
                onInventoryIdChange = { _ -> },
                serialNumber = "",
                onSerialNumberChange = { _ ->  },
                materialId = "",
                onMaterialIdChange = { _ ->  },
                isFiltersExpanded = true,
                onToggleFilters = {},
                onResetFilters = {},
                // Статус синхронизации
                pendingActionsCount = 12,
                isOnline = true,
                onSyncClick = {},
                pendingCount = mapOf()
            )
        }
    }
}

@Preview
@Composable
private fun CreateInventorySessionDialogPreview(){
    CreateInventorySessionDialog(
        assetTypes = emptyList(),
        selectedAssetTypeIds = emptySet(),
        assetClasses = emptyList(),
        assetClassesUiState = AssetViewModel.AssetClassesUiState.Idle,
        permissionDepartments = listOf(
            Departments(
                department = "Департамент информационных технологий",
                departmentCode = "RU01050099",
                nameGroup = "RDC",
                departmentName = "RDC",
                parentDepartment = "H"
            ),
            Departments(
                department = "Департамент информационных технологий",
                departmentCode = "RU01050098",
                nameGroup = "ISS",
                departmentName = "ISS",
                parentDepartment = "RDC"
            ),
            Departments(
                department = "Департамент информационных технологий",
                departmentCode = "RU01050097",
                nameGroup = "ISSS",
                departmentName = "ISSS",
                parentDepartment = "ISS"
            ),
            Departments(
                department = "Департамент информационных технологий",
                departmentCode = "RU01050096",
                nameGroup = "SDG",
                departmentName = "SDG",
                parentDepartment = "RDC"
            ),
            Departments(
                department = "RSB",
                departmentCode = "RU01050012",
                nameGroup = null,
                departmentName = null,
                parentDepartment = null
            ),
            Departments(
                department = "TEST",
                departmentCode = "RU01050013",
                nameGroup = "",
                departmentName = "",
                parentDepartment = ""
            ),
        ),
        selectedDepartmentCodes = emptySet(),
        selectedMaterialClasses = emptySet(),
        isCreating = false,
        onDismiss = {},
        onSelectedAssetTypeIdsChange = {},
        onSelectedDepartmentCodesChange = {},
        onSelectedMaterialClassesChange = {},
        onCreateSession = { _, _, _, _, _, _ -> },
        onRetry = {}
    )
}