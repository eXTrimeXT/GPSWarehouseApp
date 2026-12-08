package com.gps.warehouse.data.remote.assets_dto

import com.google.gson.annotations.SerializedName

data class InventorizationSessionDto(
    @SerializedName("session_id") val sessionId: Int,
    @SerializedName("asset_type_id") val assetTypeId: Int?,
    @SerializedName("department_codes") val departmentCodes: String?,

    // === НОВЫЕ ОТДЕЛЬНЫЕ ПОЛЯ ===
    @SerializedName("department_name") val departmentName: String?,
    @SerializedName("department_shortname") val departmentShortname: String?,
    @SerializedName("material_class_name") val materialClassName: String?,
    @SerializedName("material_class_code") val materialClassCode: String?,
    @SerializedName("asset_type_display_name") val assetTypeDisplayName: String?,

    // Старое поле (для обратной совместимости)
    @SerializedName("asset_type_name") val assetTypeName: String?,
    @SerializedName("asset_type_en_name") val assetTypeEnName: String?,

    val status: String,
    @SerializedName("status_ru") val statusRu: String,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("created_by") val createdBy: String? = null,
    @SerializedName("created_by_full_name") val createdByFullName: String? = null,
    @SerializedName("subject_to_inventory") val subjectToInventory: Boolean? = null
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
    @SerializedName("note") val note: String?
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

data class InventorizationTaskParametersDto(
    @SerializedName("asset_type_ids") val assetTypeIds: List<Int>?,
    @SerializedName("department_codes") val departmentCodes: List<String>?,
    @SerializedName("material_classes") val materialClasses: List<String>?,
    @SerializedName("start_date") val startDate: String?,
    @SerializedName("end_date") val endDate: String?
)

data class InventorizationSessionObj(
    @SerializedName("asset_type_ids") val assetTypeIds: List<Int>? = null,
    @SerializedName("department_codes") val departmentCodes: List<String>? = null,
    @SerializedName("material_classes") val materialClasses: List<String>? = null,
    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("subject_to_inventory") val subjectToInventory: Boolean = false,
)

data class InventorizationSearchItemDto(
    @SerializedName("session_id") val sessionId: Int,
    @SerializedName("session_status") val sessionStatus: String,
    @SerializedName("session_status_ru") val sessionStatusRu: String,
    @SerializedName("department_codes") val departmentCodes: String?,
    @SerializedName("asset_type_name") val assetTypeName: String?,
    @SerializedName("inventorization_id") val inventorizationId: Int,
    @SerializedName("asset_name") val assetName: String,
    @SerializedName("serial_number") val serialNumber: String?,
    @SerializedName("inventory_id") val inventoryId: String?,
    @SerializedName("material_id") val materialId: String?,
    @SerializedName("is_checked") val isChecked: Boolean,
    @SerializedName("quantity") val quantity: Int?,
    @SerializedName("quantity_fact") val quantityFact: Int?
)