package com.gps.warehouse.ui.assets_screens.assets

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.assets_dto.AssetResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetStatusDto
import com.gps.warehouse.ui.AssetViewModel
import com.gps.warehouse.ui.MainViewModel
import com.gps.warehouse.ui.components.CameraScannerDialog
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SapBadge
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.InventoryQrParser
import com.gps.warehouse.utils.ScannerManager
import com.gps.warehouse.utils.isBase64
import kotlinx.coroutines.launch
import java.net.URLEncoder

private const val TAG = "ASSETS_SCREEN"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetsByTypeScreen(
    assetTypeId: Int? = null,
    assetTypeName: String? = null,
    navController: NavHostController,
    assetViewModel: AssetViewModel,
    mainViewModel: MainViewModel,
    serialNumber: String = "",
    inventoryId: String = "",
    materialId: String = "",
    onlyMy: Boolean = false
) {
    val uiState by assetViewModel.assetsListUiState.collectAsState()
    val context = LocalContext.current
    val scannerManager = remember { ScannerManager(context) }
    val cameraScanEnabled by mainViewModel.cameraScanEnabled.collectAsState()
    var showCameraDialog by remember { mutableStateOf(false) }

    // Для поиска по серийному или инвентарному номеру
    val scope = rememberCoroutineScope()
    // Индикатор поиска
    var isSearching by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf(serialNumber) }
    var inventoryId by remember { mutableStateOf(inventoryId) }
    var materialId by remember { mutableStateOf(materialId) }
    var assetStatus by remember { mutableStateOf<String?>(null) }
    var modelId by remember { mutableStateOf("") }
    var parentId by remember { mutableStateOf("") }
    var locationId by remember { mutableStateOf("") }
    var isFiltersExpanded by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(1) }

    // Защита от параллельных запросов
    var isRequestInFlight by remember { mutableStateOf(false) }

    // Состояние для диалога выбора
    var ambiguousScanData by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) {
        Log.d(TAG, "Initial load: requesting asset statuses")
        assetViewModel.loadAssetStatuses()
    }

    // Функция извлечения вариантов из строки типа "Z000123 (1050457)"
    fun parseAmbiguousScan(raw: String): Pair<String, String>? {
        val regex = """^([a-zA-Z0-9]+)\s*\(([^)]+)\)$""".toRegex()
        val match = regex.find(raw.trim())
        return if (match != null) {
            val first = match.groupValues[1]
            val second = match.groupValues[2]
            Pair(first, second)
        } else {
            null
        }
    }

