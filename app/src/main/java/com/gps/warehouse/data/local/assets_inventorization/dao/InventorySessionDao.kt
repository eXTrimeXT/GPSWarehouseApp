package com.gps.warehouse.data.local.assets_inventorization.dao

import androidx.room.*
import com.gps.warehouse.data.local.assets_inventorization.entity.InventorySessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InventorySessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: InventorySessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<InventorySessionEntity>)

    @Query("SELECT * FROM inventory_sessions WHERE sessionId = :sessionId")
    suspend fun getSessionById(sessionId: String): InventorySessionEntity?

    @Query("UPDATE inventory_sessions SET status = :status, lastSyncedAt = :timestamp WHERE sessionId = :sessionId")
    suspend fun updateSessionStatus(sessionId: String, status: String, timestamp: Long?)

    @Query("SELECT * FROM inventory_sessions ORDER BY lastSyncedAt DESC")
    fun getAllSessionsFlow(): Flow<List<InventorySessionEntity>>

    /**
     * Ищет ID сессии, в которой содержится актив с указанным кодом.
     * Проверяет materialId, serialNumber и inventoryId во всех активах сессии.
     */
    @Query("""
        SELECT DISTINCT s.sessionId 
        FROM inventory_sessions s 
        JOIN assets a ON s.sessionId = a.sessionId 
        WHERE a.materialId = :code 
           OR a.serialNumber = :code 
           OR a.inventoryId = :code
           OR a.materialId = '0' || :code || '0000'
           OR a.inventoryId = '0' || :code
           OR a.inventoryId = '1' || :code
        LIMIT 1
    """)
    suspend fun findSessionIdByAssetCode(code: String): String?

    @Query("DELETE FROM inventory_sessions")
    suspend fun clearAllSessions()
}