package com.gps.warehouse.ui.viewmodels

import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gps.warehouse.data.local.LocalStorage
import com.gps.warehouse.data.remote.GPSApiService
import com.gps.warehouse.data.remote.gps_dto.*
import com.gps.warehouse.utils.AppThemeMode
import com.gps.warehouse.utils.NetworkMonitor
import com.gps.warehouse.utils.RsaUtils.encryptPassword
import com.gps.warehouse.utils.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.net.ssl.SSLHandshakeException

private const val TAG = "MainViewModel"

@HiltViewModel
class MainViewModel @Inject constructor(
    private val localStorage: LocalStorage,
    private val apiService: GPSApiService,
    private val networkMonitor: NetworkMonitor,
    private val sessionManager: SessionManager
) : ViewModel() {

    // ==================== СЕССИЯ (глобальное) ====================
    sealed class SessionState {
        object Unknown : SessionState()
        object Loading : SessionState()
        data class Valid(val token: String) : SessionState()
        object Expired : SessionState()
    }

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Unknown)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    // ==================== ЛОГИН (только LoginScreen) ====================
    sealed class LoginState {
        object Idle : LoginState()
        object Loading : LoginState()
        object Success : LoginState()
        data class Error(val message: String, val isWarning: Boolean = false) : LoginState()
    }

    private val _loginState = MutableStateFlow<LoginState>(LoginState.Idle)
    val loginState: StateFlow<LoginState> = _loginState.asStateFlow()

    // ==================== ПРОФИЛЬ / PERMISSIONS / UI-СОСТОЯНИЕ ====================
    sealed class ProfileState {
        object Idle : ProfileState()
        object Loading : ProfileState()
        data class Loaded(val profile: UserProfileResponse) : ProfileState()
        data class Error(val message: String) : ProfileState()
    }

    private val _profileState = MutableStateFlow<ProfileState>(ProfileState.Idle)
    val profileState: StateFlow<ProfileState> = _profileState.asStateFlow()

    private val _userProfile = MutableStateFlow<UserProfileResponse?>(null)
    val userProfile: StateFlow<UserProfileResponse?> = _userProfile.asStateFlow()

    private val _gpsPermissions = MutableStateFlow<List<PermissionDto>>(emptyList())
    val gpsPermissions: StateFlow<List<PermissionDto>> = _gpsPermissions.asStateFlow()

    private val _permissionDepartments =
        MutableStateFlow<List<PermissionDepartmentDto>>(emptyList())
    val permissionDepartments: StateFlow<List<PermissionDepartmentDto>> =
        _permissionDepartments.asStateFlow()

    private val _userIsAssetsAdmin = MutableStateFlow(true)
    val userIsAssetsAdmin: StateFlow<Boolean> = _userIsAssetsAdmin.asStateFlow()

    private val _bmList = MutableStateFlow<List<BmListDto>>(emptyList())
    val bmList: StateFlow<List<BmListDto>> = _bmList.asStateFlow()

    private val _availableWarehouses = MutableStateFlow<List<WarehousePermissionDto>>(emptyList())
    val availableWarehouses: StateFlow<List<WarehousePermissionDto>> =
        _availableWarehouses.asStateFlow()

    private val _topologies = MutableStateFlow<List<TopologyDto>>(emptyList())
    val topologies: StateFlow<List<TopologyDto>> = _topologies.asStateFlow()

    // ==================== ТЕМА ====================
    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    val cameraScanEnabled: StateFlow<Boolean> = localStorage.cameraScanEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _pendingHighlightNotificationId = MutableStateFlow<Int?>(null)
    val pendingHighlightNotificationId: StateFlow<Int?> =
        _pendingHighlightNotificationId.asStateFlow()

    // ==================== ЗАКАЗЫ (OrdersScreen) ====================
    sealed class OrdersState {
        object Idle : OrdersState()
        object Loading : OrdersState()
        data class Loaded(val orders: List<OrderDto>) : OrdersState()
        data class Error(val message: String) : OrdersState()
    }

    private val _ordersState = MutableStateFlow<OrdersState>(OrdersState.Idle)
    val ordersState: StateFlow<OrdersState> = _ordersState.asStateFlow()

    // ==================== АРХИВ (ArchiveScreen) ====================
    sealed class ArchiveState {
        object Idle : ArchiveState()
        object Loading : ArchiveState()
        data class Loaded(val orders: List<OrderDto>) : ArchiveState()
        data class Error(val message: String) : ArchiveState()
    }

    private val _archiveState = MutableStateFlow<ArchiveState>(ArchiveState.Idle)
    val archiveState: StateFlow<ArchiveState> = _archiveState.asStateFlow()

    // ==================== МАТЕРИАЛЫ ЗАКАЗА (OrderDetailsScreen) ====================
    sealed class OrderMaterialsState {
        object Idle : OrderMaterialsState()
        object Loading : OrderMaterialsState()
        data class Loaded(val materials: List<MaterialDto>, val orderNumber: String) :
            OrderMaterialsState()

        data class Error(val message: String) : OrderMaterialsState()
    }

    private val _orderMaterialsState =
        MutableStateFlow<OrderMaterialsState>(OrderMaterialsState.Idle)
    val orderMaterialsState: StateFlow<OrderMaterialsState> = _orderMaterialsState.asStateFlow()

    // ==================== УПАКОВКА НА СКЛАД (PackToWarehouse) ====================
    sealed class PackToWarehouseState {
        object Idle : PackToWarehouseState()
        object Loading : PackToWarehouseState()
        data class Success(val message: String) : PackToWarehouseState()
        data class Error(val message: String) : PackToWarehouseState()
    }

    private val _packToWarehouseState =
        MutableStateFlow<PackToWarehouseState>(PackToWarehouseState.Idle)
    val packToWarehouseState: StateFlow<PackToWarehouseState> = _packToWarehouseState.asStateFlow()

    // ==================== ФОРМИРОВАНИЕ ЗАКАЗА (PackagingScreen) ====================
    sealed class PackagingState {
        object Idle : PackagingState()
        object Loading : PackagingState()
        data class OrderCreated(val orderNumber: String) : PackagingState()
        data class Error(val message: String) : PackagingState()
    }

    private val _packagingState = MutableStateFlow<PackagingState>(PackagingState.Idle)
    val packagingState: StateFlow<PackagingState> = _packagingState.asStateFlow()

    // ==================== СКЛАД (WMS: WarehouseMaterialsScreen) ====================
    sealed class WarehouseMaterialsState {
        object Idle : WarehouseMaterialsState()
        object Loading : WarehouseMaterialsState()
        data class Loaded(val materials: List<WarehouseMaterialDto>) : WarehouseMaterialsState()
        data class Error(val message: String) : WarehouseMaterialsState()
    }

    private val _warehouseMaterialsState =
        MutableStateFlow<WarehouseMaterialsState>(WarehouseMaterialsState.Idle)
    val warehouseMaterialsState: StateFlow<WarehouseMaterialsState> =
        _warehouseMaterialsState.asStateFlow()

    // ==================== WMS (WmsScreen — остатки с пагинацией) ====================
    sealed class WmsState {
        object Idle : WmsState()
        object Loading : WmsState()
        data class Loaded(val items: List<WmsItemDto>) : WmsState()
        data class Error(val message: String) : WmsState()
    }

    private val _wmsState = MutableStateFlow<WmsState>(WmsState.Idle)
    val wmsState: StateFlow<WmsState> = _wmsState.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _hasMoreWms = MutableStateFlow(false)
    val hasMoreWms: StateFlow<Boolean> = _hasMoreWms.asStateFlow()

    private var wmsCurrentPage = 1
    private var wmsTotalPages = 1
    private var currentStorageFilterId: String? = null
    private var currentWmsSearchQuery: String = ""
    private var currentHideZeroQty: Boolean = false

    // ==================== WMS ПЕРЕМЕЩЕНИЕ (WmsItemDetailsScreen) ====================
    sealed class WmsMoveState {
        object Idle : WmsMoveState()
        object Loading : WmsMoveState()
        data class Success(val message: String?) : WmsMoveState()
        data class Error(val message: String) : WmsMoveState()
    }

    private val _wmsMoveState = MutableStateFlow<WmsMoveState>(WmsMoveState.Idle)
    val wmsMoveState: StateFlow<WmsMoveState> = _wmsMoveState.asStateFlow()

    // ==================== WMS ЗАПРОСЫ (WmsRequestsScreen) ====================
    sealed class WmsRequestsState {
        object Idle : WmsRequestsState()
        object Loading : WmsRequestsState()
        data class Loaded(val requests: List<WmsRequestDto>) : WmsRequestsState()
        data class Error(val message: String) : WmsRequestsState()
    }

    private val _wmsRequestsState = MutableStateFlow<WmsRequestsState>(WmsRequestsState.Idle)
    val wmsRequestsState: StateFlow<WmsRequestsState> = _wmsRequestsState.asStateFlow()

    // ==================== WMS ПРИЕМКА (WmsReceiveScreen) ====================
    sealed class WmsReceiveState {
        object Idle : WmsReceiveState()
        object Loading : WmsReceiveState()
        data class Success(val message: String) : WmsReceiveState()
        data class Error(val message: String) : WmsReceiveState()
    }

    private val _wmsReceiveState = MutableStateFlow<WmsReceiveState>(WmsReceiveState.Idle)
    val wmsReceiveState: StateFlow<WmsReceiveState> = _wmsReceiveState.asStateFlow()

    // ==================== WMS СПИСАНИЕ (WmsWriteOffScreen) ====================
    sealed class WmsWriteOffState {
        object Idle : WmsWriteOffState()
        object Loading : WmsWriteOffState()
        data class Success(val message: String) : WmsWriteOffState()
        data class Error(val message: String) : WmsWriteOffState()
    }

    private val _wmsWriteOffState = MutableStateFlow<WmsWriteOffState>(WmsWriteOffState.Idle)
    val wmsWriteOffState: StateFlow<WmsWriteOffState> = _wmsWriteOffState.asStateFlow()

    // ==================== ИНВЕНТАРИЗАЦИЯ (InventoryListScreen) ====================
    sealed class InventoryOrdersState {
        object Idle : InventoryOrdersState()
        object Loading : InventoryOrdersState()
        data class Loaded(val orders: List<InventoryOrderDto>) : InventoryOrdersState()
        data class Error(val message: String) : InventoryOrdersState()
    }

    private val _inventoryOrdersState =
        MutableStateFlow<InventoryOrdersState>(InventoryOrdersState.Idle)
    val inventoryOrdersState: StateFlow<InventoryOrdersState> = _inventoryOrdersState.asStateFlow()

    // ==================== ИНВЕНТАРИЗАЦИЯ: МАТЕРИАЛЫ (InventoryCheckScreen) ====================
    sealed class InventoryMaterialsState {
        object Idle : InventoryMaterialsState()
        object Loading : InventoryMaterialsState()
        data class Loaded(val materials: List<InventoryMaterialDto>, val orderNumber: String) :
            InventoryMaterialsState()

        data class Error(val message: String) : InventoryMaterialsState()
    }

    private val _inventoryMaterialsState =
        MutableStateFlow<InventoryMaterialsState>(InventoryMaterialsState.Idle)
    val inventoryMaterialsState: StateFlow<InventoryMaterialsState> =
        _inventoryMaterialsState.asStateFlow()

    // ==================== ИНВЕНТАРИЗАЦИЯ: ЗАВЕРШЕНИЕ ====================
    sealed class InventoryFinishState {
        object Idle : InventoryFinishState()
        object Loading : InventoryFinishState()
        data class Success(val message: String) : InventoryFinishState()
        data class Error(val message: String) : InventoryFinishState()
    }

    private val _inventoryFinishState =
        MutableStateFlow<InventoryFinishState>(InventoryFinishState.Idle)
    val inventoryFinishState: StateFlow<InventoryFinishState> = _inventoryFinishState.asStateFlow()

    // ==================== ЧЕРНОВИКИ ЭКРАНОВ (кэш при навигации) ====================
    private val _packagingMaterials = MutableStateFlow<List<Pair<String, Int>>>(emptyList())
    val packagingMaterials: StateFlow<List<Pair<String, Int>>> = _packagingMaterials.asStateFlow()

    data class PackToWarehouseDraft(
        val material: String = "",
        val qty: String = "",
        val code: String = ""
    )

    private val _packToWarehouseDraft = MutableStateFlow(PackToWarehouseDraft())
    val packToWarehouseDraft: StateFlow<PackToWarehouseDraft> = _packToWarehouseDraft.asStateFlow()

    private val _writeOffItems = MutableStateFlow<List<WmsWriteOffItem>>(emptyList())
    val writeOffItems: StateFlow<List<WmsWriteOffItem>> = _writeOffItems.asStateFlow()

    private val _receiveItems = MutableStateFlow<List<WmsReceiveItem>>(emptyList())
    val receiveItems: StateFlow<List<WmsReceiveItem>> = _receiveItems.asStateFlow()

    private val _activeReceiveOrder = MutableStateFlow("")
    val activeReceiveOrder: StateFlow<String> = _activeReceiveOrder.asStateFlow()

    // ==================== ВНУТРЕННИЕ ПОЛЯ ====================
    private val sessionMonitorScope =
        CoroutineScope(SupervisorJob() + viewModelScope.coroutineContext)

    private var currentToken: String? = null
    private var currentLogin: String? = null
    var currentInventoryOrder: String? = null
    var currentInventoryWarehouse: String? = null
    var isInventoryActive: Boolean = true

    // Состояние сети
    private val _isOnline = MutableStateFlow(true)
