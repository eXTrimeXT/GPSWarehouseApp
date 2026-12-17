package com.gps.warehouse.data.local.assets_inventorization.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String,        // Уникальный ID (например, material_id или asset_id)
    val sessionId: String,             // Привязка к сессии
    val materialId: String?,           // Номер материала из API
    val serialNumber: String?,         // Серийный номер / Штрихкод
    val name: String?,                 // Наименование
    val expectedQty: Int = 0,          // Ожидаемое количество (с сервера)
    var localScannedQty: Int = 0,      // Локально отсканированное (обновляется мгновенно)
    var serverScannedQty: Int = 0      // Подтвержденное сервером (обновляется после синхронизации)
)