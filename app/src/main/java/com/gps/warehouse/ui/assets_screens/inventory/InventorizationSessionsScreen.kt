package com.gps.warehouse.ui.assets_screens.inventory

import android.annotation.SuppressLint
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.assets_dto.AssetTypeDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskParametersDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskStatusDto
import com.gps.warehouse.data.remote.assets_dto.SapAssetClassDto
import com.gps.warehouse.data.remote.gps_dto.PermissionDepartmentDto
import com.gps.warehouse.ui.AssetViewModel
import com.gps.warehouse.ui.MainViewModel
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.formatIsoToReadable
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
    val context = LocalContext.current

    val inventorizationSessions by assetViewModel.inventorizationSessions.collectAsState()
    val assetTypes by assetViewModel.assetTypes.collectAsState()
    val assetClasses by assetViewModel.assetClasses.collectAsState()
    val assetClassesUiState by assetViewModel.assetClassesUiState.collectAsState()
    val inventorizationUiState by assetViewModel.inventorizationUiState.collectAsState()
    val permissionDepartments by mainViewModel.permissionDepartments.collectAsState()
    // Статусы созданных сессий
    val taskStatus by assetViewModel.creationTaskStatus.collectAsState()
    var showProgressDialog by remember { mutableStateOf(false) }

    // Состояния для пагинации
    val hasNext by assetViewModel.sessionsHasNext.collectAsState()
    val isAppending by assetViewModel.isAppendingSessions.collectAsState()
    val currentPage by assetViewModel.sessionsCurrentPage.collectAsState()

    // Автоматически показываем диалог, если задача запущена и еще не завершена
    LaunchedEffect(taskStatus) {
        if (taskStatus != null && taskStatus?.status != "completed" && taskStatus?.status != "failed") {
            showProgressDialog = true
        }
    }

    LaunchedEffect(Unit) {
        assetViewModel.loadAssetTypes()
        assetViewModel.loadAssetClasses()
        assetViewModel.loadInventorizationSessions()
        mainViewModel.loadPermissionDepartments()
        assetViewModel.checkLatestTaskStatus()
    }

    var showCreateDialog by remember { mutableStateOf(false) }

    // === НОВЫЕ множественные выборы ===
    var selectedAssetTypeIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedDepartmentCodes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedMaterialClasses by remember { mutableStateOf<Set<String>>(emptySet()) }

    // === Состояние создания сессии (для спиннера/ошибки) ===
    var isCreating by remember { mutableStateOf(false) }

    InventorizationSessionsContent(
        sessions = inventorizationSessions,
        assetTypes = assetTypes,
        assetClasses = assetClasses,
        assetClassesUiState = assetClassesUiState,
        permissionDepartments = permissionDepartments,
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
        onRefreshCheckLastStatus = {
            assetViewModel.checkLatestTaskStatus()
        },
        onShowProgressDialog = { showProgressDialog = true },
        onHideProgressDialog = { showProgressDialog = false },
        onSessionClick = { sessionId, isCompleted ->
            navController.navigate("inventorization_items/$sessionId/$isCompleted")
        },
        onShowCreateDialogChange = { showCreateDialog = it },
        onSelectedAssetTypeIdsChange = { selectedAssetTypeIds = it },
        onSelectedDepartmentCodesChange = { selectedDepartmentCodes = it },
        onSelectedMaterialClassesChange = { selectedMaterialClasses = it },
        onCreateSession = { assetTypeIds, departmentCodes, materialClasses, startDate, endDate ->
            isCreating = true
            assetViewModel.startInventorizationSession(
                assetTypeIds = assetTypeIds,
                departmentCodes = departmentCodes,
                materialClasses = materialClasses,
                startDate = startDate,
                endDate = endDate,
                onSuccess = { message ->  // ← ИЗМЕНЯЕМ: теперь получаем message
                    isCreating = false
                    showCreateDialog = false
                    // Сбрасываем выбор
                    selectedAssetTypeIds = emptySet()
                    selectedDepartmentCodes = emptySet()
                    selectedMaterialClasses = emptySet()
                    // Показываем Toast с сообщением от сервера
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                },
                onError = { error ->  // ← ИЗМЕНЯЕМ: показываем ошибку в Toast
                    isCreating = false
                    Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                }
            )
        },
        onLoadMore = {
            if (!isAppending && hasNext) {
                assetViewModel.loadInventorizationSessions(page = currentPage + 1, append = true)
            }
        },
        onRetry = {
            assetViewModel.loadInventorizationSessions()
            assetViewModel.loadAssetClasses()
        },
        onBackClick = { navController.popBackStack() }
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
    permissionDepartments: List<PermissionDepartmentDto>,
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
    onSessionClick: (sessionId: Int, isCompleted: Boolean) -> Unit,
    onShowCreateDialogChange: (Boolean) -> Unit,
    onSelectedAssetTypeIdsChange: (Set<Int>) -> Unit,
    onSelectedDepartmentCodesChange: (Set<String>) -> Unit,
    onSelectedMaterialClassesChange: (Set<String>) -> Unit,
    onCreateSession: (
        assetTypeIds: List<Int>?,
        departmentCodes: List<String>?,
        materialClasses: List<String>?,
        startDate: String?,
        endDate: String?
    ) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    // Триггер автоподгрузки при приближении к концу списка
    LaunchedEffect(listState, hasNext, isAppending) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) return@snapshotFlow false

            val lastVisibleItem = visibleItems.last()
            val totalItems = layoutInfo.totalItemsCount

            // Триггерим за 3 элемента до конца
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
                    // Кнопка рендерится ВСЕГДА, независимо от taskStatus
                    IconButton(onClick = {
                        // 1. Сначала запрашиваем актуальный статус с сервера
                        onRefreshCheckLastStatus()
                        // 2. Открываем диалог (он покажет новый статус или ничего, если задач нет)
                        onShowProgressDialog()
                    }) {
                        // Безопасное получение статуса с fallback на "sync"
                        val currentStatus = taskStatus?.status
                        val icon = when (currentStatus) {
                            "completed" -> Icons.Default.CheckCircle
                            "failed" -> Icons.Default.Error
                            else -> Icons.Default.Sync
                        }
                        val tint = when (currentStatus) {
                            "completed" -> Color(0, 150, 0, 255)
                            "failed" -> Color.Red
                            else -> MaterialTheme.colorScheme.primary
                        }

                        // Используем Box для корректного позиционирования Badge поверх иконки
                        Box(modifier = Modifier.size(24.dp)) {
                            Icon(
                                icon,
                                contentDescription = "Статус создания",
                                tint = tint,
                                modifier = Modifier.align(Alignment.Center)
                            )

                            // Индикатор (badge), показывается только если задача в процессе
                            if (currentStatus == "processing" || currentStatus == "pending") {
                                Badge(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.TopEnd)
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onShowCreateDialogChange(true) },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Новая сессия")
            }
        }
    ) { paddingValues ->
        when (uiState) {
            is AssetViewModel.InventorizationUiState.Loading -> {
                SplashLoadingScreen()
            }

            is AssetViewModel.InventorizationUiState.SessionsLoaded -> {
                val items = sessions.orEmpty()
                if (items.isEmpty()) {
                    EmptySessionsState(modifier = Modifier.padding(paddingValues))
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items, key = { it.sessionId }) { session ->
                            SessionCard(
                                session = session,
                                onClick = {
                                    val isCompleted = session.status == "completed"
                                    onSessionClick(session.sessionId, isCompleted)
                                }
                            )
                        }

                        // Индикатор подгрузки внизу списка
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
                    modifier = Modifier.padding(paddingValues)
                )
            }

            else -> {
                SplashLoadingScreen()
            }
        }

        // === ВЫЗОВ ДИАЛОГА ПРОГРЕССА ===
        if (showProgressDialog && taskStatus != null) {
            InventorizationProgressDialog(
                taskStatus = taskStatus,
                onDismiss = {
                    onHideProgressDialog()
                },
                onRefresh = {
//                    assetViewModel.checkLatestTaskStatus()
                    onRefreshCheckLastStatus()
                },
                onSessionClick = { sessionId ->
                    onHideProgressDialog() // Закрываем диалог
                    onSessionClick(sessionId, false) // Переходим к сессии (используем ваш существующий колбэк)
                }
            )
        }
    }

    // Диалог создания сессии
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
            onCreateSession = { assetTypeIds, departmentCodes, materialClasses, start, end ->
                onCreateSession(assetTypeIds, departmentCodes, materialClasses, start, end)
            },
            onRetry = { onRetry }
        )
    }
}

