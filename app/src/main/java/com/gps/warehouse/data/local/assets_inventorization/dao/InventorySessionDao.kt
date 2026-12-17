package com.gps.warehouse.data.local.assets_inventorization.dao

import androidx.room.*
import com.gps.warehouse.data.local.assets_inventorization.entity.InventorySessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InventorySessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: InventorySessionEntity)

    @Query("SELECT * FROM inventory_sessions WHERE sessionId = :sessionId")
    suspend fun getSessionById(sessionId: String): InventorySessionEntity?

    @Query("UPDATE inventory_sessions SET status = :status, lastSyncedAt = :timestamp WHERE sessionId = :sessionId")
    suspend fun updateSessionStatus(sessionId: String, status: String, timestamp: Long?)

    @Query("SELECT * FROM inventory_sessions ORDER BY lastSyncedAt DESC")
    fun getAllSessionsFlow(): Flow<List<InventorySessionEntity>>
}