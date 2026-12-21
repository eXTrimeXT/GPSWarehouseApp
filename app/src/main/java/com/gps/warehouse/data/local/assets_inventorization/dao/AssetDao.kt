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

    // Новый метод DAO для атомарного обновления
    @Query("UPDATE assets SET localScannedQty = :qty, hasPendingSync = 1, checkedByFullName = :employeeName WHERE id = :assetId AND sessionId = :sessionId")
    suspend fun updateLocalQtyAndSetPending(assetId: String, sessionId: String, qty: Int, employeeName: String?)

    // Получение активов конкретной сессии с сортировкой
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId ORDER BY name ASC")
    fun getAssetsBySessionFlow(sessionId: String): Flow<List<AssetEntity>>

    // Поиск актива по штрихкоду/ID внутри сессии (для оффлайн-поиска)
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId AND (materialId = :code OR serialNumber = :code)")
    suspend fun findAssetInSession(sessionId: String, code: String): AssetEntity?

    // Обновление данных с сервера после успешной синхронизации
    @Query("UPDATE assets SET serverScannedQty = :serverQty WHERE id = :assetId")
    suspend fun updateServerQty(assetId: String, serverQty: Int)

    // Поиск по assetId (Int)
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId AND assetId = :assetId LIMIT 1")
    suspend fun findByAssetId(sessionId: String, assetId: Int?): AssetEntity?

    // Поиск по materialId
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId AND materialId = :materialId LIMIT 1")
    suspend fun findByMaterialId(sessionId: String, materialId: String): AssetEntity?

    // Поиск по serialNumber
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId AND serialNumber = :serialNumber LIMIT 1")
    suspend fun findBySerialNumber(sessionId: String, serialNumber: String): AssetEntity?

    // Поиск по inventoryId
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId AND inventoryId = :inventoryId LIMIT 1")
    suspend fun findByInventoryId(sessionId: String, inventoryId: String): AssetEntity?

    // Обновление hasPendingChanges (после синхронизации)
    @Query("UPDATE assets SET hasPendingChanges = :hasPending WHERE id = :assetId AND sessionId = :sessionId")
    suspend fun updatePendingFlag(assetId: String, sessionId: String, hasPending: Boolean)

    // Обновление isChecked
    @Query("UPDATE assets SET isChecked = :isChecked, localScannedQty = :qty WHERE id = :assetId AND sessionId = :sessionId")
    suspend fun updateChecked(assetId: String, sessionId: String, isChecked: Boolean, qty: Int)

    // Обновление примечания
    @Query("UPDATE assets SET note = :note WHERE id = :assetId AND sessionId = :sessionId")
    suspend fun updateNote(assetId: String, sessionId: String, note: String?)

    // Все активы конкретной сессии одним списком.
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId ORDER BY inventorizationId ASC")
    fun getAllAssetsBySessionFlow(sessionId: String): Flow<List<AssetEntity>>

    @Query("UPDATE assets SET hasPendingSync = 1 WHERE id = :assetId AND sessionId = :sessionId")
    suspend fun setPendingSyncFlag(assetId: String, sessionId: String)

    @Query("UPDATE assets SET hasPendingSync = 0 WHERE id IN (:assetIds) AND sessionId = :sessionId")
    suspend fun clearPendingSyncFlags(assetIds: List<String>, sessionId: String)

    @Query("DELETE FROM assets WHERE sessionId = :sessionId")
    suspend fun clearAssetsBySession(sessionId: String)

    /**
     * Возвращает поток активов сессии, у которых есть локальные несохраненные изменения.
     */
    @Query("SELECT * FROM assets WHERE sessionId = :sessionId AND hasPendingSync = 1 ORDER BY inventorizationId ASC")
    fun getPendingAssetsBySessionFlow(sessionId: String): Flow<List<AssetEntity>>
}