// ==================== ДИАЛОГ ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInventorySessionDialog(
    assetTypes: List<AssetTypeDto>,
    selectedAssetTypeIds: Set<Int>,
    assetClasses: List<SapAssetClassDto>,
    assetClassesUiState: AssetViewModel.AssetClassesUiState,
    permissionDepartments: List<PermissionDepartmentDto>,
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
        endDate: String?
    ) -> Unit,
    onRetry: () -> Unit,
) {
    // Активная вкладка (0 = Типы активов, 1 = Департаменты, 2 = Классы)
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Департаменты", "Классы SAP", "Типы активов")

    // Даты/время
    var startDateTimeMillis by remember { mutableStateOf<Long?>(null) }
    var endDateTimeMillis by remember { mutableStateOf<Long?>(null) }
    val startTimePickerState = rememberTimePickerState()
    val endTimePickerState = rememberTimePickerState()

    // Видимость пикеров
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    // Только департаменты с правом записи
    val writableDepartments = permissionDepartments.filter { it.write }

    @SuppressLint("DefaultLocale")
    fun formatToIso(dateMillis: Long?, hour: Int, minute: Int): String? {
        if (dateMillis == null) return null
        val instant = Instant.ofEpochMilli(dateMillis)
        val zdt = instant.atZone(ZoneOffset.UTC)
        return String.format(
            "%04d-%02d-%02dT%02d:%02d",
            zdt.year, zdt.monthValue, zdt.dayOfMonth, hour, minute
        )
    }

    @SuppressLint("DefaultLocale")
    fun getDisplayText(dateMillis: Long?, timeState: TimePickerState): String {
        if (dateMillis == null) return "Не выбрано"
        val instant = Instant.ofEpochMilli(dateMillis)
        val zdt = instant.atZone(ZoneOffset.UTC)
        val dateStr = zdt.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
        val timeStr = String.format("%02d:%02d", timeState.hour, timeState.minute)
        return "$dateStr, $timeStr"
    }

    // Валидация дат
    val startFullMillis =
        remember(startDateTimeMillis, startTimePickerState.hour, startTimePickerState.minute) {
            toDateTimeMillis(
                startDateTimeMillis,
                startTimePickerState.hour,
                startTimePickerState.minute
            )
        }
    val endFullMillis =
        remember(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute) {
            toDateTimeMillis(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute)
        }
    val isEndBeforeStart =
        startFullMillis != null && endFullMillis != null && endFullMillis < startFullMillis
    val isDateRangeValid = startFullMillis != null && endFullMillis != null && !isEndBeforeStart

    // Что выбрано — хотя бы что-то одно должно быть
    val hasAnySelection = selectedAssetTypeIds.isNotEmpty() ||
            selectedDepartmentCodes.isNotEmpty() ||
            selectedMaterialClasses.isNotEmpty()

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        onDismissRequest = { if (!isCreating) onDismiss() },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.AddBox,
                    null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Новая инвентаризация", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ================= ВКЛАДКИ =================
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = TabRowDefaults.secondaryContentColor,
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { if (!isCreating) selectedTabIndex = index },
                            text = {
                                Text(
                                    modifier = Modifier.fillMaxWidth(),
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        )
                    }
                }

                // ================= КОНТЕНТ ВКЛАДОК =================
                when (selectedTabIndex) {
                    // ============ ДЕПАРТАМЕНТЫ ============
                    0 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (writableDepartments.isEmpty()) {
                                Text(
                                    "Нет доступных департаментов с правом записи",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                val allDeptCodes = writableDepartments
                                    .mapNotNull { it.departmentCode }
                                    .toSet()

                                SelectionButtonsRow(
                                    total = allDeptCodes.size,
                                    selected = selectedDepartmentCodes.size,
                                    enabled = !isCreating,
                                    onSelectAll = {
                                        onSelectedDepartmentCodesChange(allDeptCodes)
                                    },
                                    onClearAll = {
                                        onSelectedDepartmentCodesChange(emptySet())
                                    }
                                )

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    writableDepartments.forEach { dept ->
                                        val code = dept.departmentCode ?: return@forEach
                                        val isSelected = selectedDepartmentCodes.contains(code)
                                        FilterChip(
                                            modifier = Modifier.fillMaxWidth(),
                                            selected = isSelected,
                                            enabled = !isCreating,
                                            onClick = {
                                                val newSet = if (isSelected) {
                                                    selectedDepartmentCodes - code
                                                } else {
                                                    selectedDepartmentCodes + code
                                                }
                                                onSelectedDepartmentCodesChange(newSet)
                                            },
                                            label = { Text("$code - ${dept.nameGroup ?: dept.department}") },
                                            leadingIcon = if (isSelected) {
                                                {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        null,
                                                        Modifier.size(16.dp)
                                                    )
                                                }
                                            } else null
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ============ КЛАССЫ SAP ============
                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (assetClassesUiState) {
                                is AssetViewModel.AssetClassesUiState.Loading -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                    }
                                }

                                is AssetViewModel.AssetClassesUiState.Error -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "Ошибка загрузки классов: ${assetClassesUiState.message}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        OutlinedButton(
                                            onClick = { onRetry() },
                                            enabled = !isCreating
                                        ) {
                                            Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Повторить")
                                        }
                                    }
                                }

                                else -> {
                                    if (assetClasses.isEmpty()) {
                                        Text(
                                            text = "Классы SAP не найдены",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )
                                    } else {
                                        val allClassCodes =
                                            assetClasses.map { it.materialClass }.toSet()

                                        SelectionButtonsRow(
                                            total = allClassCodes.size,
                                            selected = selectedMaterialClasses.size,
                                            enabled = !isCreating,
                                            onSelectAll = {
                                                onSelectedMaterialClassesChange(allClassCodes)
                                            },
                                            onClearAll = {
                                                onSelectedMaterialClassesChange(emptySet())
                                            }
                                        )

                                        Text(
                                            "Если выбрать и типы, и классы — сессии создадутся на их пересечение.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            assetClasses.forEach { cls ->
                                                val isSelected =
                                                    selectedMaterialClasses.contains(cls.materialClass)
                                                FilterChip(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    selected = isSelected,
                                                    enabled = !isCreating,
                                                    onClick = {
                                                        val newSet = if (isSelected) {
                                                            selectedMaterialClasses - cls.materialClass
                                                        } else {
                                                            selectedMaterialClasses + cls.materialClass
                                                        }
                                                        onSelectedMaterialClassesChange(newSet)
                                                    },
                                                    label = {
                                                        Text(
                                                            text = "${cls.materialClass} - ${cls.materialClassName}",
                                                        )
                                                    },
                                                    leadingIcon = if (isSelected) {
                                                        {
                                                            Icon(
                                                                Icons.Default.Check,
                                                                null,
                                                                Modifier.size(16.dp)
                                                            )
                                                        }
                                                    } else null
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ============ ТИПЫ АКТИВОВ ============
                    2 -> {
                        Column(verticalArrangement = Arrangement.Center) {
                            if (assetTypes.isEmpty()) {
                                Text(
                                    "Нет доступных типов активов!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                // «Выбрать/Снять всё»
                                SelectionButtonsRow(
                                    total = assetTypes.size,
                                    selected = selectedAssetTypeIds.size,
                                    enabled = !isCreating,
                                    onSelectAll = {
                                        onSelectedAssetTypeIdsChange(assetTypes.map { it.assetTypeId }
                                            .toSet())
                                    },
                                    onClearAll = {
                                        onSelectedAssetTypeIdsChange(emptySet())
                                    }
                                )

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    assetTypes.forEach { type ->
                                        val isSelected =
                                            selectedAssetTypeIds.contains(type.assetTypeId)
                                        FilterChip(
                                            modifier = Modifier.fillMaxWidth(),
                                            selected = isSelected,
                                            enabled = !isCreating,
                                            onClick = {
                                                val newSet = if (isSelected) {
                                                    selectedAssetTypeIds - type.assetTypeId
                                                } else {
                                                    selectedAssetTypeIds + type.assetTypeId
                                                }
                                                onSelectedAssetTypeIdsChange(newSet)
                                            },
                                            label = { Text(type.name) },
                                            leadingIcon = if (isSelected) {
                                                {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        null,
                                                        Modifier.size(16.dp)
                                                    )
                                                }
                                            } else null,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                // ================= ДАТЫ И ВРЕМЯ =================
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Период инвентаризации:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = getDisplayText(startDateTimeMillis, startTimePickerState),
                        onValueChange = {},
                        readOnly = true,
                        enabled = !isCreating,
                        label = { Text("Начало") },
                        trailingIcon = {
                            IconButton(
                                onClick = { showStartDatePicker = true },
                                enabled = !isCreating
                            ) {
                                Icon(Icons.Default.CalendarToday, null, Modifier.size(20.dp))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        isError = isEndBeforeStart,
                    )

                    OutlinedTextField(
                        value = getDisplayText(endDateTimeMillis, endTimePickerState),
                        onValueChange = {},
                        readOnly = true,
                        enabled = !isCreating,
                        label = { Text("Окончание") },
                        trailingIcon = {
                            IconButton(
                                onClick = { showEndDatePicker = true },
                                enabled = !isCreating
                            ) {
                                Icon(Icons.Default.CalendarToday, null, Modifier.size(20.dp))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        isError = isEndBeforeStart,
                    )

                    if (isEndBeforeStart) {
                        Text(
                            text = "Дата окончания не может быть раньше даты начала",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isDateRangeValid || !hasAnySelection || isCreating) return@Button
                    onCreateSession(
                        selectedAssetTypeIds.toList().takeIf { it.isNotEmpty() },
                        selectedDepartmentCodes.toList().takeIf { it.isNotEmpty() },
                        selectedMaterialClasses.toList().takeIf { it.isNotEmpty() },
                        formatToIso(
                            startDateTimeMillis,
                            startTimePickerState.hour,
                            startTimePickerState.minute
                        ),
                        formatToIso(
                            endDateTimeMillis,
                            endTimePickerState.hour,
                            endTimePickerState.minute
                        )
                    )
                },
                enabled = isDateRangeValid && hasAnySelection && !isCreating
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Создание…")
                } else {
                    Text("Создать")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isCreating
            ) { Text("Отмена") }
        }
    )

    // ================= ПИКЕРЫ ДАТ И ВРЕМЕНИ =================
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
            dismissButton = {
                TextButton(onClick = {
                    showStartDatePicker = false
                }) { Text("Отмена") }
            }
        ) { DatePicker(state = state) }
    }

    if (showStartTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showStartTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showStartTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showStartTimePicker = false
                }) { Text("Отмена") }
            }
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
            dismissButton = {
                TextButton(onClick = {
                    showEndDatePicker = false
                }) { Text("Отмена") }
            }
        ) { DatePicker(state = state) }
    }

    if (showEndTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showEndTimePicker = false },
            confirmButton = { TextButton(onClick = { showEndTimePicker = false }) { Text("OK") } },
            dismissButton = {
                TextButton(onClick = {
                    showEndTimePicker = false
                }) { Text("Отмена") }
            }
        ) { TimePicker(state = endTimePickerState) }
    }
}


