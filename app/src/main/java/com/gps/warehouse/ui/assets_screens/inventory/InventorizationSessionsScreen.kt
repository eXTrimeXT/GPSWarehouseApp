package com.gps.warehouse.ui.assets_screens.inventory

import android.annotation.SuppressLint
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.assets_dto.AssetTypeDto
import com.gps.warehouse.data.remote.assets_dto.Departments
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskParametersDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskStatusDto
import com.gps.warehouse.data.remote.assets_dto.SapAssetClassDto
import com.gps.warehouse.ui.AssetViewModel
import com.gps.warehouse.ui.AssetViewModel.ScanMatchType
import com.gps.warehouse.ui.MainViewModel
import com.gps.warehouse.ui.components.CameraScanButton
import com.gps.warehouse.ui.components.CameraScannerDialog
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.InventoryQrParser
import com.gps.warehouse.utils.ScannerManager
import com.gps.warehouse.utils.formatIsoToReadable
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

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
        assetViewModel.loadAssetTypes()
        assetViewModel.loadAssetClasses()
        assetViewModel.loadInventorizationSessions()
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
                // 1. Используем проверенную логику поиска, чтобы определить тип и получить отформатированное значение
                val (foundAsset, usedValue, matchType) = assetViewModel.findAssetByScanValue(parsedValue)

                if (foundAsset == null) {
                    Toast.makeText(context, "Актив '$parsedValue' не найден в системе", Toast.LENGTH_LONG).show()
                    isSearching = false
                    return@launch
                }

                Log.d(TAG, "processScannedData: найдено совпадение. Тип: $matchType, Значение: $usedValue")

                // 2. Сбрасываем ВСЕ фильтры перед новым поиском, чтобы избежать конфликтов
                searchQuery = ""
                serialNumber = ""
                inventoryId = ""
                materialId = ""

                // 3. Заполняем ТОЛЬКО тот фильтр, который соответствует найденному типу актива
                when (matchType) {
                    ScanMatchType.SERIAL_NUMBER -> {
                        serialNumber = usedValue
                        Toast.makeText(context, "Поиск сессий по серийному номеру", Toast.LENGTH_SHORT).show()
                    }
                    ScanMatchType.INVENTORY_ID -> {
                        inventoryId = usedValue
                        Toast.makeText(context, "Поиск сессий по инв. номеру", Toast.LENGTH_SHORT).show()
                    }
                    ScanMatchType.MATERIAL_ID -> {
                        materialId = usedValue
                        Toast.makeText(context, "Поиск сессий по SAP-номеру", Toast.LENGTH_SHORT).show()
                    }
                    null -> {
                        // Fallback на случай непредвиденной ситуации
                        serialNumber = parsedValue
                    }
                }

                // По возможности можно раскрыть панель фильтров
                isFiltersExpanded = false

                // 4. Устанавливаем флаг для логики автоперехода (если найдётся ровно 1 сессия)
                pendingAutoNavigation = true
                lastScannedValue = usedValue

                // 5. Явно вызываем загрузку сессий с применённым фильтром.
                // (LaunchedEffect также подхватит изменение переменных, но явный вызов здесь гарантирует немедленную реакцию)
                assetViewModel.loadInventorizationSessions(
                    page = 1,
                    append = false,
                    serialNumber = serialNumber.takeIf { it.isNotBlank() },
                    inventoryId = inventoryId.takeIf { it.isNotBlank() },
                    materialId = materialId.takeIf { it.isNotBlank() }
                )

            } catch (e: Exception) {
                Log.e(TAG, "processScannedData: ошибка поиска сессий", e)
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
                    val isCompleted = session.status == "completed"

                    // Переходим в сессию с подсветкой
                    val route = if (highlightId != null) {
                        "inventorization_items/${session.sessionId}?highlightId=$highlightId"
                    } else {
                        "inventorization_items/${session.sessionId}"
                    }

                    Log.d("SCAN_DEBUG", "Navigating to: $route")
                    navController.navigate(route)
                    Toast.makeText(context, "Переход в сессию #${session.sessionId}", Toast.LENGTH_SHORT).show()
                } else {
                    // Актив не найден — переходим без подсветки
                    Log.d("SCAN_DEBUG", "Asset not found, navigating without highlight")
                    navController.navigate("inventorization_items/${session.sessionId}")
                    Toast.makeText(context, "Актив не найден в базе", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Log.e("SCAN_DEBUG", "Error during auto-navigation", e)
                // Ошибка — просто переходим в сессию
                navController.navigate("inventorization_items/${session.sessionId}")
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
        onSessionClick = { sessionId ->
            navController.navigate("inventorization_items/$sessionId")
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
        onBackClick = { navController.popBackStack() },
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
    onSessionClick: (sessionId: Int) -> Unit,
    onShowCreateDialogChange: (Boolean) -> Unit,
    onSelectedAssetTypeIdsChange: (Set<Int>) -> Unit,
    onSelectedDepartmentCodesChange: (Set<String>) -> Unit,
    onSelectedMaterialClassesChange: (Set<String>) -> Unit,
    onCreateSession: (assetTypeIds: List<Int>?, departmentCodes: List<String>?, materialClasses: List<String>?, startDate: String?, endDate: String?, subjectToInventory: Boolean) -> Unit,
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
                                    Badge(modifier = Modifier.size(8.dp).align(Alignment.TopEnd))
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
                // === Поле поиска + иконка фильтров ===
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text("Поиск...") },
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
                val hasActiveFilters =
                    inventoryId.isNotBlank() || serialNumber.isNotBlank() || materialId.isNotBlank()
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
                        val items = sessions.orEmpty()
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
                                    SessionCard(
                                        session = session,
                                        onClick = {
                                            val isCompleted = session.status == "completed"
                                            onSessionClick(session.sessionId)
                                        }
                                    )
                                }
                                if (isAppending) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp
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
                    onSessionClick(sessionId) // Переходим к сессии (используем ваш существующий колбэк)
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
            onRetry = { onRetry }
        )
    }
}