//    val isOnline = _isOnline.asStateFlow()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    // ==================== INIT ====================
    init {
        viewModelScope.launch {
            // Подписка на токен
            localStorage.tokenFlow.collect { token ->
                isSessionValid(token)
            }
            // Подписка на тему
            localStorage.themeModeFlow.collect { mode ->
                _themeMode.value = mode
            }
            // Глобальный 401 от Interceptor
            sessionManager.sessionExpiredEvent.collect {
                Log.w("MainViewModel", "Получен сигнал истечения сессии от Interceptor")
                logout()
            }
        }
        startSessionMonitoring()
        // Мгновенная инициализация из кэша
        _bmList.value = localStorage.getCachedBmList()
        _gpsPermissions.value = localStorage.getCachedPermissions()
        _permissionDepartments.value = localStorage.getCachedPermissionDepartments()
        _userIsAssetsAdmin.value = localStorage.getCachedIsAssetsAdmin()
    }

    // ==================== СЕССИЯ ====================
    private fun getTokenExpirationTime(token: String): Long? {
        return try {
            val parts = token.split(".")
            if (parts.size >= 2) {
                val payload = String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP))
                val json = JSONObject(payload)
                val expSeconds = json.optLong("exp", 0L)
                if (expSeconds > 0) expSeconds * 1000L else null
            } else null
        } catch (e: Exception) {
            Log.e("MainViewModel", "Ошибка парсинга JWT exp", e)
            null
        }
    }

    private fun startSessionMonitoring() {
        sessionMonitorScope.launch {
            while (true) {
                delay(60 * 1000L)
                val token = localStorage.getToken()
                if (!token.isNullOrEmpty()) {
                    val expTimeMs = getTokenExpirationTime(token)
                    if (expTimeMs != null && System.currentTimeMillis() >= (expTimeMs - 10000)) {
                        Log.d("MainViewModel", "Сессия истекла (по JWT exp). Выполняется выход.")
                        logout()
                    }
                }
            }
        }
    }

    private suspend fun isSessionValid(token: String?): Boolean {
        if (token.isNullOrEmpty()) {
            currentToken = null
            _sessionState.value = SessionState.Expired
            return false
        }
        val expTimeMs = getTokenExpirationTime(token)
        if (expTimeMs != null && System.currentTimeMillis() >= (expTimeMs - 10000)) {
            Log.d("MainViewModel", "Сессия невалидна (истекла по JWT). Выполняется выход.")
            logout()
            return false
        }
        currentToken = token
        if (currentLogin.isNullOrEmpty()) {
            currentLogin = extractLoginFromToken(token)
        }
        _sessionState.value = SessionState.Valid(token)
        return true
    }

