package com.gps.warehouse.data.local.assets_inventorization.dao

import androidx.room.*
import com.gps.warehouse.data.local.assets_inventorization.entity.AssetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AssetDao {
    // Массовая вставка при инициализации сессии
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssets(assets: List<AssetEntity>)

    // Мгновенное обновление количества для UI (без ожидания сети)
    @Query("UPDATE assets SET localScannedQty = localScannedQty + :qty WHERE id = :assetId AND sessionId = :sessionId")
    suspend fun incrementLocalQty(assetId: String, sessionId: String, qty: Int)

    // Получение активов конкретной сессии с сортировкой
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId ORDER BY name ASC")
    fun getAssetsBySessionFlow(sessionId: String): Flow<List<AssetEntity>>

    // Поиск актива по штрихкоду/ID внутри сессии (для оффлайн-поиска)
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId AND (materialId = :code OR serialNumber = :code)")
    suspend fun findAssetInSession(sessionId: String, code: String): AssetEntity?

    // Обновление данных с сервера после успешной синхронизации
    @Query("UPDATE assets SET serverScannedQty = :serverQty WHERE id = :assetId")
    suspend fun updateServerQty(assetId: String, serverQty: Int)
}