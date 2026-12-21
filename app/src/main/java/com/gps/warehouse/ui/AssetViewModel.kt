package com.gps.warehouse.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.NetworkType.CONNECTED
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.common.reflect.TypeToken
import com.google.gson.Gson
import com.gps.warehouse.data.local.LocalStorage
import com.gps.warehouse.data.local.assets_inventorization.entity.AssetEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.InventorySessionEntity
import com.gps.warehouse.data.remote.AssetApiService
import com.gps.warehouse.data.remote.assets_dto.AssetResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTypeDto
import com.gps.warehouse.data.remote.assets_dto.MyPcDto
import com.gps.warehouse.data.remote.assets_dto.ApiErrorResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetConfirmationResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetConfirmationStatus
import com.gps.warehouse.data.remote.assets_dto.AssetHistoryDto
import com.gps.warehouse.data.remote.assets_dto.AssetStatusDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferCancelResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferExistsResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferRequestDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferRespondResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTypeItemDto
import com.gps.warehouse.data.remote.assets_dto.AssetUpdate
import com.gps.warehouse.data.remote.assets_dto.AssetUserFullResponse
import com.gps.warehouse.data.remote.assets_dto.CheckItemRequest
import com.gps.warehouse.data.remote.assets_dto.ConfirmAssetRequestDto
import com.gps.warehouse.data.remote.assets_dto.DepartmentItemDto
import com.gps.warehouse.data.remote.assets_dto.Departments
import com.gps.warehouse.data.remote.assets_dto.EmployeeShortResponse
import com.gps.warehouse.data.remote.assets_dto.InventorizationItemDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionCreateRequest
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionObj
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskStatusDto
import com.gps.warehouse.data.remote.assets_dto.MaterialClassItemDto
import com.gps.warehouse.data.remote.assets_dto.MvzDepartments
import com.gps.warehouse.data.remote.assets_dto.NotificationDto
import com.gps.warehouse.data.remote.assets_dto.PaginatedResponse
import com.gps.warehouse.data.remote.assets_dto.ProcessConfirmationResponseDto
import com.gps.warehouse.data.remote.assets_dto.SapAssetClassDto
import com.gps.warehouse.data.remote.assets_dto.TransferActionRequestDto
import com.gps.warehouse.data.remote.assets_dto.UpdateItemNoteRequestDto
import com.gps.warehouse.data.remote.assets_dto.map.Workshop
import com.gps.warehouse.data.repository.InventoryRepository
import com.gps.warehouse.utils.NetworkMonitor
import com.gps.warehouse.workers.assets_inventorization.InventorySyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import org.json.JSONException
import retrofit2.HttpException
import java.net.ConnectException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.java

private const val TAG = "AssetViewModel"
private val gson = Gson()

