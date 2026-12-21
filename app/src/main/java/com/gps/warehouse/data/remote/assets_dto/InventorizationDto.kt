package com.gps.warehouse.data.remote.assets_dto

import com.google.gson.annotations.SerializedName

data class DepartmentItemDto(
    @SerializedName("code") val code: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("shortname") val shortname: String? = null,
    @SerializedName("display") val display: String? = null,   // shortname ?: code
)

data class MaterialClassItemDto(
    @SerializedName("code") val code: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("shortname") val shortname: String? = null,
    @SerializedName("display") val display: String? = null,
)

data class AssetTypeItemDto(
    @SerializedName("id") val id: Int? = null,
    @SerializedName("code") val code: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("name_en") val nameEn: String? = null,
    @SerializedName("display") val display: String? = null,
)

data class InventorizationSessionDto(
    @SerializedName("session_id") val sessionId: Int,
    @SerializedName("asset_type_id") val assetTypeId: Int?,

    // === СТАРЫЕ (deprecated) ===
    @SerializedName("department_codes") val departmentCodes: String? = null,
    @SerializedName("department_name") val departmentName: String? = null,
    @SerializedName("department_shortname") val departmentShortname: String? = null,

    // === НОВЫЕ ===
    @SerializedName("departments") val departments: List<DepartmentItemDto> = emptyList(),
    @SerializedName("departments_count") val departmentsCount: Int = 0,
    @SerializedName("department_display") val departmentDisplay: String? = null,

    // === НОВОЕ ===
    @SerializedName("material_classes") val materialClasses: List<MaterialClassItemDto> = emptyList(),
    @SerializedName("material_classes_count") val materialClassesCount: Int = 0,
    @SerializedName("material_class_display") val materialClassDisplay: String? = null,

    // === НОВОЕ ===
    @SerializedName("asset_types") val assetTypes: List<AssetTypeItemDto> = emptyList(),
    @SerializedName("asset_types_count") val assetTypesCount: Int = 0,
    @SerializedName("asset_type_display") val assetTypeDisplay: String? = null,

    @SerializedName("material_class_name") val materialClassName: String? = null,
    @SerializedName("material_class_code") val materialClassCode: String? = null,
    @SerializedName("asset_type_display_name") val assetTypeDisplayName: String? = null,

    @SerializedName("asset_type_name") val assetTypeName: String? = null,
    @SerializedName("asset_type_en_name") val assetTypeEnName: String? = null,

    @SerializedName("status") val status: String,
    @SerializedName("status_ru") val statusRu: String,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("created_by") val createdBy: String? = null,
    @SerializedName("created_by_full_name") val createdByFullName: String? = null,
    @SerializedName("closed_by") val closedBy: String? = null,
    @SerializedName("closed_by_full_name") val closedByFullName: String? = null,
    @SerializedName("subject_to_inventory") val subjectToInventory: Boolean? = null,
)

data class InventorizationItemDto(
    @SerializedName("inventorization_id") val inventorizationId: Int,
    @SerializedName("session_id") val sessionId: Int,
    @SerializedName("asset_id") val assetId: Int?, // Может быть null т.к. есть material_id
    @SerializedName("material_id") val materialId: String?,
    @SerializedName("serial_number") val serialNumber: String?,
    @SerializedName("inventory_id") val inventoryId: String?,
    @SerializedName("asset_name") val assetName: String,
    @SerializedName("is_checked") val isChecked: Boolean,
    @SerializedName("quantity") val quantity: Int?,
    @SerializedName("quantity_fact") val quantityFact: Int?,
    @SerializedName("checked_by_full_name") val checkedByFullName: String?,
    @SerializedName("note") val note: String?,

    // Поле в Room для отображения иконки синхронизации
    val hasPendingSync: Boolean = false
)

data class UpdateItemNoteRequestDto(
    @SerializedName("note") val note: String?,
)

data class CheckItemRequest(
    @SerializedName("asset_id") val assetId: Int? = null,
    @SerializedName("material_id") val materialId: String? = null,
    @SerializedName("quantity_fact") val quantityFact: Int? = null
)

