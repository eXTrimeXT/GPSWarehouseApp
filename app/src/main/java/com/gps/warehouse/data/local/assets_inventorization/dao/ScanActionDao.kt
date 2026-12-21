package com.gps.warehouse.data.local.assets_inventorization.dao

import androidx.room.*
import com.gps.warehouse.data.local.assets_inventorization.entity.ScanActionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanActionDao {
    @Insert
    suspend fun addAction(action: ScanActionEntity)

    // Получаем все действия, ожидающие отправки
    @Query("SELECT * FROM scan_actions WHERE syncStatus = 'PENDING' ORDER BY timestamp ASC")
    suspend fun getPendingActions(): List<ScanActionEntity>

    // Помечаем действие как успешно отправленное
    @Query("UPDATE scan_actions SET syncStatus = 'SYNCED' WHERE actionId = :actionId")
    suspend fun markAsSynced(actionId: String)

    // Помечаем действие как ошибочное (если сессия закрыта или актив не найден)
    @Query("UPDATE scan_actions SET syncStatus = 'FAILED', errorMessage = :error WHERE actionId = :actionId")
    suspend fun markAsFailed(actionId: String, error: String)

    // Получаем статистику для UI (сколько действий в очереди)
    @Query("SELECT COUNT(*) FROM scan_actions WHERE syncStatus = 'PENDING'")
    fun getPendingCountFlow(): Flow<Int>

    // Очистка старых синхронизированных действий (опционально, для экономии места)
    @Query("DELETE FROM scan_actions WHERE syncStatus = 'SYNCED'")
    suspend fun clearSyncedActions()

    // Пометить как SYNCING (чтобы не отправить дважды)
    @Query("UPDATE scan_actions SET syncStatus = 'SYNCING' WHERE actionId = :actionId")
    suspend fun markAsSyncing(actionId: String)

    // Увеличить счётчик retry
    @Query("UPDATE scan_actions SET retryCount = retryCount + 1 WHERE actionId = :actionId")
    suspend fun incrementRetry(actionId: String)

    // Получить все действия для сессии (для отладки / UI)
    @Query("SELECT * FROM scan_actions WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getActionsBySession(sessionId: String): List<ScanActionEntity>

    // Получить количество pending для сессии
    @Query("SELECT COUNT(*) FROM scan_actions WHERE sessionId = :sessionId AND syncStatus = 'PENDING'")
    fun getPendingCountBySessionFlow(sessionId: String): Flow<Int>

    // Сбрасываем hasPendingSync только у тех активов, у которых НЕТ PENDING сканов:
    @Query("""
    UPDATE assets 
    SET hasPendingSync = 0 
    WHERE id IN (
        SELECT assetId FROM scan_actions 
        WHERE sessionId = :sessionId AND syncStatus = 'SYNCED'
    )
    AND id NOT IN (
        SELECT assetId FROM scan_actions 
        WHERE sessionId = :sessionId AND syncStatus = 'PENDING'
    )
""")
    suspend fun resetPendingSyncFlagsForSynced(sessionId: String)

    @Query("SELECT COUNT(*) FROM scan_actions WHERE sessionId = :sessionId AND syncStatus = 'PENDING'")
    suspend fun getPendingCountBySession(sessionId: String): Int

    @Query("SELECT sessionId, COUNT(*) as count FROM scan_actions WHERE syncStatus = 'PENDING' GROUP BY sessionId")
    fun getPendingCountsBySessionFlow(): Flow<List<SessionPendingCount>>

    data class SessionPendingCount(val sessionId: String, val count: Int)
}