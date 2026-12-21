package com.gps.warehouse.ui.assets_screens.inventory

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Inventory
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.room.util.TableInfo
import androidx.work.WorkManager
import com.gps.warehouse.data.remote.assets_dto.InventorizationItemDto
import com.gps.warehouse.ui.AssetViewModel
import com.gps.warehouse.ui.viewmodels.MainViewModel
import com.gps.warehouse.ui.components.CameraScanButton
import com.gps.warehouse.ui.components.CameraScannerDialog
import com.gps.warehouse.ui.components.EditNoteDialog
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SapBadge
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.InventoryQrParser
import com.gps.warehouse.utils.NetworkMonitor
import com.gps.warehouse.utils.ScannerManager
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "INVENTORY_SCREEN"

// ==================== SCREEN: Логика + Навигация ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventorizationItemsScreen(
    sessionId: Int,
    isCompleted: Boolean,
    highlightInventorizationId: Int? = null,
    navController: NavHostController,
    assetViewModel: AssetViewModel,
    mainViewModel: MainViewModel
) {
    val uiState by assetViewModel.inventorizationItemsUiState.collectAsState()

    val pendingActionsCount by assetViewModel.pendingActionsCount.collectAsState()
    // Получаем количество только для ТЕКУЩЕЙ сессии
    val currentSessionPendingCount by assetViewModel.currentSessionPendingCount.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scannerManager = remember { ScannerManager(context) }
    val focusManager = LocalFocusManager.current
    val quantityFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val workManager = WorkManager.getInstance(context)

    // Индикатор серверного поиска при сканировании
    var isSearching by remember { mutableStateOf(false) }
    var isSavingFact by remember { mutableStateOf(false) }
    var isCompleting by remember { mutableStateOf(false) }

    val cameraScanEnabled by mainViewModel.cameraScanEnabled.collectAsState()
    var showCameraDialog by remember { mutableStateOf(false) }
    var selectedAsset by remember { mutableStateOf<InventorizationItemDto?>(null) }
    var inputQty by remember { mutableStateOf("") }
    var showCompleteDialog by remember { mutableStateOf(false) }

    // === Состояние для диалога редактирования примечания ===
    var noteDialogItem by remember { mutableStateOf<InventorizationItemDto?>(null) }
    var isSavingNote by remember { mutableStateOf(false) }

    // ID элемента, который нужно выделить ПОСЛЕ перезагрузки списка
    // (когда отсканированный актив скрыт фильтрами или на другой странице)
    var pendingSelectAssetId by remember { mutableStateOf<Int?>(highlightInventorizationId) }

    // === ФИЛЬТРЫ ===
    var searchQuery by remember { mutableStateOf("") }
    var inventoryId by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf("") }
    var materialId by remember { mutableStateOf("") }
    var isCheckedFilter by remember { mutableStateOf<String?>(null) }   // null | "checked" | "not_checked"
    var isFiltersExpanded by remember { mutableStateOf(false) }
    var hasPendingSyncFilter by remember { mutableStateOf<Boolean?>(null) } // null | true

    // === ПАГИНАЦИЯ ===
    var currentPage by remember { mutableIntStateOf(1) }
    var isRequestInFlight by remember { mutableStateOf(false) }

    // Статус сети
    val isOnline by mainViewModel.isOnline.collectAsState()

    Log.d(TAG, "isCompleted = $isCompleted")

    // === ХЕЛПЕР: сброс всех фильтров ===
    fun resetAllFilters() {
        Log.d(TAG, "resetAllFilters()")
        searchQuery = ""
        inventoryId = ""
        serialNumber = ""
        materialId = ""
        isCheckedFilter = null
        currentPage = 1
        hasPendingSyncFilter = null
    }

    // === Выделение / снятие выделения элемента ===
    fun toggleSelection(item: InventorizationItemDto) {
        if (selectedAsset?.inventorizationId == item.inventorizationId) {
            selectedAsset = null
            focusManager.clearFocus()
        } else {
            selectedAsset = item
            inputQty = item.quantityFact?.toString() ?: ""
        }
    }

    // ==================== СКАНЕР: обработка ====================
    fun processScannedData(scannedData: String) {
        if (scannedData.isEmpty()) return
        if (isSavingFact) {
            Toast.makeText(context, "Идёт сохранение, подождите...", Toast.LENGTH_SHORT).show()
            return
        }
        if (isCompleted) {
            Toast.makeText(
                context,
                "Инвентаризация завершена. Изменения невозможны.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val scannedValue = InventoryQrParser.parseAny(scannedData)
        if (scannedValue == null) {
            Toast.makeText(context, "Не удалось распознать QR-код", Toast.LENGTH_SHORT).show()
            return
        }

        Log.d(TAG, "processScannedData: scannedValue=$scannedValue")

        val currentState = uiState
        if (currentState !is AssetViewModel.AssetUiState.InventorizationItemsLoaded) {
            Toast.makeText(context, "Список активов ещё не загружен", Toast.LENGTH_SHORT).show()
            return
        }

        // === 1. Быстрый локальный поиск в ТЕКУЩЕМ списке (UI) ===
        val foundLocally = currentState.items.find {
            (it.assetId != null && it.assetId.toString() == scannedValue) ||
                    (it.materialId != null && it.materialId.equals(
                        scannedValue,
                        ignoreCase = true
                    )) ||
                    (it.materialId != null && it.materialId.equals(
                        "0${scannedValue}0000",
                        ignoreCase = true
                    )) ||
                    it.serialNumber.equals(scannedValue, ignoreCase = true) ||
                    it.serialNumber.equals(scannedValue.takeLast(18), ignoreCase = true) ||
                    it.inventoryId.equals(scannedValue, ignoreCase = true) ||
                    it.inventoryId.equals("0$scannedValue", ignoreCase = true) ||
                    it.inventoryId.equals("1$scannedValue", ignoreCase = true)
        }

        if (foundLocally != null) {
            Log.d(
                TAG,
                "processScannedData: найден локально inventorizationId=${foundLocally.inventorizationId}"
            )
            toggleSelection(foundLocally)
            return
        }

        // === 2. Локально не нашли — ищем в Room (полная база сессии) ===
        scope.launch {
            val foundInRoom = assetViewModel.findAssetInSession(sessionId.toString(), scannedValue)
            if (foundInRoom != null) {
                // Нашли в Room — конвертируем в DTO и выделяем
                val dto = assetViewModel.assetEntityToDto(foundInRoom)
                toggleSelection(dto)
                return@launch
            }

            // === 3. Не нашли в Room — fallback на сервер (если онлайн) ===
            // Проверяем наличие сети перед запросом
            if (!mainViewModel.isCurrentlyConnected()) {
                Toast.makeText(
                    context,
                    "Актив не найден локально. Нет подключения к сети.",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            isSearching = true
            try {
                val (foundAssetDto, usedValue) = assetViewModel.findAssetByScanValue(scannedValue)

                if (foundAssetDto == null) {
                    Toast.makeText(
                        context,
                        "Актив '$scannedValue' не найден в системе",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                // Ищем строку инвентаризации в этой сессии по найденному активу
                val foundItem = assetViewModel.findInventorizationItemByAsset(
                    sessionId = sessionId,
                    asset = foundAssetDto,
                    usedValue = usedValue
                )

                if (foundItem == null) {
                    Toast.makeText(
                        context,
                        "Актив '${foundAssetDto.name ?: scannedValue}' не входит в эту сессию",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                // Элемент найден на сервере и относится к сессии.
                // Проверяем, виден ли он в текущем UI-списке (может быть скрыт фильтрами)
                val inCurrentList = currentState.items.any {
                    it.inventorizationId == foundItem.inventorizationId
                }

                if (inCurrentList) {
                    // Уже в списке — просто выделяем
                    toggleSelection(foundItem)
                } else {
                    // Элемент есть в сессии, но скрыт фильтрами или на другой странице.
                    // Автоматически применяем фильтры, чтобы пользователь его увидел.
                    Toast.makeText(
                        context,
                        "Актив найден. Применяем фильтры...",
                        Toast.LENGTH_SHORT
                    ).show()

                    // Сбрасываем остальные фильтры и ставим один точный
                    searchQuery = ""
                    serialNumber = ""
                    materialId = ""
                    isCheckedFilter = null

                    when {
                        !foundItem.inventoryId.isNullOrBlank() -> inventoryId =
                            foundItem.inventoryId

                        !foundItem.serialNumber.isNullOrBlank() -> serialNumber =
                            foundItem.serialNumber

                        !foundItem.materialId.isNullOrBlank() -> materialId = foundItem.materialId
                        else -> searchQuery = foundItem.assetName
                    }

                    pendingSelectAssetId = foundItem.inventorizationId
                    currentPage = 1 // Сброс страницы, так как фильтры изменились
                }

            } catch (e: Exception) {
                Log.e(TAG, "processScannedData: ошибка поиска на сервере", e)
                Toast.makeText(context, "Ошибка поиска: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isSearching = false
            }
        }
    }

    // ==================== Диалог камеры ====================
    if (showCameraDialog) {
        CameraScannerDialog(
            onDismiss = { showCameraDialog = false },
            onBarcodeDetected = { scannedCode ->
                processScannedData(scannedCode)
                showCameraDialog = false
            }
        )
    }

    LaunchedEffect(uiState) {
        // Если мы загрузили список активов (значит сессия активна), планируем синхронизацию
        if (uiState is AssetViewModel.AssetUiState.InventorizationItemsLoaded) {
            assetViewModel.scheduleInventorySync(workManager)

            // Опционально: можно принудительно запустить одну синхронизацию прямо сейчас,
            // если есть несохраненные действия и есть сеть
            val pendingCount = assetViewModel.pendingActionsCount.value
            if (pendingCount > 0 && mainViewModel.isCurrentlyConnected()) {
                assetViewModel.syncWithServer()
            }
        }
    }

    LaunchedEffect(sessionId) {
        val token = assetViewModel.getToken()
        if (token.isNotEmpty()) {
            assetViewModel.initializeSession(sessionId.toString(), token)
            // Подписываемся на обновления счетчика именно этой сессии
            assetViewModel.observeCurrentSessionPendingCount(sessionId.toString())
        }
    }

    // ==================== Фокус на поле ввода количества ====================
    LaunchedEffect(selectedAsset?.inventorizationId) {
        if (selectedAsset != null) {
            kotlinx.coroutines.delay(50)
            quantityFocusRequester.requestFocus()
        }
    }

    // ==================== ТСД-сканер ====================
    LaunchedEffect(Unit) {
        scannerManager.barcodeFlow.collect { scannedData ->
            processScannedData(scannedData)
        }
    }

    // Сбрасываем отложенное выделение при ручном изменении фильтров
    LaunchedEffect(
        searchQuery,
        inventoryId,
        serialNumber,
        materialId,
        isCheckedFilter,
        hasPendingSyncFilter
    ) {
        if (pendingSelectAssetId != null) {
            Log.d(TAG, "Manual filter change -> drop pendingSelectAssetId")
            pendingSelectAssetId = null
        }
    }

    DisposableEffect(Unit) {
        scannerManager.init()
        onDispose { scannerManager.release() }
    }

    // ==================== ЕДИНЫЙ ИСТОЧНИК ЗАПРОСОВ ====================
    LaunchedEffect(
        sessionId,
        searchQuery,
        inventoryId,
        serialNumber,
        materialId,
        isCheckedFilter,
        isOnline,
        hasPendingSyncFilter
    ) {
//        val hasFilters = !searchQuery.isBlank() ||
//                !inventoryId.isBlank() ||
//                !serialNumber.isBlank() ||
//                !materialId.isBlank() ||
//                isCheckedFilter != null
//
//        // ЛОГИКА ВЫБОРА РЕЖИМА:
//        // 1. Если есть фильтры ИЛИ нет сети -> Используем мощный оффлайн-поиск по Room
//        // 2. Если нет фильтров И есть сеть -> Можно использовать старую пагинацию (опционально)
//
//        if (hasFilters || !isOnline) {
//            assetViewModel.loadInventorizationItemsWithOfflineSupport(
//                sessionId = sessionId.toString(),
//                name = searchQuery.takeIf { it.isNotBlank() },
//                inventoryId = inventoryId.takeIf { it.isNotBlank() },
//                serialNumber = serialNumber.takeIf { it.isNotBlank() },
//                materialId = materialId.takeIf { it.isNotBlank() },
//                isChecked = isCheckedFilter,
//                hasPendingSyncFilter = hasPendingSyncFilter
//            )
//        } else {
//        ) {
        val hasTextFilters = !searchQuery.isBlank() ||
                !inventoryId.isBlank() ||
                !serialNumber.isBlank() ||
                !materialId.isBlank()

        // Если включен фильтр pending или нет сети/есть текстовые фильтры -> используем Room
        if (hasPendingSyncFilter == true || hasTextFilters || !isOnline) {
            assetViewModel.loadInventorizationItemsWithOfflineSupport(
                sessionId = sessionId.toString(),
                name = searchQuery.takeIf { it.isNotBlank() },
                inventoryId = inventoryId.takeIf { it.isNotBlank() },
                serialNumber = serialNumber.takeIf { it.isNotBlank() },
                materialId = materialId.takeIf { it.isNotBlank() },
                isChecked = isCheckedFilter,
                hasPendingSync = hasPendingSyncFilter // <-- Передаем флаг
            )
        } else {
            // Старая логика пагинации для чистого списка онлайн
            assetViewModel.loadInventorizationItems(
                sessionId = sessionId,
                page = currentPage,
                pageSize = 100,
                name = searchQuery.takeIf { it.isNotBlank() },
                inventoryId = inventoryId.takeIf { it.isNotBlank() },
                serialNumber = serialNumber.takeIf { it.isNotBlank() },
                materialId = materialId.takeIf { it.isNotBlank() },
                isChecked = isCheckedFilter,
                append = currentPage > 1,
                showCacheOnStart = currentPage == 1 &&
                        searchQuery.isBlank() &&
                        inventoryId.isBlank() &&
                        serialNumber.isBlank() &&
                        materialId.isBlank() &&
                        isCheckedFilter == null,
            )
        }
    }

    // === ЛОГИКА АВТОМАТИЧЕСКОЙ СИНХРОНИЗАЦИИ ПРИ ПОЯВЛЕНИИ СЕТИ ===
    LaunchedEffect(isOnline, pendingActionsCount) {
        // Если сеть появилась И есть что отправлять И сессия не завершена
        if (isOnline && pendingActionsCount > 0 && !isCompleted) {
            Log.d(TAG, "Network restored or pending actions detected. Starting auto-sync.")
            assetViewModel.syncWithServer()
        }
    }

    // Проверка изменения состояния сети (только для разработки)
    LaunchedEffect(isOnline) {
        Log.w(TAG, "CHECK IS ONLINE = $isOnline")
    }

    // ==================== ОТЛОЖЕННОЕ ВЫДЕЛЕНИЕ после перезагрузки списка ====================
    LaunchedEffect(uiState, pendingSelectAssetId) {
        val pendingId = pendingSelectAssetId ?: return@LaunchedEffect
        Log.d(
            TAG,
            "pendingSelect: ждём элемент inventorizationId=$pendingId, uiState=${uiState::class.simpleName}"
        )

        when (val s = uiState) {
            is AssetViewModel.AssetUiState.InventorizationItemsLoaded -> {
                val target = s.items.find { it.inventorizationId == pendingId }
                if (target != null) {
                    Log.d(TAG, "pendingSelect: элемент найден, выделяем")
                    selectedAsset = target
                    inputQty = target.quantityFact?.toString() ?: ""
                    pendingSelectAssetId = null
                } else {
                    Log.d(TAG, "pendingSelect: элемент ещё не в списке, ждём дальше")
                }
            }

            is AssetViewModel.AssetUiState.Error -> {
                Log.e(TAG, "pendingSelect: ошибка загрузки, сбрасываем pending")
                pendingSelectAssetId = null
                Toast.makeText(
                    context,
                    "Не удалось загрузить список: ${s.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }

            else -> Unit
        }
    }

    // Функция сохранения примечания
    fun saveNote(item: InventorizationItemDto, newNote: String) {
        if (isSavingNote) return
        isSavingNote = true
        assetViewModel.updateInventorizationItemNote(
            sessionId = sessionId,
            inventorizationId = item.inventorizationId,
            note = newNote,
            onSuccess = {
                isSavingNote = false
                noteDialogItem = null
                Toast.makeText(context, "Примечание сохранено", Toast.LENGTH_SHORT).show()
                // Точечно обновляем список с текущими фильтрами, чтобы подтянуть свежий note
                assetViewModel.loadInventorizationItems(
                    sessionId = sessionId,
                    page = 1,
                    pageSize = 100,
                    name = searchQuery.takeIf { it.isNotBlank() },
                    inventoryId = inventoryId.takeIf { it.isNotBlank() },
                    serialNumber = serialNumber.takeIf { it.isNotBlank() },
                    materialId = materialId.takeIf { it.isNotBlank() },
                    isChecked = isCheckedFilter,
                    append = false,
                    showCacheOnStart = false,
                )
            },
            onError = { msg ->
                isSavingNote = false
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    noteDialogItem?.let { item ->
        EditNoteDialog(
            currentNote = item.note.orEmpty(),
            isLoading = isSavingNote,
            onDismiss = { if (!isSavingNote) noteDialogItem = null },
            onSave = { newNote -> saveNote(item, newNote) }
        )
    }

    // ==================== Рендер ====================
    InventorizationItemsContent(
        sessionId = sessionId,
        uiState = uiState,
        cameraScanEnabled = cameraScanEnabled,
        onCameraScanClick = { showCameraDialog = true },
        isSavingFact = isSavingFact,
        isSearching = isSearching,
        isCompleted = isCompleted,
        selectedAsset = selectedAsset,
        inputQty = inputQty,
        showCompleteDialog = showCompleteDialog,
        quantityFocusRequester = quantityFocusRequester,

        // Фильтры
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it; currentPage = 1 },
        inventoryId = inventoryId,
        onInventoryIdChange = { inventoryId = it; currentPage = 1 },
        serialNumber = serialNumber,
        onSerialNumberChange = { serialNumber = it; currentPage = 1 },
        materialId = materialId,
        onMaterialIdChange = { materialId = it; currentPage = 1 },
        isCheckedFilter = isCheckedFilter,
        onIsCheckedFilterChange = { isCheckedFilter = it; currentPage = 1 },
        isFiltersExpanded = isFiltersExpanded,
        onToggleFilters = { isFiltersExpanded = !isFiltersExpanded },
        onResetFilters = { resetAllFilters() },
        hasPendingSyncFilter = hasPendingSyncFilter,
        onHasPendingSyncFilterChange = { newValue -> hasPendingSyncFilter = newValue },

        // Статус синхронизации
        pendingActionsCount = currentSessionPendingCount,
        isOnline = isOnline,
        onSyncClick = {
            if (isOnline && !isCompleted && currentSessionPendingCount > 0) {
                assetViewModel.syncWithServer()
            }
        },

        // Пагинация
        onLoadMore = {
            if (isSavingFact) return@InventorizationItemsContent
            val state = uiState as? AssetViewModel.AssetUiState.InventorizationItemsLoaded
                ?: return@InventorizationItemsContent
            if (!state.hasNext) return@InventorizationItemsContent
            if (isRequestInFlight) return@InventorizationItemsContent
            currentPage += 1
        },

        // Обработчики
        onQtyChange = { inputQty = it },
        onAssetSelect = { asset -> toggleSelection(asset) },
        onConfirmClick = {
            val asset = selectedAsset ?: return@InventorizationItemsContent
            val qty = inputQty.toIntOrNull() ?: return@InventorizationItemsContent
            if (qty < 0 || isSavingFact) return@InventorizationItemsContent

            isSavingFact = true
            // ВАЖНО: НЕ сбрасываем selectedAsset, НЕ очищаем фильтры
            if (isOnline) {
                Log.d(TAG, "isOnline = $isOnline")
                assetViewModel.checkInventorizationItem(
                    sessionId = sessionId,
                    assetId = asset.assetId,
                    materialId = asset.materialId,
                    quantityFact = qty,
                    onSuccess = {
                        // Check прошёл. Теперь можно перезагрузить список С ТЕКУЩИМИ ФИЛЬТРАМИ
                        // и заново выделить этот же элемент (чтобы обновилось isChecked / quantityFact)
                        pendingSelectAssetId = asset.inventorizationId
                        assetViewModel.loadInventorizationItems(
                            sessionId = sessionId,
                            page = 1,   // после /check всегда тянем первую страницу
                            pageSize = 100,
                            name = searchQuery.takeIf { it.isNotBlank() },
                            inventoryId = inventoryId.takeIf { it.isNotBlank() },
                            serialNumber = serialNumber.takeIf { it.isNotBlank() },
                            materialId = materialId.takeIf { it.isNotBlank() },
                            isChecked = isCheckedFilter,
                            append = false,
                            showCacheOnStart = false,
                        )
                        isSavingFact = false
                    },
                    onError = { msg ->
                        isSavingFact = false
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                )
            } else {
                Log.d(TAG, "not isOnline = $isOnline")
                scope.launch {
                    assetViewModel.scanItem(
                        sessionId = sessionId.toString(),
                        assetId = asset.inventorizationId.toString(),
                        materialId = asset.materialId,
                        quantityFact = qty  // передаём введённое количество
                    )
                    // Закрываем выделение карточки
                    selectedAsset = null
                    // Прекращение анимации загрузки
                    isSavingFact = false
                }
            }
        },
        onShowCompleteDialogChange = { showCompleteDialog = it },
        onCompleteSession = {
            if (isCompleting) return@InventorizationItemsContent
            isCompleting = true
            assetViewModel.completeInventorizationSession(
                sessionId = sessionId,
                onSuccess = {
                    isCompleting = false
                    showCompleteDialog = false
                    Toast.makeText(context, "Инвентаризация завершена", Toast.LENGTH_SHORT).show()
                    if (navController.previousBackStackEntry != null) {
                        navController.popBackStack()
                    }
                },
                onError = { message ->
                    isCompleting = false
                    // Показываем ошибку в диалоге (см. 3.2) + Toast
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            )
        },
        onDetailsClick = { assetId -> navController.navigate("asset_details/$assetId") },
        onRetry = {
            assetViewModel.loadInventorizationItems(
                sessionId = sessionId,
                page = currentPage,
                pageSize = 100,
                name = searchQuery.takeIf { it.isNotBlank() },
                inventoryId = inventoryId.takeIf { it.isNotBlank() },
                serialNumber = serialNumber.takeIf { it.isNotBlank() },
                materialId = materialId.takeIf { it.isNotBlank() },
                isChecked = isCheckedFilter,
                append = false,
                showCacheOnStart = false,
            )
        },
        onBackClick = {
            if (navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
        },
        currentPage = currentPage,
        onNoteLongClick = { noteDialogItem = it }
    )
}

// ==================== CONTENT: UI ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventorizationItemsContent(
    sessionId: Int,
    uiState: AssetViewModel.AssetUiState,
    cameraScanEnabled: Boolean,
    onCameraScanClick: () -> Unit,
    isSavingFact: Boolean,
    isSearching: Boolean,
    isCompleted: Boolean,
    selectedAsset: InventorizationItemDto?,
    inputQty: String,
    showCompleteDialog: Boolean,
    quantityFocusRequester: FocusRequester,

    // Фильтры
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    inventoryId: String,
    onInventoryIdChange: (String) -> Unit,
    serialNumber: String,
    onSerialNumberChange: (String) -> Unit,
    materialId: String,
    onMaterialIdChange: (String) -> Unit,
    isCheckedFilter: String?,
    onIsCheckedFilterChange: (String?) -> Unit,
    isFiltersExpanded: Boolean,
    onToggleFilters: () -> Unit,
    onResetFilters: () -> Unit,
    hasPendingSyncFilter: Boolean?,
    onHasPendingSyncFilterChange: (Boolean?) -> Unit,

    // Статус синхронизации
    pendingActionsCount: Int,
    isOnline: Boolean,
    onSyncClick: () -> Unit,

    // Пагинация
    onLoadMore: () -> Unit,
    currentPage: Int,

    // Обработчики
    onQtyChange: (String) -> Unit,
    onAssetSelect: (InventorizationItemDto) -> Unit,
    onConfirmClick: () -> Unit,
    onShowCompleteDialogChange: (Boolean) -> Unit,
    onCompleteSession: () -> Unit,
    onDetailsClick: (assetId: Int) -> Unit,
    onRetry: () -> Unit,
    onBackClick: () -> Unit,
    onNoteLongClick: (InventorizationItemDto) -> Unit,
) {
    val listState = rememberLazyListState()

    // Скролл к выбранному ассету (если он есть в текущем списке)
    LaunchedEffect(selectedAsset?.inventorizationId) {
        val sel = selectedAsset ?: return@LaunchedEffect
        val state = uiState as? AssetViewModel.AssetUiState.InventorizationItemsLoaded
            ?: return@LaunchedEffect
        val index = state.items.indexOfFirst {
            it.inventorizationId == sel.inventorizationId
        }
        if (index != -1) {
            listState.animateScrollToItem(index)
        }
    }

    // Триггер пагинации в конце списка
    LaunchedEffect(listState, uiState, currentPage) {
        if (isSavingFact) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) return@snapshotFlow false
            val lastVisibleItem = visibleItems.last()
            val totalItems = layoutInfo.totalItemsCount
            lastVisibleItem.index >= totalItems - 3
        }.collect { isNearEnd ->
            val state = uiState as? AssetViewModel.AssetUiState.InventorizationItemsLoaded
            if (isNearEnd && state != null && state.hasNext) {
                onLoadMore()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            MyCustomActionBar(
                onBackClick = onBackClick,
                text = "Сверка: #$sessionId",
                actionButton = if (!isCompleted) {
                    {
                        IconButton(onClick = { onShowCompleteDialogChange(true) }) {
                            Icon(
                                Icons.Default.DoneAll,
                                contentDescription = "Завершить инвентаризацию",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else null
            )

            SyncStatusBar(
                pendingCount = pendingActionsCount,
                isOnline = isOnline,
                isSessionCompleted = isCompleted,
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
                placeholder = { Text("Поиск активов внутри сессии...") },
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
                                if (
                                    inventoryId.isNotBlank() ||
                                    serialNumber.isNotBlank() ||
                                    materialId.isNotBlank() ||
                                    isCheckedFilter != null ||
                                    hasPendingSyncFilter != null
                                ) {
                                    Badge(modifier = Modifier.size(8.dp))
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isFiltersExpanded) Icons.Default.ExpandLess
                                else Icons.Default.FilterList,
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
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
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

                        Text("Статус сверки", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            maxItemsInEachRow = 4 // или не указывать
                        ) {
                            FilterChip(
                                selected = isCheckedFilter == null && hasPendingSyncFilter == null,
                                onClick = {
                                    onIsCheckedFilterChange(null)
                                    onHasPendingSyncFilterChange(null)
                                },
                                label = { Text("Все") }
                            )
                            FilterChip(
                                selected = isCheckedFilter == "checked",
                                onClick = {
                                    onIsCheckedFilterChange("checked")
                                    onHasPendingSyncFilterChange(null)
                                },
                                label = { Text("Сверено") }
                            )
                            FilterChip(
                                selected = isCheckedFilter == "not_checked",
                                onClick = {
                                    onIsCheckedFilterChange("not_checked")
                                    onHasPendingSyncFilterChange(null)
                                },
                                label = { Text("Не сверено") }
                            )
                            FilterChip(
                                selected = hasPendingSyncFilter == true,
                                onClick = {
                                    onIsCheckedFilterChange(null)
                                    onHasPendingSyncFilterChange(true)
                                },
                                label = { Text("Ожидают синхронизации") },
                            )
                        }
                    }
                }
            }

            // === Кнопка "Сбросить" ===
            val hasActiveFilters = inventoryId.isNotBlank() ||
                    serialNumber.isNotBlank() ||
                    materialId.isNotBlank() ||
                    (isCheckedFilter != null) ||
                    (hasPendingSyncFilter != null)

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

            if (isCompleted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = "Инвентаризация завершена.\nРедактирование запрещено.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            when (uiState) {
                is AssetViewModel.AssetUiState.Loading -> SplashLoadingScreen()

                is AssetViewModel.AssetUiState.InventorizationItemsLoaded -> {
                    val items = uiState.items
                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Outlined.Inventory,
                                    null,
                                    Modifier.size(72.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    "Активы не найдены",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (hasActiveFilters) {
                                    TextButton(onClick = onResetFilters) {
                                        Text("Сбросить фильтры")
                                    }
                                }
                            }
                        }
                    } else {
                        val bottomPadding = if (cameraScanEnabled) 80.dp else 16.dp
                        Text(
                            text = "Найдено: ${items.size} / ${uiState.total}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.Start)
                                .padding(start = 16.dp)
                        )
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 16.dp,
                                bottom = bottomPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(items, key = { it.inventorizationId }) { item ->
                                InventoryItemCard(
                                    item = item,
                                    isSelected = selectedAsset?.inventorizationId == item.inventorizationId,
                                    onClick = {
                                        if (!isCompleted && !isSavingFact) onAssetSelect(
                                            item
                                        )
                                    },
                                    inputQty = if (selectedAsset?.inventorizationId == item.inventorizationId) inputQty else "",
                                    onQtyChange = if (selectedAsset?.inventorizationId == item.inventorizationId) onQtyChange else { _ -> },
                                    onConfirmClick = onConfirmClick,
                                    focusRequester = if (selectedAsset?.inventorizationId == item.inventorizationId) quantityFocusRequester else null,
                                    isLoading = isSavingFact && selectedAsset?.inventorizationId == item.inventorizationId,
                                    onLongClick = { onNoteLongClick(item) },
                                    hasPendingSync = item.hasPendingSync
                                )
                            }
                        }
                    }
                }

                is AssetViewModel.AssetUiState.Error -> ErrorStateView(
                    message = uiState.message,
                    onRetry = onRetry,
                    modifier = Modifier.weight(1f)
                )

                else -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) { SplashLoadingScreen() }
            }
        }

        // Блокировка камеры и сканера при сохранении
        if (!isCompleted && !isSavingFact) {
            CameraScanButton(
                onClick = onCameraScanClick,
                cameraScanEnabled = cameraScanEnabled,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        // Оверлей поиска
        if (isSearching) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SplashLoadingScreen(message = "Поиск ...")
                    }
                }
            }
        }

        // Оверлей сохранения факта
        if (isSavingFact) {
            SplashLoadingScreen()
        }
    }

    if (showCompleteDialog && !isCompleted) {
        AlertDialog(
            onDismissRequest = { onShowCompleteDialogChange(false) },
            icon = { Icon(Icons.Default.DoneAll, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Завершить инвентаризацию?") },
            text = { Text("Вы уверены, что хотите завершить инвентаризацию сессии #$sessionId? После этого редактирование будет невозможно.") },
            confirmButton = {
                Button(
                    onClick = {
                        onCompleteSession()
                        onShowCompleteDialogChange(false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text("Завершить") }
            },
            dismissButton = {
                TextButton(onClick = { onShowCompleteDialogChange(false) }) { Text("Отмена") }
            }
        )
    }
}

// ==================== КАРТОЧКА АКТИВА ====================
//@Composable
//fun InventoryItemCard(
//    item: InventorizationItemDto,
//    isSelected: Boolean,
//    onClick: () -> Unit,
//    onLongClick: () -> Unit = {},
//    inputQty: String = "",
//    onQtyChange: (String) -> Unit = {},
//    onConfirmClick: () -> Unit = {},
//    focusRequester: FocusRequester? = null,
//    isLoading: Boolean = false
//) {
//    var textFieldValue by remember(inputQty) {
//        mutableStateOf(TextFieldValue(text = inputQty, selection = TextRange(inputQty.length)))
//    }
//    LaunchedEffect(inputQty) {
//        textFieldValue = TextFieldValue(text = inputQty, selection = TextRange(inputQty.length))
//    }
//
//    val containerColor = when {
//        isSelected -> if (item.isChecked) MaterialTheme.colorScheme.tertiaryContainer
//        else MaterialTheme.colorScheme.primaryContainer
//        else -> MaterialTheme.colorScheme.surface
//    }
//
//    Card(
//        modifier = Modifier
//            .fillMaxWidth()
//            .combinedClickable(
//                onClick = onClick,
//                onLongClick = {
//                    // Лёгкая вибрация для тактильного отклика
//                    android.os.VibrationEffect.createOneShot(
//                        30,
//                        android.os.VibrationEffect.DEFAULT_AMPLITUDE
//                    )
//                    onLongClick()
//                }
//            ),
//        colors = CardDefaults.cardColors(containerColor = containerColor),
//        elevation = CardDefaults.cardElevation(2.dp)
//    ) {
//        Column(modifier = Modifier.padding(16.dp)) {
//            // === Шапка: название + статус + SAP ===
//            Row(verticalAlignment = Alignment.CenterVertically) {
//                Text(
//                    item.assetName,
//                    modifier = Modifier.weight(0.75f),
//                    style = MaterialTheme.typography.titleMedium,
//                    fontWeight = FontWeight.Bold
//                )
//                Spacer(Modifier.width(8.dp))
//                Icon(
//                    imageVector = if (item.isChecked) Icons.Default.CheckCircle else Icons.Default.Error,
//                    contentDescription = if (item.isChecked) "Сверено" else "Не сверено",
//                    tint = if (item.isChecked) Color(0, 150, 0, 255) else Color.Red,
//                    modifier = Modifier
//                        .size(20.dp)
//                        .weight(0.1f)
//                )
//                if (item.materialId != null) SapBadge()
//            }
//
//            Text("Asset ID: ${item.assetId ?: "Не указан"}",
//                style = MaterialTheme.typography.bodyMedium,
//                color = MaterialTheme.colorScheme.primary)
//            Text("Номер SAP: ${item.materialId ?: "Не указан"}",
//                style = MaterialTheme.typography.bodyMedium,
//                color = MaterialTheme.colorScheme.primary)
//            item.serialNumber?.let { Text("Серийный номер: $it", style = MaterialTheme.typography.bodyMedium) }
//            item.inventoryId?.let { Text("Инв. номер: $it", style = MaterialTheme.typography.bodyMedium) }
//            item.checkedByFullName?.let { Text("Отсканировал: $it", style = MaterialTheme.typography.bodyMedium) }
//
//            // === КОМПАКТНОЕ ОТОБРАЖЕНИЕ ПРИМЕЧАНИЯ ===
//            val hasNote = !item.note.isNullOrBlank()
//            Surface(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(top = 8.dp)
//                    .combinedClickable(
//                        onClick = {}, // клик по note не делает ничего, чтобы не конфликтовать с карточкой
//                        onLongClick = onLongClick
//                    ),
//                shape = RoundedCornerShape(8.dp),
//                color = if (hasNote) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
//                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
//            ) {
//                Row(
//                    modifier = Modifier
//                        .fillMaxWidth()
//                        .padding(horizontal = 10.dp, vertical = 6.dp),
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    Icon(
//                        imageVector = Icons.Default.EditNote,
//                        contentDescription = "Примечание",
//                        tint = if (hasNote) MaterialTheme.colorScheme.secondary
//                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
//                        modifier = Modifier.size(16.dp)
//                    )
//                    Spacer(Modifier.width(6.dp))
//                    Text(
//                        text = if (hasNote) item.note!! else "Нет примечания • долгое нажатие, чтобы добавить",
//                        style = MaterialTheme.typography.bodySmall,
//                        color = if (hasNote) MaterialTheme.colorScheme.onSecondaryContainer
//                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
//                        maxLines = 2,
//                        overflow = TextOverflow.Ellipsis,
//                        modifier = Modifier.weight(1f)
//                    )
//                }
//            }
//
//            Spacer(modifier = Modifier.height(8.dp))
//
//            // === План / Факт ===
//            Row(
//                modifier = Modifier.fillMaxWidth(),
//                horizontalArrangement = Arrangement.SpaceBetween,
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Text("План: ${item.quantity ?: 0}", style = MaterialTheme.typography.bodySmall)
//                Spacer(modifier = Modifier.width(16.dp))
//
//                if (isSelected) {
//                    Row(
//                        verticalAlignment = Alignment.CenterVertically,
//                        horizontalArrangement = Arrangement.spacedBy(8.dp),
//                        modifier = Modifier.weight(1f)
//                    ) {
//                        if (isLoading) {
//                            Text("Сохранение…",
//                                style = MaterialTheme.typography.bodySmall,
//                                fontWeight = FontWeight.Medium,
//                                color = MaterialTheme.colorScheme.primary)
//                            Spacer(Modifier.width(4.dp))
//                            CircularProgressIndicator(
//                                modifier = Modifier.size(20.dp), strokeWidth = 2.dp,
//                                color = MaterialTheme.colorScheme.primary
//                            )
//                        } else {
//                            Text("Факт:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
//                            OutlinedTextField(
//                                value = textFieldValue,
//                                onValueChange = { newValue ->
//                                    textFieldValue = newValue
//                                    onQtyChange(newValue.text)
//                                },
//                                placeholder = { Text("0", style = MaterialTheme.typography.bodySmall) },
//                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
//                                keyboardActions = KeyboardActions(onDone = { onConfirmClick() }),
//                                modifier = Modifier
//                                    .weight(1f)
//                                    .height(50.dp)
//                                    .then(
//                                        if (focusRequester != null) Modifier.focusRequester(
//                                            focusRequester
//                                        ) else Modifier
//                                    ),
//                                singleLine = true,
//                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
//                                colors = OutlinedTextFieldDefaults.colors(
//                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
//                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
//                                ),
//                                shape = MaterialTheme.shapes.small,
//                                enabled = !item.isChecked,
//                            )
//                            if (!item.isChecked) {
//                                IconButton(
//                                    onClick = onConfirmClick,
//                                    enabled = textFieldValue.text.toIntOrNull() != null,
//                                    modifier = Modifier.size(32.dp)
//                                ) {
//                                    Icon(
//                                        Icons.Default.Check, "Подтвердить",
//                                        modifier = Modifier.size(18.dp),
//                                        tint = if (textFieldValue.text.toIntOrNull() != null)
//                                            MaterialTheme.colorScheme.primary
//                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
//                                    )
//                                }
//                            }
//                        }
//                    }
//                } else {
//                    Text(
//                        "Факт: ${item.quantityFact ?: "–"}",
//                        style = MaterialTheme.typography.bodySmall,
//                        fontWeight = FontWeight.SemiBold,
//                        color = MaterialTheme.colorScheme.primary
//                    )
//                }
//            }
//        }
//    }
//}

@Composable
fun InventoryItemCard(
    item: InventorizationItemDto,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    inputQty: String = "",
    onQtyChange: (String) -> Unit = {},
    onConfirmClick: () -> Unit = {},
    focusRequester: FocusRequester? = null,
    isLoading: Boolean = false,
    hasPendingSync: Boolean = false
) {
    var textFieldValue by remember(inputQty) {
        mutableStateOf(TextFieldValue(text = inputQty, selection = TextRange(inputQty.length)))
    }
    LaunchedEffect(inputQty) {
        textFieldValue = TextFieldValue(text = inputQty, selection = TextRange(inputQty.length))
    }

    val containerColor = when {
        isSelected -> if (item.isChecked) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.primaryContainer
//        hasPendingSync -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) // <-- Легкое изменение фона если есть несинхронизированные данные
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    android.os.VibrationEffect.createOneShot(
                        30,
                        android.os.VibrationEffect.DEFAULT_AMPLITUDE
                    )
                    onLongClick()
                }
            ),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(if (isSelected) 4.dp else 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // === Шапка: название + статус + SAP + Индикатор синхронизации ===
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.assetName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.width(8.dp))

                // ОДНА иконка статуса с приоритетом:
                // 1. Если есть pending sync — CloudUpload (оранжевый)
                // 2. Если isChecked — CheckCircle (зелёный)
                // 3. Иначе — Error (красный)
                val (statusIcon, statusTint, statusDescription) = when {
                    hasPendingSync -> Triple(
                        Icons.Default.CloudUpload,
                        Color(0xFFF57C00), // MaterialTheme.colorScheme.primary или Color(0xFFF57C00) — оранжевый
                        "Ожидает синхронизации"
                    )

                    item.isChecked -> Triple(
                        Icons.Default.CheckCircle,
                        Color(0, 150, 0, 255),
                        "Сверено"
                    )

                    else -> Triple(
                        Icons.Default.Error,
                        Color.Red,
                        "Не сверено"
                    )
                }

                Icon(
                    imageVector = statusIcon,
                    contentDescription = statusDescription,
                    tint = statusTint,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                if (item.materialId != null) {
                    SapBadge()
                }
            }

            Text(
                "Asset ID: ${item.assetId ?: "Не указан"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Номер SAP: ${item.materialId ?: "Не указан"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            item.serialNumber?.let {
                Text(
                    "Серийный номер: $it",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            item.inventoryId?.let {
                Text(
                    "Инв. номер: $it",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            item.checkedByFullName?.let {
                Text(
                    "Отсканировал: $it",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // === КОМПАКТНОЕ ОТОБРАЖЕНИЕ ПРИМЕЧАНИЯ ===
            val hasNote = !item.note.isNullOrBlank()
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = onLongClick
                    ),
                shape = RoundedCornerShape(8.dp),
                color = if (hasNote) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = "Примечание",
                        tint = if (hasNote) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (hasNote) item.note!! else "Нет примечания • долгое нажатие, чтобы добавить",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasNote) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // === План / Факт ===
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("План: ${item.quantity ?: 0}", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.width(16.dp))

                if (isSelected) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isLoading) {
                            Text(
                                "Сохранение…",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(4.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp), strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                "Факт:",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = textFieldValue,
                                onValueChange = { newValue ->
                                    textFieldValue = newValue
                                    onQtyChange(newValue.text)
                                },
                                placeholder = {
                                    Text(
                                        "0",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { onConfirmClick() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .then(
                                        if (focusRequester != null) Modifier.focusRequester(
                                            focusRequester
                                        ) else Modifier
                                    ),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                ),
                                shape = MaterialTheme.shapes.small,
                                enabled = !item.isChecked,
                            )
                            if (!item.isChecked) {
                                IconButton(
                                    onClick = onConfirmClick,
                                    enabled = textFieldValue.text.toIntOrNull() != null,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Check, "Подтвердить",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (textFieldValue.text.toIntOrNull() != null)
                                            MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        "Факт: ${item.quantityFact ?: "–"}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

// ==================== PREVIEWS ====================
@Preview(device = "spec:width=1080px,height=3040px,dpi=440")
@Composable
private fun InventorizationItemsContentPreview() {
    MaterialTheme {
        Surface {
            InventorizationItemsContent(
                sessionId = 42,
                uiState = AssetViewModel.AssetUiState.InventorizationItemsLoaded(
                    sessionId = 42,
                    total = 5,
                    hasNext = true,
                    items = listOf(
                        InventorizationItemDto(
                            inventorizationId = 1,
                            sessionId = 42,
                            assetId = null,
                            materialId = "1",
                            serialNumber = "serial_number",
                            inventoryId = "inv_number",
                            assetName = "Компьютер Dell",
                            isChecked = true,
                            quantity = 10,
                            quantityFact = 8,
                            checkedByFullName = "Малышев Тимур Максимович",
                            note = null
                        ),
                        InventorizationItemDto(
                            inventorizationId = 2,
                            sessionId = 42,
                            assetId = null,
                            materialId = "333",
                            serialNumber = "serial_number",
                            inventoryId = "inv_number",
                            assetName = "Монитор LG",
                            isChecked = false,
                            quantity = 5,
                            quantityFact = null,
                            checkedByFullName = "ФИО",
                            note = null
                        ),
                        InventorizationItemDto(
                            inventorizationId = 3,
                            sessionId = 42,
                            assetId = 103,
                            materialId = "8735",
                            serialNumber = "serial_number",
                            inventoryId = "inv_number",
                            assetName = "Клавиатура",
                            isChecked = true,
                            quantity = 20,
                            quantityFact = null,
                            checkedByFullName = "ФИО",
                            note = null,
                            hasPendingSync = true
                        ),
                        InventorizationItemDto(
                            inventorizationId = 4,
                            sessionId = 42,
                            assetId = 105,
                            materialId = "87356787",
                            serialNumber = "serial_number",
                            inventoryId = "inv_number",
                            assetName = "Клавиатура",
                            isChecked = false,
                            quantity = 20,
                            quantityFact = null,
                            checkedByFullName = "ФИО",
                            note = null,
                            hasPendingSync = true
                        )
                    )
                ),
                cameraScanEnabled = true,
                onCameraScanClick = {},
                isSavingFact = false,
                isSearching = false,
                isCompleted = false,
                selectedAsset = InventorizationItemDto(
                    inventorizationId = 1,
                    sessionId = 42,
                    assetId = null,
                    materialId = "1",
                    serialNumber = "serial_number",
                    inventoryId = "inv_number",
                    assetName = "Компьютер Dell",
                    isChecked = true,
                    quantity = 10,
                    quantityFact = 8,
                    checkedByFullName = "ФИО",
                    note = null
                ),
                inputQty = "",
                showCompleteDialog = false,
                quantityFocusRequester = FocusRequester.Default,
                onQtyChange = {},
                onAssetSelect = {},
                onConfirmClick = {},
                onShowCompleteDialogChange = {},
                onCompleteSession = {},
                onDetailsClick = {},
                onRetry = {},
                onBackClick = {},
                materialId = "",
                inventoryId = "",
                serialNumber = "",
                onResetFilters = {},
                searchQuery = "",
                hasPendingSyncFilter = false,
                onHasPendingSyncFilterChange = {},
                // Статус синхронизации
                pendingActionsCount = 12,
                isOnline = true,
                onSyncClick = {},
                onLoadMore = {},
                onToggleFilters = {},
                isFiltersExpanded = false,
                onSearchQueryChange = { _ -> },
                currentPage = 1,
                isCheckedFilter = null,
                onMaterialIdChange = {},
                onInventoryIdChange = {},
                onSerialNumberChange = {},
                onIsCheckedFilterChange = {},
                onNoteLongClick = {}
            )
        }
    }
}

@Preview
@Composable
private fun InventorizationItemsContentPreviewLoading() {
    MaterialTheme {
        Surface {
            InventorizationItemsContent(
                sessionId = 42,
                uiState = AssetViewModel.AssetUiState.Loading,
                cameraScanEnabled = true,
                onCameraScanClick = {},
                isSavingFact = false,
                isSearching = true,
                isCompleted = false,
                selectedAsset = null,
                inputQty = "",
                showCompleteDialog = false,
                quantityFocusRequester = FocusRequester.Default,
                onQtyChange = {},
                onAssetSelect = {},
                onConfirmClick = {},
                onShowCompleteDialogChange = {},
                onCompleteSession = {},
                onDetailsClick = {},
                onRetry = {},
                onBackClick = {},
                onIsCheckedFilterChange = {},
                hasPendingSyncFilter = false,
                onHasPendingSyncFilterChange = {},
                // Статус синхронизации
                pendingActionsCount = 12,
                isOnline = true,
                onSyncClick = {},
                onLoadMore = {},
                onMaterialIdChange = {},
                onInventoryIdChange = {},
                currentPage = 1,
                isCheckedFilter = null,
                isFiltersExpanded = false,
                searchQuery = "",
                materialId = "",
                inventoryId = "",
                serialNumber = "",
                onSerialNumberChange = {},
                onResetFilters = {},
                onToggleFilters = {},
                onSearchQueryChange = {},
                onNoteLongClick = {}
            )
        }
    }
}