// ==================== НОВЫЙ ДИАЛОГ ПРОГРЕССА ====================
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
    val assetTypeIds = taskStatus.parameters?.assetTypeIds?.joinToString(", ")?.takeIf { it.isNotBlank() }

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

                        if (!assetTypeIds.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Типы: $assetTypeIds", style = MaterialTheme.typography.bodySmall)
                            }
                        }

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
//                                taskStatus.createdSessionIds.take(20).forEach { sessionId ->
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
//                                if (taskStatus.createdSessionIds.size > 20) {
//                                    Surface(
//                                        shape = RoundedCornerShape(16.dp),
//                                        color = MaterialTheme.colorScheme.surfaceVariant,
//                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
//                                    ) {
//                                        Text(
//                                            text = "+${taskStatus.createdSessionIds.size - 10}",
//                                            style = MaterialTheme.typography.labelMedium,
//                                            modifier = Modifier.padding(horizontal = 4.dp)
//                                        )
//                                    }
//                                }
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

/**
 * Строка с кнопкой "Выбрать всё" / "Снять всё" + счётчик выбранных.
 *
 * Показывает:
 *  - "Выбрать всё (N)" — если выбрано не всё
 *  - "Снять всё (N)" — если выбрано всё
 *  - "Выбрано: X из N" — справа от кнопки, мелким шрифтом
 */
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
            onClick = {
                if (isAllSelected) onClearAll() else onSelectAll()
            },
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

