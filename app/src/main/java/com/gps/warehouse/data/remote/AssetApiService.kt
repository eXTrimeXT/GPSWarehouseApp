package com.gps.warehouse.data.remote

import com.gps.warehouse.data.local.assets_inventorization.dto.SyncBatchRequest
import com.gps.warehouse.data.local.assets_inventorization.dto.SyncBatchResponse
import com.gps.warehouse.data.remote.assets_dto.AssetConfirmationResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetConfirmationStatus
import com.gps.warehouse.data.remote.assets_dto.AssetHistoryDto
import com.gps.warehouse.data.remote.assets_dto.AssetResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetStatusDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferCancelResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferExistsResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferListResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferRequestDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferRespondResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTransferResponseDto
import com.gps.warehouse.data.remote.assets_dto.AssetTypeDto
import com.gps.warehouse.data.remote.assets_dto.AssetUpdate
import com.gps.warehouse.data.remote.assets_dto.AssetUserFullResponse
import com.gps.warehouse.data.remote.assets_dto.CheckItemRequest
import com.gps.warehouse.data.remote.assets_dto.ConfirmAssetRequestDto
import com.gps.warehouse.data.remote.assets_dto.Departments
import com.gps.warehouse.data.remote.assets_dto.DeviceResponse
import com.gps.warehouse.data.remote.assets_dto.EmployeeShortResponse
import com.gps.warehouse.data.remote.assets_dto.InventorizationItemDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionCreateRequest
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionCreateResponse
import com.gps.warehouse.data.remote.assets_dto.InventorizationSessionDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskStatusDto
import com.gps.warehouse.data.remote.assets_dto.MvzListResponseDto
import com.gps.warehouse.data.remote.assets_dto.MyPcDto
import com.gps.warehouse.data.remote.assets_dto.NotificationDto
import com.gps.warehouse.data.remote.assets_dto.NotificationResponseDto
import com.gps.warehouse.data.remote.assets_dto.PaginatedResponse
import com.gps.warehouse.data.remote.assets_dto.PlaySoundResponse
import com.gps.warehouse.data.remote.assets_dto.ProcessConfirmationResponseDto
import com.gps.warehouse.data.remote.assets_dto.SapAssetClassResponseDto
import com.gps.warehouse.data.remote.assets_dto.TransferActionRequestDto
import com.gps.warehouse.data.remote.assets_dto.UpdateItemNoteRequestDto
import com.gps.warehouse.data.remote.assets_dto.map.AssetPosition
import com.gps.warehouse.data.remote.assets_dto.map.Workshop
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface AssetApiService {

    /**
     * Получение списка активов, закрепленных за текущим пользователем.
     */
    @GET("assets/assignments/me")
    suspend fun getMyAssignedAssets(
        @Header("Authorization") token: String
    ): List<AssetResponseDto>

    @GET("assets/{asset_id}")
    suspend fun getMyAssetById(
        @Header("Authorization") token: String,
        @Path("asset_id") assetId: Int
    ): AssetResponseDto

    @GET("assets/assignments/my-pc")
    suspend fun getMyPcs(
        @Header("Authorization") token: String,
        @Query("skip") skip: Int = 0,
        @Query("limit") limit: Int = 100
    ): List<MyPcDto>

    // ====================== Типы активов ======================
    @GET("assets-types/")
    suspend fun getAssetTypes(
        @Header("Authorization") token: String
    ): List<AssetTypeDto>


    // ====================== Активы ======================
    @GET("assets/")
    suspend fun getAssets(
        @Header("Authorization") token: String,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 50,
        @Query("asset_id") assetId: Int? = null,
        @Query("material_id") materialId: String? = null,
        @Query("name") name: String? = null,
        @Query("inventory_id") inventoryId: String? = null,
        @Query("serial_number") serialNumber: String? = null,
        @Query("asset_status") assetStatus: String? = null,
        @Query("model_id") modelId: Int? = null,
        @Query("asset_type_id") assetTypeId: Int? = null,
        @Query("parent_id") parentId: Int? = null,
        @Query("location_id") locationId: Int? = null,
        @Query("only_my") onlyMy: Boolean = false,
        @Query("search_mode") searchMode: String = "ALL"
    ): PaginatedResponse<AssetResponseDto>

    // ====================== Детали актива ======================
    @GET("assets/{asset_id}")
    suspend fun getAssetById(
        @Header("Authorization") token: String,
        @Path("asset_id") assetId: Int
    ): AssetResponseDto

    // ====================== Статус актива ======================
    @GET("asset-status/")
    suspend fun getAssetStatuses(
        @Header("Authorization") token: String
    ): List<AssetStatusDto>

    // ====================== Карта активов ======================
    @GET("workshops")
    suspend fun getWorkshops(
        @Header("Authorization") token: String
    ): List<Workshop>

    @GET("asset-positions")
    suspend fun getAssetPositions(
        @Header("Authorization") token: String
    ): List<AssetPosition>

    @GET("android-data/")
    suspend fun getMobileDevices(
        @Header("Authorization") token: String,
        @Query("serial_number") serialNumber: String? = null,
        @Query("skip") skip: Int = 0,
        @Query("limit") limit: Int = 100
    ): List<DeviceResponse>

    // ====================== Права доступа департаментов ======================
    @GET("permissions/departments/")
    suspend fun getPermissionsDepartments(
        @Header("Authorization") token: String
    ): List<Departments>

    // ====================== Инвентаризация ======================
    @GET("inventorization/sessions/")
    suspend fun getInventorizationSessions(
        @Header("Authorization") token: String,
        @Query("page") page: Int = 0,
        @Query("page_size") pageSize: Int = 100,
        @Query("session_id") sessionId: Int? = null,
        @Query("serial_number") serialNumber: String? = null,
        @Query("inventory_id") inventoryId: String? = null,
        @Query("material_id") materialId: String? = null,
    ): PaginatedResponse<InventorizationSessionDto>

    @GET("inventorization/sessions/{session_id}/items/")
    suspend fun getInventorizationSessionItems(
        @Header("Authorization") token: String,
        @Path("session_id") sessionId: Int,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 100,
        @Query("material_id") materialId: String? = null,
        @Query("name") name: String? = null,
        @Query("serial_number") serialNumber: String? = null,
        @Query("inventory_id") inventoryId: String? = null,
        @Query("is_checked") isChecked: String? = null,
        @Query("is_hard_search") isHardSearch: Boolean? = false,

    ): PaginatedResponse<InventorizationItemDto>

    @PATCH("inventorization/sessions/{session_id}/items/{inventorization_id}/note")
    suspend fun updateItemNote(
        @Header("Authorization") token: String,
        @Path("session_id") sessionId: Int,
        @Path("inventorization_id") inventorizationId: Int,
        @Body request: UpdateItemNoteRequestDto
    ): Response<Unit>

    @POST("inventorization/sessions/")
    suspend fun startInventorizationSession(
        @Header("Authorization") token: String,
        @Body request: InventorizationSessionCreateRequest
    ): InventorizationSessionCreateResponse

    @GET("inventorization/sessions/creation-tasks/latest")
    suspend fun getLatestCreationTaskStatus(
        @Header("Authorization") token: String,
        @Query("limit") limit: Int = 1,
        @Query("is_completed") isCompleted: Boolean = true,
    ): Response<List<InventorizationTaskStatusDto>>

    @POST("inventorization/sessions/{session_id}/check")
    suspend fun checkInventorizationItem(
        @Header("Authorization") token: String,
        @Path("session_id") sessionId: Int,
        @Body request: CheckItemRequest
    ): Map<String, String>

    @POST("inventorization/sessions/{session_id}/complete")
    suspend fun completeInventorizationSession(
        @Header("Authorization") token: String,
        @Path("session_id") sessionId: Int
    ): InventorizationSessionDto

    // Запрос на отправку сигнала для устройства с serial_number
    @POST("android-data/{serial_number}/play-sound")
    suspend fun playDeviceSound(
        @Header("Authorization") token: String,
        @Path("serial_number") serialNumber: String
    ): Response<PlaySoundResponse>

    @POST("inventorization/sessions/{sessionId}/sync-batch")
    suspend fun syncInventorySessionBatch(
        @Header("Authorization") token: String,
        @Path("sessionId") sessionId: Int,
        @Body request: SyncBatchRequest
    ): SyncBatchResponse

    // Уведомления
    @GET("notifications/my")
    suspend fun getNotifications(
        @Header("Authorization") token: String,
        @Query("direction") direction: String  = "all", // default = all, incoming, outgoing
        @Query("asset_id") assetId: Int?,
        @Query("session_id") sessionId: Int?,
    ): NotificationResponseDto

    // Пометить уведомление как прочитанное
    @PATCH("notifications/{notification_id}/read")
    suspend fun readNotification(
        @Header("Authorization") token: String,
        @Path("notification_id") notificationId: Int
    ): NotificationDto

    @GET("asset-history/{assetId}")
    suspend fun getAssetHistory(
        @Header("Authorization") token: String,
        @Path("assetId") assetId: Int
    ): List<AssetHistoryDto>

    // Обновление актива
    @PATCH("assets/{assetId}")
    suspend fun updateAssetByAssetId(
        @Header("Authorization") token: String,
        @Path("assetId") assetId: Int,
        @Body update: AssetUpdate
    ): AssetResponseDto

    @POST("assets/")
    suspend fun updateAssetByMaterialId(
        @Header("Authorization") token: String,
        @Body update: AssetUpdate
    ): AssetResponseDto

    // Запрос на получение пользователей активов
    @GET("zup/employees")
    suspend fun getEmployees(
        @Header("Authorization") token: String,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 50,
        @Query("employee_id") employeeId: String? = null,
        @Query("search_name") searchName: String? = null,
        @Query("department_guid") departmentGuid: String? = null,
        @Query("position_guid") positionGuid: String? = null,
        @Query("is_active") isActive: Boolean? = true,
        @Query("search_department") searchDepartment: String? = null,
        @Query("search_position") searchPosition: String? = null
    ): PaginatedResponse<EmployeeShortResponse>

    // Запросить свой табельный номер
    @GET("zup/employees/me")
//    suspend fun getEmployeeMe(@Header("Authorization") token: String): EmployeeShortResponse
    suspend fun getEmployeeMe(@Header("Authorization") token: String): AssetUserFullResponse

    // ==================== Передача актива ====================
    @POST("assets/transfers/request")
    suspend fun requestAssetTransfer(
        @Header("Authorization") token: String,
        @Body request: AssetTransferRequestDto
    ): AssetTransferResponseDto

    // ==================== Проверка передачи ====================
    @POST("assets/transfers/check-request")
    suspend fun checkTransferExists(
        @Header("Authorization") token: String,
        @Query("asset_id") assetId: Int
    ): AssetTransferExistsResponseDto

    // ==================== Ответ на передачу ====================
    @POST("assets/transfers/{transfer_id}/respond")
    suspend fun respondToTransfer(
        @Header("Authorization") token: String,
        @Path("transfer_id") transferId: Int,
        @Body request: TransferActionRequestDto
    ): AssetTransferRespondResponseDto

    // ==================== Отмена передачи ====================
    @POST("assets/transfers/{transfer_id}/cancel")
    suspend fun cancelTransfer(
        @Header("Authorization") token: String,
        @Path("transfer_id") transferId: Int
    ): AssetTransferCancelResponseDto

    // ==================== Список передач ====================
    @GET("assets/transfers/")
    suspend fun getAssetTransfers(
        @Header("Authorization") token: String,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 100,
        @Query("asset_id") assetId: Int? = null,
        @Query("initiator_id") initiatorId: String? = null,
        @Query("target_employee_id") targetEmployeeId: String? = null
    ): AssetTransferListResponseDto

    @GET("sap/departments")
    suspend fun getMvzList(
        @Header("Authorization") token: String
    ): MvzListResponseDto

    // ==================== Подтверждение наличия актива ====================
    @POST("asset-confirmations/confirm")
    suspend fun confirmAsset(
        @Header("Authorization") token: String,
        @Body request: ConfirmAssetRequestDto
    ): ProcessConfirmationResponseDto

    // ==================== Список запросов на подтверждение ====================
    @GET("asset-confirmations/")
    suspend fun getConfirmationsList(
        @Header("Authorization") token: String,
        @Query("asset_id") assetId: Int? = null,
        @Query("status_confirmation") statusConfirmation: AssetConfirmationStatus? = null,
        @Query("only_my") onlyMy: Boolean? = false,
        @Query("employee_id") employeeId: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 50
    ): PaginatedResponse<AssetConfirmationResponseDto>

    @GET("asset-confirmations/last")
    suspend fun getLastConfirmation(
        @Header("Authorization") token: String,
        @Query("asset_id") assetId: Int,
    ): Response<AssetConfirmationResponseDto>

    // ==================== SAP: Классы активов ====================
    @GET("sap/asset-classes")
    suspend fun getAssetClasses(
        @Header("Authorization") token: String,
        @Query("limit") limit: Int = 200,
        @Query("offset") offset: Int = 0,
        @Query("language") language: String = "R"
    ): SapAssetClassResponseDto
}