@HiltViewModel
class AssetViewModel @Inject constructor(
    private val localStorage: LocalStorage,
    private val assetApiService: AssetApiService,
    private val networkMonitor: NetworkMonitor,
    private val inventoryRepository: InventoryRepository,
    private val workManager: WorkManager
) : ViewModel() {

    sealed class AssetUiState {
        object Idle : AssetUiState()
        object Loading : AssetUiState()
        object SessionExpired : AssetUiState() // Явное состояние для истечения сессии
        data class MyAssetsLoaded(val assets: List<AssetResponseDto>) : AssetUiState()
        data class Error(val message: String) : AssetUiState()
        data class MyAssetDetailsLoaded(val asset: AssetResponseDto) : AssetUiState()
        data class MyPcsLoaded(val pcs: List<MyPcDto>) : AssetUiState()
        data class AssetTypesLoaded(val types: List<AssetTypeDto>) : AssetUiState()
        data class AssetDetailsLoaded(val asset: AssetResponseDto) : AssetUiState()

        // Пагинация для списка активов (из типов активов)
        data class AssetsLoadedPaginated(
            val assets: List<AssetResponseDto>,
            val total: Int,
            val page: Int,
            val pageSize: Int,
            val totalPages: Int,
            val hasNext: Boolean,
            val hasPrevious: Boolean
        ) : AssetUiState()

        data class InventorizationItemsLoaded(
            val items: List<InventorizationItemDto>,
            val total: Int = items.size,
            val hasNext: Boolean,
            val sessionId: Int
        ) : AssetUiState()

        // ====================== Уведомления ======================
        data class NotificationsLoaded(val notifications: List<NotificationDto>) : AssetUiState()
        // =========================================================
    }

    sealed class InventorizationUiState {
        object Idle : InventorizationUiState()
        object Loading : InventorizationUiState()
        data class SessionsLoaded(val sessions: List<InventorizationSessionDto>) :
            InventorizationUiState()

        data class Error(val message: String) : InventorizationUiState()
    }

    sealed class AssetTypesUiState {
        object Idle : AssetTypesUiState()
        object Loading : AssetTypesUiState()
        data class Loaded(val assetTypes: List<AssetTypeDto>) : AssetTypesUiState()
        data class Error(val message: String) : AssetTypesUiState()
    }

    sealed class TransferStatus {
        object None : TransferStatus()  // Нет активных передач

        data class Outgoing(  // Я инициатор, ожидает ответа
            val notificationId: Int,
            val targetEmployeeName: String,
            val targetEmployeeId: String,
            val assignmentType: String,
            val comment: String?,
            val createdAt: String
        ) : TransferStatus()

        data class Incoming(  // Я получатель, ожидает моего ответа
            val notificationId: Int,
            val initiatorName: String,
            val initiatorId: String,
            val assetId: Int,
            val assetName: String,
            val assignmentType: String,
            val comment: String?,
            val createdAt: String
        ) : TransferStatus()
    }

    sealed class AssetClassesUiState {
        object Idle : AssetClassesUiState()
        object Loading : AssetClassesUiState()
        data class Loaded(val classes: List<SapAssetClassDto>) : AssetClassesUiState()
        data class Error(val message: String) : AssetClassesUiState()
    }

    private val _uiState = MutableStateFlow<AssetUiState>(AssetUiState.Idle)
    val uiState = _uiState.asStateFlow()

    private val sessionMonitorScope =
        CoroutineScope(SupervisorJob() + viewModelScope.coroutineContext)

    // StateFlow для хранения списка активов (для поиска по ID)
    private val _myAssetsList = MutableStateFlow<List<AssetResponseDto>>(emptyList())
    val myAssetsList = _myAssetsList.asStateFlow()

    private val _assetStatuses = MutableStateFlow<List<AssetStatusDto>>(emptyList())
    val assetStatuses = _assetStatuses.asStateFlow()

    private val _myPcsList = MutableStateFlow<List<MyPcDto>>(emptyList())
    val myPcsList = _myPcsList.asStateFlow()

    private val _assetTypesUiState = MutableStateFlow<AssetTypesUiState>(AssetTypesUiState.Idle)
    val assetTypesUiState = _assetTypesUiState.asStateFlow()

    private val _assetTypes = MutableStateFlow<List<AssetTypeDto>>(emptyList())
    val assetTypes = _assetTypes.asStateFlow()

    private val _assetDetailsUiState = MutableStateFlow<List<AssetResponseDto>>(emptyList())
    val assetDetailUiState = _assetDetailsUiState.asStateFlow()

    // Добавляем отдельный StateFlow для UI-состояния инвентаризации
    private val _inventorizationUiState =
        MutableStateFlow<InventorizationUiState>(InventorizationUiState.Idle)
    val inventorizationUiState = _inventorizationUiState.asStateFlow()

    private val _inventorizationSessions = MutableStateFlow<List<InventorizationSessionDto>?>(null)
    val inventorizationSessions = _inventorizationSessions.asStateFlow()

    // === Новые StateFlow для пагинации сессий ===
    private val _sessionsCurrentPage = MutableStateFlow(1)
    val sessionsCurrentPage = _sessionsCurrentPage.asStateFlow()

    private val _sessionsHasNext = MutableStateFlow(false)
    val sessionsHasNext = _sessionsHasNext.asStateFlow()

    private val _isAppendingSessions = MutableStateFlow(false)
    val isAppendingSessions = _isAppendingSessions.asStateFlow()

    private val _inventorizationItems = MutableStateFlow<List<InventorizationItemDto>>(emptyList())
    val inventorizationItems = _inventorizationItems.asStateFlow()

    private val _notificationItems = MutableStateFlow<List<NotificationDto>>(emptyList())
    val notificationItems = _notificationItems.asStateFlow()

    private var currentFilterAssetId: Int? = null
    private var currentFilterSessionId: Int? = null

    private val _notificationUncheckedCount = MutableStateFlow(0)
    val notificationUncheckedCount = _notificationUncheckedCount.asStateFlow()

    private val _assetHistory = MutableStateFlow<List<AssetHistoryDto>>(emptyList())
    val assetHistory = _assetHistory.asStateFlow()

    private val _workshops = MutableStateFlow<List<Workshop>>(emptyList())
    val workshops = _workshops.asStateFlow()

    private val _mvzDepartments = MutableStateFlow<List<MvzDepartments>>(emptyList())
    val mvzDepartments = _mvzDepartments.asStateFlow()

    private val _employees = MutableStateFlow<PaginatedResponse<EmployeeShortResponse>?>(null)
    val employees = _employees.asStateFlow()

//    private val _employeeMe = MutableStateFlow<EmployeeShortResponse?>(null)
    private val _employeeMe = MutableStateFlow<AssetUserFullResponse?>(null)
    val employeeMe = _employeeMe.asStateFlow()

    // Состояние для хранения информации о передаче
    private val _transferStatus = MutableStateFlow<TransferStatus>(TransferStatus.None)
    val transferStatus = _transferStatus.asStateFlow()

    private val _transferInfo = MutableStateFlow<AssetTransferExistsResponseDto?>(null)
    val transferInfo = _transferInfo.asStateFlow()

    private val _assetTransfers = MutableStateFlow<List<AssetTransferDto>>(emptyList())
    val assetTransfers = _assetTransfers.asStateFlow()

    private val _assetConfirmations =
        MutableStateFlow<List<AssetConfirmationResponseDto>>(emptyList())
    val assetConfirmations = _assetConfirmations.asStateFlow()

    private val _assetConfirmationLast = MutableStateFlow<AssetConfirmationResponseDto?>(null)
    val assetConfirmationLast = _assetConfirmationLast.asStateFlow()

    // ==================== SAP: Классы активов ====================
    private val _assetClasses = MutableStateFlow<List<SapAssetClassDto>>(emptyList())
    val assetClasses = _assetClasses.asStateFlow()

    private val _assetClassesUiState =
        MutableStateFlow<AssetClassesUiState>(AssetClassesUiState.Idle)
    val assetClassesUiState = _assetClassesUiState.asStateFlow()

    private var eventSource: EventSource? = null


    // ===== РАЗДЕЛЁННЫЕ СОСТОЯНИЯ ПО ЭКРАНАМ =====

    // Список активов (AssetsByTypeScreen)
    private val _assetsListUiState = MutableStateFlow<AssetUiState>(AssetUiState.Idle)
    val assetsListUiState = _assetsListUiState.asStateFlow()

    // Детали актива (AssetDetailsScreen) — НЕ путать с _assetDetailsUiState (это List<AssetResponseDto>)
    private val _assetDetailsScreenUiState = MutableStateFlow<AssetUiState>(AssetUiState.Idle)
    val assetDetailsScreenUiState = _assetDetailsScreenUiState.asStateFlow()

    // ПК пользователя (MyPcsScreen)
    private val _myPcsUiState = MutableStateFlow<AssetUiState>(AssetUiState.Idle)
    val myPcsUiState = _myPcsUiState.asStateFlow()

    // Права на департаменты
    private val _permissionDepartments = MutableStateFlow<List<Departments?>>(emptyList())
    val permissionDepartments = _permissionDepartments.asStateFlow()

    // Элементы инвентаризации (InventorizationItemsScreen)
    private val _inventorizationItemsUiState = MutableStateFlow<AssetUiState>(AssetUiState.Idle)
    val inventorizationItemsUiState = _inventorizationItemsUiState.asStateFlow()

    private val _currentSessionPendingCount = MutableStateFlow(0)
    val currentSessionPendingCount: StateFlow<Int> = _currentSessionPendingCount.asStateFlow()

    // StateFlow для хранения статуса текущей задачи создания
    private val _creationTaskStatus = MutableStateFlow<InventorizationTaskStatusDto?>(null)
    val creationTaskStatus = _creationTaskStatus.asStateFlow()

    private var pollingJob: Job? = null

    // Уведомления (NotificationsScreen)
    private val _notificationsUiState = MutableStateFlow<AssetUiState>(AssetUiState.Idle)
    val notificationsUiState = _notificationsUiState.asStateFlow()


    // Новая логика оффлайн режима для инвентаризации
    // Состояние для списка активов текущей сессии
    private val _sessionAssets = MutableStateFlow<List<AssetEntity>>(emptyList())
    val sessionAssets = _sessionAssets.asStateFlow()

    // Состояние для количества несохраненных действий (для индикатора оффлайна)
    private val _pendingActionsCount = MutableStateFlow(0)
    val pendingActionsCount = _pendingActionsCount.asStateFlow()

    // Состояние для ОБЩЕГО количества несохраненных действий (для экрана списка сессий)
    private val _totalPendingActionsCount = MutableStateFlow(0)
    val totalPendingActionsCount: StateFlow<Int> = _totalPendingActionsCount.asStateFlow()


    private val _sessionPendingCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val sessionPendingCounts: StateFlow<Map<String, Int>> = _sessionPendingCounts.asStateFlow()

    init {
        // Подписка на ОБЩЕЕ количество действий при создании ViewModel
        viewModelScope.launch {
            inventoryRepository.getPendingActionsCountFlow().collect { count ->
                _totalPendingActionsCount.value = count
            }
        }

        // Подписываемся на изменения в базе данных при создании ViewModel
        viewModelScope.launch {
            inventoryRepository.getPendingCountsBySessionFlow().collect { countsMap ->
                _sessionPendingCounts.value = countsMap
            }
        }
    }

    // Вспомогательная функция парсинга ошибок
    private fun getErrorMessage(e: Exception): String? {
        if (e is HttpException) {
            val errorBody = e.response()?.errorBody()?.string()
            if (!errorBody.isNullOrEmpty()) {
                try {
                    // Пытаемся распарсить JSON вида {"detail": "Текст ошибки"}
                    val gson = Gson()
                    val errorResponse = gson.fromJson(errorBody, ApiErrorResponseDto::class.java)
                    return errorResponse.detail
                } catch (jsonEx: JSONException) {
                    // Если структура JSON другая, возвращаем стандартное сообщение
                }
            }
            return e.message() // Например, "HTTP 403 Forbidden", если body пустой
        }
        return e.message
    }

    // Получить текущий токен
    suspend fun getToken(): String {
        val token = localStorage.getToken()
        if (token.isNullOrEmpty()) {
            _uiState.value = AssetUiState.SessionExpired
            throw Exception("Пользователь не авторизован. Автовыход.")
        }
        return token
    }

    // Метод получения ПК текущего пользователя
    fun loadMyPcs() {
        viewModelScope.launch {
            val cachedPcs = localStorage.getCachedMyPcs()

            if (cachedPcs.isNotEmpty()) {
                _myPcsList.value = cachedPcs
                _myPcsUiState.value = AssetUiState.MyPcsLoaded(cachedPcs)
            } else {
                _myPcsUiState.value = AssetUiState.Loading
            }

            if (!networkMonitor.isCurrentlyConnected()) {
                if (cachedPcs.isEmpty()) {
                    _myPcsUiState.value = AssetUiState.Error("Нет сети и нет сохраненных данных")  // ←
                }
                return@launch
            }

            try {
                val freshPcs = assetApiService.getMyPcs("Bearer ${getToken()}")
                _myPcsList.value = freshPcs
                localStorage.saveMyPcsCache(freshPcs)
                _myPcsUiState.value = AssetUiState.MyPcsLoaded(freshPcs)     // ←
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки ПК (используем кэш)", e)
                if (cachedPcs.isEmpty()) {
                    _myPcsUiState.value = AssetUiState.Error(getErrorMessage(e) ?: "Ошибка загрузки")  // ←
                }
            }
        }
    }

    // Типы активов
    fun loadAssetTypes() {
        viewModelScope.launch {
            val cachedTypes = localStorage.getCachedAssetTypes()

            // Мгновенно показываем кэш
            if (cachedTypes.isNotEmpty()) {
                _assetTypes.value = cachedTypes
                _assetTypesUiState.value = AssetTypesUiState.Loaded(cachedTypes)
            } else {
                _uiState.value = AssetUiState.Loading
            }

            // Если сети нет, выходим (мы уже показали кэш)
            if (!networkMonitor.isCurrentlyConnected()) {
                if (cachedTypes.isEmpty()) {
                    _assetTypesUiState.value =
                        AssetTypesUiState.Error("Нет сети и нет сохраненных данных")
                }
                return@launch
            }

            // Если сеть есть, загружаем свежие данные
            try {
                val freshTypes = assetApiService.getAssetTypes("Bearer ${getToken()}")
                _assetTypes.value = freshTypes
                localStorage.saveAssetTypesCache(freshTypes) // Обновляем кэш
                _assetTypesUiState.value = AssetTypesUiState.Loaded(freshTypes)
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки типов активов (используем кэш)", e)
                // Не меняем состояние на Error, если у нас уже есть кэш
                if (cachedTypes.isEmpty()) {
                    _assetTypesUiState.value =
                        AssetTypesUiState.Error(getErrorMessage(e) ?: "Ошибка загрузки")
                }
            }
        }
    }

    // Загрузка истории актива
    fun loadAssetHistory(assetId: Int) {
        viewModelScope.launch {
            try {
                val history = assetApiService.getAssetHistory("Bearer ${getToken()}", assetId)
                _assetHistory.value = history
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                // Логируем, но не показываем пользователю
            }
        }
    }

    // Загружаем данные о цехах
    fun loadWorkshops() {
        viewModelScope.launch {
            try {
                _workshops.value = assetApiService.getWorkshops("Bearer ${getToken()}")
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                // TODO: Дописать логику ошибок для цехов
            }
        }
    }

    fun loadMvzDepartments() {
        viewModelScope.launch {
            try {
                val response = assetApiService.getMvzList("Bearer ${getToken()}")
                _mvzDepartments.value = response.response.data
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                // TODO: Дописать логику ошибок для департаментов
            }
        }
    }

    // Обновление актива
    fun updateAsset(assetId: Int, update: AssetUpdate) {
        viewModelScope.launch {
            _assetDetailsScreenUiState.value = AssetUiState.Loading
            try {
                val updated =
                    assetApiService.updateAssetByAssetId("Bearer ${getToken()}", assetId, update)
                _assetDetailsScreenUiState.value = AssetUiState.AssetDetailsLoaded(updated)
                loadAssetDetails(updated.assetId)
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                _assetDetailsScreenUiState.value = AssetUiState.Error(getErrorMessage(e) ?: "Ошибка обновления")
            }
        }
    }

    // Обновление актива
    fun upsertAsset(update: AssetUpdate) {
        viewModelScope.launch {
            _assetDetailsScreenUiState.value = AssetUiState.Loading
            try {
                val updated = assetApiService.updateAssetByMaterialId("Bearer ${getToken()}", update)
                _assetDetailsScreenUiState.value = AssetUiState.AssetDetailsLoaded(updated)
                loadAssetDetails(updated.assetId)
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                _assetDetailsScreenUiState.value = AssetUiState.Error(getErrorMessage(e) ?: "Ошибка создания-обновления")
            }
        }
    }

    // Метод загрузки статусов
    fun loadAssetStatuses() {
        viewModelScope.launch {
            try {
                val statuses = assetApiService.getAssetStatuses("Bearer ${getToken()}")
                _assetStatuses.value = statuses
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                // Логируем, но не показываем пользователю — фильтры могут работать и без статусов
                Log.e(TAG, "Ошибка загрузки статусов: ${e.message}")
            }
        }
    }

    // Метод загрузки списка активов с фильтрами:
    fun loadAssetsByFilters(
        page: Int,
        pageSize: Int = 50,
        name: String? = null,
        serialNumber: String? = null,
        inventoryId: String? = null,
        materialId: String? = null,
        assetStatus: String? = null,
        modelId: Int? = null,
        assetTypeId: Int? = null,
        parentId: Int? = null,
        locationId: Int? = null,
        onlyMy: Boolean = false
    ) {
        viewModelScope.launch {
//            val currentState = _uiState.value
            val currentState = _assetsListUiState.value

            val oldAssets = if (currentState is AssetUiState.AssetsLoadedPaginated && page > 1) {
                currentState.assets
            } else {
                emptyList()
            }

            // Передаем фильтры в функцию получения кэша!
            if (page == 1) {
                val cachedAssets =
                    localStorage.getCachedAssets(assetTypeId = assetTypeId, onlyMy = onlyMy)
                if (cachedAssets.isNotEmpty()) {
                    _assetsListUiState.value = AssetUiState.AssetsLoadedPaginated(
                        assets = cachedAssets, total = cachedAssets.size, page = 1,
                        pageSize = pageSize, totalPages = 1, hasNext = false, hasPrevious = false
                    )
                } else {
                    _assetsListUiState.value = AssetUiState.Loading
                }
            }

            if (!networkMonitor.isCurrentlyConnected()) {
                if (page == 1 && localStorage.getCachedAssets(
                        assetTypeId = assetTypeId,
                        onlyMy = onlyMy
                    ).isEmpty()
                ) {
                    _assetsListUiState.value = AssetUiState.Error("Нет подключения к сети")
                }
                return@launch
            }

            try {
                val response = assetApiService.getAssets(
                    token = "Bearer ${getToken()}", page = page, pageSize = pageSize,
                    name = name, inventoryId = inventoryId,
                    serialNumber = serialNumber, materialId = materialId,
                    assetStatus = assetStatus, modelId = modelId, assetTypeId = assetTypeId,
                    parentId = parentId,
                    locationId = locationId, onlyMy = onlyMy
                )

                val newItems = response.items.filterNot { incoming ->
                    oldAssets.any { existing ->
                        (existing.assetId != null && existing.assetId == incoming.assetId) ||
                                (existing.materialId != null && existing.materialId == incoming.materialId) ||
                                (existing.inventoryId != null && existing.inventoryId == incoming.inventoryId)
                    }
                }
                val updatedAssets = oldAssets + newItems
                val effectiveHasNext = response.hasNext && newItems.isNotEmpty()

                if (page == 1) {
                    localStorage.saveAssetsCache(
                        updatedAssets,
                        assetTypeId = assetTypeId,
                        onlyMy = onlyMy
                    )
                }

                _assetsListUiState.value = AssetUiState.AssetsLoadedPaginated(
                    assets = updatedAssets,
                    total = response.total,
                    page = page,
                    pageSize = pageSize,
                    totalPages = response.totalPages,
                    hasNext = effectiveHasNext,
                    hasPrevious = response.hasPrevious
                )
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки активов (используем кэш)", e)
                if (page == 1) {
                    _assetsListUiState.value = AssetUiState.Error(e.message ?: "Ошибка загрузки")
                }
            }
        }
    }

    /**
     * Ищет актив по отсканированному значению.
     * Порядок поиска (строгий):
     *   1. Серийный номер (сначала полный, затем последние 18 символов)
     *   2. Инвентарный номер
     *   3. SAP-номер (material_id)
     *
     * @return Triple(найденный актив или null, фактическое значение поиска, тип совпадения)
     */
    enum class ScanMatchType { SERIAL_NUMBER, INVENTORY_ID, MATERIAL_ID }

    suspend fun findAssetByScanValue(scannedValue: String, isIlike: Boolean = true): Triple<AssetResponseDto?, String, ScanMatchType?> {
        return try {
            val token = "Bearer ${getToken()}"

            // Форматированные значения для поиска
            val inventoryId = when {
                scannedValue.length == 11 && !scannedValue.startsWith("0") -> "0$scannedValue"
                else -> scannedValue
            }

            val materialId = when {
                scannedValue.length == 8 -> "0${scannedValue}0000"
                scannedValue.length == 11 && !scannedValue.startsWith("0") -> "0${scannedValue}0000"
                else -> scannedValue
            }

            val shortSerial = if (scannedValue.length > 18) scannedValue.takeLast(18) else null

            // === Список стратегий поиска (аналогично findInventorizationItemByAsset) ===
            data class SearchStrategy(
                val name: String,
                val matchType: ScanMatchType,
                val searchValue: String,
                val search: suspend () -> AssetResponseDto?
            )

            val strategies = listOf(
                // 1. Поиск по полному серийному номеру
                SearchStrategy(
                    name = "полный серийный номер",
                    matchType = ScanMatchType.SERIAL_NUMBER,
                    searchValue = scannedValue,
                    search = {
                        assetApiService.getAssets(
                            token = token,
                            serialNumber = scannedValue,
                            page = 1,
                            pageSize = 5
                        ).items.firstOrNull()
                    }
                ),
                // 2. Поиск по сокращённому серийному номеру (последние 18 символов)
                SearchStrategy(
                    name = "сокращённый серийный номер",
                    matchType = ScanMatchType.SERIAL_NUMBER,
                    searchValue = shortSerial ?: "",
                    search = {
                        shortSerial?.let { sn ->
                            assetApiService.getAssets(
                                token = token,
                                serialNumber = sn,
                                page = 1,
                                pageSize = 5
                            ).items.firstOrNull()
                        }
                    }
                ),
                // 3. Поиск по инвентарному номеру
                SearchStrategy(
                    name = "инвентарный номер",
                    matchType = ScanMatchType.INVENTORY_ID,
                    searchValue = inventoryId,
                    search = {
                        assetApiService.getAssets(
                            token = token,
                            inventoryId = inventoryId,
                            page = 1,
                            pageSize = 5
                        ).items.firstOrNull()
                    }
                ),
                // 4. Поиск по SAP-номеру (material_id)
                SearchStrategy(
                    name = "SAP-номер",
                    matchType = ScanMatchType.MATERIAL_ID,
                    searchValue = materialId,
                    search = {
                        assetApiService.getAssets(
                            token = token,
                            materialId = materialId,
                            page = 1,
                            pageSize = 5
                        ).items.firstOrNull()
                    }
                )
            )

            // === Перебираем стратегии по очереди ===
            for (strategy in strategies) {
                // Пропускаем стратегии с пустым searchValue (например, shortSerial если строка <= 18)
                if (strategy.searchValue.isBlank()) continue

                Log.d(TAG, "findAssetByScanValue: поиск по ${strategy.name}: '${strategy.searchValue}'")

                val result = strategy.search()
                if (result != null) {
                    Log.d(TAG, "findAssetByScanValue: найден по ${strategy.name}, assetId=${result.assetId}")
                    return Triple(result, strategy.searchValue, strategy.matchType)
                }
            }

            // === Ничего не найдено ===
            Log.d(TAG, "findAssetByScanValue: актив не найден по значению '$scannedValue'")
            Triple(null, scannedValue, null)

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "findAssetByScanValue: ошибка поиска актива: ${e.message}", e)
            Triple(null, scannedValue, null)
        }
    }

    // Метод для загрузки деталей актива
    fun loadAssetDetails(assetId: Int? = null, materialId: String? = null) {
        viewModelScope.launch {
            require(assetId != null || materialId != null) { "Должен быть указан assetId или materialId" }

            val cachedDetail = localStorage.getCachedAssetDetail(assetId, materialId)

            if (cachedDetail != null) {
                _assetDetailsScreenUiState.value = AssetUiState.AssetDetailsLoaded(cachedDetail)  // ←
                loadAssetHistory(cachedDetail.assetId ?: 0)
            } else {
                _assetDetailsScreenUiState.value = AssetUiState.Loading                            // ←
            }

            if (!networkMonitor.isCurrentlyConnected()) {
                if (cachedDetail == null) {
                    _assetDetailsScreenUiState.value = AssetUiState.Error("Нет сети и нет сохраненных данных")  // ←
                }
                return@launch
            }

            try {
                val response = assetApiService.getAssets(
                    token = "Bearer ${getToken()}",
                    page = 1,
                    pageSize = 1,
                    assetId = assetId,
                    materialId = materialId
                )

                if (response.items.isNotEmpty()) {
                    val asset = response.items.first()
                    localStorage.saveAssetDetailCache(assetId, materialId, asset)
                    _assetDetailsScreenUiState.value = AssetUiState.AssetDetailsLoaded(asset)      // ←
                    asset.assetId?.let { id -> loadAssetHistory(id) }
                } else {
                    if (cachedDetail == null) {
                        _assetDetailsScreenUiState.value = AssetUiState.Error("Актив не найден")   // ←
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки деталей актива (используем кэш)", e)
                if (cachedDetail == null) {
                    _assetDetailsScreenUiState.value = AssetUiState.Error(getErrorMessage(e) ?: "Ошибка загрузки")  // ←
                }
            }
        }
    }

    // ================== Запрос на права доступа департаментов ==================
    fun loadPermissionsDepartments() {
        viewModelScope.launch {
            try {
                _permissionDepartments.value = assetApiService.getPermissionsDepartments(
                    token = "Bearer ${getToken()}"
                )
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки сессий инвентаризации: ${e.message}", e)
            }
        }
    }

    // ================== Инвентаризация ==================
    fun loadInventorizationSessions(
        page: Int = 1,
        append: Boolean = false,
        sessionId: Int? = null,
        serialNumber: String? = null,
        inventoryId: String? = null,
        materialId: String? = null,
    ) {
        viewModelScope.launch {
            // Показываем глобальный Loading ТОЛЬКО если мы загружаем полный список (sessionId == null)
            if (append) {
                _isAppendingSessions.value = true
            } else if (sessionId == null) {
                _inventorizationUiState.value = InventorizationUiState.Loading
            }

            try {
                val response = assetApiService.getInventorizationSessions(
                    token = "Bearer ${getToken()}",
                    page = page,
                    sessionId = sessionId, // <-- Передаем sessionId, если запрашиваем конкретную сессию
                    serialNumber = serialNumber,
                    inventoryId = inventoryId,
                    materialId = materialId,

                )

                val uniqueFresh = response.items.distinctBy { it.sessionId }
                val currentSessions = _inventorizationSessions.value ?: emptyList()
                val updatedSessions = if (append) currentSessions + uniqueFresh else uniqueFresh

                _inventorizationSessions.value = updatedSessions
                _sessionsCurrentPage.value = page
                _sessionsHasNext.value = response.hasNext

                // Сохраняем в кэш и обновляем UI ТОЛЬКО для полного списка
                if (!append && sessionId == null) {
                    localStorage.saveInventorySessionsCache(updatedSessions)
                    _inventorizationUiState.value = InventorizationUiState.SessionsLoaded(updatedSessions)
                }
                // Если sessionId != null, мы просто обновили данные в фоне, не трогая _inventorizationUiState,
                // чтобы не перезагружать экран InventorizationItemsScreen
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки сессий инвентаризации: ${e.message}", e)
                if (!append && sessionId == null) {
                    val cachedSessions = localStorage.getCachedInventorySessions()
                    if (cachedSessions.isEmpty()) {
                        _inventorizationUiState.value = InventorizationUiState.Error(getErrorMessage(e) ?: "Ошибка загрузки сессий")
                    }
                }
            } finally {
                _isAppendingSessions.value = false
            }
        }
    }

    /**
     * Умный поиск сессии по отсканированному коду.
     * 1. Сначала ищет в Room (оффлайн).
     * 2. Если не нашла и есть сеть — ищет через API.
     */
    suspend fun findSessionByScanValue(scannedValue: String): InventorizationSessionDto? {
        // 1. Локальный поиск
        val localSessionEntity = inventoryRepository.findSessionByAssetCodeLocally(scannedValue)
        if (localSessionEntity != null) {
            Log.d(TAG, "findSessionByScanValue: найдена локально sessionId=${localSessionEntity.sessionId}")
            return entityToDto(localSessionEntity)
        }

        // 2. Поиск на сервере (если есть сеть)
        if (networkMonitor.isCurrentlyConnected()) {
            try {
                Log.d(TAG, "findSessionByScanValue: локально не найдено, ищу на сервере...")
                // Используем существующий метод API с фильтрами
                val response = assetApiService.getInventorizationSessions(
                    token = "Bearer ${getToken()}",
                    page = 1,
                    pageSize = 1,
                    serialNumber = scannedValue.takeIf { it.length > 5 }, // Оптимизация: длинные коды чаще серийники
                    inventoryId = scannedValue.takeIf { it.length in 8..12 },
                    materialId = scannedValue.takeIf { it.length == 8 || it.length == 11 }
                )

                if (response.items.isNotEmpty()) {
                    val serverSession = response.items.first()
                    // Сохраняем найденную сессию в кэш для будущего оффлайна
                    inventoryRepository.cacheSessions(listOf(dtoToEntity(serverSession)))
                    return serverSession
                }
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка поиска сессии на сервере", e)
            }
        }

        return null
    }

    /**
     * Ищет строку инвентаризации в сессии по найденному на сервере активу.
     * Пробует несколько идентификаторов, т.к. getInventorizationSessionItems
     * не поддерживает фильтр по assetId.
     */
    suspend fun findInventorizationItemByAsset(
        sessionId: Int,
        asset: AssetResponseDto,
        usedValue: String
    ): InventorizationItemDto? {
        // 1. Если у актива есть materialId — самый надёжный ключ для API
        asset.materialId?.takeIf { it.isNotBlank() }?.let { matId ->
            val resp = assetApiService.getInventorizationSessionItems(
                token = "Bearer ${getToken()}",
                sessionId = sessionId,
                page = 1,
                pageSize = 5,
                materialId = matId
            )
            resp.items.firstOrNull()?.let { return it }
        }

        // 2. По serialNumber
        asset.serialNumber?.takeIf { it.isNotBlank() }?.let { sn ->
            val resp = assetApiService.getInventorizationSessionItems(
                token = "Bearer ${getToken()}",
                sessionId = sessionId,
                page = 1,
                pageSize = 5,
                serialNumber = sn
            )
            resp.items.firstOrNull()?.let { return it }
        }

        // 3. По inventoryId
        asset.inventoryId?.takeIf { it.isNotBlank() }?.let { inv ->
            val resp = assetApiService.getInventorizationSessionItems(
                token = "Bearer ${getToken()}",
                sessionId = sessionId,
                page = 1,
                pageSize = 5,
                inventoryId = inv
            )
            resp.items.firstOrNull()?.let { return it }
        }

        // 4. Fallback — по значению, которым искали на сервере
        if (usedValue.isNotBlank()) {
            val resp = assetApiService.getInventorizationSessionItems(
                token = "Bearer ${getToken()}",
                sessionId = sessionId,
                page = 1,
                pageSize = 5,
                inventoryId = usedValue
            )
            resp.items.firstOrNull()?.let { return it }
        }

        return null
    }

    fun loadInventorizationItems(
        sessionId: Int,
        page: Int = 1,
        pageSize: Int = 50,
        materialId: String? = null,
        name: String? = null,
        serialNumber: String? = null,
        inventoryId: String? = null,
        isChecked: String? = null,
        append: Boolean = false,
        showCacheOnStart: Boolean = true, // показывать кэш только при первом открытии без фильтров,
        isHardSearch: Boolean = false
    ) {
        viewModelScope.launch {
            val hasFilters = !name.isNullOrBlank() ||
                    !inventoryId.isNullOrBlank() ||
                    !serialNumber.isNullOrBlank() ||
                    !materialId.isNullOrBlank() ||
                    !isChecked.isNullOrBlank()

            // Кэш показываем только если это первая загрузка без фильтров
            val cachedItems = if (showCacheOnStart && page == 1 && !append && !hasFilters) {
                localStorage.getCachedInventoryItems(sessionId)
            } else {
                emptyList()
            }

            if (cachedItems.isNotEmpty()) {
                _inventorizationItems.value = cachedItems
                _inventorizationItemsUiState.value = AssetUiState.InventorizationItemsLoaded(
                    items = cachedItems,
                    hasNext = true,
                    sessionId = sessionId
                )
            } else if (page == 1 && !append) {
                _inventorizationItemsUiState.value = AssetUiState.Loading
            }

            if (!networkMonitor.isCurrentlyConnected()) {
                if (cachedItems.isEmpty()) {
                    _inventorizationItemsUiState.value = AssetUiState.Error("Нет сети и нет сохраненных данных")
                }
                return@launch
            }

            try {
                val response = assetApiService.getInventorizationSessionItems(
                    token = "Bearer ${getToken()}",
                    sessionId = sessionId,
                    page = page,
                    pageSize = pageSize,
                    materialId = materialId?.takeIf { it.isNotBlank() },
                    name = name?.takeIf { it.isNotBlank() },
                    serialNumber = serialNumber?.takeIf { it.isNotBlank() },
                    inventoryId = inventoryId?.takeIf { it.isNotBlank() },
                    isChecked = isChecked?.takeIf { it.isNotBlank() },
                    isHardSearch = isHardSearch
                )

                // Объединяем с уже загруженными (при append)
                val currentState = _inventorizationItemsUiState.value
                val oldItems =
                    if (append && currentState is AssetUiState.InventorizationItemsLoaded) {
                        currentState.items
                    } else {
                        emptyList()
                    }

                val updatedItems = (oldItems + response.items).sortedBy { it.inventorizationId }


                // Сохраняем в кэш ТОЛЬКО если нет фильтров (чтобы не затереть полный список)
                if (!hasFilters && page == 1) {
                    localStorage.saveInventoryItemsCache(sessionId, updatedItems)
                }

                _inventorizationItems.value = updatedItems
                _inventorizationItemsUiState.value = AssetUiState.InventorizationItemsLoaded(
                    items = updatedItems,
                    total = response.total,
                    hasNext = response.hasNext,
                    sessionId = sessionId
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки элементов инвентаризации", e)

                // ГЛАВНОЕ ИСПРАВЛЕНИЕ:
                // Если загрузка не удалась, но у нас уже есть какие-то элементы в StateFlow,
                // мы НЕ показываем ошибку пользователю, чтобы не прерывать работу.
                // Мы просто оставляем текущий список как есть (он может быть из Room).
                val currentItems = _inventorizationItems.value
                if (currentItems.isEmpty() && page == 1 && !append) {
                    _inventorizationItemsUiState.value =
                        AssetUiState.Error(getErrorMessage(e) ?: "Ошибка загрузки элементов")
                } else {
                    Log.d(TAG, "Загрузка не удалась, но используем имеющиеся данные (${currentItems.size} шт.)")
                    // Опционально: можно обновить состояние, сохранив старые данные,
                    // чтобы UI знал, что hasNext теперь false (так как мы не знаем правды от сервера)
                    if (currentItems.isNotEmpty()) {
                        _inventorizationItemsUiState.value = AssetUiState.InventorizationItemsLoaded(
                            items = currentItems,
                            total = currentItems.size,
                            hasNext = false, // Безопаснее считать, что дальше ничего нет, если сеть отвалилась
                            sessionId = sessionId
                        )
                    }
                }
            }
        }
    }


    /**
     * Загрузка элементов инвентаризации с поддержкой оффлайн-фильтрации.
     * Если сеть есть — можем использовать серверную пагинацию (опционально).
     * Если сети нет или включен режим "Локальный поиск" — фильтруем Room.
     */
//    fun loadInventorizationItemsWithOfflineSupport(
//        sessionId: String,
//        name: String? = null,
//        inventoryId: String? = null,
//        serialNumber: String? = null,
//        materialId: String? = null,
//        isChecked: String? = null,
//    ) {
//        viewModelScope.launch {
//            // Переключаем UI в состояние загрузки только если список пуст
//            if (_inventorizationItemsUiState.value !is AssetUiState.InventorizationItemsLoaded) {
//                _inventorizationItemsUiState.value = AssetUiState.Loading
//            }
//
//            // Получаем поток ВСЕХ активов из Room
//            inventoryRepository.getAllAssetsForOfflineFiltering(sessionId).collect { allAssets ->
//
//                // Применяем фильтры локально
//                val filteredAssets = allAssets.filter { asset ->
//                    var match = true
//
//                    // Фильтр по имени/поиску
//                    if (!name.isNullOrBlank()) {
//                        match = match && (asset.name?.contains(name, ignoreCase = true) == true)
//                    }
//
//                    // Фильтр по инвентарному номеру
//                    if (!inventoryId.isNullOrBlank()) {
//                        match = match && (asset.inventoryId?.contains(inventoryId, ignoreCase = true) == true)
//                    }
//
//                    // Фильтр по серийному номеру
//                    if (!serialNumber.isNullOrBlank()) {
//                        match = match && (asset.serialNumber?.contains(serialNumber, ignoreCase = true) == true)
//                    }
//
//                    // Фильтр по Material ID
//                    if (!materialId.isNullOrBlank()) {
//                        match = match && (asset.materialId?.contains(materialId, ignoreCase = true) == true)
//                    }
//
//                    // Фильтр по статусу проверки
//                    if (isChecked != null) {
//                        val isCheckRequired = isChecked == "checked"
//                        match = match && (asset.isChecked == isCheckRequired)
//                    }
//
//                    match
//                }
//
//                // Маппим отфильтрованные Entity в DTO для UI
//                val dtos = filteredAssets.map { assetEntityToDto(it) }
//
//                // Обновляем StateFlow
//                _inventorizationItemsUiState.value = AssetUiState.InventorizationItemsLoaded(
//                    items = dtos,
//                    total = dtos.size,
//                    hasNext = false, // В оффлайне пагинация не нужна, мы показали всё
//                    sessionId = sessionId.toIntOrNull() ?: 0
//                )
//            }
//        }
//    }
// В AssetViewModel.kt

    fun loadInventorizationItemsWithOfflineSupport(
        sessionId: String,
        name: String? = null,
        inventoryId: String? = null,
        serialNumber: String? = null,
        materialId: String? = null,
        isChecked: String? = null,
        hasPendingSync: Boolean? = null
    ) {
        viewModelScope.launch {
            if (_inventorizationItemsUiState.value !is AssetUiState.InventorizationItemsLoaded) {
                _inventorizationItemsUiState.value = AssetUiState.Loading
            }

            // Выбираем источник данных в зависимости от фильтра
            val assetsFlow = if (hasPendingSync == true) {
                // Если включен фильтр "Требует синхронизации", берем только pending активы
                inventoryRepository.getPendingAssetsForOfflineFiltering(sessionId)
            } else {
                // Иначе берем все активы сессии
                inventoryRepository.getAllAssetsForOfflineFiltering(sessionId)
            }

            assetsFlow.collect { allAssets ->
                // Применяем остальные фильтры локально
                val filteredAssets = allAssets.filter { asset ->
                    var match = true

                    if (!name.isNullOrBlank()) {
                        match = match && (asset.name?.contains(name, ignoreCase = true) == true)
                    }
                    if (!inventoryId.isNullOrBlank()) {
                        match = match && (asset.inventoryId?.contains(inventoryId, ignoreCase = true) == true)
                    }
                    if (!serialNumber.isNullOrBlank()) {
                        match = match && (asset.serialNumber?.contains(serialNumber, ignoreCase = true) == true)
                    }
                    if (!materialId.isNullOrBlank()) {
                        match = match && (asset.materialId?.contains(materialId, ignoreCase = true) == true)
                    }
                    if (isChecked != null) {
                        val isCheckRequired = isChecked == "checked"
                        match = match && (asset.isChecked == isCheckRequired)
                    }

                    match
                }

                val dtos = filteredAssets.map { assetEntityToDto(it) }

                _inventorizationItemsUiState.value = AssetUiState.InventorizationItemsLoaded(
                    items = dtos,
                    total = dtos.size,
                    hasNext = false,
                    sessionId = sessionId.toIntOrNull() ?: 0
                )
            }
        }
    }


    /**
     * Запускает создание сессии и сразу начинает опрос статуса.
     */
    fun startInventorizationSession(
        assetTypeIds: List<Int>? = null,
        departmentCodes: List<String>? = null,
        materialClasses: List<String>? = null,
        startDate: String? = null,
        endDate: String? = null,
        subjectToInventory: Boolean = false,
        onSuccess: (message: String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val response = assetApiService.startInventorizationSession(
                    "Bearer ${getToken()}",
                    InventorizationSessionCreateRequest(
                        obj = InventorizationSessionObj(
                            assetTypeIds = assetTypeIds?.takeIf { it.isNotEmpty() },
                            departmentCodes = departmentCodes?.takeIf { it.isNotEmpty() },
                            materialClasses = materialClasses?.takeIf { it.isNotEmpty() },
                            startDate = startDate,
                            endDate = endDate,
                            subjectToInventory = subjectToInventory
                        )
                    )
                )

                if (response.success) {
                    onSuccess(response.message)
                    // Запускаем опрос статуса сразу после успешного старта
                    startPollingTaskStatus()
                } else {
                    onError(response.message)
                }
            } catch (e: ConnectException) {
                val msg = "Нет подключения к сети!"
                Log.e(TAG, "startInventorizationSession: $msg", e)
                onError(msg)
            } catch (e: Exception) {
                val msg = getErrorMessage(e) ?: "Ошибка создания"
                Log.e(TAG, "startInventorizationSession: $msg", e)
                onError(msg)
            }
        }
    }

    /**
     * Запускает периодический опрос сервера о статусе задачи.
     */
    private fun startPollingTaskStatus() {
        pollingJob?.cancel() // Отменяем предыдущий опрос, если был
        pollingJob = viewModelScope.launch {
            while (isActive) {
                fetchLatestTaskStatusInternal()

                val currentStatus = _creationTaskStatus.value?.status
                // Если задача завершена или упала с ошибкой, останавливаем опрос
                if (currentStatus == "completed" || currentStatus == "failed") {
                    if (currentStatus == "completed") {
                        // Опционально: обновляем список сессий, так как появились новые
                        loadInventorizationSessions(page = 1, append = false)
                    }
                    break
                }

                delay(3000) // Опрос каждые 3 секунды
            }
        }
    }

    /**
     * Внутренний метод для получения статуса (без запуска цикла).
     */
    private suspend fun fetchLatestTaskStatusInternal() {
        try {
            val response = assetApiService.getLatestCreationTaskStatus("Bearer ${getToken()}")
            if (response.isSuccessful) {
                _creationTaskStatus.value = (response.body())?.get(0)
            } else if (response.code() == 404) {
                // 404 означает, что активных задач нет
                _creationTaskStatus.value = null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка при опросе статуса задачи: ${e.message}")
        }
    }

    /**
     * Публичный метод для ручного запроса статуса (например, при нажатии кнопки в ActionBar).
     */
    fun checkLatestTaskStatus() {
        viewModelScope.launch {
            fetchLatestTaskStatusInternal()
        }
    }

    // ВАЖНО: Очищаем Job при уничтожении ViewModel, чтобы избежать утечек памяти
    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
    }

//    fun loadInventorizationSessionsFromCacheAndNetwork() {
//        viewModelScope.launch {
//            // 1. Сначала подписываемся на Room (показываем кэш мгновенно)
//            launch {
//                inventoryRepository.getLocalSessionsFlow().collect { localSessions ->
//                    if (localSessions.isNotEmpty()) {
//                        // Маппим Entity обратно в DTO для UI
//                        val dtos = localSessions.sortedByDescending { it.sessionId }.map { entityToDto(it) }
//                        _inventorizationSessions.value = dtos
//                        // Обновляем состояние только если оно еще не Loaded или если данных стало больше
//                        if (_inventorizationUiState.value !is InventorizationUiState.SessionsLoaded ||
//                            (_inventorizationUiState.value as? InventorizationUiState.SessionsLoaded)?.sessions?.size != dtos.size) {
//                            _inventorizationUiState.value = InventorizationUiState.SessionsLoaded(dtos)
//                        }
//                    }
//                }
//            }
//
//            // 2. Если есть сеть, обновляем данные с сервера и сохраняем в Room
//            if (networkMonitor.isCurrentlyConnected()) {
//                try {
//                    val response = assetApiService.getInventorizationSessions(
//                        token = "Bearer ${getToken()}",
//                        page = 1,
//                        pageSize = 100
//                    )
//
//                    val serverSessions = response.items.sortedByDescending { it.sessionId }
//                    // Маппим DTO в Entity для сохранения в БД
//                    val entities = serverSessions.map { dtoToEntity(it) }
//
//                    // Сохраняем в Room (это триггернет collect выше и обновит UI свежими данными)
//                    inventoryRepository.cacheSessions(entities)
//
//                } catch (e: Exception) {
//                    Log.e(TAG, "Ошибка обновления сессий из сети", e)
//                    // Если ошибка сети, мы остаемся на данных из Room, которые уже показали
//                }
//            } else {
//                Log.d(TAG, "Нет сети, используем только локальный кэш")
//            }
//        }
//    }

    fun loadInventorizationSessionsFromCacheAndNetwork() {
        viewModelScope.launch {
            // 1. Мгновенно показываем то, что есть в Room (для скорости UI)
            launch {
                inventoryRepository.getLocalSessionsFlow().collect { localSessions ->
                    if (localSessions.isNotEmpty()) {
                        val dtos = localSessions.sortedByDescending { it.sessionId }.map { entityToDto(it) }
                        _inventorizationSessions.value = dtos
                        // Обновляем UI состояние только если оно еще не загружено или изменилось количество
                        if (_inventorizationUiState.value !is InventorizationUiState.SessionsLoaded ||
                            (_inventorizationUiState.value as? InventorizationUiState.SessionsLoaded)?.sessions?.size != dtos.size) {
                            _inventorizationUiState.value = InventorizationUiState.SessionsLoaded(dtos)
                        }
                    }
                }
            }

            // 2. Если есть сеть — делаем ПОЛНУЮ синхронизацию
            if (networkMonitor.isCurrentlyConnected()) {
                try {
                    // Запрашиваем ВСЕ сессии сразу (page_size = 0 или большое число)
                    val response = assetApiService.getInventorizationSessions(
                        token = "Bearer ${getToken()}",
                        page = 1,
                        pageSize = 0 // <-- Ключевой момент: просим всё сразу
                    )

                    val serverSessions = response.items

                    // Маппим в Entity
                    val entities = serverSessions.map { dtoToEntity(it) }

                    // ВАЖНО: Полностью заменяем данные в Room.
                    // Room сам удалит те, которых нет в новом списке (если использовать insert with REPLACE и правильную логику),
                    // но лучше явно очистить таблицу перед вставкой нового полного списка, если ID могут меняться.
                    // В данном случае, так как мы используем sessionId как PrimaryKey, insertSessions(onConflict=REPLACE) обновит существующие и добавит новые.
                    // Но чтобы удалить старые, нам нужно либо чистить таблицу, либо доверять тому, что сервер прислал полный список.

                    // Для надежности очистим таблицу сессий перед полной синхронизацией:
                    inventoryRepository.clearAndCacheSessions(entities)

                    Log.d(TAG, "Full sync of sessions completed. Count: ${entities.size}")

                } catch (e: Exception) {
                    Log.e(TAG, "Error during full session sync", e)
                }
            }
        }
    }

    private fun dtoToEntity(dto: InventorizationSessionDto): InventorySessionEntity {
        return InventorySessionEntity(
            sessionId = dto.sessionId.toString(),
            name = dto.assetTypeDisplayName ?: "Сессия #${dto.sessionId}",
            status = dto.status,
            lastSyncedAt = System.currentTimeMillis(),

            // Сериализуем списки
            departmentsJson = gson.toJson(dto.departments),
            materialClassesJson = gson.toJson(dto.materialClasses),
            assetTypesJson = gson.toJson(dto.assetTypes),

            // Сохраняем остальные поля
            assetTypeId = dto.assetTypeId,
            createdAt = dto.createdAt,
            startDate = dto.startDate,
            endDate = dto.endDate,
            createdBy = dto.createdBy,
            createdByFullName = dto.createdByFullName,
            closedBy = dto.closedBy,
            closedByFullName = dto.closedByFullName,
            subjectToInventory = dto.subjectToInventory
        )
    }

    private fun entityToDto(entity: InventorySessionEntity): InventorizationSessionDto {
        // Создаем TypeToken для корректной десериализации списков
        val deptType = object : TypeToken<List<DepartmentItemDto>>() {}.type
        val matType = object : TypeToken<List<MaterialClassItemDto>>() {}.type
        val assetType = object : TypeToken<List<AssetTypeItemDto>>() {}.type

        // Безопасная десериализация с проверкой на пустую строку или null
        val departments: List<DepartmentItemDto> = try {
            if (entity.departmentsJson.isNotEmpty() && entity.departmentsJson != "null") {
                gson.fromJson(entity.departmentsJson, deptType) ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }

        val materialClasses: List<MaterialClassItemDto> = try {
            if (entity.materialClassesJson.isNotEmpty() && entity.materialClassesJson != "null") {
                gson.fromJson(entity.materialClassesJson, matType) ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }

        val assetTypes: List<AssetTypeItemDto> = try {
            if (entity.assetTypesJson.isNotEmpty() && entity.assetTypesJson != "null") {
                gson.fromJson(entity.assetTypesJson, assetType) ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }

        return InventorizationSessionDto(
            sessionId = entity.sessionId.toInt(),
            status = entity.status,
            statusRu = if (entity.status == "completed") "Завершена" else "В работе",
            assetTypeDisplayName = entity.name,

            // Восстанавливаем списки
            departments = departments,
            materialClasses = materialClasses,
            assetTypes = assetTypes,

            // Восстанавливаем ID и даты
            assetTypeId = entity.assetTypeId,
            createdAt = entity.createdAt,
            startDate = entity.startDate,
            endDate = entity.endDate,

            // Восстанавливаем информацию о создателе/закрывшем
            createdBy = entity.createdBy,
            createdByFullName = entity.createdByFullName,
            closedBy = entity.closedBy,
            closedByFullName = entity.closedByFullName,
            subjectToInventory = entity.subjectToInventory,

            // Заполняем производные поля (счетчики и display-строки)
            departmentsCount = departments.size,
            materialClassesCount = materialClasses.size,
            assetTypesCount = assetTypes.size,

            // Формируем display-строки для UI
            departmentDisplay = departments.joinToString(", ") { it.display ?: it.code },
            materialClassDisplay = materialClasses.joinToString(", ") { it.display ?: it.name ?: it.code },
            assetTypeDisplay = assetTypes.joinToString(", ") { it.display ?: it.name ?: it.code },

            // Остальные legacy-поля оставляем null, так как мы используем новые списки
            departmentCodes = null,
            departmentName = null,
            departmentShortname = null,
            materialClassName = null,
            materialClassCode = null,
            assetTypeName = null,
            assetTypeEnName = null
        )
    }

    fun checkInventorizationItem(
        sessionId: Int,
        assetId: Int?,
        materialId: String?,
        quantityFact: Int?,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                assetApiService.checkInventorizationItem(
                    token = "Bearer ${getToken()}",
                    sessionId = sessionId,
                    request = CheckItemRequest(
                        assetId = assetId,
                        materialId = materialId,
                        quantityFact = quantityFact
                    )
                )
                onSuccess()
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: ConnectException) {
                val msg = "Нет сети! Сохраняем локально!"
                Log.e(TAG, "checkInventorizationItem: $msg", e)
                onError(msg)
//                throw e // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                val msg = getErrorMessage(e) ?: "Ошибка проверки актива"
                Log.e(TAG, "checkInventorizationItem: $msg", e)
                onError(msg)
            }
        }
    }

    /**
     * Обновление примечания (note) у элемента инвентаризации.
     */
    fun updateInventorizationItemNote(
        sessionId: Int,
        inventorizationId: Int,
        note: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val response = assetApiService.updateItemNote(
                    token = "Bearer ${getToken()}",
                    sessionId = sessionId,
                    inventorizationId = inventorizationId,
                    request = UpdateItemNoteRequestDto(note = note.takeIf { it.isNotBlank() })
                )
                if (response.isSuccessful) {
                    onSuccess()
                } else {
                    val errBody = response.errorBody()?.string()
                    val msg = try {
                        Gson().fromJson(errBody, ApiErrorResponseDto::class.java)?.detail
                    } catch (_: Exception) { null }
                    onError(msg ?: "HTTP ${response.code()}: не удалось сохранить примечание")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = getErrorMessage(e) ?: "Ошибка сохранения примечания"
                Log.e(TAG, "updateInventorizationItemNote: $msg", e)
                onError(msg)
            }
        }
    }

    fun completeInventorizationSession(
        sessionId: Int,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                assetApiService.completeInventorizationSession("Bearer ${getToken()}", sessionId)
                loadInventorizationSessions()
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ConnectException) {
                val msg = "Нет подключения к сети!"
                Log.e(TAG, "completeInventorizationSession: $msg", e)
                onError(msg)
            } catch (e: Exception) {
                val msg = getErrorMessage(e) ?: "Ошибка завершения сессии"
                Log.e(TAG, "completeInventorizationSession: $msg", e)
                onError(msg)
            }
        }
    }


    // ================== Оффлайн режим инвентаризации ==================
    /**
     * Инициализация сессии: скачиваем данные с сервера и сохраняем в Room.
     * Вызывается один раз при выборе сессии.
     */
    fun initializeSession(sessionId: String, token: String) {
        viewModelScope.launch {
            try {
                // 1. Проверяем, есть ли уже активы в Room. Если есть и их много — можно показать сразу.
                // Но для гарантии актуальности лучше всегда делать запрос к сети, если она есть.

                if (!networkMonitor.isCurrentlyConnected()) {
                    // Оффлайн режим: просто наблюдаем за тем, что есть в БД
                    observeSessionAssets(sessionId)
                    return@launch
                }

                // 2. Онлайн режим: ПОЛНАЯ загрузка всех элементов сессии
                Log.d(TAG, "Starting full sync for session $sessionId")

                // Запрашиваем ВСЕ элементы (pageSize = 0)
                val response = assetApiService.getInventorizationSessionItems(
                    token = "Bearer $token",
                    sessionId = sessionId.toInt(),
                    page = 1,
                    pageSize = 0 // <-- Получаем всё сразу
                )

                // 3. Очищаем старые данные этой сессии в Room и вставляем новые
                inventoryRepository.clearAndCacheAssetsForSession(sessionId, response.items)

                // 4. Подписываемся на обновления
                observeSessionAssets(sessionId)

                Log.d(TAG, "Full sync of session items completed. Count: ${response.items.size}")

            } catch (e: Exception) {
                Log.e(TAG, "Ошибка инициализации сессии", e)
                // Если ошибка сети, пробуем загрузить из кэша
                observeSessionAssets(sessionId)
            }
        }
    }

    suspend fun findAssetInSession(sessionId: String, scannedValue: String): AssetEntity? {
        return inventoryRepository.findAssetInSession(sessionId, scannedValue)
    }

    /**
     * Подписка на изменения списка активов в Room.
     * UI будет обновляться автоматически при каждом сканировании.
     */
    private fun observeSessionAssets(sessionId: String) {
        viewModelScope.launch {
            inventoryRepository.getAssetsBySessionFlow(sessionId).collect { assets ->
                _sessionAssets.value = assets.sortedBy { it.inventorizationId }
                // Обновляем uiState из Room (чтобы UI видел изменения)
                _inventorizationItemsUiState.value = AssetUiState.InventorizationItemsLoaded(
                    items = assets.sortedBy { it.inventorizationId }.map { assetEntityToDto(it) },
                    total = assets.size,
                    hasNext = false,  // пагинация из Room не нужна (все активы уже в Room)
                    sessionId = sessionId.toIntOrNull() ?: 0
                )
            }
        }

        // Также следим за очередью действий
        viewModelScope.launch {
            inventoryRepository.getPendingActionsCountFlow().collect { count ->
                _pendingActionsCount.value = count
            }
        }
    }

    /**
     * Подписка на количество pending действий для конкретной сессии.
     * Вызывать при открытии сессии.
     */
    fun observeCurrentSessionPendingCount(sessionId: String) {
        viewModelScope.launch {
            inventoryRepository.getPendingActionsCountBySessionFlow(sessionId).collect { count ->
                _currentSessionPendingCount.value = count
            }
        }
    }

    /**
     * Основная функция сканирования.
     * Работает мгновенно, даже без интернета.
     */
    fun scanItem(sessionId: String, assetId: String, materialId: String?, quantityFact: Int) {
        viewModelScope.launch {
            val employeeName = _employeeMe.value?.fullNameRu
            inventoryRepository.processOfflineScan(
                sessionId = sessionId,
                assetId = assetId,
                materialId = materialId,
                quantityFact = quantityFact,
                employeeName = employeeName
            )
            // Enqueue sync
            scheduleInventorySync(workManager)
            Log.d(TAG, "scanItem: sessionId=$sessionId assetId=$assetId materialId=$materialId quantityFact=$quantityFact employeeName=$employeeName")
        }
    }

    /**
     * Ручной запуск синхронизации (или вызов из WorkManager).
     */
    fun syncWithServer() {
        viewModelScope.launch {
            inventoryRepository.syncPendingActions(getToken())
        }
    }

    fun scheduleInventorySync(workManager: WorkManager) {
        // Ограничения: работа только при подключении к сети
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(CONNECTED)
            .build()

        // Запускаем задачу каждые 15 минут (минимальный интервал для PeriodicWorkRequest)
        // Но благодаря setInitialDelay она сработает сразу при появлении сети, если есть PENDING действия
        val syncRequest = OneTimeWorkRequestBuilder<InventorySyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15, TimeUnit.SECONDS
            )
            .build()

        workManager.enqueueUniqueWork(
            "inventory_sync_work",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            syncRequest
        )
    }

    private fun AssetEntity.toDto(): InventorizationItemDto {
        return InventorizationItemDto(
            inventorizationId = this.id.toIntOrNull() ?: 0,
            sessionId = this.sessionId.toIntOrNull() ?: 0,
            assetId = this.assetId,
            materialId = this.materialId,
            serialNumber = this.serialNumber,
            inventoryId = this.inventoryId,
            assetName = this.name ?: "",
            isChecked = this.isChecked,
            quantity = this.expectedQty,
            quantityFact = if (this.isChecked) this.localScannedQty else null,
            checkedByFullName = null,  // в Room нет — можно добавить
            note = this.note
        )
    }

    fun assetEntityToDto(entity: AssetEntity): InventorizationItemDto {
        return InventorizationItemDto(
            inventorizationId = entity.inventorizationId ?: 0,
            sessionId = entity.sessionId.toIntOrNull() ?: 0,
            assetId = entity.assetId,
            materialId = entity.materialId,
            serialNumber = entity.serialNumber,
            inventoryId = entity.inventoryId,
            assetName = entity.name ?: "",
            isChecked = entity.isChecked,
            quantity = entity.expectedQty,
//            quantityFact = if (entity.isChecked) entity.localScannedQty else null,
            quantityFact = if (entity.isChecked || entity.localScannedQty > 0) entity.localScannedQty else null,
            checkedByFullName = entity.checkedByFullName,
            note = entity.note,
            hasPendingSync = entity.hasPendingSync
        )
    }

    // В AssetViewModel.kt

    /**
     * Загрузка только тех элементов, которые требуют синхронизации (локально изменены).
     */
    fun loadPendingInventorizationItems(sessionId: String) {
        viewModelScope.launch {
            _inventorizationItemsUiState.value = AssetUiState.Loading

            inventoryRepository.getPendingAssetsForOfflineFiltering(sessionId).collect { pendingAssets ->
                val dtos = pendingAssets.map { assetEntityToDto(it) }

                _inventorizationItemsUiState.value = AssetUiState.InventorizationItemsLoaded(
                    items = dtos,
                    total = dtos.size,
                    hasNext = false,
                    sessionId = sessionId.toIntOrNull() ?: 0
                )
            }
        }
    }
    // ================== Оффлайн режим инвентаризации ==================


    // ================== Уведомления ==================
    fun loadNotifications(assetId: Int? = null, sessionId: Int? = null) {
        viewModelScope.launch {
            currentFilterAssetId = assetId
            currentFilterSessionId = sessionId

            val cachedNotifications = localStorage.getCachedNotifications()
            if (cachedNotifications.isNotEmpty()) {
                _notificationItems.value = cachedNotifications
                _notificationsUiState.value = AssetUiState.NotificationsLoaded(cachedNotifications)
            } else {
//                _notificationsUiState.value = AssetUiState.Loading
            }

            if (!networkMonitor.isCurrentlyConnected()) {
                if (cachedNotifications.isEmpty()) {
                    _notificationsUiState.value = AssetUiState.Error("Нет сети и нет сохраненных данных")
                }
                return@launch
            }

            try {
                val response = assetApiService.getNotifications(
                    token = "Bearer ${getToken()}",
                    assetId = assetId,
                    sessionId = sessionId
                )

                _notificationItems.value = response.items
                _notificationUncheckedCount.value = response.uncheckedCount
                localStorage.saveNotificationsCache(response.items) // Сохраняем в кэш
                _notificationsUiState.value = AssetUiState.NotificationsLoaded(response.items)

//                startSseStream(getToken())
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки уведомлений (используем кэш)", e)
                if (cachedNotifications.isEmpty()) {
                    _notificationsUiState.value = AssetUiState.Error(e.message ?: "Ошибка сети")
                }
            }
        }
    }

    fun readNotification(notificationId: Int) {
        viewModelScope.launch {
            try {
                val responseReadNotification = assetApiService.readNotification("Bearer ${getToken()}", notificationId)
                Log.d(
                    TAG,
                    "Уведомление с id = ${responseReadNotification.notificationId} status=${responseReadNotification.status}"
                )
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                _notificationsUiState.value = AssetUiState.Error(getErrorMessage(e) ?: "Ошибка чтения уведомления")
            }
        }
    }