/** Собирает дату + время в epoch millis (UTC). */
private fun toDateTimeMillis(
    dateMillis: Long?,
    hour: Int,
    minute: Int
): Long? {
    if (dateMillis == null) return null
    val instant = Instant.ofEpochMilli(dateMillis)
    val zdt = instant.atZone(ZoneOffset.UTC)
        .withHour(hour)
        .withMinute(minute)
        .withSecond(0)
        .withNano(0)
    return zdt.toInstant().toEpochMilli()
}

// ==================== ВСПОМОГАТЕЛЬНЫЕ COMPOSABLES ====================
@Composable
private fun EmptySessionsState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.Inventory2,
                null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Нет активных сессий",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SessionCard(session: InventorizationSessionDto, onClick: () -> Unit) {
    // Парсим asset_type_name один раз
    val parsed = remember(session.assetTypeName) {
        parseAssetTypeName(session.assetTypeName)
    }

    // === Цвета и иконки по статусу ===
    val (statusContainer, statusContent, statusIcon) = when (session.status) {
        "pending" -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.outline,
            Icons.Default.Pending
        )

        "in_progress" -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Default.Sync
        )

        "completed" -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Default.CheckCircle
        )

        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Inventory2
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {

            // ==================== ШАПКА ====================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = statusContent
                        )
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
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusContainer
                ) {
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
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
            Spacer(Modifier.height(10.dp))

            // ==================== БЛОК: Департамент / Класс / Тип ====================
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {

                // Департамент (+ код)
                CompactInfoRow(
                    icon = Icons.Outlined.AccountTree,
                    label = "Департамент",
                    value = buildString {
                        val name = parsed.departmentName?.takeIf { it.isNotBlank() }
                        val code = parsed.departmentCode?.takeIf { it.isNotBlank() }
                        when {
                            name != null && code != null -> append("$name ($code)")
                            name != null -> append(name)
                            code != null -> append(code)
                            else -> append("—")
                        }
                    }
                )

                // Класс (+ код)
                CompactInfoRow(
                    icon = Icons.AutoMirrored.Filled.Label,
                    label = "Класс",
                    value = buildString {
                        val name = parsed.className?.takeIf { it.isNotBlank() }
                        val code = parsed.classCode?.takeIf { it.isNotBlank() }
                        when {
                            name != null && code != null -> append("$name ($code)")
                            name != null -> append(name)
                            code != null -> append(code)
                            else -> append("—")
                        }
                    }
                )

                // Тип
                CompactInfoRow(
                    icon = Icons.Outlined.Category,
                    label = "Тип",
                    value = parsed.typeName?.takeIf { it.isNotBlank() } ?: "—"
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
            Spacer(Modifier.height(10.dp))

            // ==================== НИЗ: Даты слева + стрелка справа ====================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "с ${session.startDate?.formatIsoToReadable() ?: "—"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Event,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "по ${session.endDate?.formatIsoToReadable() ?: "—"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = "Открыть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }
}


// Ниже написана логика парсинга департамента, класса и типа инвентаризации
data class ParsedAssetTypeInfo(
    val departmentName: String? = null,
    val departmentCode: String? = null,
    val className: String? = null,
    val classCode: String? = null,
    val typeName: String? = null,
) {
    val hasAny: Boolean
        get() = !departmentName.isNullOrBlank() ||
                !departmentCode.isNullOrBlank() ||
                !className.isNullOrBlank() ||
                !classCode.isNullOrBlank() ||
                !typeName.isNullOrBlank()
}

/**
 * Парсит строку вида:
 * "Департамент: X | Код департамента: Y | Класс: A: B | Код класса: Z | Тип: T"
 *
 * Правила:
 * - Разделитель фрагментов — `|`.
 * - Фрагмент `<key>: <value>` — делим по ПЕРВОМУ `:`, чтобы сохранить `:` внутри `value`.
 * - Ключи сопоставляются по нормализованному виду (lowercase + trim).
 */
fun parseAssetTypeName(raw: String?): ParsedAssetTypeInfo {
    if (raw.isNullOrBlank()) return ParsedAssetTypeInfo()

    var departmentName: String? = null
    var departmentCode: String? = null
    var className: String? = null
    var classCode: String? = null
    var typeName: String? = null

    raw.split("|").forEach { fragment ->
        val trimmed = fragment.trim()
        if (trimmed.isEmpty()) return@forEach

        // Делим по ПЕРВОМУ ':', чтобы сохранить ':' внутри value
        val colonIndex = trimmed.indexOf(':')
        if (colonIndex <= 0) return@forEach

        val key = trimmed.substring(0, colonIndex).trim().lowercase()
        val value = trimmed.substring(colonIndex + 1).trim().takeIf { it.isNotEmpty() }

        when (key) {
            "департамент" -> departmentName = value
            "код департамента" -> departmentCode = value
            "класс" -> className = value
            "код класса" -> classCode = value
            "тип" -> typeName = value
        }
    }

    return ParsedAssetTypeInfo(
        departmentName = departmentName,
        departmentCode = departmentCode,
        className = className,
        classCode = classCode,
        typeName = typeName,
    )
}

@Composable
private fun CompactInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top   // верхнее выравнивание, а не Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier
                .size(18.dp)
                .padding(top = 2.dp)   // визуально центрируем иконку по первой строке label
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
                // без maxLines / overflow — текст переносится на нужное кол-во строк
            )
        }
    }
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
@PreviewLightDark
@Composable
private fun InventorizationSessionsContentPreview_Loaded() {
    val mockSessions = listOf(
        InventorizationSessionDto(
            sessionId = 1,
            assetTypeId = null,
            departmentCodes = null,
            assetTypeName = "Департамент: Группа поддержки производства | Код департамента: RU01050020 | Класс: МБП: Оргтехника в эксплуатации ОХР | Код класса: R1006000 | Тип: Без типа",
            assetTypeEnName = "computers",
            status = "pending",
            statusRu = "В ожидании",
            createdAt = "2026-07-23T08:59:53.158615Z",
            startDate = "2026-07-23T08:59:53.158615Z",
            endDate = "2026-07-30T08:59:53.158615Z",
            createdBy = "0000015370",
            createdByFullName = "ФИО"
        ),
        InventorizationSessionDto(
            sessionId = 2,
            assetTypeId = null,
            departmentCodes = null,
            assetTypeName = "Департамент: RU10050020 | Тип: Без типа",
            assetTypeEnName = "without_type",
            status = "in_progress",
            statusRu = "В работе",
            createdAt = "2026-07-23T08:59:53.158615Z",
            startDate = "2026-07-23T08:59:53.158615Z",
            endDate = "2026-07-30T08:59:53.158615Z",
            createdBy = "0000015370",
            createdByFullName = "ФИО"
        ),
    )
    MaterialTheme {
        Surface {
            InventorizationSessionsContent(
                sessions = mockSessions,
                assetTypes = listOf(
                    AssetTypeDto(
                        1,
                        "Компьютеры",
                        "computers",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    ),
                    AssetTypeDto(
                        13,
                        "Без типа",
                        "without_type",
                        null,
                        "2026-07-06T07:18:41.873769",
                        null
                    )
                ),
                assetClasses = emptyList(),
                assetClassesUiState = AssetViewModel.AssetClassesUiState.Idle,
                permissionDepartments = listOf(
                    PermissionDepartmentDto(
                        department = "RDC",
                        nameGroup = "Активы RDC",
                        departmentCode = "RU10050099",
                        read = true,
                        write = true
                    ),
                    PermissionDepartmentDto(
                        department = "MSG",
                        nameGroup = "Активы MSG",
                        departmentCode = "RU10050020",
                        read = true,
                        write = true
                    )
                ),
                uiState = AssetViewModel.InventorizationUiState.SessionsLoaded(mockSessions),
                showCreateDialog = false,
                selectedAssetTypeIds = emptySet(),
                selectedDepartmentCodes = emptySet(),
                selectedMaterialClasses = emptySet(),
                isCreating = false,
                hasNext = true,
                isAppending = true,
                taskStatus = InventorizationTaskStatusDto(
                    taskId = "ab0556bf-be2a-4db4-8494-ace0d219ad81",
                    employeeId = "0000015370",
                    status = "pending", // completed failed processing pending
                    totalSessionsToCreate = 7,
                    createdSessionsCount = 7,
                    emptySessionsCount = 3,
                    progressPercent = 100,
                    createdSessionIds = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10),
                    errorMessage = null,
                    parameters = InventorizationTaskParametersDto(
                        assetTypeIds = listOf(1, 2, 3, 4, 5),
                        departmentCodes = listOf("RU01050099", "RU01050019"),
                        materialClasses = listOf(),
                        startDate = "2026-12-20 12:21:43",
                        endDate = "2027-12-20 12:21:43",
                    ),
                    createdAt = "2026-12-20 12:21:40",
                    updatedAt = "2026-12-20 12:23:36",
                ),
                onShowProgressDialog = {},
                onHideProgressDialog = {},
                onRefreshCheckLastStatus = {},
                onSessionClick = { _, _ -> },
                onShowCreateDialogChange = {},
                onSelectedAssetTypeIdsChange = {},
                onSelectedDepartmentCodesChange = {},
                onSelectedMaterialClassesChange = {},
                onCreateSession = { _, _, _, _, _ -> },
                onLoadMore = {},
                onRetry = {},
                showProgressDialog = true,
                onBackClick = {},
            )
        }
    }
}

