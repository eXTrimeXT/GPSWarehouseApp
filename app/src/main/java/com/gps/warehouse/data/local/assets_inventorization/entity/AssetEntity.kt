package com.gps.warehouse.data.local.assets_inventorization.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String,         // Уникальный ID (например, material_id или asset_id)
    val inventorizationId: Int? = null, // ID с сервера (для API)
    val sessionId: String,              // Привязка к сессии
    val materialId: String?,            // Номер материала из API
    val serialNumber: String?,          // Серийный номер / Штрихкод
    val name: String?,                  // Наименование
    val expectedQty: Int = 0,           // Ожидаемое количество (с сервера)
    var localScannedQty: Int = 0,       // Локально отсканированное (обновляется мгновенно)
    var serverScannedQty: Int = 0,      // Подтвержденное сервером (обновляется после синхронизации)

    val inventoryId: String? = null,                        // Инвентарный номер (для поиска)
    val assetId: Int? = null,                               // assetId (для поиска и API)
    val isChecked: Boolean = false,                         // Сверено ли (localScannedQty > 0)
    val hasPendingChanges: Boolean = false,                 // Есть ли pending-сканы
    val note: String? = null,                               // Примечание
    val localUpdatedAt: Long = System.currentTimeMillis(),  // Время локального обновления
    val hasPendingSync: Boolean = false,                    // Статус: ожидает синхронизации
    val checkedByFullName: String? = null                   // ФИО кто отсканировал
)