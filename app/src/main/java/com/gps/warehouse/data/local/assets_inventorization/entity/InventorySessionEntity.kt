package com.gps.warehouse.data.local.assets_inventorization.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "inventory_sessions")
data class InventorySessionEntity(
    @PrimaryKey val sessionId: String,
    val name: String,                  // assetTypeDisplayName
    val status: String,
    val lastSyncedAt: Long? = null,
    val isOfflineMode: Boolean = false,

    // JSON списки
    val departmentsJson: String = "[]",
    val materialClassesJson: String = "[]",
    val assetTypesJson: String = "[]",

    // Дополнительные поля для полного отображения
    val assetTypeId: Int? = null,
    val createdAt: String = "",
    val startDate: String? = null,
    val endDate: String? = null,
    val createdBy: String? = null,
    val createdByFullName: String? = null,
    val closedBy: String? = null,
    val closedByFullName: String? = null,
    val subjectToInventory: Boolean? = null,
)