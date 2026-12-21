package com.gps.warehouse.data.local.assets_inventorization.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "scan_actions")
data class ScanActionEntity(
    @PrimaryKey val actionId: String = UUID.randomUUID().toString(), // Для идемпотентности
    val sessionId: String,
    val assetId: String,             // Ссылка на актив
    val materialId: String?,
    val quantity: Int = 1,           // Количество за одно сканирование
    val timestamp: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING", // PENDING, SYNCING, SYNCED, FAILED
    val errorMessage: String? = null,

    val inventorizationId: Int? = null,     // ID элемента инвентаризации (для sync-batch)
    val retryCount: Int = 0,                // Количество попыток (для exponential backoff)
    val employeeFullName: String? = null,
)