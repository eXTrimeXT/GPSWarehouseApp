package com.gps.warehouse.data.repository

import android.util.Log
import com.gps.warehouse.data.local.assets_inventorization.database.AppDatabase
import com.gps.warehouse.data.local.assets_inventorization.dto.SyncActionItem
import com.gps.warehouse.data.local.assets_inventorization.dto.SyncBatchRequest
import com.gps.warehouse.data.local.assets_inventorization.entity.AssetEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.InventorySessionEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.ScanActionEntity
import com.gps.warehouse.data.remote.AssetApiService
import com.gps.warehouse.data.remote.assets_dto.InventorizationItemDto
import com.gps.warehouse.utils.NetworkMonitor
import com.gps.warehouse.utils.getCurrentEmployeeId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "InventoryRepository"


@Singleton
class InventoryRepository @Inject constructor(
    private val db: AppDatabase,
    private val api: AssetApiService,
    private val networkMonitor: NetworkMonitor
) {
    private val sessionDao = db.sessionDao()
    private val assetDao = db.assetDao()
    private val scanActionDao = db.scanActionDao()

    // Работа с Сессиями
    suspend fun saveSession(session: InventorySessionEntity) {
        withContext(Dispatchers.IO) {
            sessionDao.insertSession(session)
        }
    }

    fun getSessionsFlow(): Flow<List<InventorySessionEntity>> {
        return sessionDao.getAllSessionsFlow()
    }

    // --- Работа с Сессиями (Кэш) ---
    suspend fun cacheSessions(sessions: List<InventorySessionEntity>) {
        withContext(Dispatchers.IO) {
            if (sessions.isNotEmpty()) {
                sessionDao.insertSessions(sessions) // Нужно добавить insertSessions в DAO
            }
        }
    }

    fun getLocalSessionsFlow(): Flow<List<InventorySessionEntity>> {
        return sessionDao.getAllSessionsFlow()
    }

    suspend fun updateLocalSessionStatus(sessionId: String, status: String) {
        withContext(Dispatchers.IO) {
            sessionDao.updateSessionStatus(sessionId, status, System.currentTimeMillis())
        }
    }

    // Работа с Активами (Кэш)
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

    suspend fun findAssetInSession(sessionId: String, scannedValue: String): AssetEntity? {
        return withContext(Dispatchers.IO) {
            // 1. По assetId
            scannedValue.toIntOrNull()?.let { id ->
                assetDao.findByAssetId(sessionId, id)?.let { return@withContext it }
            }

            // 2. По materialId
            assetDao.findByMaterialId(sessionId, scannedValue)?.let { return@withContext it }
            assetDao.findByMaterialId(sessionId, "0${scannedValue}0000")?.let { return@withContext it }

            // 3. По serialNumber (полный и последние 18)
            assetDao.findBySerialNumber(sessionId, scannedValue)?.let { return@withContext it }
            if (scannedValue.length > 18) {
                assetDao.findBySerialNumber(sessionId, scannedValue.takeLast(18))?.let { return@withContext it }
            }

            // 4. По inventoryId (с вариантами)
            assetDao.findByInventoryId(sessionId, scannedValue)?.let { return@withContext it }
            assetDao.findByInventoryId(sessionId, "0$scannedValue")?.let { return@withContext it }
            assetDao.findByInventoryId(sessionId, "1$scannedValue")?.let { return@withContext it }

            null
        }
    }

    // Оффлайн Сканирование (Outbox Pattern)
    /**
     * Вызывается при каждом сканировании.
     * 1. Мгновенно обновляет UI через localScannedQty.
     * 2. Добавляет действие в очередь на отправку.
     */
    suspend fun processOfflineScan(
        sessionId: String,
        assetId: String,
        materialId: String?,
        quantityFact: Int,  // абсолютное значение
        employeeName: String? = null
    ) {
        withContext(Dispatchers.IO) {
            // Перезаписываем
            assetDao.updateLocalQtyAndSetPending(assetId, sessionId, quantityFact, employeeName)

            // Создаём запись в очереди
            val action = ScanActionEntity(
                sessionId = sessionId,
                assetId = assetId,
                materialId = materialId,
                quantity = quantityFact,
                timestamp = System.currentTimeMillis(),
                employeeFullName = employeeName
            )
            scanActionDao.addAction(action)
            Log.d(TAG, "processOfflineScan: Создаём запись в очереди: sessionId=$sessionId, assetId=$assetId materialId=$materialId, quantityFact=$quantityFact")
        }
    }

    // Синхронизация с Сервером
    /**
     * Отправляет все pending действия на сервер.
     * здесь вызов нового эндпоинта /sync-batch,
     */
    suspend fun syncPendingActions(token: String) {
        if (!networkMonitor.isCurrentlyConnected()) return

        val pendingActions = withContext(Dispatchers.IO) {
            scanActionDao.getPendingActions()
        }
        if (pendingActions.isEmpty()) return

        // Группируем по sessionId (batch-эндпоинт работает с одной сессией)
        val groupedBySession = pendingActions.groupBy { it.sessionId }

        for ((sessionId, actions) in groupedBySession) {
            try {
                // Формируем batch-запрос
                val batchActions = actions.map { action ->
                    // Преобразуем время без TimeZone
                    val datetimeWithoutTimeZone = Instant.ofEpochMilli(action.timestamp)
                        .atZone(ZoneOffset.UTC)
                        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME).toString()

                    SyncActionItem(
                        clientActionId = action.actionId,
                        materialId = action.materialId ?: "",
                        assetId = action.assetId.toIntOrNull(),
                        quantityFact = action.quantity,
                        timestamp = datetimeWithoutTimeZone.replace("Z", "")
                    )
                }

                // Отправляем на сервер
                val response = api.syncInventorySessionBatch(
                    token = "Bearer $token",
                    sessionId = sessionId.toInt(),
                    request = SyncBatchRequest(
                        employeeId = getCurrentEmployeeId(token),
                        actions = batchActions
                    )
                )

                // Обрабатываем ответ
                response.processed.forEach { clientActionId ->
                    scanActionDao.markAsSynced(clientActionId)
                }
                response.alreadySynced.forEach { clientActionId ->
                    scanActionDao.markAsSynced(clientActionId)
                    // Сбрасываем флаг отображения синхронизации актива
                    val syncedAssetIds = actions.map { it.assetId }.toSet()
                    if (syncedAssetIds.isNotEmpty()) {
                        assetDao.clearPendingSyncFlags(syncedAssetIds.toList(), sessionId)
                    }
                }
                response.failed.forEach { failed ->
                    scanActionDao.markAsFailed(failed.clientActionId, failed.reason)
                }

                // Обновляем hasPendingChanges у items (если все сканы для item — SYNCED)
                scanActionDao.resetPendingSyncFlagsForSynced(sessionId)
            } catch (e: IOException) {
                // Нет сети — оставляем PENDING, retry позже
                Log.w("InventoryRepo", "syncPendingActions: нет сети", e)
                throw e  // WorkManager сделает retry
            } catch (e: Exception) {
                Log.e("InventoryRepo", "syncPendingActions error", e)
                actions.forEach { scanActionDao.markAsFailed(it.actionId, e.message ?: "Unknown error") }
            }
        }
    }

    /**
     * Фильтрация всех активов в локальной БД (Room).
     */
    fun getAllAssetsForOfflineFiltering(sessionId: String): Flow<List<AssetEntity>> {
        return assetDao.getAllAssetsBySessionFlow(sessionId)
    }

    /**
     * Поиск сессии по коду актива в локальной БД (Room).
     * Возвращает Entity сессии, если найдена.
     */
    suspend fun findSessionByAssetCodeLocally(code: String): InventorySessionEntity? {
        return withContext(Dispatchers.IO) {
            val sessionId = sessionDao.findSessionIdByAssetCode(code)
            if (sessionId != null) {
                sessionDao.getSessionById(sessionId)
            } else {
                null
            }
        }
    }


    suspend fun clearAndCacheSessions(sessions: List<InventorySessionEntity>) {
        withContext(Dispatchers.IO) {
            sessionDao.clearAllSessions()
            if (sessions.isNotEmpty()) {
                sessionDao.insertSessions(sessions)
            }
        }
    }

    suspend fun clearAndCacheAssetsForSession(sessionId: String, items: List<InventorizationItemDto>) {
        withContext(Dispatchers.IO) {
            // Сначала удаляем все активы этой сессии
            assetDao.clearAssetsBySession(sessionId)

            // Маппим и вставляем новые
            val localAssets = items.map { item ->
                AssetEntity(
                    id = item.inventorizationId.toString(),
                    sessionId = sessionId,
                    inventorizationId = item.inventorizationId,
                    assetId = item.assetId,
                    materialId = item.materialId,
                    serialNumber = item.serialNumber,
                    inventoryId = item.inventoryId,
                    name = item.assetName,
                    expectedQty = item.quantity ?: 1,
                    isChecked = item.isChecked,
                    localScannedQty = item.quantityFact ?: 0,
                    note = item.note,
                    hasPendingSync = false, // При полной синхронизации сбрасываем флаг
                    checkedByFullName = item.checkedByFullName
                )
            }
            if (localAssets.isNotEmpty()) {
                assetDao.insertAssets(localAssets)
            }
        }
    }

    /**
     * Возвращает Flow карты: SessionId -> Количество pending действий
     */
    fun getPendingCountsBySessionFlow(): Flow<Map<String, Int>> {
        return scanActionDao.getPendingCountsBySessionFlow()
            .map { list ->
                // Преобразуем список объектов в удобную Map для UI
                list.associate { it.sessionId to it.count }
            }
    }

    /**
     * Общее количество pending действий по всем сессиям (для глобального индикатора)
     */
    fun getPendingActionsCountFlow(): Flow<Int> {
        return scanActionDao.getPendingCountFlow()
    }

    /**
     * Количество pending действий для конкретной сессии
     */
    fun getPendingActionsCountBySessionFlow(sessionId: String): Flow<Int> {
        return scanActionDao.getPendingCountBySessionFlow(sessionId)
    }

    fun getPendingAssetsForOfflineFiltering(sessionId: String): Flow<List<AssetEntity>> {
        return assetDao.getPendingAssetsBySessionFlow(sessionId)
    }
}