// ==================== КАРТОЧКА СЕССИИ (ОБНОВЛЁННАЯ) ====================
@Composable
fun SessionCard(session: InventorizationSessionDto, onClick: () -> Unit) {
    val (statusContainer, statusContent, statusIcon) = when (session.status) {
        "pending" -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.outline, Icons.Default.Pending)
        "in_progress" -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Icons.Default.Sync)
        "completed" -> Triple(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer, Icons.Default.CheckCircle)
        else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Inventory2)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // === ШАПКА ===
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(8.dp), color = statusContainer, modifier = Modifier.size(36.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(imageVector = statusIcon, contentDescription = null, modifier = Modifier.size(20.dp), tint = statusContent)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Сессия #${session.sessionId}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(shape = RoundedCornerShape(6.dp), color = statusContainer) {
                    Text(
                        text = session.statusRu,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(10.dp))

            // TODO: Добавить поле subject_to_inventory
            // === Флаг "Подлежит инвентаризации" ===
            val subject = session.subjectToInventory ?: false
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (subject) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (subject) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (subject) "Подлежит описи инвентаризации" else "Не подлежит описи инвентаризации",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (subject) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(10.dp))

            // === БЛОК: Департамент / Класс / Тип (БЕЗ ПАРСИНГА) ===
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Департамент (shortname + name)
                CompactInfoRow(
                    icon = Icons.Outlined.AccountTree,
//                    label = "Департамент",
                    label = "",
                    name = session.departmentName?.takeIf { it.isNotBlank() },
                    code = session.departmentCodes?.takeIf { it.isNotBlank() },
                    shortName = session.departmentShortname?.takeIf { it.isNotBlank() }
                )

                // Класс SAP
                CompactInfoRow(
                    icon = Icons.AutoMirrored.Filled.Label,
                    label = "Класс SAP",
                    name = session.materialClassName?.takeIf { it.isNotBlank() },
                    code = session.materialClassCode?.takeIf { it.isNotBlank() },
                )

                // Тип актива
                CompactInfoRow(
                    icon = Icons.Outlined.Category,
                    label = "Тип",
                    name = session.assetTypeDisplayName?.takeIf { it.isNotBlank() } ?: "—"
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(10.dp))

            // TODO: добавить 2 поля при наличии session.createdByFullName и session.closedByFullName