//    fun logout() {
//        viewModelScope.launch {
//            localStorage.clearToken()
//            currentToken = null
//            _sessionState.value = SessionState.Expired
//            Log.e("MainViewModel", "logout: Токен очищен. Выполняется автовыход.")
//        }
//    }

    suspend fun getTokenOrThrow(): String {
        if (currentToken.isNullOrEmpty() && localStorage.getToken().isNullOrEmpty()) {
            logout()
            throw Exception("Пользователь не авторизован. Автовыход.")
        }
        return currentToken ?: localStorage.getToken()
        ?: throw Exception("Пользователь не авторизован")
    }

    private fun extractLoginFromToken(token: String): String? {
        return try {
            val parts = token.split(".")
            if (parts.size >= 2) {
                val payload = String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP))
                val json = JSONObject(payload)
                json.optString("login", "login")
            } else null
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error parsing JWT", e)
            null
        }
    }

    // ==================== ЛОГИН ====================
    fun login(username: String, password: String) {
        viewModelScope.launch {
            _loginState.value = LoginState.Loading
            try {
                val publicKey = apiService.getPublicKey()
                val encryptedPassword = encryptPassword(password, publicKey)
                val gpsResponse = apiService.login(LoginRequest(username, encryptedPassword))

                if (gpsResponse.status == "success" && gpsResponse.data != null) {
                    val gpsToken = gpsResponse.data.token
                    localStorage.saveToken(gpsToken)
                    currentToken = gpsToken
                    currentLogin = username
                    _sessionState.value = SessionState.Valid(gpsToken)
                    _loginState.value = LoginState.Success
                } else {
                    _loginState.value = LoginState.Error(
                        gpsResponse.msg.ifEmpty { "Ошибка авторизации" }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnknownHostException) {
                Log.e("MainViewModel", "Ошибка сети: ${e.message}", e)
                _loginState.value = LoginState.Error("Сетевая ошибка, попробуйте еще раз!")
            } catch (e: SSLHandshakeException) {
                Log.e("MainViewModel", "Ошибка сертификата: ${e.message}", e)
                _loginState.value = LoginState.Error("Настройте дату и время!", isWarning = true)
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка входа: ${e.message}", e)
                _loginState.value = LoginState.Error(e.message ?: "Ошибка сети")
            }
        }
    }

    fun clearLoginError() {
        if (_loginState.value is LoginState.Error) {
            _loginState.value = LoginState.Idle
        }
    }

    // ==================== ПРОФИЛЬ / PERMISSIONS ====================
//    fun loadUserProfile() {
//        viewModelScope.launch {
//            _profileState.value = ProfileState.Loading
//            val hasCache = _bmList.value.isNotEmpty() || _gpsPermissions.value.isNotEmpty()
//            try {
//                val gpsProfile = apiService.getUserProfile(GetUserProfileRequest(getTokenOrThrow()))
//                val storages = gpsProfile.warehousePermissions
//                val isAssetsAdmin = gpsProfile.assets?.role == "ADMIN"
//                val permissions = gpsProfile.assets?.types ?: emptyList()
//                val permissionDepartments = gpsProfile.permissionDepartments ?: emptyList()
//                val bmList = gpsProfile.bmList ?: emptyList()
//
//                _userProfile.value = gpsProfile
//                if (storages != null) _availableWarehouses.value = storages
//                _userIsAssetsAdmin.value = isAssetsAdmin
//                _gpsPermissions.value = permissions
//                _permissionDepartments.value = permissionDepartments
//                _bmList.value = bmList
//
//                localStorage.saveProfileCache(
//                    bmList = bmList,
//                    permissions = permissions,
//                    permissionDepartments = permissionDepartments,
//                    isAssetsAdmin = isAssetsAdmin
//                )
//
//                _profileState.value = ProfileState.Loaded(gpsProfile)
//            } catch (e: CancellationException) {
//                throw e
//            } catch (e: Exception) {
//                Log.e("MainViewModel", "Ошибка загрузки профиля (используем кэш)", e)
//                if (!hasCache) {
//                    // Ничего не пишем в _uiState — профиль не критичен для UI
//                }
//            }
//        }
//    }

    fun loadUserProfile() {
        viewModelScope.launch {
            _profileState.value = ProfileState.Loading

            // 1. Пытаемся загрузить ВСЕ данные из кэша (и профиль, и права отдельно)
            val cachedProfile = localStorage.getCachedUserProfile()
            val cachedBmList = localStorage.getCachedBmList()
            val cachedPermissions = localStorage.getCachedPermissions()
            val cachedDepts = localStorage.getCachedPermissionDepartments()
            val cachedIsAdmin = localStorage.getCachedIsAssetsAdmin()

            val hasCache = cachedProfile != null || cachedBmList.isNotEmpty()

            if (hasCache) {
                // Показываем профиль, если есть
                if (cachedProfile != null) {
                    _userProfile.value = cachedProfile
                }

                // ВАЖНО: Права загружаем из отдельных ключей (как в рабочей v1),
                // так как они надежнее для UI меню
                _bmList.value = cachedBmList
                _gpsPermissions.value = cachedPermissions
                _permissionDepartments.value = cachedDepts
                _userIsAssetsAdmin.value = cachedIsAdmin

                if (cachedProfile != null) _profileState.value = ProfileState.Loaded(cachedProfile)

                Log.d(TAG, "Данные профиля и прав загружены из кэша")
            } else {
                _profileState.value = ProfileState.Idle // Ждем сети
            }

            // 2. Если нет сети, выходим (мы уже показали кэш)
            if (!networkMonitor.isCurrentlyConnected()) {
                if (!hasCache) {
                    _profileState.value = ProfileState.Error("Нет сети и нет сохраненных данных")
                }
                return@launch
            }

            // 3. Загружаем свежие данные с сервера
            try {
                val freshProfile = apiService.getUserProfile(GetUserProfileRequest(getTokenOrThrow()))

                // Извлекаем права
                val bmList = freshProfile.bmList ?: emptyList()
                val permissions = freshProfile.permissions ?: emptyList()
                val permissionDepartments = freshProfile.permissionDepartments ?: emptyList()
                // Определяем админа по роли (как в v1)
                val isAssetsAdmin = freshProfile.assets?.role == "ADMIN"

                // Сохраняем ВЕСЬ профиль целиком (для экрана профиля)
                localStorage.saveUserProfileCache(freshProfile)

                // Сохраняем права ОТДЕЛЬНО (для надежности меню и фильтров)
                localStorage.saveProfileCache(
                    bmList = bmList,
                    permissions = permissions,
                    permissionDepartments = permissionDepartments,
                    isAssetsAdmin = isAssetsAdmin
                )

                // Обновляем StateFlow свежими данными
                _userProfile.value = freshProfile
                _bmList.value = bmList
                _gpsPermissions.value = permissions
                _permissionDepartments.value = permissionDepartments
                _userIsAssetsAdmin.value = isAssetsAdmin

                _profileState.value = ProfileState.Loaded(freshProfile)
                Log.d(TAG, "Профиль и права успешно обновлены с сервера")

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка загрузки профиля", e)
                // Если кэша не было вообще, показываем ошибку
                if (!hasCache) {
                    _profileState.value = ProfileState.Error(e.message ?: "Ошибка загрузки профиля")
                }
            }
        }
    }

    // При логауте очищаем кэш профиля
    fun logout() {
        viewModelScope.launch {
            localStorage.clearToken()
            localStorage.clearUserProfileCache()
            currentToken = null
            _sessionState.value = SessionState.Expired
            Log.e("MainViewModel", "logout: Токен и профиль очищены.")
        }
    }

    fun loadPermissions() {
        viewModelScope.launch {
            try {
                val profile = apiService.getUserProfile(GetUserProfileRequest(getTokenOrThrow()))
                _gpsPermissions.value = profile.permissions ?: emptyList()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки прав", e)
            }
        }
    }

    fun loadPermissionDepartments() {
        viewModelScope.launch {
            try {
                val profile = apiService.getUserProfile(GetUserProfileRequest(getTokenOrThrow()))
                _permissionDepartments.value = profile.permissionDepartments ?: emptyList()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки прав департаментов", e)
            }
        }
    }

    fun loadAvailableWarehouses() {
        viewModelScope.launch {
            try {
                val profile = apiService.getUserProfile(GetUserProfileRequest(getTokenOrThrow()))
                _availableWarehouses.value = profile.warehousePermissions ?: emptyList()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки складов", e)
            }
        }
    }

    // ==================== ТЕМА ====================
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            localStorage.setThemeMode(mode)
            _themeMode.value = mode
        }
    }

    fun setPendingHighlightId(id: Int?) {
        _pendingHighlightNotificationId.value = id
    }

    fun setCameraScanEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStorage.setCameraScanEnabled(enabled)
        }
    }

    // Метод проверки наличия сети
    fun isCurrentlyConnected(): Boolean {
        _isOnline.value = networkMonitor.isCurrentlyConnected()
        return networkMonitor.isCurrentlyConnected()
    }

    // ==================== ЗАКАЗЫ ====================
    fun loadOrders() {
        loadOrdersGeneric(
            type = "status",
            stateFlow = _ordersState,
            cacheGetter = { localStorage.getCachedOrders() },
            cacheSaver = { localStorage.saveOrdersCache(it) }
        )
    }

    fun loadArchive() {
        loadOrdersGeneric(
            type = "archive",
            stateFlow = _archiveState,
            cacheGetter = { localStorage.getCachedOrders() },
            cacheSaver = { localStorage.saveOrdersCache(it) }
        )
    }

    private fun loadOrdersGeneric(
        type: String,
        stateFlow: MutableStateFlow<out Any>,
        cacheGetter: () -> List<OrderDto>,
        cacheSaver: (List<OrderDto>) -> Unit
    ) {
        viewModelScope.launch {
            val cachedData = cacheGetter()
            if (cachedData.isNotEmpty()) {
                @Suppress("UNCHECKED_CAST")
                (stateFlow as MutableStateFlow<Any>).value = if (type == "archive") {
                    ArchiveState.Loaded(cachedData)
                } else {
                    OrdersState.Loaded(cachedData)
                }
            }
            if (!networkMonitor.isCurrentlyConnected()) {
                if (cachedData.isEmpty()) {
                    @Suppress("UNCHECKED_CAST")
                    (stateFlow as MutableStateFlow<Any>).value = if (type == "archive") {
                        ArchiveState.Error("Нет подключения к сети и нет сохраненных данных")
                    } else {
                        OrdersState.Error("Нет подключения к сети и нет сохраненных данных")
                    }
                }
                return@launch
            }
            try {
                val response = apiService.getOrders(GetOrdersRequest(getTokenOrThrow(), type, null))
                cacheSaver(response)
                @Suppress("UNCHECKED_CAST")
                (stateFlow as MutableStateFlow<Any>).value = if (type == "archive") {
                    ArchiveState.Loaded(response)
                } else {
                    OrdersState.Loaded(response)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки заказов (используем кэш)", e)
                // Кэш уже показан — не перезаписываем
            }
        }
    }

    // ==================== МАТЕРИАЛЫ ЗАКАЗА ====================
    fun loadMaterials(orderNumber: String) {
        viewModelScope.launch {
            val cached = localStorage.getCachedOrderMaterials(orderNumber)
            if (cached.isNotEmpty()) {
                _orderMaterialsState.value = OrderMaterialsState.Loaded(cached, orderNumber)
            }
            if (!networkMonitor.isCurrentlyConnected()) {
                if (cached.isEmpty()) {
                    _orderMaterialsState.value = OrderMaterialsState.Error("Нет подключения к сети")
                }
                return@launch
            }
            try {
                val response = apiService.getOrderMaterials(
                    GetOrderMaterialsRequest(getTokenOrThrow(), orderNumber, "receive")
                )
                val materials = response.firstOrNull()?.materials ?: emptyList()
                localStorage.saveOrderMaterialsCache(orderNumber, materials)
                _orderMaterialsState.value = OrderMaterialsState.Loaded(materials, orderNumber)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки материалов", e)
                if (cached.isEmpty()) {
                    _orderMaterialsState.value = OrderMaterialsState.Error(e.message ?: "Ошибка")
                }
            }
        }
    }

    // ==================== ОБНОВЛЕНИЕ / УДАЛЕНИЕ / ДОБАВЛЕНИЕ МАТЕРИАЛА В ЗАКАЗ ====================
    fun changeMaterialOnServer(
        order: String,
        material: String,
        qty: Int,
        idMat: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                val request = OrderMatRequest(
                    token = token,
                    order = order,
                    material = material,
                    qty = qty.toString(),
                    type = "change",
                    id_mat = idMat
                )
                val responseString = apiService.updateOrderMaterial(request).string().trim()
                Log.d("MainViewModel", "Change response: $responseString")
                handleOrderMatResponse(responseString, order, onSuccess, onError)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка changeMaterialOnServer", e)
                onError(e.message ?: "Ошибка сети")
            }
        }
    }

    fun deleteMaterialFromServer(
        order: String,
        material: String,
        idMat: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                val request = OrderMatRequest(
                    token = token,
                    order = order,
                    material = material,
                    qty = "0",
                    type = "delete",
                    id_mat = idMat
                )
                val responseString = apiService.updateOrderMaterial(request).string().trim()
                Log.d("MainViewModel", "Delete response: $responseString")
                handleOrderMatResponse(responseString, order, onSuccess, onError)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка deleteMaterialFromServer", e)
                onError(e.message ?: "Ошибка сети")
            }
        }
    }

    fun addNewMaterialToOrder(
        order: String,
        material: String,
        qty: Int,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                val request = OrderMatRequest(
                    token = token,
                    order = order,
                    material = material,
                    qty = qty.toString(),
                    type = "add",
                    id_mat = "0"
                )
                val responseString = apiService.updateOrderMaterial(request).string().trim()
                Log.d("MainViewModel", "Add response: $responseString")
                handleOrderMatResponse(responseString, order, onSuccess, onError)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка addNewMaterialToOrder", e)
                onError(e.message ?: "Ошибка сети")
            }
        }
    }

    private fun handleOrderMatResponse(
        responseString: String,
        orderNumber: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        when {
            responseString.contains("success", ignoreCase = true) ||
                    responseString.contains("успешно", ignoreCase = true) ||
                    responseString.contains("изменен", ignoreCase = true) ||
                    responseString.contains("добавлен", ignoreCase = true) -> {
                loadMaterials(orderNumber)
                onSuccess()
            }

            responseString.contains("Доступ запрещен", ignoreCase = true) -> {
                onError("Доступ запрещён. Проверьте права и токен.")
            }

            responseString.startsWith("{") -> {
                try {
                    val json = JSONObject(responseString)
                    val status = json.optString("status", "")
                    val message = json.optString("message", json.optString("msg", ""))
                    if (status.equals("success", ignoreCase = true)) {
                        loadMaterials(orderNumber)
                        onSuccess()
                    } else {
                        onError(message.ifEmpty { "Ошибка сервера" })
                    }
                } catch (e: Exception) {
                    onError(responseString.ifEmpty { "Неизвестная ошибка" })
                }
            }

            else -> {
                onError(responseString.ifEmpty { "Неизвестная ошибка" })
            }
        }
    }

    // ==================== УПАКОВКА НА СКЛАД ====================
    fun enterPackToWarehouseScreen() {
        _packToWarehouseState.value = PackToWarehouseState.Idle
    }

    fun packMaterial(material: String, qty: Int, code: String) {
        viewModelScope.launch {
            _packToWarehouseState.value = PackToWarehouseState.Loading
            try {
                val response = apiService.packMaterial(
                    PackMaterialRequest(getTokenOrThrow(), material, qty, code)
                )
                if (response.status == "success") {
                    _packToWarehouseState.value = PackToWarehouseState.Success(response.message)
                } else {
                    _packToWarehouseState.value = PackToWarehouseState.Error(response.message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка упаковки", e)
                _packToWarehouseState.value = PackToWarehouseState.Error(e.message ?: "Ошибка")
            }
        }
    }

    // ==================== ФОРМИРОВАНИЕ ЗАКАЗА ====================
    fun createOrder(materials: List<Pair<String, Int>>) {
        viewModelScope.launch {
            _packagingState.value = PackagingState.Loading
            try {
                val token = getTokenOrThrow()
                val materialsData = materials.map { MaterialQty(it.first, it.second) }
                val response = apiService.createOrder(CreateOrderRequest(token, materialsData))
                if (response.success == "ok") {
                    _packagingState.value = PackagingState.OrderCreated(response.order)
                } else {
                    _packagingState.value =
                        PackagingState.Error(response.success ?: "Не удалось создать заказ")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка создания заказа: $e")
                _packagingState.value = PackagingState.Error(e.message ?: "Ошибка сети")
            }
        }
    }

    // ==================== СКЛАД (WarehouseMaterialsScreen) ====================
    fun loadWarehouseMaterials(startDate: String, endDate: String, sapNum: String = "") {
        viewModelScope.launch {
            val cached = localStorage.getCachedWarehouseMaterials()
            if (cached.isNotEmpty()) {
                _warehouseMaterialsState.value = WarehouseMaterialsState.Loaded(cached)
            }
            if (!networkMonitor.isCurrentlyConnected()) {
                if (cached.isEmpty()) {
                    _warehouseMaterialsState.value =
                        WarehouseMaterialsState.Error("Нет подключения к сети")
                }
                return@launch
            }
            try {
                val response = apiService.getWarehouseMaterials(
                    GetWarehouseMaterialsRequest(getTokenOrThrow(), sapNum, "", startDate, endDate)
                )
                localStorage.saveWarehouseMaterialsCache(response)
                _warehouseMaterialsState.value = WarehouseMaterialsState.Loaded(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки склада", e)
                if (cached.isEmpty()) {
                    _warehouseMaterialsState.value =
                        WarehouseMaterialsState.Error(e.message ?: "Ошибка")
                }
            }
        }
    }

    // ==================== WMS ====================
    fun loadWmsData(page: Int = 1, append: Boolean = false) {
        viewModelScope.launch {
            val cached = localStorage.getCachedWms()
            if (page == 1 && !append && cached.isNotEmpty()) {
                _wmsState.value = WmsState.Loaded(cached)
            }
            if (!networkMonitor.isCurrentlyConnected()) {
                if (page == 1 && cached.isEmpty()) {
                    _wmsState.value = WmsState.Error("Нет подключения к сети")
                }
                return@launch
            }
            if (page == 1 && !append) _wmsState.value = WmsState.Loading
            if (append) _isLoadingMore.value = true
            try {
                val token = getTokenOrThrow()
                val request = GetWmsRequest(
                    token = token,
                    numSap = currentWmsSearchQuery,
                    nameSap = "",
                    stloPop = currentStorageFilterId ?: "",
                    isHideStock = if (currentHideZeroQty) 1 else 0,
                    page = page,
                    limit = 50
                )
                val response = apiService.getWmsData(request)
                wmsCurrentPage = response.page
                wmsTotalPages = response.totalPages
                _hasMoreWms.value = response.page < response.totalPages

                val currentState = _wmsState.value
                val oldItems =
                    if (append && currentState is WmsState.Loaded) currentState.items else emptyList()
                val updatedList = oldItems + response.data
                localStorage.saveWmsCache(updatedList)
                _wmsState.value = WmsState.Loaded(updatedList)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки WMS", e)
                if (page == 1 && !append && cached.isEmpty()) {
                    _wmsState.value = WmsState.Error(e.message ?: "Ошибка")
                }
            } finally {
                if (append) _isLoadingMore.value = false
            }
        }
    }

    fun loadMoreWmsData() {
        if (_isLoadingMore.value) return
        if (!_hasMoreWms.value) return
        if (wmsCurrentPage >= wmsTotalPages) return
        loadWmsData(page = wmsCurrentPage + 1, append = true)
    }

    fun updateWmsFilters(storageId: String?, searchQuery: String, hideZeroQty: Boolean) {
        currentStorageFilterId = storageId
        currentWmsSearchQuery = searchQuery
        currentHideZeroQty = hideZeroQty
        wmsCurrentPage = 1
        loadWmsData(page = 1, append = false)
    }

    fun searchWmsByMaterial(materialCode: String) {
        currentWmsSearchQuery = materialCode
        wmsCurrentPage = 1
        loadWmsData(page = 1, append = false)
    }

    fun moveWmsMaterial(material: String, fromStorage: String, toStorage: String, qty: Int) {
        viewModelScope.launch {
            _wmsMoveState.value = WmsMoveState.Loading
            try {
                val token = getTokenOrThrow()
                val request = MoveWmsRequest(
                    token = token,
                    moveMaterial = material,
                    moveFrom = fromStorage,
                    moveTo = toStorage,
                    moveQty = qty.toString()
                )
                val response = apiService.moveWms(request)
                if (response.status == "success" || response.status == "ok") {
                    _wmsMoveState.value =
                        WmsMoveState.Success(response.message ?: "Перемещение успешно")
                } else {
                    _wmsMoveState.value =
                        WmsMoveState.Error(response.message ?: "Ошибка перемещения")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка перемещения: $e")
                _wmsMoveState.value = WmsMoveState.Error(e.message ?: "Ошибка сети")
            }
        }
    }

    fun loadWmsRequests() {
        viewModelScope.launch {
            _wmsRequestsState.value = WmsRequestsState.Loading
            try {
                val allRequests = apiService.getWmsRequests(
                    GetWmsRequestsRequest(getTokenOrThrow())
                )
                _wmsRequestsState.value = WmsRequestsState.Loaded(allRequests)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки запросов", e)
                _wmsRequestsState.value = WmsRequestsState.Error(e.message ?: "Ошибка")
            }
        }
    }

    fun cancelWmsRequest(requestId: String, onComplete: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                val request = WmsRequestAction(token = token, idPop = requestId, type = "cancel")
                val response = apiService.cancelWmsRequest(request)
                if (response.status == "success" || response.status == "ok") {
                    onComplete(true, response.message ?: "Запрос отменён")
                } else {
                    onComplete(false, response.message ?: "Ошибка отмены")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка отмены запроса: $e")
                onComplete(false, e.message ?: "Ошибка сети")
            }
        }
    }

    fun acceptWmsRequest(requestId: String, onComplete: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                val request = WmsRequestAction(token = token, idPop = requestId, type = "accept")
                val response = apiService.acceptWmsRequest(request)
                if (response.status == "success" || response.status == "ok") {
                    onComplete(true, response.message ?: "Запрос принят")
                } else {
                    onComplete(false, response.message ?: "Ошибка принятия")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка принятия запроса: $e")
                onComplete(false, e.message ?: "Ошибка сети")
            }
        }
    }

    fun loadTopologies(storageId: String) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                _topologies.value = apiService.getTopologies(GetTopologyRequest(storageId, token))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки топологий", e)
                _topologies.value = emptyList()
            }
        }
    }

    fun updateWmsItem(
        item: WmsItemDto,
        newPosition: List<String>,
        newPositionId: List<Int>,
        newMin: Int,
        newMax: Int,
        newMaterial: String? = null,
        newQty: Int? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                val request = UpdateWmsRequest(
                    id = item.id,
                    material = newMaterial?.ifBlank { item.material } ?: item.material,
                    max = newMax,
                    min = newMin,
                    positionId = newPositionId,
                    position = newPosition,
                    storageId = item.storageId?.toString() ?: "",
                    storage = item.storage,
                    price = item.price.toString(),
                    qty = newQty ?: item.qty.toInt(),
                    sapA = item.sapA,
                    name = item.name,
                    token = token
                )
                val responseBody = apiService.updateWmsItem(request)
                val responseString = responseBody.toString().trim()
                if (responseString.contains("success", ignoreCase = true) ||
                    responseString.contains("ok", ignoreCase = true)
                ) {
                    onSuccess()
                } else {
                    onError(responseString.ifEmpty { "Ошибка сервера" })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка обновления материала", e)
                onError(e.message ?: "Ошибка сети")
            }
        }
    }

    // ==================== ПОЛУЧЕНИЕ ИМЕНИ МАТЕРИАЛА ====================
    suspend fun getNameMaterial(material: String): String {
        return try {
            val token = getTokenOrThrow()
            val request = GetNameMaterialRequest(token = token, material = material)
            val response = apiService.getNameMaterial(request)
            Log.d("MainViewModel", "[getNameMaterial] material name: ${response.name}")
            response.name ?: ""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("MainViewModel", "Ошибка получения имени материала", e)
            ""
        }
    }

    // ==================== СБРОС СОСТОЯНИЙ ЭКРАНОВ ====================
    fun resetReceiveState() {
        if (_wmsReceiveState.value is WmsReceiveState.Success ||
            _wmsReceiveState.value is WmsReceiveState.Error
        ) {
            _wmsReceiveState.value = WmsReceiveState.Idle
        }
    }

    fun resetWriteOffState() {
        if (_wmsWriteOffState.value is WmsWriteOffState.Success ||
            _wmsWriteOffState.value is WmsWriteOffState.Error
        ) {
            _wmsWriteOffState.value = WmsWriteOffState.Idle
        }
    }

    fun resetWmsRequestActionState() {
        // В новой архитектуре действия с запросами (cancel/accept) возвращают результат
        // через колбэк onComplete и не пишут в отдельный StateFlow.
        // Метод оставлен для совместимости, если где-то вызывается.
    }

    fun resetStateToIdle() {
        // Сбрасывает все экранные состояния (для совместимости)
        _loginState.value = LoginState.Idle
        _ordersState.value = OrdersState.Idle
        _archiveState.value = ArchiveState.Idle
        _orderMaterialsState.value = OrderMaterialsState.Idle
        _packToWarehouseState.value = PackToWarehouseState.Idle
        _packagingState.value = PackagingState.Idle
        _warehouseMaterialsState.value = WarehouseMaterialsState.Idle
        _wmsState.value = WmsState.Idle
        _wmsMoveState.value = WmsMoveState.Idle
        _wmsRequestsState.value = WmsRequestsState.Idle
        _wmsReceiveState.value = WmsReceiveState.Idle
        _wmsWriteOffState.value = WmsWriteOffState.Idle
        _inventoryOrdersState.value = InventoryOrdersState.Idle
        _inventoryMaterialsState.value = InventoryMaterialsState.Idle
        _inventoryFinishState.value = InventoryFinishState.Idle
    }

    // ==================== WMS ПРИЕМКА ====================
    fun receiveWmsMaterials(materials: List<WmsReceiveItem>) {
        viewModelScope.launch {
            _wmsReceiveState.value = WmsReceiveState.Loading
            try {
                val token = getTokenOrThrow()
                val response = apiService.receiveWmsMaterials(WmsReceiveRequest(token, materials))
                val responseString = response.string().trim()
                _wmsReceiveState.value = if (responseString.equals("ok", true) ||
                    responseString.equals("success", true) ||
                    responseString.contains("success", true)
                ) {
                    WmsReceiveState.Success("Приемка успешно завершена")
                } else {
                    WmsReceiveState.Error(responseString.take(150))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка приемки WMS: $e")
                _wmsReceiveState.value = WmsReceiveState.Error(e.message ?: "Ошибка сети")
            }
        }
    }

    // ==================== WMS СПИСАНИЕ ====================
    fun writeOffWmsMaterials(materials: List<WmsWriteOffItem>) {
        viewModelScope.launch {
            _wmsWriteOffState.value = WmsWriteOffState.Loading
            try {
                val token = getTokenOrThrow()
                val response = apiService.writeOffMaterials(WmsWriteOffRequest(token, materials))
                val responseString = response.string().trim()
                _wmsWriteOffState.value = if (responseString.equals("ok", true) ||
                    responseString.equals("success", true) ||
                    responseString.contains("success", true)
                ) {
                    WmsWriteOffState.Success("Списание успешно завершено")
                } else {
                    WmsWriteOffState.Error(responseString.take(150))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка списания WMS: $e")
                _wmsWriteOffState.value = WmsWriteOffState.Error(e.message ?: "Ошибка сети")
            }
        }
    }

    // ==================== ИНВЕНТАРИЗАЦИЯ ====================
    fun loadInventoryOrders() {
        viewModelScope.launch {
            val cached = localStorage.getCachedInventoryOrders()
            if (cached.isNotEmpty()) {
                _inventoryOrdersState.value = InventoryOrdersState.Loaded(cached)
            }
            if (!networkMonitor.isCurrentlyConnected()) {
                if (cached.isEmpty()) {
                    _inventoryOrdersState.value =
                        InventoryOrdersState.Error("Нет подключения к сети")
                }
                return@launch
            }
            try {
                val response = apiService.getInventoryOrders(
                    GetInventoryOrdersRequest(getTokenOrThrow(), "status")
                )
                localStorage.saveInventoryOrdersCache(response)
                _inventoryOrdersState.value = InventoryOrdersState.Loaded(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки заказов инвентаризации", e)
                if (cached.isEmpty()) {
                    _inventoryOrdersState.value = InventoryOrdersState.Error(e.message ?: "Ошибка")
                }
            }
        }
    }

    fun loadInventoryMaterials(orderNumber: String) {
        viewModelScope.launch {
            val cached = localStorage.getCachedInventoryMaterials(orderNumber)
            if (cached.isNotEmpty()) {
                _inventoryMaterialsState.value = InventoryMaterialsState.Loaded(cached, orderNumber)
            }
            if (!networkMonitor.isCurrentlyConnected()) {
                if (cached.isEmpty()) {
                    _inventoryMaterialsState.value =
                        InventoryMaterialsState.Error("Нет подключения к сети")
                }
                return@launch
            }
            try {
                val response = apiService.getInventoryMaterials(
                    GetInventoryMaterialsRequest(getTokenOrThrow(), orderNumber)
                )
                localStorage.saveInventoryMaterialsCache(orderNumber, response)
                _inventoryMaterialsState.value =
                    InventoryMaterialsState.Loaded(response, orderNumber)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка загрузки материалов инвентаризации", e)
                if (cached.isEmpty()) {
                    _inventoryMaterialsState.value =
                        InventoryMaterialsState.Error(e.message ?: "Ошибка")
                }
            }
        }
    }

    fun checkInventoryMaterial(material: String, order: String, qty: Int) {
        viewModelScope.launch {
            try {
                val token = getTokenOrThrow()
                val responseList = apiService.checkInventoryMaterial(
                    CheckInventoryMaterialRequest(token, material, order, qty)
                )
                if (responseList.isNotEmpty()) {
                    loadInventoryMaterials(order)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка сверки", e)
                val currentState = _inventoryMaterialsState.value
                if (currentState is InventoryMaterialsState.Loaded) {
                    val updated = currentState.materials.map {
                        if (it.material == material) it.copy(hasError = true, isJustChecked = false)
                        else it.copy(hasError = false, isJustChecked = false)
                    }
                    _inventoryMaterialsState.value = InventoryMaterialsState.Loaded(updated, order)
                }
            }
        }
    }

    fun finishInventoryOrder(orderNumber: String) {
        viewModelScope.launch {
            _inventoryFinishState.value = InventoryFinishState.Loading
            try {
                val token = getTokenOrThrow()
                val warehouse = currentInventoryWarehouse ?: throw Exception("Склад не определен")
                val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.getDefault())
                val currentDate = dateFormat.format(Date())
                val request = FinishInventoryRequest(token, warehouse, currentDate, orderNumber)
                val response = apiService.finishInventoryOrder(request)
                if (response.isNotEmpty()) {
                    _inventoryFinishState.value =
                        InventoryFinishState.Success("Инвентаризация завершена")
                    isInventoryActive = false
                    loadInventoryMaterials(orderNumber)
                } else {
                    _inventoryFinishState.value = InventoryFinishState.Error("Ошибка завершения")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Ошибка завершения инвентаризации", e)
                _inventoryFinishState.value = InventoryFinishState.Error(e.message ?: "Ошибка")
            }
        }
    }

    fun setInventoryContext(orderNumber: String, warehouse: String, isActive: Boolean) {
        currentInventoryOrder = orderNumber
        currentInventoryWarehouse = warehouse
        isInventoryActive = isActive
    }

    // ==================== ЧЕРНОВИКИ ====================
    fun addPackagingMaterial(material: String, qty: Int) {
        val current = _packagingMaterials.value.toMutableList()
        val idx = current.indexOfFirst { it.first == material }
        if (idx != -1) current[idx] = Pair(material, current[idx].second + qty)
        else current.add(Pair(material, qty))
        _packagingMaterials.value = current
    }

    fun removePackagingMaterial(index: Int) {
        val current = _packagingMaterials.value.toMutableList()
        if (index in current.indices) current.removeAt(index)
        _packagingMaterials.value = current
    }

    fun updatePackagingMaterial(index: Int, material: String, qty: Int) {
        val current = _packagingMaterials.value.toMutableList()
        if (index in current.indices) current[index] = Pair(material, qty)
        _packagingMaterials.value = current
    }

    fun clearPackagingMaterials() {
        _packagingMaterials.value = emptyList()
    }

    fun updatePackToWarehouseDraft(
        material: String? = null,
        qty: String? = null,
        code: String? = null
    ) {
        val current = _packToWarehouseDraft.value
        _packToWarehouseDraft.value = current.copy(
            material = material ?: current.material,
            qty = qty ?: current.qty,
            code = code ?: current.code
        )
    }

    fun clearPackToWarehouseDraft() {
        _packToWarehouseDraft.value = PackToWarehouseDraft()
    }

    fun addWriteOffItem(item: WmsWriteOffItem) {
        _writeOffItems.value = _writeOffItems.value + item
    }

    fun updateWriteOffItem(index: Int, item: WmsWriteOffItem) {
        val current = _writeOffItems.value.toMutableList()
        if (index in current.indices) current[index] = item
        _writeOffItems.value = current
    }

    fun removeWriteOffItem(index: Int) {
        val current = _writeOffItems.value.toMutableList()
        if (index in current.indices) current.removeAt(index)
        _writeOffItems.value = current
    }

    fun clearWriteOffItems() {
        _writeOffItems.value = emptyList()
    }

    fun setReceiveItems(items: List<WmsReceiveItem>) {
        _receiveItems.value = items
    }

    fun updateReceiveItem(index: Int, item: WmsReceiveItem) {
        val current = _receiveItems.value.toMutableList()
        if (index in current.indices) current[index] = item
        _receiveItems.value = current
    }

    fun removeReceiveItem(index: Int) {
        val current = _receiveItems.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            if (current.isEmpty()) _activeReceiveOrder.value = ""
        }
        _receiveItems.value = current
    }

    fun setActiveReceiveOrder(order: String) {
        _activeReceiveOrder.value = order
    }

    fun clearReceiveItems() {
        _receiveItems.value = emptyList()
        _activeReceiveOrder.value = ""
    }
}