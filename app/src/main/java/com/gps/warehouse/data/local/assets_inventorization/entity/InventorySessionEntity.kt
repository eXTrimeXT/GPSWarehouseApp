package com.gps.warehouse.data.local.assets_inventorization.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "inventory_sessions")
data class InventorySessionEntity(
    @PrimaryKey val sessionId: String, // ID сессии с сервера
    val name: String,                  // Название сессии
    val status: String,                // DRAFT, IN_PROGRESS, COMPLETED
    val lastSyncedAt: Long? = null,    // Время последней успешной синхронизации
    val isOfflineMode: Boolean = false // Флаг для UI
)