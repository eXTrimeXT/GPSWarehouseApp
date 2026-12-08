package com.gps.warehouse.ui.assets_screens.assets

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.assets_dto.*
import com.gps.warehouse.data.remote.assets_dto.map.Workshop
import com.gps.warehouse.ui.AssetViewModel
import com.gps.warehouse.ui.components.EmployeeSearchDialog
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.InfoRow
import com.gps.warehouse.ui.components.InfoRowSmall
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.formatIsoToReadable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.automirrored.filled.FactCheck
import com.gps.warehouse.ui.MainViewModel
import com.gps.warehouse.ui.components.AssetDatePickerDialog
import com.gps.warehouse.ui.components.CameraScannerDialog
import com.gps.warehouse.ui.components.InfoRowWriteOffDate
import com.gps.warehouse.utils.InventoryQrParser
import com.gps.warehouse.utils.ScannerManager

// ================= SCREEN: Логика + Навигация =================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailsScreen(
    assetId: Int? = null,
    materialId: String? = null,
    navController: NavHostController,
    assetViewModel: AssetViewModel,
    mainViewModel: MainViewModel,
) {
    val uiState by assetViewModel.assetDetailsScreenUiState.collectAsState()
    val context = LocalContext.current
    val assetStatuses by assetViewModel.assetStatuses.collectAsState()
    val assetTypes by assetViewModel.assetTypes.collectAsState()
    val assetHistory by assetViewModel.assetHistory.collectAsState()

    var showEmployeeSearchDialog by remember { mutableStateOf<UserType?>(null) }
    val employees by assetViewModel.employees.collectAsState()
    val employeeMe by assetViewModel.employeeMe.collectAsState()

    val assetTransfers by assetViewModel.assetTransfers.collectAsState()

    // Получаем список цехов
    val workshops by assetViewModel.workshops.collectAsState()
    // Получаем список MVZ
    val mvzDepartments by assetViewModel.mvzDepartments.collectAsState()

    // Подтверждения актива
    val confirmations by assetViewModel.assetConfirmations.collectAsState()
    // Получить последнее подтверждение
    val lastConfirmation by assetViewModel.assetConfirmationLast.collectAsState()

    var isEditing by remember { mutableStateOf(false) }
    var showNextServiceDatePicker by remember { mutableStateOf(false) }
    var showNextCheckDatePicker by remember { mutableStateOf(false) }
    var showDateIssuePicker by remember { mutableStateOf(false) }
    var showDatePurchasingPicker by remember { mutableStateOf(false) }
    var userPendingRemoval by remember { mutableStateOf<Pair<UserType, AssetUserFullResponse>?>(null) }

    var editState by remember { mutableStateOf<AssetEditState?>(null) }

    // Передача актива
    var showTransferDialog by remember { mutableStateOf(false) }
    var showEmployeeSearchForTransfer by remember { mutableStateOf(false) }
    var selectedEmployeeForTransfer by remember { mutableStateOf<EmployeeShortResponse?>(null) }
    var isTransferring by remember { mutableStateOf(false) }

    // Новый state для диалога подтверждения
    var transferToCancel by remember { mutableStateOf<Int?>(null) }
    var isCancellingTransfer by remember { mutableStateOf(false) }

    // Диалог действия по передаче (принять/отклонить)
    var transferToRespond by remember { mutableStateOf<AssetTransferDto?>(null) }
    var isRespondingTransfer by remember { mutableStateOf(false) }

    // Подтверждение наличия актива
    var showConfirmDialog by remember { mutableStateOf(false) }
    var isConfirming by remember { mutableStateOf(false) }

    // Вкладки
    val pagerState = rememberPagerState(pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    // Сканер для подтверждения наличия
    val scannerManager = remember { ScannerManager(context) }

    // Сканирование с помощью камеры
    val cameraScanEnabled by mainViewModel.cameraScanEnabled.collectAsState()
    var showCameraDialog by remember { mutableStateOf(false) }

    // Загружаем данные при открытии
    LaunchedEffect(assetId, materialId) {
        firstLoadData(
            viewModel = assetViewModel,
            assetId = assetId,
            materialId = materialId
        )
    }

    // Инициализируем editState когда всё загружено
    LaunchedEffect(uiState, assetStatuses, assetTypes) {
        if (uiState is AssetViewModel.AssetUiState.AssetDetailsLoaded &&
            assetStatuses.isNotEmpty() && assetTypes.isNotEmpty()
        ) {

            (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)?.asset?.let { original ->
                editState = AssetEditState.fromAsset(original)
            }
            if (isEditing) isEditing = false
        }
    }

    // Загрузка списка передач
    LaunchedEffect(uiState) {
        val asset = (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)?.asset
        if (asset?.assetId != null) {
            assetViewModel.loadAssetTransfers(asset.assetId)
        }
    }

    DisposableEffect(Unit) {
        scannerManager.init()
        onDispose { scannerManager.release() }
    }

    // Диалоги
    showEmployeeSearchDialog?.let { userType ->
        EmployeeSearchDialog(
            userType = userType,
            onDismiss = { showEmployeeSearchDialog = null },
            onEmployeeSelected = { selectedType, employee ->
                editState?.let { state ->
                    editState = state.addUser(type = selectedType, employee = employee)
                }
                showEmployeeSearchDialog = null
            },
            onSearch = { searchName, employeeId, searchDepartment, page ->
                assetViewModel.loadEmployees(
                    page = page,
                    pageSize = 20,
                    employeeId = employeeId,
                    searchDepartment = searchDepartment,
                    searchName = searchName,
                )
            },
            paginatedEmployees = employees,
            isLoading = employees == null,
            currentPage = employees?.page ?: 1
        )
    }

    userPendingRemoval?.let { (userType, user) ->
        val roleText = when (userType) {
            UserType.USER -> "Владелец"
            UserType.SERVING -> "Обслуживающий персонал"
            else -> ""
        }
        AlertDialog(
            onDismissRequest = { userPendingRemoval = null },
            icon = { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Подтверждение удаления") },
            text = { Text("Вы уверены, что хотите удалить сотрудника\n\"${user.fullNameRu}\"\nиз списка \"${roleText}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        editState?.let { state ->
                            editState = state.removeUser(type = userType, userGuid = user.guid)
                        }
                        userPendingRemoval = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    userPendingRemoval = null
                }) { Text("Отмена") }
            }
        )
    }

    if (showNextServiceDatePicker) {
        AssetDatePickerDialog(
            initialIsoDate = editState?.nextService,
            onDismiss = { showNextServiceDatePicker = false },
            onDateSelected = { iso ->
                editState = editState?.copy(nextService = iso)
            }
        )
    }

    if (showNextCheckDatePicker) {
        AssetDatePickerDialog(
            initialIsoDate = editState?.nextCheck,
            onDismiss = { showNextCheckDatePicker = false },
            onDateSelected = { iso ->
                editState = editState?.copy(nextCheck = iso)
            }
        )
    }

    if (showDateIssuePicker) {
        AssetDatePickerDialog(
            initialIsoDate = editState?.dateIssue,
            onDismiss = { showDateIssuePicker = false },
            onDateSelected = { iso ->
                editState = editState?.copy(dateIssue = iso)
            }
        )
    }

    if (showDatePurchasingPicker) {
        AssetDatePickerDialog(
            initialIsoDate = editState?.datePurchasing,
            onDismiss = { showDatePurchasingPicker = false },
            onDateSelected = { iso ->
                editState = editState?.copy(datePurchasing = iso)
            }
        )
    }

    if (showEmployeeSearchForTransfer) {
        EmployeeSearchDialog(
            userType = UserType.USER,
            onDismiss = { showEmployeeSearchForTransfer = false },
            onEmployeeSelected = { _, employee ->
                selectedEmployeeForTransfer = employee
                showEmployeeSearchForTransfer = false
                showTransferDialog = true
            },
            onSearch = { searchName, employeeId, searchDepartment, page ->
                assetViewModel.loadEmployees(
                    page = page,
                    pageSize = 20,
                    employeeId = employeeId,
                    searchDepartment = searchDepartment,
                    searchName = searchName
                )
            },
            paginatedEmployees = employees,
            isLoading = employees == null,
            currentPage = employees?.page ?: 1
        )
    }

    if (showTransferDialog && selectedEmployeeForTransfer != null) {
        val currentAsset = (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)?.asset
        if (currentAsset != null) {
            AssetTransferDialog(
                asset = currentAsset,
                targetEmployee = selectedEmployeeForTransfer!!,
                isLoading = isTransferring,
                onDismiss = {
                    if (!isTransferring) {
                        showTransferDialog = false
                        selectedEmployeeForTransfer = null
                    }
                },
                onConfirm = { assignmentType, comment ->
                    isTransferring = true
                    assetViewModel.requestAssetTransfer(
                        assetId = currentAsset.assetId,
                        materialId = currentAsset.materialId,
                        targetEmployeeId = selectedEmployeeForTransfer!!.employeeId,
                        assignmentType = assignmentType,
                        comment = comment,
                        onSuccess = { response ->
                            isTransferring = false
                            showTransferDialog = false
                            selectedEmployeeForTransfer = null
                            Toast.makeText(context, response.message, Toast.LENGTH_LONG).show()
                        },
                        onError = { error ->
                            isTransferring = false
                            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                        }
                    )
                }
            )
        }
    }

    // Диалог подтверждения отмены
    transferToCancel?.let { transferId ->
        AlertDialog(
            onDismissRequest = {
                if (!isCancellingTransfer) transferToCancel = null
            },
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Отменить передачу?") },
            text = { Text("Запрос на передачу актива будет отменён. Это действие нельзя отменить.") },
//            confirmButton = {
//                Button(
//                    onClick = {
//                        isCancellingTransfer = true
//                        assetViewModel.cancelTransfer(
//                            transferId = transferId,
//                            assetId = assetId,
//                            onSuccess = { response ->
//                                isCancellingTransfer = false
//                                transferToCancel = null
//                                Toast.makeText(context, response.message, Toast.LENGTH_LONG).show()
//                            },
//                            onError = { error ->
//                                isCancellingTransfer = false
//                                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
//                            }
//                        )
//                    },
//                    enabled = !isCancellingTransfer,
//                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
//                ) {
//                    if (isCancellingTransfer) {
//                        // Для кнопок лучше оставить CircularProgressIndicator, а не SplashLoadingScreen
//                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
//                        Spacer(Modifier.width(8.dp))
//                    }
//                    Text("Отменить")
//                }
//            },
            confirmButton = {
                Button(
                    onClick = {
                        isCancellingTransfer = true
                        // Берём assetId из uiState, а не из параметра экрана —
                        // параметр может быть null, если экран открыт по materialId
                        val currentAssetId = (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)
                            ?.asset?.assetId

                        assetViewModel.cancelTransfer(
                            transferId = transferId,
                            assetId = currentAssetId,
                            onSuccess = { response ->
                                isCancellingTransfer = false
                                transferToCancel = null
                                Toast.makeText(context, response.message, Toast.LENGTH_LONG).show()

                                // Перезагружаем всё, что связано с активом
                                currentAssetId?.let { id ->
                                    assetViewModel.loadAssetDetails(assetId = id, materialId = null)
                                    assetViewModel.loadAssetTransfers(id)
                                    assetViewModel.checkTransferExists(id)
                                    assetViewModel.loadConfirmationsList(
                                        assetId = id, page = 1, pageSize = 50
                                    )
                                }
                            },
                            onError = { error ->
                                isCancellingTransfer = false
                                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                            }
                        )
                    },
                    enabled = !isCancellingTransfer,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    if (isCancellingTransfer) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Отменить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { transferToCancel = null },
                    enabled = !isCancellingTransfer
                ) { Text("Назад") }
            }
        )
    }

    // Диалог действия: принять / отклонить
    transferToRespond?.let { transfer ->
        TransferActionDialog(
            transfer = transfer,
            isLoading = isRespondingTransfer,
            onDismiss = {
                if (!isRespondingTransfer) transferToRespond = null
            },
            onAccept = { comment ->
                isRespondingTransfer = true
                assetViewModel.respondToTransfer(
                    transferId = transfer.transferId,
                    action = "accept",
                    assetId = assetId,
                    comment = comment,
                    onSuccess = { response ->
                        isRespondingTransfer = false
                        transferToRespond = null
                        Toast.makeText(context, response.message, Toast.LENGTH_LONG).show()
                    },
                    onError = { error ->
                        isRespondingTransfer = false
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                )
            },
            onDecline = { comment ->
                isRespondingTransfer = true
                assetViewModel.respondToTransfer(
                    transferId = transfer.transferId,
                    action = "decline",
                    comment = comment,
                    onSuccess = { response ->
                        isRespondingTransfer = false
                        transferToRespond = null
                        Toast.makeText(context, response.message, Toast.LENGTH_LONG).show()
                        (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)
                            ?.asset?.assetId?.let { assetId ->
                                assetViewModel.loadAssetTransfers(assetId)
                                assetViewModel.checkTransferExists(assetId)
                            }
                    },
                    onError = { error ->
                        isRespondingTransfer = false
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }

    // ДИАЛОГ ПОДТВЕРЖДЕНИЯ НАЛИЧИЯ
    if (showConfirmDialog) {
        val currentAsset = (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)?.asset
        if (currentAsset != null) {
            ConfirmAssetDialog(
                asset = currentAsset,
                cameraScanEnabled = cameraScanEnabled,
                isLoading = isConfirming,
                onDismiss = {
                    if (!isConfirming) showConfirmDialog = false
                },
                onConfirm = { status, comment ->
                    isConfirming = true
                    assetViewModel.confirmAsset(
                        request = ConfirmAssetRequestDto(
                            assetId = currentAsset.assetId,
                            serialNumber = currentAsset.serialNumber,
                            inventoryId = currentAsset.inventoryId,
                            status = status,
                            comment = comment
                        ),
                        currentAssetId = currentAsset.assetId,
                        onSuccess = { response ->
                            isConfirming = false
                            showConfirmDialog = false
                            Toast.makeText(
                                context,
                                response.message.ifBlank { "Готово" },
                                Toast.LENGTH_LONG
                            ).show()
                            // Перезагружаем подтверждения и последнее подтверждение
                            currentAsset.assetId?.let { id ->
                                assetViewModel.getLastConfirmation(assetId = id)
                                assetViewModel.loadConfirmationsList(assetId = id, page = 1, pageSize = 50)
                            }
                        },
                        onError = { error ->
                            isConfirming = false
                            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                        }
                    )
                }
            )
        }
    }

    // Контент
    AssetDetailsContent(
        uiState = uiState,
        assetStatuses = assetStatuses,
        mvzDepartments = mvzDepartments,
        assetTypes = assetTypes,
        assetHistory = assetHistory,
        isEditing = isEditing,
        editState = editState,
        pagerState = pagerState,
        coroutineScope = coroutineScope,
        onEditStateChange = { newState -> editState = newState },
        onToggleEdit = { isEditing = !isEditing },
        workshops = workshops,
        onSave = {
            editState?.let { state ->
                (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)?.asset?.let { original ->
                    val idToUpdate = original.assetId ?: assetId
                    val materialIdToUpdate = original.materialId ?: materialId

                    if (idToUpdate != null) {
                        assetViewModel.updateAsset(idToUpdate, state.toUpdate(original))
                    } else if (materialIdToUpdate != null) {
                        assetViewModel.upsertAsset(state.toUpdate(original))
                    } else {
                        Log.e("AssetDetailsScreen", "Невозможно обновить: assetId отсутствует")
                    }
                }
            }
        },
        onCancelEdit = {
            isEditing = false
            (uiState as? AssetViewModel.AssetUiState.AssetDetailsLoaded)?.asset?.let { original ->
                editState = AssetEditState.fromAsset(original)
            }
        },
        onBackClick = { navController.popBackStack() },
        onNavigateToNotifications = { assetId -> navController.navigate("asset_notifications/asset/$assetId") },
        onNavigateToParent = { parentId -> navController.navigate("asset_details/$parentId") },
        onRetryClick = {
            firstLoadData(
                viewModel = assetViewModel,
                assetId = assetId,
                materialId = materialId,
            )
        },
        onAddUser = { userType ->
            showEmployeeSearchDialog = userType
            assetViewModel.loadEmployees(page = 1, pageSize = 20)
        },
        onRemoveUser = { userType, user ->
            userPendingRemoval = Pair(userType, user)
        },
        onNextServiceClick = { showNextServiceDatePicker = true },
        onNextCheckClick = { showNextCheckDatePicker = true },
        onDateIssueClick = { showDateIssuePicker = true },
        onDatePurchasingClick = { showDatePurchasingPicker = true },
        onTransferClick = {
            showEmployeeSearchForTransfer = true
            assetViewModel.loadEmployees(page = 1, pageSize = 20)
        },
        assetTransfers = assetTransfers,
        confirmations = confirmations,
        lastConfirmation = lastConfirmation,
        onConformationClick = { showConfirmDialog = true },
        currentEmployeeId = employeeMe?.employeeId,
        onCancelTransfer = { transferId ->
            // Открываем диалог подтверждения через state
            transferToCancel = transferId
        },
        onRespondTransfer = { transfer -> transferToRespond = transfer }
    )
}

fun firstLoadData(
    viewModel: AssetViewModel,
    assetId: Int?,
    materialId: String?,
) {
    viewModel.loadAssetDetails(assetId = assetId, materialId = materialId)
    viewModel.loadAssetStatuses()
    viewModel.loadAssetTypes()
    viewModel.getEmployeeMe()
    viewModel.loadWorkshops()
    viewModel.loadMvzDepartments()

    // Загружаем подтверждения асинхронно, не блокируя основной экран
    if (assetId != null) {
        viewModel.loadConfirmationsList(assetId = assetId, page = 1, pageSize = 50)
        viewModel.getLastConfirmation(assetId = assetId)
    }
}

// ================= CONTENT: UI + TABS =================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailsContent(
    uiState: AssetViewModel.AssetUiState,
    assetStatuses: List<AssetStatusDto>,
    mvzDepartments: List<MvzDepartments>,
    assetTypes: List<AssetTypeDto>,
    assetHistory: List<AssetHistoryDto>,
    workshops: List<Workshop>,
    isEditing: Boolean,
    editState: AssetEditState?,
    pagerState: PagerState,
    coroutineScope: CoroutineScope,
    onEditStateChange: (AssetEditState) -> Unit,
    onToggleEdit: () -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
    onBackClick: () -> Unit,
    onNavigateToNotifications: (Int) -> Unit,
    onNavigateToParent: (Int) -> Unit,
    onRetryClick: () -> Unit,
    onAddUser: ((UserType) -> Unit)? = null,
    onRemoveUser: ((UserType, AssetUserFullResponse) -> Unit)? = null,
    onNextServiceClick: (() -> Unit)? = null,
    onNextCheckClick: (() -> Unit)? = null,
    onDateIssueClick: (() -> Unit)? = null,
    onDatePurchasingClick : (() -> Unit)? = null,
    onTransferClick: () -> Unit,
    assetTransfers: List<AssetTransferDto>,
    confirmations: List<AssetConfirmationResponseDto>,
    lastConfirmation: AssetConfirmationResponseDto?,
    onConformationClick: () -> Unit,
    currentEmployeeId: String?,
    onCancelTransfer: (Int) -> Unit,
    onRespondTransfer: (AssetTransferDto) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        when (uiState) {
            is AssetViewModel.AssetUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SplashLoadingScreen()
                }
            }
            is AssetViewModel.AssetUiState.Error -> {
                MyCustomActionBar(
                    text = "Загрузка актива...",
                    onBackClick = onBackClick,
                )
                ErrorStateView(
                    message = uiState.message,
                    onRetry = onRetryClick,
                    modifier = Modifier.fillMaxSize()
                )
            }
            is AssetViewModel.AssetUiState.AssetDetailsLoaded -> {
                val asset = uiState.asset
                Column(modifier = Modifier.fillMaxSize()) {
                    // ActionBar (только Назад + Редактировать / Save+Cancel)
                    MyCustomActionBar(
                        text = asset.name,
                        onBackClick = onBackClick,
                        actionButton = {
                            Row {
                                if (isEditing) {
                                    IconButton(onClick = onSave) {
                                        Icon(
                                            Icons.Default.Save, "Сохранить",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = onCancelEdit) {
                                        Icon(
                                            Icons.Default.Close, "Отмена",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                } else {
                                    IconButton(onClick = onToggleEdit) {
                                        Icon(
                                            Icons.Default.Edit, "Редактировать",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    )
                    // Вкладки
                    TabRow(
                        selectedTabIndex = pagerState.currentPage,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Tab(
                            selected = pagerState.currentPage == 0,
                            onClick = { coroutineScope.launch { pagerState.animateScrollToPage(0) } },
                            text = { Text("Основное") }
                        )
                        Tab(
                            selected = pagerState.currentPage == 1,
                            onClick = { coroutineScope.launch { pagerState.animateScrollToPage(1) } },
                            text = { Text("Люди") }
                        )
                        Tab(
                            selected = pagerState.currentPage == 2,
                            onClick = { coroutineScope.launch { pagerState.animateScrollToPage(2) } },
                            text = { Text("История") }
                        )
                    }

                    // Контент вкладок (свайп)
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (page) {
                            0 -> MainInfoTab(
                                asset = asset,
                                assetTypes = assetTypes,
                                assetStatuses = assetStatuses,
                                mvzDepartments = mvzDepartments,
                                workshops = workshops,
                                isEditing = isEditing,
                                editState = editState,
                                onEditStateChange = onEditStateChange,
                                onNavigateToParent = onNavigateToParent,
                                onNextServiceClick = onNextServiceClick,
                                onNextCheckClick = onNextCheckClick,
                                onDateIssueClick = onDateIssueClick,
                                onDatePurchasingClick = onDatePurchasingClick,
                                onSave = onSave
                            )

                            1 -> UsersTab(
                                asset = asset,
                                isEditing = isEditing,
                                editState = editState,
                                onAddUser = onAddUser,
                                onRemoveUser = onRemoveUser,
                                onTransferClick = onTransferClick,
                                onCancelTransfer = onCancelTransfer,
                                transfers = assetTransfers,
                                confirmations = confirmations,
                                lastConfirmation = lastConfirmation,
                                onConformationClick = onConformationClick,
                                currentEmployeeId = currentEmployeeId,
                                onRespondTransfer = onRespondTransfer,
                            )

                            2 -> HistoryTab(
                                asset = asset,
                                history = assetHistory,
                                onNavigateToNotifications = onNavigateToNotifications
                            )
                        }
                    }
                }
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SplashLoadingScreen()
                }
            }
        }
    }
}

// ================= FIXED HEADER CARD =================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetHeaderCard(
    asset: AssetResponseDto,
    isEditing: Boolean = true,
    assetStatuses: List<AssetStatusDto>,
    editState: AssetEditState?,
    onStatusChange: (Int?) -> Unit
) {
    val currentStatusId = if (isEditing) editState?.assetStatusId ?: asset.assetStatusId
    else asset.assetStatusId

    val statusText = assetStatuses.find { it.id == currentStatusId }?.status
        ?: asset.assetStatus ?: "Не указан"

    val statusColor = when (statusText.lowercase()) {
        "приемка", "отремонтирован", "на складе", "в работе", "в эксплуатации" -> Color(
            0,
            150,
            0,
            170
        )

        "удален", "списан" -> Color(220, 0, 0, 170)
        "на обслуживании", "ожидает зч", "требует проверки", "в ремонте" -> Color(255, 193, 7, 170)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = statusColor.copy(alpha = 0.15f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Иконка статуса
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (currentStatusId == 10) Icons.Default.CheckCircle else Icons.Default.Info,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    if (isEditing) {
                        var expanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }) {
                            OutlinedTextField(
                                value = statusText,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Статус") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                )
                            )
                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }) {
                                assetStatuses.forEach { statusDto ->
                                    DropdownMenuItem(
                                        text = { Text(statusDto.status) },
                                        onClick = {
                                            onStatusChange(statusDto.id)
                                            expanded = false
                                        },
                                        leadingIcon = {
                                            if (statusDto.id == currentStatusId) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    null,
                                                    Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            "Статус", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            statusText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactIdRow(icon: ImageVector, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
    ) {
        Icon(
            icon, null, Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "$label: ", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value, style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

// ================= TAB 1: MAIN INFO =================
@Composable
fun MainInfoTab(
    asset: AssetResponseDto,
    assetTypes: List<AssetTypeDto>,
    assetStatuses: List<AssetStatusDto>,
    mvzDepartments: List<MvzDepartments>,
    workshops: List<Workshop>,
    isEditing: Boolean,
    editState: AssetEditState?,
    onEditStateChange: (AssetEditState) -> Unit,
    onNavigateToParent: (Int) -> Unit,
    onNextServiceClick: (() -> Unit)?,
    onNextCheckClick: (() -> Unit)?,
    onDateIssueClick: (() -> Unit)?,
    onDatePurchasingClick: (() -> Unit)?,
    onSave: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            // Фиксированный хедер со статусом
            AssetHeaderCard(
                asset = asset,
//                isEditing = isEditing,
                assetStatuses = assetStatuses,
                editState = editState,
                onStatusChange = { newStatusId ->
                    editState?.let { state ->
                        onEditStateChange(state.copy(assetStatusId = newStatusId))
                        onSave()
                    }
                }
            )
        }
        item {
            if (isEditing) {
                EditableInfoSection(
                    asset = asset,
                    assetTypes = assetTypes,
                    editState = editState ?: AssetEditState.fromAsset(asset),
                    onEditStateChange = onEditStateChange,
                    onDateIssueClick = onDateIssueClick,
                    onDatePurchasingClick = onDatePurchasingClick
                )
            } else {
                ReadOnlyInfoSection(asset = asset, onNavigateToParent = onNavigateToParent)
            }
        }
        item {
            DepartmentFromCard(
                code = asset.costCenterCodeFrom,
                name = asset.costCenterNameFrom,
//                isEditing = isEditing,
                mvzDepartments = mvzDepartments,
                editState = editState,
                onEditStateChange = onEditStateChange
            )
        }
        item {
            DepartmentToCard(
                code = asset.costCenterCode,
                name = asset.costCenterName,
                isEditing = isEditing,
                mvzDepartments = mvzDepartments,
                editState = editState,
                onEditStateChange = onEditStateChange
            )
        }
        item {
            ServiceCard(
                asset = asset,
                isEditing = isEditing,
                editState = editState,
                onEditStateChange = onEditStateChange,
                onNextServiceClick = onNextServiceClick
            )
        }
        item {
            CheckCard(
                asset = asset,
                isEditing = isEditing,
                editState = editState,
                onEditStateChange = onEditStateChange,
                onNextCheckClick = onNextCheckClick
            )
        }
        item {
            LocationCard(
                location = asset.location,
                workshops = workshops,
                isEditing = isEditing,
                editState = editState,
                onEditStateChange = onEditStateChange
            )
        }
    }
}

// ================= TAB 2: USERS =================
@Composable
fun UsersTab(
    asset: AssetResponseDto,
    isEditing: Boolean,
    editState: AssetEditState?,
    onAddUser: ((UserType) -> Unit)?,
    onRemoveUser: ((UserType, AssetUserFullResponse) -> Unit)?,
    onTransferClick: () -> Unit,
    transfers: List<AssetTransferDto>,
    confirmations: List<AssetConfirmationResponseDto>,
    lastConfirmation: AssetConfirmationResponseDto?,
    onConformationClick: () -> Unit,
    currentEmployeeId: String?,
    onCancelTransfer: (Int) -> Unit,
    onRespondTransfer: (AssetTransferDto) -> Unit
) {
    val currentUsers = editState?.currentUsers ?: asset.users
    val currentServingUsers = editState?.currentServingUsers ?: asset.servingUsers

    // Определяем: есть ли текущий пользователь среди владельцев
    val isCurrentUserOwner = currentEmployeeId != null &&
            currentUsers?.any { it.employeeId == currentEmployeeId } == true

    // Проверяем, пуст ли вообще весь контент вкладки (кроме режима редактирования)
    val isEverythingEmpty = currentUsers.isNullOrEmpty() &&
            currentServingUsers.isNullOrEmpty() &&
            transfers.isEmpty() &&
            !isEditing

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
        // Если всё пусто, центрируем заглушку по вертикали
        // verticalArrangement = if (isEverythingEmpty) Arrangement.Center else Arrangement.spacedBy(12.dp)
    ) {
        if (isEverythingEmpty) {
            // ЗАГЛУШКА, ЕСЛИ НИКОГО НЕТ
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.GroupOff,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Сотрудники не назначены",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            // ОБЫЧНЫЙ КОНТЕНТ

//            // Кнопка "Передать актив" — только если мы владелец
//            if (!isEditing && isCurrentUserOwner) {
//                item {
//                    Spacer(Modifier.height(8.dp))
//                    Button(
//                        onClick = onTransferClick,
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .height(56.dp),
//                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
//                    ) {
//                        Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(20.dp))
//                        Spacer(Modifier.width(8.dp))
//                        Text(
//                            "Передать актив",
//                            style = MaterialTheme.typography.bodyLarge,
//                            fontWeight = FontWeight.SemiBold
//                        )
//                    }
//                    Spacer(Modifier.height(16.dp))
//                }
//            }
//
//            // Кнопка "Подтвердить наличие актива"
//            if (!isEditing && lastConfirmation != null && lastConfirmation.status == "pending") {
//                item {
//                    Spacer(Modifier.height(8.dp))
//                    Button(
//                        onClick = onConformationClick,
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .height(56.dp),
//                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
//                    ) {
//                        Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(20.dp))
//                        Spacer(Modifier.width(8.dp))
//                        Text(
//                            "Подтвердить наличие актива",
//                            style = MaterialTheme.typography.bodyLarge,
//                            fontWeight = FontWeight.SemiBold
//                        )
//                    }
//                    Spacer(Modifier.height(16.dp))
//                }
//            }

            // === Карточка «Управление» — все действия с людьми ===
            val hasPendingConfirmation = !isEditing &&
                    lastConfirmation != null &&
                    lastConfirmation.status.equals("pending", ignoreCase = true)

            val showActionsCard = !isEditing && (isCurrentUserOwner || hasPendingConfirmation)

            if (showActionsCard) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Кнопка «Подтвердить наличие актива» — только если есть pending
                            if (hasPendingConfirmation) {
                                Button(
                                    onClick = onConformationClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.FactCheck, null, Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Подтвердить наличие",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                            }

                            // Кнопка «Передать актив» — только если мы владелец
                            if (isCurrentUserOwner) {
                                Button(
                                    onClick = onTransferClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Передать актив",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            // Если ни одно условие не сработало — не рендерим карточку (showActionsCard = false)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            // Владелец
            item {
                UsersSection(
                    title = "Владелец",
                    users = currentUsers,
                    icon = Icons.Default.Person,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    isEditing = isEditing,
                    onAddUser = if (isEditing) {
                        { onAddUser?.invoke(UserType.USER) }
                    } else null,
                    onRemoveUser = onRemoveUser
                )
            }

            // Обслуживающий персонал
            item {
                UsersSection(
                    title = "Обслуживающий персонал",
                    users = currentServingUsers,
                    icon = Icons.Default.Build,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    isEditing = isEditing,
                    onAddUser = if (isEditing) {
                        { onAddUser?.invoke(UserType.SERVING) }
                    } else null,
                    onRemoveUser = onRemoveUser
                )
            }

            // Подтверждения актива
            if (!isEditing && confirmations.isNotEmpty()) {
                item {
                    AssetConfirmationsSection(confirmations = confirmations)
                }
            }

            // История передач
            if (!isEditing && transfers.isNotEmpty()) {
                item {
                    AssetTransfersSection(
                        transfers = transfers,
                        currentEmployeeId = currentEmployeeId,
                        onCancelTransfer = onCancelTransfer,
                        onRespondTransfer = onRespondTransfer
                    )
                }
            }
        }
    }
}

// ================= TAB 3: HISTORY =================
@Composable
fun HistoryTab(
    asset: AssetResponseDto,
    history: List<AssetHistoryDto>,
    onNavigateToNotifications: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Уведомления (переход на отдельный экран)
        item {
            asset.assetId?.let { assetId ->
                OutlinedCard(
                    onClick = { onNavigateToNotifications(assetId) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.NotificationsActive, null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Уведомления по активу",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Все связанные уведомления и действия",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Заголовок истории
        item {
            Text(
                "История изменений",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (history.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Outlined.History, null,
                            Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "История изменений пока пуста",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(history) { entry ->
                HistoryItemCard(entry = entry)
            }
        }
    }
}

@Composable
private fun HistoryItemCard(entry: AssetHistoryDto) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                alpha = 0.5f
            )
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = entry.fieldName ?: "Поле",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    entry.changedAt.formatIsoToReadable() ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Кем: ${entry.changerFullNameRu}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (entry.oldValue != null || entry.newValue != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Было
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                "Было", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                entry.oldValue ?: "—",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    // Стало
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                "Стало", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                entry.newValue ?: "—",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InfoSectionCard(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(32.dp))
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
            content()
        }
    }
}

@Composable
fun ReadOnlyInfoSection(asset: AssetResponseDto, onNavigateToParent: (Int) -> Unit) {
    InfoSectionCard(icon = Icons.Default.Info, title = "Основная информация") {
        InfoRow(label = "Asset ID", value = asset.assetId.toString())   // TODO: удалить для PROD
        InfoRow(label = "Номер SAP", value = asset.materialId)          // TODO: удалить для PROD
        InfoRow(label = "Название", value = asset.name)
        InfoRow(label = "Серийный номер", value = asset.serialNumber)
        InfoRow(label = "Инв. номер", value = asset.inventoryId)
        InfoRow(label = "Тип", value = asset.assetTypeName)
        InfoRow(label = "Класс", value = asset.materialClassName)
        InfoRow(label = "Код класса", value = asset.materialClass)
        InfoRow(label = "Модель", value = asset.modelName)
        InfoRow(label = "Количество", value = asset.quantity.toString())
        InfoRow(label = "Производитель", value = asset.manufacturerName)
        InfoRow(label = "Поставщик", value = asset.vendorName)
        InfoRow(label = "Дата выдачи", value = asset.dateIssue)
        InfoRow(label = "Дата покупки", value = asset.datePurchasing)
        InfoRowWriteOffDate(label = "Дата списания", value = asset.writeOffDate.toString())
        InfoRow(label = "Операционная система", value = asset.osName)
        asset.parentName?.let { parentName ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { asset.parentId?.let(onNavigateToParent) }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Родительский актив: ", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        parentName, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew, null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
        }
        asset.comment?.let { comment ->
            Spacer(Modifier.height(8.dp))
            Text(
                "Комментарий: ", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                comment, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
            HorizontalDivider(
                modifier = Modifier,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditableInfoSection(
    asset: AssetResponseDto,
    assetTypes: List<AssetTypeDto>,
    editState: AssetEditState,
    onEditStateChange: (AssetEditState) -> Unit,
    onDateIssueClick: (() -> Unit)?,
    onDatePurchasingClick: (() -> Unit)?
) {
    InfoSectionCard(icon = Icons.Default.Edit, title = "Редактирование") {
        OutlinedTextField(
            value = editState.name ?: "",
            onValueChange = { onEditStateChange(editState.copy(name = it.take(150))) },
            label = { Text("Название") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.serialNumber ?: "",
            onValueChange = { onEditStateChange(editState.copy(serialNumber = it.take(100))) },
            label = { Text("Серийный номер") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,

        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.inventoryId ?: "",
            onValueChange = { onEditStateChange(editState.copy(inventoryId = it.take(100))) },
            label = { Text("Инв. номер") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))

        var expanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }) {
            OutlinedTextField(
                value = assetTypes.find { it.assetTypeId == editState.assetTypeId }?.name
                    ?: "Выберите тип",
                onValueChange = {},
                readOnly = true,
                label = { Text("Тип актива") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(),
                singleLine = true
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }) {
                assetTypes.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type.name) },
                        onClick = {
                            onEditStateChange(editState.copy(assetTypeId = type.assetTypeId))
                            expanded = false
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.modelName ?: "",
            onValueChange = { onEditStateChange(editState.copy(modelName = it.take(300))) },
            label = { Text("Модель") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.quantity?.toString() ?: "",
            onValueChange = { onEditStateChange(editState.copy(quantity = it.toIntOrNull())) },
            label = { Text("Количество") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.manufacturerName ?: "",
            onValueChange = { onEditStateChange(editState.copy(manufacturerName = it.take(100))) },
            label = { Text("Производитель") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.vendorName ?: "",
            onValueChange = { onEditStateChange(editState.copy(vendorName = it.take(100))) },
            label = { Text("Поставщик") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.dateIssue ?: "",
            onValueChange = { },
            label = { Text("Дата выдачи") },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onDateIssueClick?.invoke() },
            readOnly = true,
            singleLine = true,
            placeholder = { Text("ДД.ММ.ГГГГ") },
            trailingIcon = {
                if (onDateIssueClick != null) {
                    IconButton(onClick = onDateIssueClick) {
                        Icon(Icons.Default.CalendarToday, "Выбрать дату")
                    }
                }
            }
        )

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.datePurchasing ?: "",
            onValueChange = { },
            label = { Text("Дата покупки") },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onDatePurchasingClick?.invoke() },
            readOnly = true,
            singleLine = true,
            placeholder = { Text("ДД.ММ.ГГГГ") },
            trailingIcon = {
                if (onDatePurchasingClick != null) {
                    IconButton(onClick = onDatePurchasingClick) {
                        Icon(Icons.Default.CalendarToday, "Выбрать дату")
                    }
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.osName ?: "",
            onValueChange = { onEditStateChange(editState.copy(osName = it.take(100))) },
            label = { Text("Операционная система") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = editState.comment ?: "",
            onValueChange = { onEditStateChange(editState.copy(comment = it.take(500))) },
            label = { Text("Комментарий") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 5
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentFromCard(
    code: String?,
    name: String?,
    isEditing: Boolean = false,
    mvzDepartments: List<MvzDepartments>,
    editState: AssetEditState?,
    onEditStateChange: (AssetEditState) -> Unit
) {
    InfoSectionCard(icon = Icons.Default.Business, title = "Ответственное МВЗ") {
        if (!isEditing) {
            val isDeleted = name?.startsWith("#") == true

            if (!isDeleted) {
                Text(
                    text = name?.takeIf { it.isNotBlank() } ?: "Без названия",
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Text(
                    text = code?.takeIf { it.isNotBlank() } ?: "Без кода",
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            } else {
                Text(
                    "Удален",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = name.takeIf { it.isNotBlank() } ?: "Без названия",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Text(
                    text = code?.takeIf { it.isNotBlank() } ?: "Без кода",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            }
        } else {
            var expanded by remember { mutableStateOf(false) }
            val currentCode = editState?.costCenterCodeFrom ?: code
            val displayText = if (currentCode.isNullOrBlank()) {
                "Выберите МВЗ"
            } else {
                mvzDepartments.find { it.departmentCode == currentCode }?.departmentName
                    ?: "Неизвестный МВЗ ($currentCode)"
            }

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = displayText,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("МВЗ (Откуда)") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    singleLine = true
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    mvzDepartments.forEach { dept ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = dept.departmentName?.takeIf { it.isNotBlank() }
                                            ?: "Без названия",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = dept.departmentCode?.takeIf { it.isNotBlank() }
                                            ?: "Без кода",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                editState?.let { state ->
                                    onEditStateChange(
                                        state.copy(
                                            costCenterCodeFrom = dept.departmentCode ?: "",
                                            costCenterNameFrom = dept.departmentName ?: ""
                                        )
                                    )
                                }
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentToCard(
    code: String?,
    name: String?,
    isEditing: Boolean,
    mvzDepartments: List<MvzDepartments>,
    editState: AssetEditState?,
    onEditStateChange: (AssetEditState) -> Unit
) {
    InfoSectionCard(icon = Icons.Default.AccountTree, title = "МВЗ Пользователь") {
        if (!isEditing) {
            val isDeleted = name?.startsWith("#") == true

            if (!isDeleted) {
                Text(
                    text = name?.takeIf { it.isNotBlank() } ?: "Без названия",
                    style = MaterialTheme.typography.bodySmall,
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Text(
                    text = code?.takeIf { it.isNotBlank() } ?: "Без кода",
                    style = MaterialTheme.typography.bodySmall,
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            } else {
                Text(
                    "Удален",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = name.takeIf { it.isNotBlank() } ?: "Без названия",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Text(
                    text = code?.takeIf { it.isNotBlank() } ?: "Без кода",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                HorizontalDivider(
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            }
        } else {
            var expanded by remember { mutableStateOf(false) }
            val currentCode = editState?.costCenterCode ?: code
            val displayText = if (currentCode.isNullOrBlank()) {
                "Выберите МВЗ"
            } else {
                mvzDepartments.find { it.departmentCode == currentCode }?.departmentName
                    ?: "Неизвестный МВЗ ($currentCode)"
            }

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = displayText,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("МВЗ (Куда)") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    singleLine = true
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    mvzDepartments.forEach { dept ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = dept.departmentName?.takeIf { it.isNotBlank() }
                                            ?: "Без названия",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = dept.departmentCode?.takeIf { it.isNotBlank() }
                                            ?: "Без кода",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                editState?.let { state ->
                                    onEditStateChange(
                                        state.copy(
                                            costCenterCode = dept.departmentCode ?: "",
                                            costCenterName = dept.departmentName ?: ""
                                        )
                                    )
                                }
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationCard(
    location: AssetLocationResponse?,
    workshops: List<Workshop>,
    isEditing: Boolean,
    editState: AssetEditState?,
    onEditStateChange: (AssetEditState) -> Unit
) {
    // Если локации нет, вообще не показываем карточку
    if (location == null && !isEditing) return

    InfoSectionCard(icon = Icons.Default.LocationOn, title = "Локация") {
        if (!isEditing) {
            // Режим просмотра
            InfoRow(label = "Цех", value = location?.workshopName ?: "")
            InfoRow(label = "Место", value = location?.place ?: "")
            InfoRow(label = "Этаж", value = location?.level?.toString() ?: "")
        } else {
            // Режим редактирования
            // Берем текущее состояние локации, или создаем его из оригинальной, если его еще нет
            val currentLocation = editState?.location ?: location.let {
                AssetLocationUpdate(
                    workshopId = it?.workshopId,
                    place = it?.place,
                    level = it?.level,
                    x = it?.x,
                    y = it?.y
                )
            }


            if (currentLocation != null) {
                var expanded by remember { mutableStateOf(false) }

                // Находим имя цеха по ID для отображения в текстовом поле
                val selectedWorkshopName = workshops.find { it.workshopId == currentLocation.workshopId }?.name
                    ?: "Выберите цех"

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedWorkshopName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Цех") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(),
                        singleLine = true
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        workshops.forEach { workshop ->
                            DropdownMenuItem(
                                text = { Text(workshop.name) },
                                onClick = {
                                    editState?.let { state ->
                                        onEditStateChange(
                                            state.copy(
                                                // Обновляем только workshopId, имя подтянется из справочника
                                                location = currentLocation.copy(workshopId = workshop.workshopId)
                                            )
                                        )
                                    }
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = currentLocation.place ?: "",
                    onValueChange = { newValue ->
                        editState?.let { state ->
                            onEditStateChange(
                                state.copy(
                                    location = currentLocation.copy(place = newValue.take(100))
                                )
                            )
                        }
                    },
                    label = { Text("Место") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = currentLocation.level?.toString() ?: "",
                    onValueChange = { newValue ->
                        editState?.let { state ->
                            onEditStateChange(
                                state.copy(
                                    location = currentLocation.copy(level = newValue.take(2).toIntOrNull())
                                )
                            )
                        }
                    },
                    label = { Text("Этаж") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        }

        // Кнопка "Открыть карту" (оставляем как заглушку)
        Spacer(Modifier.height(12.dp))
        val ctx = LocalContext.current
        OutlinedButton(
            onClick = {
                Toast.makeText(ctx, "В разработке...", Toast.LENGTH_LONG).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Открыть карту")
        }
    }
}

@Composable
fun ServiceCard(
    asset: AssetResponseDto,
    isEditing: Boolean,
    editState: AssetEditState?,
    onEditStateChange: (AssetEditState) -> Unit,
    onNextServiceClick: (() -> Unit)?
) {
    InfoSectionCard(icon = Icons.Default.MiscellaneousServices, title = "Сервис") {
        if (!isEditing) {
            InfoRow(
                label = "Дата обслуживания",
                value = asset.nextService?.formatIsoToReadable()
            )
            InfoRow(
                label = "Период (дни)",
                value = (editState?.servicePeriod ?: asset.servicePeriod)?.toString()
            )
        } else {
            OutlinedTextField(
                value = editState?.nextService ?: asset.nextService ?: "",
                onValueChange = { },
                label = { Text("Дата обслуживания") },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNextServiceClick?.invoke() },
                readOnly = true,
                placeholder = { Text("ДД.ММ.ГГГГ") },
                trailingIcon = {
                    IconButton(onClick = { onNextServiceClick?.invoke() }) {
                        Icon(Icons.Default.CalendarToday, "Выбрать дату")
                    }
                },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = editState?.servicePeriod?.toString() ?: "",
                onValueChange = { input ->
                    val period: Int? = if (input.isBlank()) {
                        null
                    } else {
                        input.toIntOrNull()
                    }
                    editState?.let { state ->
                        onEditStateChange(state.copy(servicePeriod = period))
                    }
                },
                label = { Text("Период (дни)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(min = 60.dp),
                singleLine = true
            )
        }
    }
}

@Composable
fun CheckCard(
    asset: AssetResponseDto,
    isEditing: Boolean,
    editState: AssetEditState?,
    onEditStateChange: (AssetEditState) -> Unit,
    onNextCheckClick: (() -> Unit)?
) {
    InfoSectionCard(icon = Icons.Default.LibraryAddCheck, title = "Проверка") {
        if (!isEditing) {
            InfoRow(
                label = "Дата проверки",
                value = asset.nextCheck?.formatIsoToReadable()
            )
            InfoRow(
                label = "Период (дни)",
                value = (editState?.checkPeriod ?: asset.checkPeriod)?.toString()
            )
        } else {
            OutlinedTextField(
                value = editState?.nextCheck ?: asset.nextCheck ?: "",
                onValueChange = { },
                label = { Text("Дата проверки") },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNextCheckClick?.invoke() },
                readOnly = true,
                placeholder = { Text("ДД.ММ.ГГГГ") },
                trailingIcon = {
                    IconButton(onClick = { onNextCheckClick?.invoke() }) {
                        Icon(Icons.Default.CalendarToday, "Выбрать дату")
                    }
                },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = editState?.checkPeriod?.toString() ?: "",
                onValueChange = { input ->
                    val period: Int? = if (input.isBlank()) {
                        null
                    } else {
                        input.toIntOrNull()
                    }
                    editState?.let { state ->
                        onEditStateChange(state.copy(checkPeriod = period))
                    }
                },
                label = { Text("Период (дни)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(min = 60.dp),
                singleLine = true
            )
        }
    }
}

@Composable
fun UsersSection(
    title: String,
    users: List<AssetUserFullResponse>?,
    icon: ImageVector,
    color: Color = MaterialTheme.colorScheme.surfaceVariant,
    isEditing: Boolean = false,
    initiallyExpanded: Boolean = false,
    onAddUser: ((UserType) -> Unit)? = null,
    onRemoveUser: ((UserType, AssetUserFullResponse) -> Unit)? = null
) {
    if (users.isNullOrEmpty() && !isEditing) return

    val userType = when (title) {
        "Владелец" -> UserType.USER
        "Обслуживающий персонал" -> UserType.SERVING
        else -> UserType.USER
    }

    val count = users?.size ?: 0

    CollapsibleSectionCard(
        icon = icon,
        title = title,
        subtitle = if (count > 0) {
            "$count ${pluralize(count, "сотрудник", "сотрудника", "сотрудников")}"
        } else if (isEditing) {
            "Нет сотрудников"
        } else null,
        initiallyExpanded = initiallyExpanded
    ) {
        // Список пользователей
        users?.forEach { user ->
            ExpandableUserCard(
                user = user,
                color = color,
                icon = icon,
                isEditing = isEditing,
                onRemoveUser = if (isEditing && onRemoveUser != null) {
                    { onRemoveUser(userType, user) }
                } else null
            )
        }

        // Кнопка «Добавить» — только в режиме редактирования
        if (onAddUser != null && isEditing) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onAddUser(userType) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Добавить")
            }
        }

        // Если в режиме редактирования и список пуст — показать подсказку
        if (isEditing && users.isNullOrEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Сотрудники не назначены. Нажмите «Добавить», чтобы добавить.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExpandableUserCard(
    user: AssetUserFullResponse,
    color: Color,
    icon: ImageVector,
    isEditing: Boolean,
    onRemoveUser: ((AssetUserFullResponse) -> Unit)? = null
) {
    var expanded by rememberSaveable(user.guid) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { expanded = !expanded },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .animateContentSize(animationSpec = spring())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50), color = color,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon, null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        user.fullNameRu,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    user.position?.name?.let { position ->
                        Text(
                            position,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (onRemoveUser != null && isEditing) {
                    IconButton(
                        onClick = { onRemoveUser(user) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close, "Удалить",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InfoRowSmall(label = "ФИО", value = user.fullNameRu)
                    user.position?.name?.let { position ->
                        InfoRowSmall(label = "Должность", value = position)
                    }
                    InfoRowSmall(label = "Таб. номер", value = user.employeeId)
                    user.department?.shortName?.let { dept ->
                        InfoRowSmall(label = "Департамент", value = dept)
                    }
                    user.division?.shortName?.let { division ->
                        InfoRowSmall(label = "Отдел", value = division)
                    }
                    user.group?.shortName?.let { group ->
                        InfoRowSmall(label = "Группа", value = group)
                    }
                    if (user.startDate != null || user.endDate != null) {
                        InfoRowSmall(
                            label = "Период владения",
                            value = "${user.startDate ?: "–"} – ${user.endDate ?: "∞"}"
                        )
                    }
                    user.assignmentType?.let { type ->
                        InfoRowSmall(
                            label = "Тип",
                            value = when (type) {
                                "user" -> "Пользователь"
                                "serving" -> "Обслуживающий"
                                else -> type
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetTransfersSection(
    transfers: List<AssetTransferDto>,
    currentEmployeeId: String?,
    onCancelTransfer: (Int) -> Unit,
    onRespondTransfer: (AssetTransferDto) -> Unit
) {
    // Считаем сколько ещё «в ожидании» — покажем в шапке
    val pendingCount = transfers.count { it.status.equals("PENDING", ignoreCase = true) }

    CollapsibleSectionCard(
        icon = Icons.Default.SwapHoriz,
        title = "История передач",
        subtitle = buildString {
            append("${transfers.size} ")
            append(pluralize(transfers.size, "запись", "записи", "записей"))
            if (pendingCount > 0) append(" · $pendingCount в ожидании")
        },
        initiallyExpanded = false
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            transfers.forEach { transfer ->
                AssetTransferCard(
                    transfer = transfer,
                    currentEmployeeId = currentEmployeeId,
                    onCancelTransfer = onCancelTransfer,
                    onRespondTransfer = onRespondTransfer
                )
            }
        }
    }
}

@Composable
private fun AssetTransferCard(
    transfer: AssetTransferDto,
    currentEmployeeId: String?,
    onCancelTransfer: (Int) -> Unit,
    onRespondTransfer: (AssetTransferDto) -> Unit
) {
    var expanded by rememberSaveable(transfer.transferId) { mutableStateOf(false) }
    val statusInfo = transferStatusInfo(transfer.status)

    // Показываем кнопку отмены, если:
    // 1. Transfer в статусе PENDING
    // 2. Мы инициатор
    val canCancel = transfer.status.equals("PENDING", ignoreCase = true) &&
            currentEmployeeId != null &&
            transfer.initiator.employeeId == currentEmployeeId

    val canRespond = transfer.status.equals("PENDING", ignoreCase = true) &&
            currentEmployeeId != null &&
            transfer.targetEmployee.employeeId == currentEmployeeId

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .animateContentSize(animationSpec = spring()),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = statusInfo.containerColor.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Верхняя строка: дата + статус
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = transfer.createdAt.formatIsoToReadable() ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusInfo.containerColor
                ) {
                    Text(
                        text = statusInfo.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusInfo.contentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Кто кому
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "От кого",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        transfer.initiator.fullName ?: transfer.initiator.employeeId,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    Icons.Default.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Кому",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        transfer.targetEmployee.fullName ?: transfer.targetEmployee.employeeId,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Иконка раскрытия
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Раскрытая часть
            if (expanded) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Spacer(Modifier.height(10.dp))

                // Роль
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Badge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Роль: ${transfer.assignmentTypeRu ?: transfer.assignmentType}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // ID передачи
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ConfirmationNumber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "ID передачи: ${transfer.transferId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Комментарий инициатора
                transfer.initiatorComment?.takeIf { it.isNotBlank() }?.let { comment ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Комментарий инициатора",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        comment,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Комментарий получателя
                transfer.responderComment?.takeIf { it.isNotBlank() }?.let { comment ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Комментарий получателя",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        comment,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Дата ответа
                transfer.respondedAt?.let { respondedAt ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Ответ: ${respondedAt.formatIsoToReadable() ?: respondedAt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }

                // Кнопка «Действие» (принять/отклонить)
                if (canRespond) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onRespondTransfer(transfer) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Действие")
                    }
                }

                // Кнопка отмены (для инициатора)
                if (canCancel) {
                    Spacer(Modifier.height(if (canRespond) 6.dp else 12.dp))
                    OutlinedButton(
                        onClick = { onCancelTransfer(transfer.transferId) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Cancel,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Отменить передачу")
                    }
                }
            }
        }
    }
}

// ================= СЕКЦИЯ ПОДТВЕРЖДЕНИЙ =================
@Composable
private fun AssetConfirmationsSection(
    confirmations: List<AssetConfirmationResponseDto>
) {
    if (confirmations.isEmpty()) return

    val pendingCount = confirmations.count { it.status.equals("pending", ignoreCase = true) }

    CollapsibleSectionCard(
        icon = Icons.Default.VerifiedUser,
        title = "Подтверждения наличия",
        subtitle = buildString {
            append("${confirmations.size} ")
            append(pluralize(confirmations.size, "запись", "записи", "записей"))
            if (pendingCount > 0) append(" · $pendingCount в ожидании")
        },
        initiallyExpanded = false
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            confirmations.forEach { confirmation ->
                ConfirmationCard(confirmation = confirmation)
            }
        }
    }
}

// ================= КАРТОЧКА ОДНОГО ПОДТВЕРЖДЕНИЯ =================
@Composable
private fun ConfirmationCard(
    confirmation: AssetConfirmationResponseDto
) {
    var expanded by rememberSaveable(confirmation.id) { mutableStateOf(false) }

    // Надежное получение статуса без enum
    val statusInfo = getConfirmationStatusInfo(confirmation.statusRu)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .animateContentSize(animationSpec = spring()),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = statusInfo.containerColor.copy(alpha = 0.2f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Верхняя строка: Дата + Статус
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = confirmation.createdAt.formatIsoToReadable() ?: "Дата неизвестна",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusInfo.containerColor
                ) {
                    Text(
                        text = statusInfo.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusInfo.contentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Основная информация: Сотрудник
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = confirmation.employeeFullName ?: "Сотрудник",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Таб. номер: ${confirmation.employeeId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Раскрытая часть (только если есть данные)
            if (expanded) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Spacer(Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    confirmation.employeeFullName?.let {
                        InfoRowSmall(label = "ФИО", value = it)
                    }
                    // Безопасный рендер: показываем только если значение не null и не пустое
                    confirmation.assetName?.takeIf { it.isNotBlank() }?.let {
                        InfoRowSmall(label = "Актив", value = it)
                    }

                    confirmation.requestedFullName?.takeIf { it.isNotBlank() }?.let {
                        InfoRowSmall(label = "Инициатор", value = it)
                    }

                    confirmation.comment?.takeIf { it.isNotBlank() }?.let { comment ->
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    "Комментарий",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = comment,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    confirmation.confirmedAt?.takeIf { it.isNotBlank() }?.let {
                        InfoRowSmall(label = "Время подтверждения", value = it.formatIsoToReadable() ?: it)
                    }

                    InfoRowSmall(label = "ID записи", value = "#${confirmation.id}")
                }
            }
        }
    }
}

// ================= ПРОСТОЙ И НАДЕЖНЫЙ ХЕЛПЕР СТАТУСОВ (БЕЗ ENUM) =================
@Composable
private fun getConfirmationStatusInfo(statusRu: String?): StatusInfo {
    // Приводим к нижнему регистру и убираем пробелы для надежного сравнения
    val status = statusRu?.lowercase()?.trim() ?: "неизвестно"

    return when {
        // Используем contains, чтобы ловить "подтверждено", "подтвержден", "подтвержденный" и т.д.
        status.contains("подтвержд") -> StatusInfo(
            label = statusRu ?: "Подтверждено",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
        status.contains("не найден") || status.contains("не найдено") -> StatusInfo(
            label = statusRu ?: "Не найден",
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
        status.contains("поврежден") || status.contains("поврежд") -> StatusInfo(
            label = statusRu ?: "Поврежден",
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )
        status.contains("ожидает") || status.contains("pending") -> StatusInfo(
            label = statusRu ?: "В ожидании",
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Fallback для абсолютно любого другого статуса, чтобы приложение НИКОГДА не упало
        else -> StatusInfo(
            label = statusRu?.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } ?: "Неизвестно",
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Хелпер для статуса
data class StatusInfo(
    val label: String,
    val containerColor: Color,
    val contentColor: Color
)

@Composable
private fun transferStatusInfo(status: String): StatusInfo {
    return when (status.uppercase()) {
        "PENDING" -> StatusInfo(
            label = "Ожидает",
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )

        "ACCEPTED" -> StatusInfo(
            label = "Принята",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )

        "DECLINED" -> StatusInfo(
            label = "Отклонена",
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )

        "CANCELLED" -> StatusInfo(
            label = "Отменена",
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )

        else -> StatusInfo(
            label = status,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ================= ДИАЛОГ ПЕРЕДАЧИ =================
@Composable
fun AssetTransferDialog(
    asset: AssetResponseDto,
    targetEmployee: EmployeeShortResponse,
    isLoading: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (assignmentType: String, comment: String?) -> Unit
) {
    var comment by remember { mutableStateOf("") }
    var assignmentType by remember { mutableStateOf("user") }

    AlertDialog(
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .imePadding(), // Ключевой модификатор для корректной работы с клавиатурой
        onDismissRequest = { if (!isLoading) onDismiss() },
        icon = {
            Icon(
                Icons.AutoMirrored.Filled.Send, null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                "Передать актив",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            asset.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Инв. №: ${asset.inventoryId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        asset.serialNumber?.let { serial ->
                            Text(
                                "Серийный №: $serial",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Получатель",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            targetEmployee.fullNameRu ?: targetEmployee.employeeId,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        targetEmployee.position?.name?.let { position ->
                            Text(
                                position,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Комментарий...") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(assignmentType, comment.takeIf { it.isNotBlank() })
                },
                enabled = !isLoading
            ) {
                if (isLoading) {
                    // Для кнопок лучше оставить CircularProgressIndicator, а не SplashLoadingScreen
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Передать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) { Text("Отмена") }
        }
    )
}

@Composable
fun TransferActionDialog(
    transfer: AssetTransferDto,
    isLoading: Boolean = false,
    onDismiss: () -> Unit,
    onAccept: (comment: String?) -> Unit,
    onDecline: (comment: String?) -> Unit
) {
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .imePadding(), // Ключевой модификатор для корректной работы с клавиатурой
        onDismissRequest = { if (!isLoading) onDismiss() },
        icon = {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                "Действие по передаче",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Информация об инициаторе
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "От кого",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            transfer.initiator.fullName ?: transfer.initiator.employeeId,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Роль
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Роль",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            transfer.assignmentTypeRu ?: transfer.assignmentType,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Комментарий инициатора
                transfer.initiatorComment?.takeIf { it.isNotBlank() }?.let { initComment ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "Комментарий",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                initComment,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // Поле для нашего комментария
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Ваш комментарий (опционально)") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    minLines = 2,
                    maxLines = 4
                )
            }
        },
        confirmButton = {
            // Кнопка "Принять"
            Button(
                onClick = {
                    onAccept(comment.takeIf { it.isNotBlank() })
                },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                if (isLoading) {
                    // Для кнопок лучше оставить CircularProgressIndicator, а не SplashLoadingScreen
                    CircularProgressIndicator(
                        Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Принять")
            }
        },
        dismissButton = {
            // Кнопка "Отклонить"
            OutlinedButton(
                onClick = {
                    onDecline(comment.takeIf { it.isNotBlank() })
                },
                enabled = !isLoading,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(Icons.Default.Close, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Отклонить")
            }
        }
    )
}

@Composable
fun CollapsibleSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }

    Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
        }
    }
}

// ================= ДИАЛОГ ПОДТВЕРЖДЕНИЯ НАЛИЧИЯ =================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmAssetDialog(
    asset: AssetResponseDto,
    cameraScanEnabled: Boolean,
    isLoading: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (status: String, comment: String?) -> Unit
) {
    val context = LocalContext.current

    // "not_found" | "damaged" | "confirmed"
    var selectedStatus by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    // Результат сканирования
    var scannedValue by remember { mutableStateOf<String?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }

    // Камера
    var showCamera by remember { mutableStateOf(false) }

    // Сканер ТСД
    val scannerManager = remember { ScannerManager(context) }

    DisposableEffect(Unit) {
        scannerManager.init()
        onDispose { scannerManager.release() }
    }

    // Совпадает ли скан с инвентарным или серийным номером
    val isScanMatched = remember(scannedValue, asset) {
        val code = scannedValue?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember false
        code.equals(asset.inventoryId, ignoreCase = true) ||
                code.equals(asset.serialNumber, ignoreCase = true)
    }

    // Комментарий обязателен для not_found / damaged
    val isCommentRequired = selectedStatus == "not_found" || selectedStatus == "damaged"
    val isCommentValid = !isCommentRequired || comment.isNotBlank()

    // Кнопка "Подтвердить"
    val isConfirmEnabled = when (selectedStatus) {
        "confirmed" -> isScanMatched
        "not_found", "damaged" -> isCommentValid
        else -> false
    }

    // Функция обработки отсканированного значения
    fun handleScanned(raw: String) {
        if (raw.isBlank()) return
        // Парсим как простой текст или QR-JSON
        val parsed = InventoryQrParser.parseAny(raw) ?: raw.trim()
        scannedValue = parsed
        val matches = parsed.equals(asset.inventoryId, ignoreCase = true) ||
                parsed.equals(asset.serialNumber, ignoreCase = true)
        scanError = if (matches) null
        else "Код '$parsed' не совпадает с инвентарным или серийным номером"
        if (matches) {
            selectedStatus = "confirmed"
            comment = ""
        }
    }

    // Слушаем сканер ТСД
    LaunchedEffect(Unit) {
        scannerManager.barcodeFlow.collect { raw ->
            handleScanned(raw)
        }
    }

    // Диалог камеры
    if (showCamera) {
        CameraScannerDialog(
            onDismiss = { showCamera = false },
            onBarcodeDetected = { code ->
                showCamera = false
                handleScanned(code)
            }
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isLoading,
            dismissOnClickOutside = !isLoading
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .imePadding(),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.FactCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Подтверждение наличия",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // === Карточка актива ===
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            asset.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Инв: ${asset.inventoryId ?: "—"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            asset.serialNumber?.takeIf { it.isNotBlank() }?.let { serial ->
                                Text(
                                    "SN: $serial",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // === Статусы ===

                // 1) Не найден
                ConfirmStatusChip(
                    label = "Не найден",
                    selected = selectedStatus == "not_found",
                    color = MaterialTheme.colorScheme.error,
                    icon = Icons.Default.SearchOff,
                    enabled = !isLoading,
                    onClick = {
                        selectedStatus = "not_found"
                        scannedValue = null
                        scanError = null
                    }
                )

                // 2) Повреждён
                ConfirmStatusChip(
                    label = "Повреждён",
                    selected = selectedStatus == "damaged",
                    color = MaterialTheme.colorScheme.tertiary,
                    icon = Icons.Default.Warning,
                    enabled = !isLoading,
                    onClick = {
                        selectedStatus = "damaged"
                        scannedValue = null
                        scanError = null
                    }
                )

                // 3) Подтверждён — только через скан
                ConfirmStatusChip(
                    label = if (isScanMatched) "Подтверждён"
                    else "Отсканируйте QR-код",
                    selected = selectedStatus == "confirmed" && isScanMatched,
                    color = MaterialTheme.colorScheme.primary,
                    icon = if (isScanMatched) Icons.Default.CheckCircle
                    else Icons.Default.QrCodeScanner,
                    enabled = false,
                    onClick = { }
                )

                // === Блок сканирования ===
                if (selectedStatus == "confirmed" || scannedValue != null || scanError != null) {
                    ScanResultBlock(
                        scannedValue = scannedValue,
                        isMatched = isScanMatched,
                        error = scanError,
                        expectedInventoryId = asset.inventoryId,
                        expectedSerialNumber = asset.serialNumber
                    )
                } else {
                    // Подсказка + кнопка «Сканировать камерой»
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.QrCodeScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Чтобы поставить «Подтверждён», отсканируйте QR/штрихкод актива",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (cameraScanEnabled) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { showCamera = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !isLoading
                                ) {
                                    Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Сканировать камерой")
                                }
                            }
                        }
                    }
                }

                // Если скан уже был, но не совпал — тоже даём кнопку «Сканировать камерой»
                if (scannedValue != null && !isScanMatched && cameraScanEnabled) {
                    OutlinedButton(
                        onClick = { showCamera = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading
                    ) {
                        Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Сканировать камерой")
                    }
                }

                // === Комментарий (для not_found / damaged) ===
                AnimatedVisibility(
                    visible = isCommentRequired,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Причина") },
                        placeholder = { Text("Опишите причину") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        minLines = 2,
                        maxLines = 3,
                        isError = comment.isBlank(),
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedStatus, comment.takeIf { it.isNotBlank() })
                },
                enabled = !isLoading && isConfirmEnabled,
                modifier = Modifier.height(40.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when (selectedStatus) {
                        "not_found" -> MaterialTheme.colorScheme.error
                        "damaged" -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = when (selectedStatus) {
                        "not_found" -> "Не найден"
                        "damaged" -> "Повреждён"
                        "confirmed" -> "Подтвердить"
                        else -> "Выберите статус"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoading,
                modifier = Modifier.height(40.dp)
            ) {
                Text("Отмена", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
private fun ScanResultBlock(
    scannedValue: String?,
    isMatched: Boolean,
    error: String?,
    expectedInventoryId: String?,
    expectedSerialNumber: String?
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isMatched)
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        else
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isMatched) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = if (isMatched) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isMatched) "Код совпадает — можно подтвердить"
                    else "Код не совпадает",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMatched) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }

            scannedValue?.takeIf { it.isNotBlank() }?.let { code ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Отсканировано: $code",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!isMatched) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Ожидается: ${expectedInventoryId ?: "—"} / ${expectedSerialNumber ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            error?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

// ================= Компактный chip =================
@Composable
private fun ConfirmStatusChip(
    label: String,
    selected: Boolean,
    color: Color,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) color.copy(alpha = 0.15f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = if (selected) BorderStroke(1.5.dp, color) else null,
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) color else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.weight(1f))
            if (selected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// ================= Радио-опция статуса =================
@Composable
private fun StatusRadioOption(
    label: String,
    description: String,
    selected: Boolean,
    color: Color,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) color.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(
                    selectedColor = color
                )
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) color else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// Хелпер для раскрытия/скрытия карточек
private fun pluralize(count: Int, one: String, few: String, many: String): String {
    val mod10 = count % 10
    val mod100 = count % 100
    return when {
        mod10 == 1 && mod100 != 11 -> one
        mod10 in 2..4 && mod100 !in 12..14 -> few
        else -> many
    }
}


// ================= PREVIEWS =================
@Preview(
    showBackground = true,
    showSystemUi = true,
    name = "Вкладка Основное",
    device = "spec:width=380dp,height=2000dp"
)
@Composable
private fun AssetDetailsPreview_MainTab() {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    MaterialTheme {
        Surface {
            AssetDetailsContent(
                uiState = AssetViewModel.AssetUiState.AssetDetailsLoaded(getSampleAsset()),
                assetStatuses = emptyList(),
                assetTypes = emptyList(),
                mvzDepartments = emptyList(),
                assetHistory = emptyList(),
                isEditing = true,
                editState = AssetEditState.fromAsset(getSampleAsset()),
                pagerState = pagerState,
                coroutineScope = coroutineScope,
                workshops = emptyList(),
                onEditStateChange = {},
                onToggleEdit = {},
                onSave = {},
                onCancelEdit = {},
                onBackClick = {},
                onNavigateToNotifications = {},
                onNavigateToParent = {},
                onRetryClick = {},
                onAddUser = {},
                onRemoveUser = { _, _ -> },
                onTransferClick = {},
                assetTransfers = listOf(
                    AssetTransferDto(
                        transferId = 1,
                        assetId = 48,
                        initiator = EmployeeInfoDto("0000010680", "Малых Андрей Владимирович"),
                        targetEmployee = EmployeeInfoDto("0000015370", "Малышев Тимур Максимович"),
                        assignmentType = "user",
                        assignmentTypeRu = "Пользователь",
                        status = "ACCEPTED",
                        initiatorComment = "Передаю коллеге",
                        responderComment = null,
                        createdAt = "2026-09-22T12:11:50.200708Z",
                        respondedAt = "2026-09-25T09:35:55.606425Z"
                    )
                ),
                confirmations = listOf(),
                lastConfirmation = null,
                onConformationClick = {},
                currentEmployeeId = "0000015370",   // или null
                onCancelTransfer = {},
                onRespondTransfer = {}
            )
        }
    }
}

@Preview(
    showBackground = true,
    showSystemUi = true,
    name = "Вкладка Люди",
    device = "spec:width=380dp,height=1150dp"
)
@Composable
private fun AssetDetailsPreview_UserTab() {
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    MaterialTheme {
        Surface {
            AssetDetailsContent(
                uiState = AssetViewModel.AssetUiState.AssetDetailsLoaded(getSampleAsset()),
                assetStatuses = emptyList(),
                mvzDepartments = emptyList(),
                assetTypes = emptyList(),
                assetHistory = emptyList(),
                isEditing = false,
                editState = AssetEditState.fromAsset(getSampleAsset()),
                pagerState = pagerState,
                coroutineScope = coroutineScope,
                workshops = emptyList(),
                onEditStateChange = {},
                onToggleEdit = {},
                onSave = {},
                onCancelEdit = {},
                onBackClick = {},
                onNavigateToNotifications = {},
                onNavigateToParent = {},
                onRetryClick = {},
                onAddUser = {},
                onRemoveUser = { _, _ -> },
                onTransferClick = {},
                assetTransfers = listOf(
                    AssetTransferDto(
                        transferId = 1,
                        assetId = 48,
                        initiator = EmployeeInfoDto("0000010680", "Малых Андрей Владимирович"),
                        targetEmployee = EmployeeInfoDto("0000015370", "Малышев Тимур Максимович"),
                        assignmentType = "user",
                        assignmentTypeRu = "Пользователь",
                        status = "ACCEPTED",
                        initiatorComment = "Передаю коллеге",
                        responderComment = null,
                        createdAt = "2026-09-22T12:11:50.200708Z",
                        respondedAt = "2026-09-25T09:35:55.606425Z"
                    )
                ),
                confirmations = listOf(
                    AssetConfirmationResponseDto(
                        id = 0,
                        assetId = 7,
                        assetName = "Актив PENDING",
                        employeeId = "0000015370",
                        employeeFullName = "Малышев Тимур Максимович",
                        requestedBy = "Малых Андрей Владимирович",
                        status = "pending",
                        statusRu = "В ожидании",
                        comment = "комментарий",
                        createdAt = "11.11.2026 10:49:17",
                        confirmedAt = "12.12.2026 12:59:39"
                    ),
                    AssetConfirmationResponseDto(
                        id = 0,
                        assetId = 7,
                        assetName = "Актив NOT_FOUND",
                        employeeId = "0000015370",
                        employeeFullName = "Малышев Тимур Максимович",
                        requestedBy = "Малых Андрей Владимирович",
                        status = "not_found",
                        statusRu = "Не найдено",
                        comment = "комментарий",
                        createdAt = "11.11.2026 10:49:17",
                        confirmedAt = "12.12.2026 12:59:39"
                    ),
                    AssetConfirmationResponseDto(
                        id = 0,
                        assetId = 7,
                        assetName = "Актив DAMAGED",
                        employeeId = "0000015370",
                        employeeFullName = "Малышев Тимур Максимович",
                        requestedBy = "Малых Андрей Владимирович",
                        status = "damaged",
                        statusRu = "Поврежденный",
                        comment = "комментарий",
                        createdAt = "11.11.2026 10:49:17",
                        confirmedAt = "12.12.2026 12:59:39"
                    ),
                    AssetConfirmationResponseDto(
                        id = 0,
                        assetId = 7,
                        assetName = "Актив CONFIRMED",
                        employeeId = "0000015370",
                        employeeFullName = "Малышев Тимур Максимович",
                        requestedBy = "Малых Андрей Владимирович",
                        status = "confirmed",
                        statusRu = "Подтвержденный",
                        comment = "комментарий",
                        createdAt = "11.11.2026 10:49:17",
                        confirmedAt = "12.12.2026 12:59:39"
                    ),
                ),
                lastConfirmation = AssetConfirmationResponseDto(
                    id = 0,
                    assetId = 7,
                    assetName = "Актив PENDING",
                    employeeId = "0000015370",
                    employeeFullName = "Малышев Тимур Максимович",
                    requestedBy = "Малых Андрей Владимирович",
                    status = "pending",
                    statusRu = "В ожидании",
                    comment = "комментарий",
                    createdAt = "11.11.2026 10:49:17",
                    confirmedAt = "12.12.2026 12:59:39"
                ),
                onConformationClick = {},
                currentEmployeeId = "0000015370",   // или null
                onCancelTransfer = {}, onRespondTransfer = {}
            )
        }
    }
}

@Preview(
    showBackground = true,
    showSystemUi = true,
    name = "Вкладка История",
    device = "spec:width=380dp,height=600dp"
)
@Composable
private fun AssetDetailsPreview_HistoryTab() {
    val pagerState = rememberPagerState(initialPage = 2, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    val sampleHistory = listOf(
        AssetHistoryDto(
            id = 12, assetId = 48, actionType = "update",
            fieldName = "asset_status_id", oldValue = "9", newValue = "10",
            changedBy = "0000015370",
            changedAt = "2026-09-03T06:26:16.840853Z",
            comment = "comment",
            sessionId = "session_1",
            changerFullNameRu = "Малышев Тимур Максимович",
            changerFullNameEn = "TMM"
        )
    )
    MaterialTheme {
        Surface {
            AssetDetailsContent(
                uiState = AssetViewModel.AssetUiState.AssetDetailsLoaded(getSampleAsset()),
                assetStatuses = emptyList(),
                mvzDepartments = emptyList(),
                assetTypes = emptyList(),
                assetHistory = sampleHistory,
                isEditing = false,
                editState = AssetEditState.fromAsset(getSampleAsset()),
                pagerState = pagerState,
                coroutineScope = coroutineScope,
                workshops = emptyList(),
                onEditStateChange = {},
                onToggleEdit = {},
                onSave = {},
                onCancelEdit = {},
                onBackClick = {},
                onNavigateToNotifications = {},
                onNavigateToParent = {},
                onRetryClick = {},
                onAddUser = {},
                onRemoveUser = { _, _ -> },
                onTransferClick = {},
                assetTransfers = listOf(
                    AssetTransferDto(
                        transferId = 1,
                        assetId = 48,
                        initiator = EmployeeInfoDto("0000010680", "Малых Андрей Владимирович"),
                        targetEmployee = EmployeeInfoDto("0000015370", "Малышев Тимур Максимович"),
                        assignmentType = "user",
                        assignmentTypeRu = "Пользователь",
                        status = "ACCEPTED",
                        initiatorComment = "Передаю коллеге",
                        responderComment = null,
                        createdAt = "2026-09-22T12:11:50.200708Z",
                        respondedAt = "2026-09-25T09:35:55.606425Z"
                    )
                ),
                confirmations = listOf(),
                lastConfirmation = null,
                onConformationClick = {},
                currentEmployeeId = "0000015370",   // или null
                onCancelTransfer = {},
                onRespondTransfer = {}
            )
        }
    }
}


@Preview
@Composable
private fun ConfirmAssetDialogPreview(){
    ConfirmAssetDialog(
        asset = getSampleAsset(),
        cameraScanEnabled = true,
        isLoading = false,
        onDismiss = {},
        onConfirm = { _, _ -> }
    )
}

@Preview
@Composable
private fun AssetTransferDialogPreview(){
    AssetTransferDialog(
        asset = getSampleAsset(),
        targetEmployee = EmployeeShortResponse(
            guid = "974f470d-a7cd-11ef-a3b2-000c290ca5c4",
            employeeId = "0000010680",
            fullNameRu = "Малых Андрей Владимирович",
            fullNameEn = "Malykh Andrey Vladimirovich",
            email = "hmmr@hmmr.ru",
            phone = "+7999837223727856",
            comment = "",
            society = null,
            department = null,
            division = null,
            group = null,
            position = PositionResponse(
                name = "Младший инженер по внедрению информационных систем 2 категории",
                nameEn = null
            ),
        ),
        isLoading = false,
        onConfirm = { _, _ -> },
        onDismiss = {}
    )
}

@Preview
@Composable
private fun TransferActionDialogPreview(){
    TransferActionDialog(
        transfer = AssetTransferDto(
            transferId = 1,
            assetId = 48,
            initiator = EmployeeInfoDto("0000010680", "Малых Андрей Владимирович"),
            targetEmployee = EmployeeInfoDto("0000015370", "Малышев Тимур Максимович"),
            assignmentType = "user",
            assignmentTypeRu = "Пользователь",
            status = "ACCEPTED",
            initiatorComment = "Передаю коллеге",
            responderComment = null,
            createdAt = "2026-09-22T12:11:50.200708Z",
            respondedAt = "2026-09-25T09:35:55.606425Z"
        ),
        isLoading = false,
        onDismiss = {},
        onAccept = { _ -> },
        onDecline = {}
    )
}

fun getSampleAsset(): AssetResponseDto {
    return AssetResponseDto(
        assetId = null,
        materialId = null,
        name = "Актив 2",
        inventoryId = "INV_NUMBER_48",
        serialNumber = "SER_NUMBER_48",
        assetStatus = "В работе",
        assetStatusId = 10,
        comment = "Описание123123",
        dateIssue = "2026-08-19",
        writeOffDate = "00000000",
        datePurchasing = null,
        modelId = null,
        modelName = "модель 3",
        assetTypeId = 10,
        parentId = null,
        locationId = null,
        quantity = 120,
        preparedBy = null,
        checkedBy = null,
        parentName = "чего то там",
        manufacturerName = "китай",
        vendorName = null,
        osName = "окнО",
        everyWeekCheck = false,
        nextService = "2026-09-08",
        servicePeriod = 8,
        nextCheck = "2026-10-16",
        checkPeriod = 16,
        createdBy = "0000012657",
        updatedBy = "0000015370",
        createdAt = "2026-07-14T19:23:04.784110",
        updatedAt = "2026-09-03T09:26:16.840853",
        assetTypeName = "Оборудование M&U",
        materialClass = "R1002000",
        materialClassName = "МБП: Оргтехника в эксплуатации ОХР",
        location = AssetLocationResponse(
            workshopId = 6,
            workshopName = "Департамент производства систем трасмиссии",
            place = "mesto213111111111111",
            level = 4,
            x = 237,
            y = 415
        ),
        users = listOf(
            AssetUserFullResponse(
                guid = "974f470d-a7cd-11ef-a3b2-000c290ca5c4",
                employeeId = "0000010680",
                birthDate = "1994-12-30",
                employmentDate = "2024-11-21",
                dismissalDate = null,
                phone = "+79805882104",
                email = "Andrey.Malykh@hmmr.ru",
                comment = null,
                positionGuid = "f508e032-1c57-11f1-a3ca-000c290ca5c4",
                departmentGuid = "80911547-78ee-11f0-a3c1-000c290ca5c4",
                createdAt = "2026-07-08T14:17:34.650680",
                updatedAt = "2026-09-03T02:00:11.229864",
                fullNameRu = "Малых Андрей Владимирович",
                fullNameEn = "Malykh Andrey Vladimirovich",
                society = null,
                department = null,
                division = null,
                group = null,
                position = PositionResponse(
                    name = "Младший инженер по внедрению информационных систем 2 категории",
                    nameEn = null
                ),
                startDate = "2026-08-24",
                endDate = null,
                assignmentType = "user"
            ),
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
                society = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "SOCIETY",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                department = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "DEPARTMENT",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                division = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "DIVISION",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                group = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "GROUP",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                position = PositionResponse(
                    name = "Разработчик Программного Обеспечения",
                    nameEn = null
                ),
                startDate = "2026-08-26",
                endDate = null,
                assignmentType = "user"
            )
        ),
        responsibleUsers = listOf(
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
            )
        ),
        servingUsers = listOf(
            AssetUserFullResponse(
                guid = "c0ed588f-1c4a-11f1-a3ca-000c290ca5c4",
                employeeId = "0000014942",
                birthDate = "2003-04-19",
                employmentDate = "2026-03-10",
                dismissalDate = null,
                phone = "+79805882044",
                email = "Oleg.Feshchenko@hmmr.ru",
                comment = null,
                positionGuid = "f508e032-1c57-11f1-a3ca-000c290ca5c4",
                departmentGuid = "6334328f-f69a-11f0-a3c7-000c290ca5c4",
                createdAt = "2026-07-08T14:17:43.360340",
                updatedAt = "2026-09-03T02:00:11.229864",
                fullNameRu = "Фещенко Олег Игоревич",
                fullNameEn = "Feshchenko Oleg Igorevich",
                society = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "SOCIETY",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                department = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "DEPARTMENT",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                division = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "DIVISION",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                group = WorkplaceResponse(
                    guid = "295dd391-1099-11e7-80ca-6c0b843fb628",
                    name = "ХАВЕЙЛ",
                    nameEn = "",
                    shortName = "GROUP",
                    creationDate = "2019-08-01",
                    closureDate = null,
                    parentGuid = "00000000-0000-0000-0000-000000000000"
                ),
                position = PositionResponse(
                    name = "Младший инженер по внедрению информационных систем 2 категории",
                    nameEn = null
                ),
                startDate = "2026-09-02",
                endDate = null,
                assignmentType = "serving"
            )
        ),
        currentUser = "0000012657",
        currentUserFullName = "Евсиков Константин Александрович",
        parent = null,

        costCenterCodeFrom = "RU01050007",
        costCenterNameFrom = "#Отдел поддержки базовых сервисов",
        costCenterShortnameFrom = "BSSS",
//        costCenterCodeFrom = "",
//        costCenterNameFrom = "",
        costCenterCode = "",
        costCenterName = "",
        costCenterShortname = "TM",
    )
}