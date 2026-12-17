package com.gps.warehouse.data.repository

import android.util.Log
import com.gps.warehouse.data.local.assets_inventorization.dao.AppDatabase
import com.gps.warehouse.data.local.assets_inventorization.entity.AssetEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.InventorySessionEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.ScanActionEntity
import com.gps.warehouse.data.remote.AssetApiService
import com.gps.warehouse.data.remote.assets_dto.CheckItemRequest
import com.gps.warehouse.utils.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InventoryRepository @Inject constructor(
    private val db: AppDatabase,
    private val api: AssetApiService,
    private val networkMonitor: NetworkMonitor
) {
    private val sessionDao = db.sessionDao()
    private val assetDao = db.assetDao()
    private val scanActionDao = db.scanActionDao()

    // --- Работа с Сессиями ---

    suspend fun saveSession(session: InventorySessionEntity) {
        withContext(Dispatchers.IO) {
            sessionDao.insertSession(session)
        }
    }

    fun getSessionsFlow(): Flow<List<InventorySessionEntity>> {
        return sessionDao.getAllSessionsFlow()
    }

    // --- Работа с Активами (Кэш) ---

    suspend fun cacheAssetsForSession(assets: List<AssetEntity>) {
        withContext(Dispatchers.IO) {
            if (assets.isNotEmpty()) {
                assetDao.insertAssets(assets)
            }
        }
    }

    fun getAssetsBySessionFlow(sessionId: String): Flow<List<AssetEntity>> {
        return assetDao.getAssetsBySessionFlow(sessionId)
    }

//    suspend fun findAssetInSession(sessionId: String, code: String): AssetEntity? {
//        return withContext(Dispatchers.IO) {
//            assetDao.findAssetInSession(sessionId, code)
//        }
//    }

    // --- Оффлайн Сканирование (Outbox Pattern) ---

    /**
     * Вызывается при каждом сканировании.
     * 1. Мгновенно обновляет UI через localScannedQty.
     * 2. Добавляет действие в очередь на отправку.
     */
    suspend fun processOfflineScan(
        sessionId: String,
        assetId: String,
        materialId: String?,
        quantity: Int = 1
    ) {
        withContext(Dispatchers.IO) {
            // 1. Обновляем локальное количество для мгновенного отклика UI
            assetDao.incrementLocalQty(assetId, sessionId, quantity)

            // 2. Создаем запись в очереди действий
            val action = ScanActionEntity(
                sessionId = sessionId,
                assetId = assetId,
                materialId = materialId,
                quantity = quantity
            )
            scanActionDao.addAction(action)

            Log.d("InventoryRepo", "Scan processed locally for asset $assetId. Pending actions: ${scanActionDao.getPendingCountFlow()}")
        }
    }

    fun getPendingActionsCountFlow(): Flow<Int> {
        return scanActionDao.getPendingCountFlow()
    }

    // --- Синхронизация с Сервером ---

    /**
     * Отправляет все pending действия на сервер.
     * В идеале здесь должен быть вызов нового эндпоинта /sync-batch,
     * но пока используем поштучную отправку через существующий API для совместимости.
     */
    suspend fun syncPendingActions(token: String) {
        if (!networkMonitor.isCurrentlyConnected()) return

        val pendingActions = withContext(Dispatchers.IO) {
            scanActionDao.getPendingActions()
        }

        if (pendingActions.isEmpty()) return

        Log.d("InventoryRepo", "Starting sync of ${pendingActions.size} actions...")

        for (action in pendingActions) {
            try {
                // Помечаем как SYNCING, чтобы не отправить дважды, если процесс прервется
                withContext(Dispatchers.IO) {
                    // В Room нет прямого update по ID без select, поэтому просто вызываем API
                }

                // Вызов существующего API (в будущем заменить на batch-эндпоинт)
                api.checkInventorizationItem(
                    token = "Bearer $token",
                    sessionId = action.sessionId.toInt(), // Внимание: преобразование типов
                    request = CheckItemRequest(
                        assetId = action.assetId.toIntOrNull(),
                        materialId = action.materialId,
                        quantityFact = action.quantity
                    )
                )

                // Если успех — помечаем как синхронизированное
                withContext(Dispatchers.IO) {
                    scanActionDao.markAsSynced(action.actionId)
                    // Также можно обновить serverScannedQty, если API возвращает актуальное состояние
                }

            } catch (e: Exception) {
                Log.e("InventoryRepo", "Sync failed for action ${action.actionId}", e)
                withContext(Dispatchers.IO) {
                    scanActionDao.markAsFailed(action.actionId, e.message ?: "Unknown error")
                }
            }
        }

        Log.d("InventoryRepo", "Sync finished.")
    }
}