//    fun startSseStream(token: String) {
//        eventSource?.cancel()
//
//        // НАСТРАИВАЕМ ТАЙМАУТЫ: 0 означает "бесконечно", что критично для SSE
//        val client = OkHttpClient.Builder()
//            .readTimeout(0, TimeUnit.SECONDS)      // Ждать данные от сервера бесконечно
//            .writeTimeout(0, TimeUnit.SECONDS)     // Бесконечный таймаут на запись
//            .connectTimeout(10, TimeUnit.SECONDS)  // На подключение даем стандартные 10 сек
//            .build()
//
//        val request = Request.Builder()
//            // param: direction=all || outgoing || incoming
//            .url("${com.gps.warehouse.utils.Constants.ASSET_URL}notifications/stream?direction=incoming")
//            .addHeader("Authorization", "Bearer $token")
//            .addHeader("Accept", "text/event-stream") // Обязательно для SSE
//            .build()
//
//        Log.d(TAG, "startSseStream: Попытка подключения к SSE потоку...")
//
//        eventSource = EventSources.createFactory(client).newEventSource(request, object : EventSourceListener() {
//            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
//                Log.d(TAG, "startSseStream: Получены сырые данные SSE (длина: ${data.length})")
//                try {
//                    val gson = Gson()
//                    val responseDto = gson.fromJson(data, NotificationResponseDto::class.java)
//
//                    Log.d(TAG, "startSseStream: Успешно распарсено. Source: ${responseDto.source}, Элементов: ${responseDto.items.size}")
//
//                    val currentState = _uiState.value
//                    if (currentState is AssetUiState.NotificationsLoaded) {
//                        val currentList = currentState.notifications.toMutableList()
//
//                        // Обновляем существующие или добавляем новые
//                        for (incoming in responseDto.items) {
//                            // ЗАЩИТА: Если мы смотрим конкретный актив или сессию,
//                            // игнорируем SSE-уведомления, которые к ним не относятся
//                            if (currentFilterAssetId != null && incoming.assetId != currentFilterAssetId) continue
//                            if (currentFilterSessionId != null && incoming.sessionId != currentFilterSessionId) continue
//
//
//                            val existingIndex = currentList.indexOfFirst { it.notificationId == incoming.notificationId }
//                            if (existingIndex != -1) {
//                                val existing = currentList[existingIndex]
//                                currentList[existingIndex] = existing.copy(
//                                    status = incoming.status.ifEmpty { existing.status },
//                                    statusRu = incoming.statusRu.ifEmpty { existing.statusRu },
//                                    respondedAt = incoming.respondedAt ?: existing.respondedAt
//                                )
//                            } else {
//                                currentList.add(0, incoming)
//                            }
//                        }
//                        _uiState.value = AssetUiState.NotificationsLoaded(currentList)
//                        Log.d(TAG, "startSseStream: Список уведомлений обновлен. Всего: ${currentList.size}")
//                    } else {
//                        _uiState.value = AssetUiState.NotificationsLoaded(responseDto.items)
//                        Log.d(TAG, "startSseStream: Список уведомлений инициализирован из SSE. Всего: ${responseDto.items.size}")
//                    }
//                } catch (e: Exception) {
//                    Log.e(TAG, "startSseStream: Ошибка парсинга JSON из SSE: ${e.message}", e)
//                    Log.e(TAG, "startSseStream: Проблемная строка data: $data")
//                }
//            }
//
//            override fun onClosed(eventSource: EventSource) {
//                super.onClosed(eventSource)
//                Log.d(TAG, "SSE поток закрыт сервером штатно")
//            }
//
//            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
//                val code = response?.code
//                val errorBody = try { response?.body?.string() } catch (e: Exception) { "Не удалось прочитать" }
//                Log.e(TAG, "Ошибка SSE соединения. HTTP Код: $code, Тело: $errorBody, Exception: ${t?.message}")
//            }
//        })
//    }
    // ================== Уведомления ==================

    // ================== Пользователи ==================
    // Загрузка списка сотрудников с фильтрами
    fun loadEmployees(
        page: Int = 1,
        pageSize: Int = 50,
        employeeId: String? = null,
        searchName: String? = null,
        departmentGuid: String? = null,
        positionGuid: String? = null,
        isActive: Boolean? = true,
        searchDepartment: String? = null,
        searchPosition: String? = null
    ) {
        viewModelScope.launch {
            try {
                val response = assetApiService.getEmployees(
                    token = "Bearer ${getToken()}",
                    page = page,
                    pageSize = pageSize,
                    employeeId = employeeId,
                    searchName = searchName,
                    departmentGuid = departmentGuid,
                    positionGuid = positionGuid,
                    isActive = isActive,
                    searchDepartment = searchDepartment,
                    searchPosition = searchPosition
                )
                _employees.value = response
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
//                _uiState.value = AssetUiState.Error(getErrorMessage(e) ?: "Ошибка загрузки сотрудников")
                Log.e(TAG, "Ошибка загрузки сотрудников: ${e.message}")
                _employees.value = null
            }
        }
    }

    fun getEmployeeMe() {
        viewModelScope.launch {
            try {
                val response = assetApiService.getEmployeeMe(token = "Bearer ${getToken()}")
                _employeeMe.value = response
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки текущего сотрудника: ${e.message}")
                _employees.value = null
            }
        }
    }

    // ================== Пользователи ==================


    // ================== Передача актива ==================
    fun requestAssetTransfer(
        assetId: Int? = null,
        materialId: String? = null,
        targetEmployeeId: String,
        assignmentType: String = "user",
        comment: String? = null,
        onSuccess: (AssetTransferResponseDto) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _assetDetailsScreenUiState.value = AssetUiState.Loading
            try {
                // TODO: Сделать проверку только лишь на одни id:
                //  * asset_id и material_id
                var request: AssetTransferRequestDto

                if (assetId != null) {
                    request = AssetTransferRequestDto(
                        assetId = assetId,
                        targetEmployeeId = targetEmployeeId,
                        assignmentType = assignmentType,
                        comment = comment
                    )
                } else {
                    request = AssetTransferRequestDto(
                        materialId = materialId,
                        targetEmployeeId = targetEmployeeId,
                        assignmentType = assignmentType,
                        comment = comment
                    )
                }

                val response = assetApiService.requestAssetTransfer(
                    token = "Bearer ${getToken()}",
                    request = request
                )

                Log.d(TAG, "Передача актива успешна: ${response.message}")
                onSuccess(response)

                // Перезагружаем детали актива после успешной передачи
                loadAssetDetails(assetId = response.asset.assetId)

            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                val errorMessage = getErrorMessage(e) ?: "Ошибка передачи актива"
                Log.e(TAG, "Ошибка передачи актива: $errorMessage")
                onError(errorMessage)
                _assetDetailsScreenUiState.value = AssetUiState.Error(errorMessage)
            }
        }
    }

    // ==================== Управление передачами ====================
    fun loadAssetTransfers(assetId: Int) {
        viewModelScope.launch {
            try {
                val response = assetApiService.getAssetTransfers(
                    token = "Bearer ${getToken()}",
                    page = 1,
                    pageSize = 100,
                    assetId = assetId
                )
                _assetTransfers.value = response.items
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки передач: ${e.message}")
                _assetTransfers.value = emptyList()
            }
        }
    }

    /**
     * Проверяет наличие активного запроса на передачу актива
     */
    fun checkTransferExists(assetId: Int) {
        viewModelScope.launch {
            try {
                val response = assetApiService.checkTransferExists(
                    token = "Bearer ${getToken()}",
                    assetId = assetId
                )
                _transferInfo.value = response
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка проверки передачи: ${e.message}")
                _transferInfo.value = null
            }
        }
    }

    /**
     * Отвечает на запрос передачи (принять или отклонить)
     */
    fun respondToTransfer(
        transferId: Int,
        action: String, // "accept" или "decline"
        comment: String? = null,
        assetId: Int? = null,
        onSuccess: (AssetTransferRespondResponseDto) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val request = TransferActionRequestDto(action = action, comment = comment)
                val response = assetApiService.respondToTransfer(
                    token = "Bearer ${getToken()}",
                    transferId = transferId,
                    request = request
                )
                onSuccess(response)
                // Обновляем информацию о передаче

                _transferInfo.value = null
                if (assetId != null) {
                    loadAssetDetails(assetId = assetId)
                }
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                val errorMessage = getErrorMessage(e) ?: "Ошибка обработки запроса"
                Log.e(TAG, "Ошибка ответа на передачу: $errorMessage")
                onError(errorMessage)
//                _uiState.value = AssetUiState.Error(errorMessage)
            }
        }
    }

    /**
     * Отменяет запрос на передачу (доступно только инициатору)
     */
    fun cancelTransfer(
        transferId: Int,
        assetId: Int? = null,
        onSuccess: (AssetTransferCancelResponseDto) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val response = assetApiService.cancelTransfer(
                    token = "Bearer ${getToken()}",
                    transferId = transferId
                )
                onSuccess(response)
                // Обновляем информацию о передаче

                _transferInfo.value = null
                if (assetId != null) {
                    loadAssetDetails(assetId = assetId)
                }
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                val errorMessage = getErrorMessage(e) ?: "Ошибка отмены запроса"
                Log.e(TAG, "Ошибка отмены передачи: $errorMessage")
                onError(errorMessage)
//                _uiState.value = AssetUiState.Error(errorMessage)
            }
        }
    }

    // ==================== Подтверждение наличия актива ====================
    /**
     * Подтверждает наличие актива (вручную или через отсканированный QR/штрих-код с ТСД Honeywell)
     *
     * @param request DTO с данными для подтверждения (assetId, serialNumber, inventoryId, status, comment)
     * @param currentAssetId ID текущего актива на экране. Необходим для точечного обновления списка подтверждений.
     * @param onSuccess Коллбек, возвращающий ProcessConfirmationResponseDto
     * @param onError Коллбек с текстом ошибки для отображения пользователю
     */
    fun confirmAsset(
        request: ConfirmAssetRequestDto,
        currentAssetId: Int? = null,
        onSuccess: (ProcessConfirmationResponseDto) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            // ВАЖНО: Мы НЕ меняем _uiState.value = AssetUiState.Loading здесь.
            // Изменение глобального состояния экрана во вторичных запросах вызывает баг
            // "затирания" данных при переключении вкладок.
            // Состояние загрузки кнопки должно управляться локально в UI (Composable).

            try {
                val response = assetApiService.confirmAsset(
                    token = "Bearer ${getToken()}",
                    request = request
                )

                // Успешно передаем результат в UI (например, для показа Toast или закрытия диалога)
                onSuccess(response)

                // Точечно обновляем список подтверждений ИМЕННО для этого актива.
                // Это гарантирует, что на вкладке "Люди" сразу появится новая запись.
                if (currentAssetId != null) {
                    loadConfirmationsList(assetId = currentAssetId, page = 1, pageSize = 50)
                }

                // Опционально: Если подтверждение меняет общий статус актива,
                // можно также обновить детали актива, чтобы обновилась "шапка" экрана:
                if (currentAssetId != null) {
                    loadAssetDetails(assetId = currentAssetId, materialId = null)
                }

            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                // getErrorMessage должен извлекать поле "detail" из HTTP-ошибок Retrofit
                val errorMessage = getErrorMessage(e) ?: "Ошибка подтверждения актива"
                Log.e(TAG, "Ошибка подтверждения актива: $errorMessage", e)

                onError(errorMessage)

                // Тут _uiState.value = AssetUiState.Error(errorMessage)
                // сломает отображение основного экрана. Ошибка обрабатывается только через onError.
            }
        }
    }

    // ==================== Список запросов на подтверждение ====================
    /**
     * Получает список запросов на подтверждение с фильтрацией и пагинацией
     */
    fun loadConfirmationsList(
        assetId: Int?,
        statusConfirmation: AssetConfirmationStatus? = null,
        onlyMy: Boolean = false,
        employeeId: String? = null,
        page: Int = 1,
        pageSize: Int = 50,
        onSuccess: (PaginatedResponse<AssetConfirmationResponseDto>) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
//            _uiState.value = AssetUiState.Loading
            try {
                val response = assetApiService.getConfirmationsList(
                    token = "Bearer ${getToken()}",
                    assetId = assetId,
                    statusConfirmation = statusConfirmation,
                    onlyMy = onlyMy,
                    employeeId = employeeId,
                    page = page,
                    pageSize = pageSize
                )
                onSuccess(response)
                _assetConfirmations.value = response.items
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                val errorMessage = getErrorMessage(e) ?: "Ошибка получения списка подтверждений"
                Log.e(TAG, "Ошибка получения списка подтверждений: $errorMessage", e)
                onError(errorMessage)
//                _uiState.value = AssetUiState.Error(errorMessage)
            }
        }
    }

    fun getLastConfirmation(assetId: Int) {
        viewModelScope.launch {
//            _uiState.value = AssetUiState.Loading
            try {
                val response = assetApiService.getLastConfirmation(
                    token = "Bearer ${getToken()}",
                    assetId = assetId,
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    _assetConfirmationLast.value = body   // может быть null
                    if (body == null) {
                        Log.d(
                            TAG,
                            "getLastConfirmation: тело ответа пустое (нет активных подтверждений)"
                        )
                    }
                } else if (response.code() == 404) {
                    // 404 — нет запроса на подтверждение, это НЕ ошибка
                    Log.d(TAG, "getLastConfirmation: 404 — активных подтверждений нет")
                    _assetConfirmationLast.value = null
                } else {
                    // Другие HTTP-коды — реальная ошибка
                    val errorMessage = "HTTP ${response.code()}: ${response.message()}"
                    Log.e(TAG, "getLastConfirmation: $errorMessage")
                    _assetConfirmationLast.value = null
                    // Не ставим Error в uiState, чтобы не ломать экран
                }
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка получения последнего подтверждения: ${e.message}", e)
                _assetConfirmationLast.value = null
                // Не ставим Error в uiState — отсутствие подтверждения не критично
            }
        }
    }

    // ==================== SAP: Классы активов ====================
    fun loadAssetClasses() {
        viewModelScope.launch {
            _assetClassesUiState.value = AssetClassesUiState.Loading
            try {
                val response = assetApiService.getAssetClasses(
                    token = "Bearer ${getToken()}",
                    limit = 200,
                    offset = 0,
                    language = "R"
                )
                val classes = response.response?.data.orEmpty()
                _assetClasses.value = classes
                _assetClassesUiState.value = AssetClassesUiState.Loaded(classes)
                Log.d(TAG, "loadAssetClasses: загружено ${classes.size} классов")
            } catch (e: CancellationException) {
                throw e   // отмена — не ошибка, пробрасываем
            } catch (e: ConnectException) {
                val msg = "Нет подключения к сети!"
                Log.e(TAG, "loadAssetClasses: $msg", e)
                _assetClassesUiState.value = AssetClassesUiState.Error(msg)
            } catch (e: Exception) {
                val msg = getErrorMessage(e) ?: "Ошибка загрузки классов активов"
                Log.e(TAG, "loadAssetClasses: $msg", e)
                _assetClassesUiState.value = AssetClassesUiState.Error(msg)
                // Не сбрасываем _assetClasses — если что-то было загружено ранее, оставляем
            }
        }
    }
}