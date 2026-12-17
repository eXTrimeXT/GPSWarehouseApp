package com.gps.warehouse.data.local.assets_inventorization.dto

import com.google.gson.annotations.SerializedName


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