@Preview(device = "spec:width=1080px,height=2740px,dpi=440")
@Composable
private fun CreateInventorySessionDialogPreview() {
    MaterialTheme {
        CreateInventorySessionDialog(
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
                    "MES оборудование",
                    "mes",
                    null,
                    "2026-07-06T07:18:41.873769",
                    null
                ),
                AssetTypeDto(
                    3,
                    "Расходные материалы",
                    "supplies",
                    null,
                    "2026-07-06T07:18:41.873769",
                    null
                ),
                AssetTypeDto(
                    7,
                    "Сетевое оборудование",
                    "network",
                    null,
                    "2026-07-06T07:18:41.873769",
                    null
                ),
                AssetTypeDto(
                    8,
                    "Печатное оборудование",
                    "printing",
                    null,
                    "2026-07-06T07:21:39.334371",
                    null
                ),
            ),
            permissionDepartments = listOf(
                PermissionDepartmentDto(
                    department = "RDC",
                    nameGroup = "Активы RDC",
                    departmentCode = "RU01050099",
                    read = true,
                    write = true
                ),
                PermissionDepartmentDto(
                    department = "MSG",
//                    nameGroup = "Активы MSG",
                    nameGroup = null,
                    departmentCode = "RU01050020",
                    read = true,
                    write = true
                ),
                PermissionDepartmentDto(
                    department = null,
                    nameGroup = "Активы (только чтение)",
                    departmentCode = "RU01000098",
                    read = true,
                    write = false
                )
            ),
            selectedAssetTypeIds = setOf(1, 2),
            selectedDepartmentCodes = setOf("RU01050099", "RU01050020"),
            isCreating = false,
            onDismiss = {},
            assetClasses = listOf(
                SapAssetClassDto(
                    materialClass = "R1006000",
                    materialClassName = "МБП: Оргтехника в эксплуатации ОХР",
                    materialClassShort = "МБП: ОвЭОХР",
                    language = "R"
                ),
                SapAssetClassDto(
                    materialClass = "R1009000",
                    materialClassName = "МБП: Малоценное имущество в эксплуатации",
                    materialClassShort = "МБП: МИвЭ",
                    language = "R"
                ),
                SapAssetClassDto(
                    materialClass = "R1011000 ",
                    materialClassName = "СИЗ: Спецодежда и СИЗ > 100 000 и > 12 мес.",
                    materialClassShort = "СИЗ",
                    language = "R"
                ),
            ),
            assetClassesUiState = AssetViewModel.AssetClassesUiState.Idle,
            selectedMaterialClasses = setOf("R1006000", "R1009000"),
            onSelectedMaterialClassesChange = {},
            onSelectedAssetTypeIdsChange = {},
            onSelectedDepartmentCodesChange = {},
            onCreateSession = { _, _, _, _, _ -> },
            onRetry = {}
        )
    }
}