//    fun processScannedData(scannedData: String) {
//        if (scannedData.isEmpty()) return
//        Log.d("AssetScan", "processScannedData: $scannedData")
//
//        val scannedValue = InventoryQrParser.parseAny(scannedData)
//        if (scannedValue == null) {
//            Toast.makeText(context, "Не удалось распознать код", android.widget.Toast.LENGTH_SHORT).show()
//            return
//        }
//
//        // Запускаем серверный поиск в корутине
//        scope.launch {
//            isSearching = true
//            try {
//                val (foundAsset, usedValue, matchType) = assetViewModel.findAssetByScanValue(scannedValue)
//
//                if (foundAsset != null) {
//                    val assetTypeIdStr = foundAsset.assetTypeId?.toString() ?: "0"
//                    val assetTypeNameStr = URLEncoder.encode(foundAsset.assetTypeName ?: "Без типа", "UTF-8")
//
//                    var route = "assets_list?assetTypeId=$assetTypeIdStr&assetTypeName=$assetTypeNameStr"
//
//                    when (matchType) {
//                        AssetViewModel.ScanMatchType.SERIAL_NUMBER ->
//                            route += "&serialNumber=${URLEncoder.encode(foundAsset.serialNumber ?: "", "UTF-8")}"
//                        AssetViewModel.ScanMatchType.INVENTORY_ID ->
//                            route += "&inventoryId=${URLEncoder.encode(foundAsset.inventoryId ?: "", "UTF-8")}"
//                        AssetViewModel.ScanMatchType.MATERIAL_ID ->
//                            route += "&materialId=${URLEncoder.encode(foundAsset.materialId ?: "", "UTF-8")}"
//                        null -> Unit
//                    }
//
//                    Log.d("AssetScan", "Navigating to route: $route")
//                    navController.navigate(route) { launchSingleTop = true }
//                } else {
//                    if (scannedData.isBase64()) {
//                        Toast.makeText(
//                            context,
//                            "Отсканированный QR-код зашифрован в формате Base64 !",
//                            Toast.LENGTH_LONG
//                        ).show()
//                    } else {
//                        Toast.makeText(
//                            context,
//                            "Актив '$scannedValue' не найден",
//                            Toast.LENGTH_LONG
//                        ).show()
//                    }
//                }
//            } catch (e: Exception) {
//                Log.e("AssetScan", "Ошибка поиска: ${e.message}", e)
//                Toast.makeText(context, "Ошибка поиска: ${e.message}", Toast.LENGTH_SHORT).show()
//            } finally {
//                isSearching = false
//            }
//        }
//
//    }


    fun executeSearch(valueToSearch: String) {
        scope.launch {
            isSearching = true
            try {
                val (foundAsset, usedValue, matchType) = assetViewModel.findAssetByScanValue(valueToSearch)

                if (foundAsset != null) {
                    val assetTypeIdStr = foundAsset.assetTypeId?.toString() ?: "0"
                    val assetTypeNameStr = URLEncoder.encode(foundAsset.assetTypeName ?: "Без типа", "UTF-8")

                    var route = "assets_list?assetTypeId=$assetTypeIdStr&assetTypeName=$assetTypeNameStr"

                    when (matchType) {
                        AssetViewModel.ScanMatchType.SERIAL_NUMBER ->
                            route += "&serialNumber=${URLEncoder.encode(foundAsset.serialNumber ?: "", "UTF-8")}"
                        AssetViewModel.ScanMatchType.INVENTORY_ID ->
                            route += "&inventoryId=${URLEncoder.encode(foundAsset.inventoryId ?: "", "UTF-8")}"
                        AssetViewModel.ScanMatchType.MATERIAL_ID ->
                            route += "&materialId=${URLEncoder.encode(foundAsset.materialId ?: "", "UTF-8")}"
                        null -> Unit
                    }

                    navController.navigate(route) { launchSingleTop = true }
                } else {
                    if (valueToSearch.isBase64()) {
                        Toast.makeText(context, "Отсканированный QR-код зашифрован в формате Base64 !", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Актив '$valueToSearch' не найден", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка поиска: ${e.message}")
                Toast.makeText(context, "Ошибка поиска: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isSearching = false
            }
        }
    }

    fun processScannedData(scannedData: String) {
        if (scannedData.isEmpty()) return
        Log.d(TAG, "processScannedData: $scannedData")

        val parsedValue = InventoryQrParser.parseAny(scannedData)
        if (parsedValue == null) {
            Toast.makeText(context, "Не удалось распознать код", Toast.LENGTH_SHORT).show()
            return
        }

        // Проверяем на формат "Z000123 (1050457)"
        val ambiguous = parseAmbiguousScan(parsedValue)
        if (ambiguous != null) {
            // Если формат совпал, показываем диалог и НЕ ищем сразу
            ambiguousScanData = ambiguous
        } else {
            // Если формат обычный, ищем сразу
            executeSearch(parsedValue)
        }
    }

    LaunchedEffect(Unit) {
        scannerManager.barcodeFlow.collect { scannedData -> processScannedData(scannedData) }
    }
    DisposableEffect(Unit) {
        scannerManager.init()
        onDispose { scannerManager.release() }
    }

    if (showCameraDialog) {
        CameraScannerDialog(
            onDismiss = { showCameraDialog = false },
            onBarcodeDetected = { scannedCode ->
                processScannedData(scannedCode)
                showCameraDialog = false
            }
        )
    }

    // ЕДИНЫЙ источник запросов: срабатывает при изменении любого фильтра или currentPage
    LaunchedEffect(
        searchQuery,
        serialNumber,
        inventoryId,
        materialId,
        assetStatus,
        modelId,
        parentId,
        locationId,
        currentPage,
        assetTypeId
    ) {
        Log.d(
            TAG,
            "LaunchedEffect TRIGGERED -> page=$currentPage, " +
                    "search='$searchQuery', inv='$inventoryId', materialId='$materialId', sn='$serialNumber', " +
                    "status=$assetStatus, modelId='$modelId', parentId='$parentId', " +
                    "locationId='$locationId', assetTypeId=$assetTypeId"
        )
        isRequestInFlight = true
        try {
            assetViewModel.loadAssetsByFilters(
                page = currentPage,
                pageSize = 100,
                name = searchQuery.takeIf { it.isNotBlank() },
                serialNumber = serialNumber.takeIf { it.isNotBlank() },
                inventoryId = inventoryId.takeIf { it.isNotBlank() },
                materialId = materialId.takeIf { it.isNotBlank() },
                assetStatus = assetStatus,
                modelId = modelId.toIntOrNull(),
                assetTypeId = assetTypeId,
                parentId = parentId.toIntOrNull(),
                locationId = locationId.toIntOrNull(),
                onlyMy = onlyMy
            )
        } finally {
            isRequestInFlight = false
            Log.d(TAG, "Request for page=$currentPage finished dispatching")
        }
    }

    // Логируем каждое изменение uiState
    LaunchedEffect(uiState) {
        when (val s = uiState) {
            is AssetViewModel.AssetUiState.Loading -> Log.d(TAG, "uiState -> Loading")
            is AssetViewModel.AssetUiState.AssetsLoadedPaginated -> Log.d(
                TAG,
                "uiState -> Loaded page=${s.page}/${s.totalPages}, " +
                        "items=${s.assets.size}, total=${s.total}, hasNext=${s.hasNext}"
            )
            is AssetViewModel.AssetUiState.Error -> Log.e(TAG, "uiState -> Error: ${s.message}")
            else -> Log.d(TAG, "uiState -> ${s::class.simpleName}")
        }
    }

    AssetsByTypeScreenContent(
        assetTypeName = assetTypeName ?: "Без типа",
        uiState = uiState,
        cameraScanEnabled = cameraScanEnabled,
        onCameraScanClick = { showCameraDialog = true },
        assetStatuses = assetViewModel.assetStatuses.collectAsState().value,
        searchQuery = searchQuery,
        isSearching = isSearching,
        onSearchQueryChange = {
            Log.d(TAG, "searchQuery changed: '$it'")
            searchQuery = it
            currentPage = 1
        },
        isFiltersExpanded = isFiltersExpanded,
        onToggleFilters = { isFiltersExpanded = !isFiltersExpanded },
        serialNumber = serialNumber,
        onSerialNumberChange = {
            Log.d(TAG, "serialNumber changed: '$it'")
            serialNumber = it
            currentPage = 1
        },
        inventoryId = inventoryId,
        onInventoryIdChange = {
            Log.d(TAG, "inventoryId changed: '$it'")
            inventoryId = it
            currentPage = 1
        },
        materialId = materialId,
        onMaterialIdChange = {
            Log.d(TAG, "materialId changed: '$it'")
            materialId = it
            currentPage = 1
        },
        assetStatus = assetStatus,
        onAssetStatusChange = {
            Log.d(TAG, "assetStatus changed: '$it'")
            assetStatus = it
            currentPage = 1
        },
        onResetFilters = {
            Log.d(TAG, "Reset filters")
            searchQuery = ""
            serialNumber = ""
            inventoryId = ""
            materialId = ""
            assetStatus = null
            modelId = ""
            parentId = ""
            locationId = ""
            currentPage = 1
        },
        onRetry = {
            Log.d(TAG, "Retry requested")
            assetViewModel.loadAssetsByFilters(
                page = currentPage,
                pageSize = 100,
                name = searchQuery.takeIf { it.isNotBlank() },
                serialNumber = serialNumber.takeIf { it.isNotBlank() },
                inventoryId = inventoryId.takeIf { it.isNotBlank() },
                materialId = materialId.takeIf { it.isNotBlank() },
                assetStatus = assetStatus,
                modelId = modelId.toIntOrNull(),
                assetTypeId = assetTypeId,
                parentId = parentId.toIntOrNull(),
                locationId = locationId.toIntOrNull(),
                onlyMy = onlyMy
            )
        },
        onLoadMore = {
            val state = uiState as? AssetViewModel.AssetUiState.AssetsLoadedPaginated
            if (state == null) {
                Log.d(TAG, "onLoadMore ignored: state is not AssetsLoadedPaginated ($uiState)")
                return@AssetsByTypeScreenContent
            }
            if (!state.hasNext) {
                Log.d(TAG, "onLoadMore ignored: hasNext=false")
                return@AssetsByTypeScreenContent
            }
            if (isRequestInFlight) {
                Log.d(TAG, "onLoadMore ignored: request already in flight")
                return@AssetsByTypeScreenContent
            }
            val nextPage = state.page + 1
            if (nextPage == currentPage) {
                Log.d(TAG, "onLoadMore ignored: already on page $currentPage")
                return@AssetsByTypeScreenContent
            }
            Log.d(TAG, "onLoadMore: switching page from $currentPage to $nextPage (state.page=${state.page})")
            currentPage = nextPage
        },
        onAssetClick = { assetId, materialId ->
            Log.d(TAG, "Asset clicked: assetId=$assetId, materialId=$materialId")
            navController.navigate("asset_details?assetId=$assetId&materialId=$materialId")
        },
        onBackClick = { navController.popBackStack() }
    )

    // Диалог выбора при неоднозначном QR
    ambiguousScanData?.let { (option1, option2) ->
        AlertDialog(
            onDismissRequest = { ambiguousScanData = null },
            icon = { Icon(Icons.Default.Search, contentDescription = null) },
            title = { Text("Какой номер использовать?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Считанный QR-код содержит два номера. Выберите, по какому искать актив:")
                    Spacer(modifier = Modifier.height(4.dp))

                    // Кнопки-варианты
                    Button(
                        onClick = {
                            ambiguousScanData = null
                            executeSearch(option1)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Text(option1)
                    }

                    Button(
                        onClick = {
                            ambiguousScanData = null
                            executeSearch(option2)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Text(option2)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { ambiguousScanData = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetsByTypeScreenContent(
    assetTypeName: String,
    uiState: AssetViewModel.AssetUiState,
    cameraScanEnabled: Boolean,
    onCameraScanClick: () -> Unit,
    assetStatuses: List<AssetStatusDto>,
    searchQuery: String,
    isSearching: Boolean,
    onSearchQueryChange: (String) -> Unit,
    isFiltersExpanded: Boolean,
    onToggleFilters: () -> Unit,
    inventoryId: String,
    onInventoryIdChange: (String) -> Unit,
    materialId: String,
    onMaterialIdChange: (String) -> Unit,
    serialNumber: String,
    onSerialNumberChange: (String) -> Unit,
    assetStatus: String?,
    onAssetStatusChange: (String?) -> Unit,
    onResetFilters: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onAssetClick: (Int?, String?) -> Unit,
    onBackClick: () -> Unit
) {
    val listState = rememberLazyListState()

    // Локальный флаг, защищающий от повторного вызова onLoadMore пока идёт загрузка.
    // Синхронизируется с page из uiState.
    var lastHandledPage by remember { mutableIntStateOf(0) }
    var isLoadingMore by remember { mutableStateOf(false) }

    // Сброс isLoadingMore, когда пришла новая страница или ошибка
    LaunchedEffect(uiState) {
        when (val s = uiState) {
            is AssetViewModel.AssetUiState.AssetsLoadedPaginated -> {
                if (s.page != lastHandledPage) {
                    Log.d(
                        "PAGINATION_DEBUG",
                        "Page loaded: page=${s.page}, items=${s.assets.size}, hasNext=${s.hasNext}. Resetting isLoadingMore=false"
                    )
                    lastHandledPage = s.page
                    isLoadingMore = false
                } else {
                    Log.d(
                        "PAGINATION_DEBUG",
                        "uiState updated but page unchanged (${s.page}). isLoadingMore stays $isLoadingMore"
                    )
                }
            }
            is AssetViewModel.AssetUiState.Error -> {
                Log.e("PAGINATION_DEBUG", "Error received, resetting isLoadingMore=false")
                isLoadingMore = false
            }
            else -> Unit
        }
    }

    // Триггер пагинации. БЕЗ distinctUntilChanged — иначе повторный триггер в конце списка теряется.
    LaunchedEffect(listState, uiState) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) return@snapshotFlow false
            val lastVisibleItem = visibleItems.last()
            val totalItems = layoutInfo.totalItemsCount
            lastVisibleItem.index >= totalItems - 5
        }.collect { isNearEnd ->
            val state = uiState as? AssetViewModel.AssetUiState.AssetsLoadedPaginated
            Log.d(
                "PAGINATION_DEBUG",
                "📏 isNearEnd=$isNearEnd | isLoadingMore=$isLoadingMore | " +
                        "state.page=${state?.page} | hasNext=${state?.hasNext} | " +
                        "lastHandledPage=$lastHandledPage"
            )
            if (isNearEnd && !isLoadingMore) {
                if (state != null && state.hasNext) {
                    Log.d(
                        "PAGINATION_DEBUG",
                        "TRIGGERING onLoadMore! state.page=${state.page}, lastHandledPage=$lastHandledPage"
                    )
                    isLoadingMore = true
                    onLoadMore()
                } else {
                    Log.d(
                        "PAGINATION_DEBUG",
                        "️isNearEnd=true, but no more pages (hasNext=${state?.hasNext})"
                    )
                }
            }
        }
    }

    Scaffold(
        topBar = {
            MyCustomActionBar(
                text = assetTypeName,
                onBackClick = onBackClick,
                actionButton = {
                    if (cameraScanEnabled) {
                        IconButton(onClick = onCameraScanClick) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = "Сканировать камерой",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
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
                                if (
                                    serialNumber.isNotBlank() ||
                                    inventoryId.isNotBlank() ||
                                    materialId.isNotBlank() ||
                                    assetStatus != null
                                ) {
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
                shape = RoundedCornerShape(12.dp)
            )

            // Основные фильтры: серийный, инвентарный номер, статус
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
                            value = serialNumber,
                            onValueChange = onSerialNumberChange,
                            label = { Text("Серийный номер") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )

                        OutlinedTextField(
                            value = inventoryId,
                            onValueChange = onInventoryIdChange,
                            label = { Text("Инвентарный номер") },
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

            // Кнопка "Сбросить" — видна, если есть активные фильтры
            val hasActiveFilters = inventoryId.isNotBlank() ||
                    serialNumber.isNotBlank() ||
                    assetStatus != null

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
                        Icon(
                            Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Сбросить фильтры",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            when (uiState) {
                is AssetViewModel.AssetUiState.Loading -> { SplashLoadingScreen() }
                is AssetViewModel.AssetUiState.AssetsLoadedPaginated -> {
                    val assets = uiState.assets
                    if (assets.isEmpty() && uiState.page == 1) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Outlined.Inventory,
                                    "Пусто",
                                    modifier = Modifier.size(72.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    "Активы не найдены",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Найдено: ${assets.size} из ${uiState.total} (стр. ${uiState.page}/${uiState.totalPages})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp)
                        )
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = assets,
                                key = { asset ->
                                    asset.assetId?.toString()
                                        ?: asset.materialId
                                        ?: asset.inventoryId
                                        ?: "fallback_${asset.hashCode()}"
                                }
                            ) { asset ->
                                AssetCardModern(
                                    asset = asset,
                                    onClick = { onAssetClick(asset.assetId, asset.materialId) }
                                )
                            }

                            if (uiState.hasNext) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        SplashLoadingScreen()
                                    }
                                }
                            }
                        }
                    }
                }
                is AssetViewModel.AssetUiState.Error -> ErrorStateView(
                    message = uiState.message,
                    onRetry = onRetry,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                else -> { SplashLoadingScreen() }
            }
        }
        // Оверлей с индикатором во время поиска
        if (isSearching) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(0.35f)
                            .fillMaxHeight(0.35f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SplashLoadingScreen(message = "Поиск ...")
                    }
                }
            }
        }
    }
}


@Composable
fun AssetCardModern(asset: AssetResponseDto, onClick: () -> Unit) {
    val statusColor = when (asset.assetStatus?.lowercase()) {
        "приемка", "в эксплуатации", "active", "available" -> MaterialTheme.colorScheme.primary
        "списан", "inactive", "scrapped" -> MaterialTheme.colorScheme.error
        "в ремонте", "maintenance" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val statusContainerColor = when (asset.assetStatus?.lowercase()) {
        "приемка", "в эксплуатации", "active", "available" -> MaterialTheme.colorScheme.primaryContainer
        "списан", "inactive", "scrapped" -> MaterialTheme.colorScheme.errorContainer
        "в ремонте", "maintenance" -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = CardDefaults.outlinedCardBorder().copy(
            width = 1.dp,
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = asset.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = statusContainerColor,
                    modifier = Modifier.heightIn(min = 24.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(statusColor))
                        Text(
                            text = asset.assetStatus ?: "Неизвестно",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = statusColor
                        )
                    }
                }
                if (asset.materialId != null){
                    SapBadge()
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!asset.serialNumber.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.QrCode,
                            "Серийный номер",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SN: ${asset.serialNumber}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (!asset.inventoryId.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Numbers,
                            "Инвентарный номер",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "INV: ${asset.inventoryId}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = asset.assetTypeName ?: "Без типа",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (!asset.parentName.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Icon(
                            Icons.Outlined.AccountTree,
                            "В составе",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                        Text(
                            text = asset.parentName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// PREVIEW ФУНКЦИИ
// ==========================================
@Preview(showBackground = true, name = "Экран: Список активов (Современный)")
@Composable
fun AssetsByTypeScreenContentPreview_Loaded() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AssetsByTypeScreenContent(
                assetTypeName = "Компьютеры",
                uiState = AssetViewModel.AssetUiState.AssetsLoadedPaginated(
                    assets = listOf(
                        getSampleAsset(),
                        getSampleAsset().copy(
                            assetId = null,
                            materialId = "MAT-002",
                            name = "Старый монитор Dell",
                            inventoryId = "INV-2020-9999",
                            serialNumber = "DL-999888",
                            assetStatus = "Списан",
                            assetTypeName = "Периферия",
                            parentName = null
                        ),
                        getSampleAsset().copy(
                            name = "Ноутбук Lenovo ThinkPad",
                            inventoryId = "INV-1",
                            assetId = 1,
                            materialId = "1",
                            assetStatus = "В эксплуатации",
                            parentName = "Склад №2"
                        ),
                        getSampleAsset().copy(
                            name = "Принтер HP LaserJet",
                            inventoryId = "INV-2",
                            assetId = 2,
                            materialId = "2",
                            assetStatus = "В ремонте",
                            assetTypeName = "Периферия"
                        )
                    ),
                    total = 45,
                    page = 1,
                    pageSize = 100,
                    totalPages = 1,
                    hasNext = true,
                    hasPrevious = true
                ),
                cameraScanEnabled = true,
                onCameraScanClick = {},
                assetStatuses = listOf(
                    AssetStatusDto(1, "Приемка"),
                    AssetStatusDto(2, "В ремонте"),
                    AssetStatusDto(3, "В эксплуатации"),
                    AssetStatusDto(7, "Списан")
                ),
                searchQuery = "",
                isSearching = false,
                onSearchQueryChange = {},
                isFiltersExpanded = false,
                onToggleFilters = {},
                inventoryId = "",
                onInventoryIdChange = {},
                serialNumber = "",
                onSerialNumberChange = {},
                materialId = "",
                onMaterialIdChange = {},
                assetStatus = null,
                onAssetStatusChange = {},
                onResetFilters = {},
                onRetry = {},
                onLoadMore = {},
                onAssetClick = { _, _ -> {} },
                onBackClick = {}
            )
        }
    }
}

@Preview(showBackground = true, name = "Экран: Пустой список с фильтрами")
@Composable
fun AssetsByTypeScreenContentPreview_Empty() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AssetsByTypeScreenContent(
                assetTypeName = "Компьютеры",
                uiState = AssetViewModel.AssetUiState.AssetsLoadedPaginated(
                    assets = emptyList(),
                    total = 0,
                    page = 1,
                    pageSize = 100,
                    totalPages = 0,
                    hasNext = false,
                    hasPrevious = false
                ),
                cameraScanEnabled = true,
                onCameraScanClick = {},
                assetStatuses = listOf(
                    AssetStatusDto(1, "Приемка"),
                    AssetStatusDto(2, "В ремонте"),
                    AssetStatusDto(7, "Списан")
                ),
                searchQuery = "",
                isSearching = true,
                onSearchQueryChange = {},
                isFiltersExpanded = true,
                onToggleFilters = {},
                inventoryId = "TEST-999",
                onInventoryIdChange = {},
                serialNumber = "",
                onSerialNumberChange = {},
                materialId = "",
                onMaterialIdChange = {},
                assetStatus = "Списан",
                onAssetStatusChange = {},
                onResetFilters = {},
                onRetry = {},
                onLoadMore = {},
                onAssetClick = { _, _ -> {} },
                onBackClick = {}
            )
        }
    }
}