// === СОЗДАЛ / ЗАКРЫЛ ===
// Показываем блок, только если есть хотя бы одно имя
            if (!session.createdByFullName.isNullOrBlank() || !session.closedByFullName.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Создал
                    session.createdByFullName?.takeIf { it.isNotBlank() }?.let { creator ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Создал: $creator",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Закрыл (только если сессия завершена)
                    session.closedByFullName?.takeIf { it.isNotBlank() }?.let { closer ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PersonRemove, // или Icons.Default.CheckCircle
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Закрыл: $closer",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(Modifier.height(10.dp))
            }

            // === НИЗ: Даты + стрелка ===
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CalendarToday, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(text = "с ${session.startDate?.formatIsoToReadable() ?: "—"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Event, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(text = "по ${session.endDate?.formatIsoToReadable() ?: "—"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(Icons.Default.ChevronRight, "Открыть", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun CompactInfoRow(
    icon: ImageVector,
    label: String,
    name: String?,
    code: String? = null,
    shortName: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            icon,
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier
                .size(18.dp)
                .padding(top = 2.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                if (label.isNotBlank()) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                }

                if (shortName != null) {
                    Text(
                        text = shortName ?: "Департамент",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = name ?: "-",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (code != null) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

// ==================== ИЕРАРХИЯ ДЕПАРТАМЕНТОВ (исправленная) ====================
data class DepartmentTreeNode(
    val node: Departments,
    val children: List<DepartmentTreeNode> = emptyList(),
    val allDescendantCodes: Set<String> = emptySet()
)

/**
 * Строит иерархическое дерево департаментов.
 *
 * ВАЖНО: parent_department в API содержит name_group родителя (а не department_code!).
 * Поэтому ключом дерева является name_group.
 * Используем epartmentCode как fallback-ключ, если nameGroup пустой. DepartmentCode тоже уникален.
 */
fun buildDepartmentTree(departments: List<Departments?>): List<DepartmentTreeNode> {
    // Ключ узла: nameGroup → departmentCode → department
    fun keyOf(d: Departments): String? =
        d.nameGroup?.takeIf { it.isNotBlank() }
            ?: d.departmentCode?.takeIf { it.isNotBlank() }
            ?: d.department?.takeIf { it.isNotBlank() }

    val validDepartments = departments.filter { it != null && keyOf(it) != null }

    val nodeMap = validDepartments.associateBy { keyOf(it!!)!! }

    // Дополнительные карты для поиска родителя по department и departmentCode
    val byDepartment = validDepartments.associateBy { it!!.department }
    val byDepartmentCode = validDepartments.associateBy { it!!.departmentCode }

    // Группируем детей по parentDepartment
    val childrenMap = validDepartments.groupBy { it?.parentDepartment }

    // Найти узел по parentDepartment: сначала по nameGroup, потом по department, потом по departmentCode
    fun findParentKey(parentRef: String?): String? {
        if (parentRef.isNullOrBlank()) return null
        // 1. По nameGroup
        nodeMap[parentRef]?.let { return keyOf(it) }
        // 2. По department (человеческое название)
        byDepartment[parentRef]?.let { return keyOf(it) }
        // 3. По departmentCode
        byDepartmentCode[parentRef]?.let { return keyOf(it) }
        return null
    }

    fun buildNode(key: String, visited: MutableSet<String> = mutableSetOf()): DepartmentTreeNode? {
        if (visited.contains(key)) return null
        visited.add(key)

        val node = nodeMap[key] ?: return null

        // Дети — это те, у кого parentDepartment ссылается на этот узел
        // (по nameGroup, department или departmentCode)
        val children = validDepartments
            .filter { child ->
                val childKey = keyOf(child!!) ?: return@filter false
                if (childKey == key) return@filter false   // не сам себя
                val parentRef = child.parentDepartment
                if (parentRef.isNullOrBlank()) return@filter false
                findParentKey(parentRef) == key
            }
            .mapNotNull { child -> buildNode(keyOf(child!!)!!, visited) }

        val allDescendantCodes = children.flatMap { child ->
            child.allDescendantCodes + listOfNotNull(child.node.departmentCode?.takeIf { it.isNotBlank() })
        }.toSet()

        return DepartmentTreeNode(node, children, allDescendantCodes)
    }

    // Корни: parentDepartment = "H" / null / пустой / не найден в дереве
    return validDepartments.filter { dept ->
        val parentRef = dept!!.parentDepartment
        parentRef.isNullOrBlank() || parentRef == "H" || findParentKey(parentRef) == null
    }.mapNotNull { buildNode(keyOf(it!!)!!) }
}

@Composable
fun DepartmentTreeNodeItem(
    node: DepartmentTreeNode,
    selectedDepartmentCodes: Set<String>,
    onToggleSubtree: (Set<String>, Boolean) -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    val hasChildren = node.children.isNotEmpty()

    // ВСЕ коды, которые относятся к этому узлу: сам узел + все потомки
    val nodeCode = node.node.departmentCode?.takeIf { it.isNotBlank() }
    val allCodesOfSubtree = remember(node) {
        buildSet {
            nodeCode?.let { add(it) }
            addAll(node.allDescendantCodes)
        }
    }

    // Чекбокс выбран, если выбраны ВСЕ коды поддерева (и их хотя бы один)
    val allSelected = allCodesOfSubtree.isNotEmpty() &&
            allCodesOfSubtree.all { selectedDepartmentCodes.contains(it) }

    // Частично выбран (для визуализации "indeterminate")
    val someSelected = !allSelected && allCodesOfSubtree.any { selectedDepartmentCodes.contains(it) }

    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            // Стрелочка
            if (hasChildren) {
                IconButton(onClick = { isExpanded = !isExpanded }, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(24.dp))
            }

            // Чекбокс (TriState, чтобы показывать "частично выбран")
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
                modifier = Modifier.size(24.dp)
            )

            // Текст
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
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

            // Кнопка массового выбора
            if (hasChildren) {
                TextButton(
                    onClick = {
                        if (allCodesOfSubtree.isNotEmpty()) {
                            onToggleSubtree(allCodesOfSubtree, !allSelected)
                        }
                    },
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text(
                        text = if (allSelected) "Снять все" else "Выбрать все",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (isExpanded && hasChildren) {
            Column(modifier = Modifier.padding(start = 24.dp)) {
                node.children.forEach { child ->
                    DepartmentTreeNodeItem(
                        node = child,
                        selectedDepartmentCodes = selectedDepartmentCodes,
                        onToggleSubtree = onToggleSubtree
                    )
                }
            }
        }
    }
}

@Composable
fun CompactDepartmentTreeNodeItem(
    node: DepartmentTreeNode,
    selectedDepartmentCodes: Set<String>,
    onToggleSubtree: (Set<String>, Boolean) -> Unit
) {
//    var isExpanded by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(true) }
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
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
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
            Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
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

// Вспомогательная функция для рекурсивного поиска по дереву
fun matchesSearch(node: DepartmentTreeNode, query: String): Boolean {
    val q = query.trim()
    if (q.isBlank()) return true

    val matchesCurrent = (node.node.department?.contains(q, ignoreCase = true) == true) ||
            (node.node.departmentCode?.contains(q, ignoreCase = true) == true) ||
            (node.node.nameGroup?.contains(q, ignoreCase = true) == true)

    if (matchesCurrent) return true

    // Рекурсивно проверяем детей
    return node.children.any { matchesSearch(it, query) }
}

/**
 * Фильтрует дерево департаментов по поисковому запросу.
 * Возвращает список корневых узлов с сохранённой иерархией —
 * показываются только совпадающие узлы и их предки.
 */
fun filterDepartmentTree(
    nodes: List<DepartmentTreeNode>,
    query: String
): List<DepartmentTreeNode> {
    if (query.isBlank()) return nodes

    fun filterNode(node: DepartmentTreeNode): DepartmentTreeNode? {
        val currentMatches = (node.node.department?.contains(query, ignoreCase = true) == true) ||
                (node.node.departmentCode?.contains(query, ignoreCase = true) == true) ||
                (node.node.nameGroup?.contains(query, ignoreCase = true) == true)

        // Если сам узел совпал — оставляем ВСЕХ его детей (не фильтруем),
        // чтобы пользователь видел полную структуру совпавшего департамента.
        if (currentMatches) {
            return node   // ← дети остаются как есть
        }

        // Иначе — фильтруем детей, и если кто-то из них совпал — оставляем узел
        val filteredChildren = node.children.mapNotNull { filterNode(it) }

        return if (filteredChildren.isNotEmpty()) {
            node.copy(children = filteredChildren)
        } else {
            null
        }
    }

    return nodes.mapNotNull { filterNode(it) }
}

// ==================== ДИАЛОГ СОЗДАНИЯ ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInventorySessionDialog(
    assetTypes: List<AssetTypeDto>,
    selectedAssetTypeIds: Set<Int>,
    assetClasses: List<SapAssetClassDto>,
    assetClassesUiState: AssetViewModel.AssetClassesUiState,
    permissionDepartments: List<Departments?>,
    selectedDepartmentCodes: Set<String>,
    selectedMaterialClasses: Set<String>,
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onSelectedAssetTypeIdsChange: (Set<Int>) -> Unit,
    onSelectedDepartmentCodesChange: (Set<String>) -> Unit,
    onSelectedMaterialClassesChange: (Set<String>) -> Unit,
    onCreateSession: (
        assetTypeIds: List<Int>?,
        departmentCodes: List<String>?,
        materialClasses: List<String>?,
        startDate: String?,
        endDate: String?,
        subjectToInventory: Boolean
    ) -> Unit,
    onRetry: () -> Unit,
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Отделы", "Классы", "Типы")

    var startDateTimeMillis by remember { mutableStateOf<Long?>(null) }
    var endDateTimeMillis by remember { mutableStateOf<Long?>(null) }
    val startTimePickerState = rememberTimePickerState()
    val endTimePickerState = rememberTimePickerState()

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    var departmentSearchQuery by remember { mutableStateOf("") }
    var classSearchQuery by remember { mutableStateOf("") }
    var subjectToInventory by remember { mutableStateOf(false) }

    // Фильтрация
    val filteredDepartments = permissionDepartments.filter { dept ->
        dept != null && (
                dept.department?.contains(departmentSearchQuery, ignoreCase = true) == true ||
                        dept.departmentCode?.contains(departmentSearchQuery, ignoreCase = true) == true ||
                        dept.nameGroup?.contains(departmentSearchQuery, ignoreCase = true) == true
                )
    }
    val filteredClasses = assetClasses.filter { cls ->
        cls.materialClass.contains(classSearchQuery, ignoreCase = true) ||
                cls.materialClassName.contains(classSearchQuery, ignoreCase = true)
    }

    fun formatToIso(dateMillis: Long?, hour: Int, minute: Int): String? {
        if (dateMillis == null) return null
        val instant = Instant.ofEpochMilli(dateMillis)
        val zdt = instant.atZone(ZoneOffset.UTC)
        return String.format("%04d-%02d-%02dT%02d:%02d", zdt.year, zdt.monthValue, zdt.dayOfMonth, hour, minute)
    }

    fun getDisplayText(dateMillis: Long?, timeState: TimePickerState): String {
        if (dateMillis == null) return "Выбрать"
        val instant = Instant.ofEpochMilli(dateMillis)
        val zdt = instant.atZone(ZoneOffset.UTC)
        val dateStr = zdt.format(DateTimeFormatter.ofPattern("dd.MM.yy"))
        val timeStr = String.format("%02d:%02d", timeState.hour, timeState.minute)
        return "$dateStr, $timeStr"
    }

    val startFullMillis = remember(startDateTimeMillis, startTimePickerState.hour, startTimePickerState.minute) {
        toDateTimeMillis(startDateTimeMillis, startTimePickerState.hour, startTimePickerState.minute)
    }
    val endFullMillis = remember(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute) {
        toDateTimeMillis(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute)
    }
    val isEndBeforeStart = startFullMillis != null && endFullMillis != null && endFullMillis < startFullMillis
    val isDateRangeValid = startFullMillis != null && endFullMillis != null && !isEndBeforeStart
    val hasAnySelection = selectedAssetTypeIds.isNotEmpty() || selectedDepartmentCodes.isNotEmpty() || selectedMaterialClasses.isNotEmpty()

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismissRequest = { if (!isCreating) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false), // Позволяет занять почти весь экран
        modifier = Modifier
            .fillMaxWidth(0.95f) // Занимает 95% ширины экрана
            .padding(vertical = 16.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.AddBox, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("Новая инвентаризация", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // === ВКЛАДКИ (компактные) ===
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabs.forEachIndexed { index, title ->
                        SegmentedButton(
                            selected = selectedTabIndex == index,
                            onClick = { if (!isCreating) selectedTabIndex = index },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                            enabled = !isCreating,
                            label = { Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // === ВКЛАДКА "ОТДЕЛЫ" ===
                if (selectedTabIndex == 0) {
                    if (permissionDepartments.isEmpty()) {
                        Text("Нет доступных департаментов", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val tree = remember(permissionDepartments) { buildDepartmentTree(permissionDepartments) }
                        val filteredTree = remember(tree, departmentSearchQuery) { filterDepartmentTree(tree, departmentSearchQuery) }

                        // Поиск
                        OutlinedTextField(
                            value = departmentSearchQuery,
                            onValueChange = { departmentSearchQuery = it },
                            placeholder = { Text("Поиск...") },
                            leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (departmentSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { departmentSearchQuery = "" }) {
                                        Icon(Icons.Default.Clear, "Очистить", Modifier.size(18.dp))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            textStyle = MaterialTheme.typography.bodySmall
                        )

                        Spacer(Modifier.height(4.dp))

                        // Кнопки "Выбрать / Снять" (иконки, чтобы не занимать место)
                        val allVisibleCodes = filteredTree.flatMap { it.allDescendantCodes + listOfNotNull(it.node.departmentCode) }.toSet()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { onSelectedDepartmentCodesChange(selectedDepartmentCodes + allVisibleCodes) }) {
                                    Icon(Icons.Default.SelectAll, "Выбрать все", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onSelectedDepartmentCodesChange(selectedDepartmentCodes - allVisibleCodes) }) {
                                    Icon(Icons.Default.ClearAll, "Снять все", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text(
                                text = "Выбрано: ${selectedDepartmentCodes.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Дерево
                        if (filteredTree.isEmpty() && departmentSearchQuery.isNotBlank()) {
                            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp), contentAlignment = Alignment.Center) {
                                Text("Ничего не найдено", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 250.dp)
                                    .verticalScroll(rememberScrollState()) // Вложенный скролл для дерева
                            ) {
                                filteredTree.forEach { node ->
                                    CompactDepartmentTreeNodeItem(
//                                    DepartmentTreeNodeItem(
                                        node = node,
                                        selectedDepartmentCodes = selectedDepartmentCodes,
                                        onToggleSubtree = { codes, select ->
                                            if (select) onSelectedDepartmentCodesChange(selectedDepartmentCodes + codes)
                                            else onSelectedDepartmentCodesChange(selectedDepartmentCodes - codes)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // === ВКЛАДКА "КЛАССЫ" ===
                if (selectedTabIndex == 1) {
                    OutlinedTextField(
                        value = classSearchQuery,
                        onValueChange = { classSearchQuery = it },
                        placeholder = { Text("Поиск...") },
                        leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        textStyle = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(4.dp))

                    when (assetClassesUiState) {
                        is AssetViewModel.AssetClassesUiState.Loading -> {
                            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                        is AssetViewModel.AssetClassesUiState.Error -> {
                            Column {
                                Text("Ошибка: ${assetClassesUiState.message}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = onRetry, enabled = !isCreating) { Text("Повторить") }
                            }
                        }
                        else -> {
                            if (filteredClasses.isEmpty() && classSearchQuery.isNotBlank()) {
                                Text("Ничего не найдено", style = MaterialTheme.typography.bodySmall)
                            } else if (filteredClasses.isNotEmpty()) {
                                val allClassCodes = filteredClasses.map { it.materialClass }.toSet()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = { onSelectedMaterialClassesChange(selectedMaterialClasses + allClassCodes) }) {
                                            Icon(Icons.Default.SelectAll, "Выбрать все", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { onSelectedMaterialClassesChange(selectedMaterialClasses - allClassCodes) }) {
                                            Icon(Icons.Default.ClearAll, "Снять все", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Text("Выбрано: ${selectedMaterialClasses.intersect(allClassCodes).size}", style = MaterialTheme.typography.labelSmall)
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    filteredClasses.forEach { cls ->
                                        val isSelected = selectedMaterialClasses.contains(cls.materialClass)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = !isCreating,
                                            onClick = {
                                                val newSet = if (isSelected) selectedMaterialClasses - cls.materialClass
                                                else selectedMaterialClasses + cls.materialClass
                                                onSelectedMaterialClassesChange(newSet)
                                            },
                                            label = {
                                                Text(
                                                    text = "${cls.materialClass} · ${cls.materialClassShort}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Check, null, Modifier.size(14.dp)) }
                                            } else null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // === ВКЛАДКА "ТИПЫ" ===
                if (selectedTabIndex == 2) {
                    if (assetTypes.isEmpty()) {
                        Text("Нет доступных типов", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val allTypeIds = assetTypes.map { it.assetTypeId }.toSet()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { onSelectedAssetTypeIdsChange(allTypeIds) }) {
                                    Icon(Icons.Default.SelectAll, "Выбрать все", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onSelectedAssetTypeIdsChange(emptySet()) }) {
                                    Icon(Icons.Default.ClearAll, "Снять все", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text("Выбрано: ${selectedAssetTypeIds.size}", style = MaterialTheme.typography.labelSmall)
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            assetTypes.forEach { type ->
                                val isSelected = selectedAssetTypeIds.contains(type.assetTypeId)
                                FilterChip(
                                    selected = isSelected,
                                    enabled = !isCreating,
                                    onClick = {
                                        val newSet = if (isSelected) selectedAssetTypeIds - type.assetTypeId
                                        else selectedAssetTypeIds + type.assetTypeId
                                        onSelectedAssetTypeIdsChange(newSet)
                                    },
                                    label = {
                                        Text(
                                            text = type.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Default.Check, null, Modifier.size(14.dp)) }
                                    } else null
                                )
                            }
                        }
                    }
                }

                // === ОБЩИЕ НАСТРОЙКИ (чекбокс + даты) ===
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                // Чекбокс
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { subjectToInventory = !subjectToInventory }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = subjectToInventory,
                        onCheckedChange = { subjectToInventory = it },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Включить в опись", style = MaterialTheme.typography.bodySmall)
                }

                // Даты — компактные кнопки
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // === ДАТЫ (с подписями) ===
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Начало
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Начало",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                            )
                            OutlinedButton(
                                onClick = { showStartDatePicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isCreating,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (startDateTimeMillis != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    null,
                                    Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    getDisplayText(startDateTimeMillis, startTimePickerState),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Конец
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Окончание",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                            )
                            OutlinedButton(
                                onClick = { showEndDatePicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isCreating,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (endDateTimeMillis != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    null,
                                    Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    getDisplayText(endDateTimeMillis, endTimePickerState),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (isEndBeforeStart) {
                    Text("Окончание раньше начала", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        // Кнопки внизу (вынесены из стандартных, чтобы не зависеть от размера)
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss, enabled = !isCreating) {
                    Text("Отмена", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (!isDateRangeValid || !hasAnySelection || isCreating) return@Button
                        onCreateSession(
                            selectedAssetTypeIds.toList().takeIf { it.isNotEmpty() },
                            selectedDepartmentCodes.toList().takeIf { it.isNotEmpty() },
                            selectedMaterialClasses.toList().takeIf { it.isNotEmpty() },
                            formatToIso(startDateTimeMillis, startTimePickerState.hour, startTimePickerState.minute),
                            formatToIso(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute),
                            subjectToInventory
                        )
                    },
                    enabled = isDateRangeValid && hasAnySelection && !isCreating
                ) {
                    if (isCreating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("Создать", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        dismissButton = null // Убрали стандартный dismissButton, используем Row в confirmButton
    )

    // === ДИАЛОГИ ДАТ И ВРЕМЕНИ ===
    if (showStartDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = startDateTimeMillis)
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    startDateTimeMillis = state.selectedDateMillis
                    showStartDatePicker = false
                    if (state.selectedDateMillis != null) showStartTimePicker = true
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showStartDatePicker = false }) { Text("Отмена") } }
        ) { DatePicker(state = state) }
    }
    if (showStartTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showStartTimePicker = false },
            confirmButton = { TextButton(onClick = { showStartTimePicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showStartTimePicker = false }) { Text("Отмена") } }
        ) { TimePicker(state = startTimePickerState) }
    }
    if (showEndDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = endDateTimeMillis)
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    endDateTimeMillis = state.selectedDateMillis
                    showEndDatePicker = false
                    if (state.selectedDateMillis != null) showEndTimePicker = true
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showEndDatePicker = false }) { Text("Отмена") } }
        ) { DatePicker(state = state) }
    }
    if (showEndTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showEndTimePicker = false },
            confirmButton = { TextButton(onClick = { showEndTimePicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showEndTimePicker = false }) { Text("Отмена") } }
        ) { TimePicker(state = endTimePickerState) }
    }
}

// ==================== ДИАЛОГ ПРОГРЕССА ====================
@Composable
fun InventorizationProgressDialog(
    taskStatus: InventorizationTaskStatusDto,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSessionClick: ((Int) -> Unit)? = null // Опционально: клик по ID сессии для перехода
) {
    val isCompleted = taskStatus.status == "completed"
    val isFailed = taskStatus.status == "failed"
    val isProcessing = taskStatus.status == "processing" || taskStatus.status == "pending"

    // Плавная анимация прогресс-бара
    val animatedProgress by animateFloatAsState(
        targetValue = taskStatus.progressPercent / 100f,
        animationSpec = tween(durationMillis = 500, easing = LinearEasing),
        label = "progress"
    )

    // Форматирование дат для отображения (берем первые 10 символов: YYYY-MM-DD)
    val startDate = taskStatus.parameters?.startDate?.substring(0, 10) ?: "Не указана"
    val endDate = taskStatus.parameters?.endDate?.substring(0, 10) ?: "Не указана"
    val departments = taskStatus.parameters?.departmentCodes?.joinToString(", ") ?: "Все"
    val materialClasses = taskStatus.parameters?.materialClasses?.joinToString(", ")?.takeIf { it.isNotBlank() }
//    val assetTypes = taskStatus.parameters?.assetTypeIds?.joinToString(", ")?.takeIf { it.isNotBlank() }

    AlertDialog(
        onDismissRequest = { if (isCompleted || isFailed) onDismiss() },
        icon = {
            Icon(
                imageVector = when {
                    isCompleted -> Icons.Default.CheckCircle
                    isFailed -> Icons.Default.Error
                    else -> Icons.Default.Sync
                },
                contentDescription = null,
                tint = when {
                    isCompleted -> Color(0, 150, 0, 255)
                    isFailed -> Color.Red
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = when {
                        isCompleted -> "Сессии успешно созданы"
                        isFailed -> "Ошибка создания"
                        else -> "Создание сессий..."
                    },
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge
                )
                // Показываем время выполнения или инициатора мелким шрифтом
                Text(
                    text = "Инициатор: ${taskStatus.employeeId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()), // Добавляем скролл на случай длинного списка
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Статус / Ошибка
                Text(
                    text = taskStatus.errorMessage ?: "Обработка данных на сервере",
                    color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium
                )

                // 2. Прогресс (если не failed)
                if (!isFailed) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = if (isCompleted) Color(0, 150, 0, 255) else MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${taskStatus.progressPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Создано: ${taskStatus.createdSessionsCount} из ${taskStatus.totalSessionsToCreate}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 3. Параметры задачи (в красивой карточке)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Параметры задачи:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Business, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Департаменты: $departments", style = MaterialTheme.typography.bodySmall)
                        }

                        if (!materialClasses.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Классы SAP: $materialClasses", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        // TODO: Добавить отображение департаментов, классов и типов строкой
//                        if (!assetTypes.isNullOrBlank()) {
//                            Row(verticalAlignment = Alignment.CenterVertically) {
//                                Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
//                                Spacer(Modifier.width(8.dp))
//                                Text("Классы SAP: $materialClasses", style = MaterialTheme.typography.bodySmall)
//                            }
//                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DateRange, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Период: $startDate – $endDate", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // 4. Результаты (только при завершении)
                if (isCompleted) {
                    if (taskStatus.emptySessionsCount > 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Пустых сессий (без активов): ${taskStatus.emptySessionsCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    // 5. Список созданных сессий (Чипсы)
                    if (taskStatus.createdSessionIds.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Созданные сессии:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Показываем максимум 10 сессий, чтобы не перегружать диалог
                                taskStatus.createdSessionIds.forEach { sessionId ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .clickable { onSessionClick?.invoke(sessionId) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Сессия #$sessionId",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Кнопка ручного обновления (если в процессе)
                if (isProcessing) {
                    TextButton(
                        onClick = onRefresh,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Обновить статус")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            ) {
                Text(if (isFailed || isProcessing) "Свернуть" else "Понятно")
            }
        }
    )
}

@Composable
private fun SelectionButtonsRow(
    total: Int,
    selected: Int,
    enabled: Boolean,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
) {
    val isAllSelected = total > 0 && selected == total
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        OutlinedButton(
            onClick = { if (isAllSelected) onClearAll() else onSelectAll() },
            enabled = enabled && total > 0,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Icon(
                imageVector = if (isAllSelected) Icons.Default.ClearAll else Icons.Default.SelectAll,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isAllSelected) "Снять всё ($total)" else "Выбрать всё ($total)",
                style = MaterialTheme.typography.labelMedium
            )
        }
        Text(
            text = "Выбрано: $selected из $total",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun toDateTimeMillis(dateMillis: Long?, hour: Int, minute: Int): Long? {
    if (dateMillis == null) return null
    val instant = Instant.ofEpochMilli(dateMillis)
    val zdt = instant.atZone(ZoneOffset.UTC)
        .withHour(hour).withMinute(minute).withSecond(0).withNano(0)
    return zdt.toInstant().toEpochMilli()
}

@Composable
fun TimePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        text = { content() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    )
}


// ==================== PREVIEWS ====================

@Preview
@Composable
private fun InventorizationSessionsContentPreview_Loaded() {
    val mockSessions = listOf(
        InventorizationSessionDto(
            sessionId = 613,
            assetTypeId = 0,
            departmentCodes = "RU01050024",
            departmentName = "Группа поддержки платформы 1С",
            departmentShortname = "1CSG",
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
            subjectToInventory = true
        ),
        InventorizationSessionDto(
            sessionId = 686,
            assetTypeId = 1,
            departmentCodes = null,
            departmentName = null,
            departmentShortname = null,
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
            subjectToInventory = false
        ),
        InventorizationSessionDto(
            sessionId = 627,
            assetTypeId = null,
            departmentCodes = "RU01050099",
            departmentName = "Департамент информационных технологий",
            departmentShortname = "RDC",
            materialClassName = null,
            materialClassCode = null,
            assetTypeDisplayName = null,
            assetTypeName = "Департамент: Департамент информационных технологий | Код департамента: RU01050099",
            assetTypeEnName = "combined_or_none",
            status = "in_progress",
            statusRu = "В работе",
            createdAt = "2026-12-03T13:10:39.265796Z",
            startDate = "2026-12-01T00:00:00",
            endDate = "2026-12-17T00:00:00",
            createdBy = "0000015370",
            createdByFullName = "Малышев Тимур Максимович",
            subjectToInventory = false
        )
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
                    )
                ),
                assetClasses = emptyList(),
                assetClassesUiState = AssetViewModel.AssetClassesUiState.Idle,
                permissionDepartments = listOf(
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050099",
                        nameGroup = "RDC",
                        parentDepartment = "H"
                    ),
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050098",
                        nameGroup = "ISS",
                        parentDepartment = "RDC"
                    ),
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050097",
                        nameGroup = "ISSS",
                        parentDepartment = "ISS"
                    ),
                    Departments(
                        department = "Департамент информационных технологий",
                        departmentCode = "RU01050096",
                        nameGroup = "SDG",
                        parentDepartment = "RDC"
                    ),
                    Departments(
                        department = "RSB",
                        departmentCode = "RU01050012",
                        nameGroup = null,
                        parentDepartment = null
                    ),
                    Departments(
                        department = "TEST",
                        departmentCode = "RU01050013",
                        nameGroup = "",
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
                onSessionClick = { _ -> },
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
                onSessionClick = { _ -> },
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
                onSessionClick = { _ -> },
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
                onSessionClick = { _ -> },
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
                isAppending = true,
                taskStatus = InventorizationTaskStatusDto(
                    taskId = "ab0556bf-be2a-4db4-8494-ace0d219ad82",
                    employeeId = "0000015370",
                    status = "completed",
                    totalSessionsToCreate = 10,
                    createdSessionsCount = 5,
                    emptySessionsCount = 1,
                    progressPercent = 50,
                    createdSessionIds = listOf(572, 573, 574, 575, 576),
                    errorMessage = null,
                    parameters = InventorizationTaskParametersDto(
                        assetTypeIds = listOf(0, 1),
                        departmentCodes = listOf("RU01050099", "RU01050020"),
                        materialClasses = null,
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
                onSessionClick = { _ -> },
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
                parentDepartment = "H"
            ),
            Departments(
                department = "Департамент информационных технологий",
                departmentCode = "RU01050098",
                nameGroup = "ISS",
                parentDepartment = "RDC"
            ),
            Departments(
                department = "Департамент информационных технологий",
                departmentCode = "RU01050097",
                nameGroup = "ISSS",
                parentDepartment = "ISS"
            ),
            Departments(
                department = "Департамент информационных технологий",
                departmentCode = "RU01050096",
                nameGroup = "SDG",
                parentDepartment = "RDC"
            ),
            Departments(
                department = "RSB",
                departmentCode = "RU01050012",
                nameGroup = null,
                parentDepartment = null
            ),
            Departments(
                department = "TEST",
                departmentCode = "RU01050013",
                nameGroup = "",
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