data class InventorizationSessionCreateRequest(
    @SerializedName("obj") val obj: InventorizationSessionObj
)

// Обновленный ответ на POST запрос создания
data class InventorizationSessionCreateResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String,
    @SerializedName("task_id") val taskId: String,
    @SerializedName("total_sessions_to_create") val totalSessionsToCreate: Int,
    @SerializedName("creator_employee_id") val creatorEmployeeId: String
)

// DTO для статуса фоновой задачи
data class InventorizationTaskStatusDto(
    @SerializedName("task_id") val taskId: String,
    @SerializedName("employee_id") val employeeId: String,
    @SerializedName("status") val status: String, // "pending", "processing", "completed", "failed"
    @SerializedName("total_sessions_to_create") val totalSessionsToCreate: Int,
    @SerializedName("created_sessions_count") val createdSessionsCount: Int,
    @SerializedName("empty_sessions_count") val emptySessionsCount: Int,
    @SerializedName("progress_percent") val progressPercent: Int,
    @SerializedName("created_session_ids") val createdSessionIds: List<Int>,
    @SerializedName("error_message") val errorMessage: String?,
    @SerializedName("parameters") val parameters: InventorizationTaskParametersDto?,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("updated_at") val updatedAt: String
)

data class InventorizationSessionObj(
    @SerializedName("asset_type_ids") val assetTypeIds: List<Int>? = null,
    @SerializedName("department_codes") val departmentCodes: List<String>? = null,
    @SerializedName("material_classes") val materialClasses: List<String>? = null,
    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("subject_to_inventory") val subjectToInventory: Boolean = false,
)


data class TaskAssetTypeItemDto(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String? = null,
    @SerializedName("name_en") val nameEn: String? = null,
    @SerializedName("display") val display: String? = null,
)

data class TaskMaterialClassItemDto(
    @SerializedName("code") val code: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("shortname") val shortname: String? = null,
    @SerializedName("display") val display: String? = null,
)

data class InventorizationTaskParametersDto(
    @SerializedName("asset_type_ids") val assetTypeIds: List<Int>? = null,
    @SerializedName("department_codes") val departmentCodes: List<String>? = null,
    @SerializedName("material_classes_raw") val materialClassesRaw: List<String>? = null,

    @SerializedName("asset_types") val assetTypes: List<TaskAssetTypeItemDto> = emptyList(),
    @SerializedName("departments") val departments: List<DepartmentItemDto> = emptyList(),
    @SerializedName("material_classes") val materialClasses: List<TaskMaterialClassItemDto> = emptyList(),

    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("subject_to_inventory") val subjectToInventory: Boolean? = null,
    @SerializedName("creator_role") val creatorRole: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("file_name") val fileName: String? = null,
    @SerializedName("sheet_names") val sheetNames: List<String>? = null,
)

data class SyncActionItem(
    @SerializedName("client_action_id") val clientActionId: String,
    @SerializedName("material_id") val materialId: String,
    @SerializedName("asset_id") val assetId: Int?,
    @SerializedName("quantity_fact") val quantityFact: Int,
    @SerializedName("timestamp") val timestamp: String  // ISO-8601
)

data class SyncBatchRequest(
    @SerializedName("employee_id") val employeeId: String,
    val actions: List<SyncActionItem>
)

data class SyncBatchResponse(
    val status: String,
    @SerializedName("session_status") val sessionStatus: String,
    val processed: List<String>,
    val failed: List<SyncActionFailed>,
    @SerializedName("already_synced") val alreadySynced: List<String>,
    @SerializedName("updated_session_state") val updatedSessionState: UpdatedSessionState?
)

data class SyncActionFailed(
    @SerializedName("client_action_id") val clientActionId: String,
    val reason: String
)

data class UpdatedSessionState(
    @SerializedName("total_items") val totalItems: Int,
    @SerializedName("checked_items") val checkedItems: Int,
    @SerializedName("progress_percent") val progressPercent: Double
)