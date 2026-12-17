package com.gps.warehouse.data.repository

import android.util.Log
import com.gps.warehouse.data.local.assets_inventorization.database.AppDatabase
import com.gps.warehouse.data.local.assets_inventorization.dto.SyncActionItem
import com.gps.warehouse.data.local.assets_inventorization.dto.SyncBatchRequest
import com.gps.warehouse.data.local.assets_inventorization.entity.AssetEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.InventorySessionEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.ScanActionEntity
import com.gps.warehouse.data.remote.AssetApiService
import com.gps.warehouse.utils.NetworkMonitor
import com.gps.warehouse.utils.getCurrentEmployeeId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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
        quantityFact: Int  // ← абсолютное значение
    ) {
        withContext(Dispatchers.IO) {
            // Перезаписываем (а не инкрементируем)
            assetDao.updateLocalQty(assetId, sessionId, quantityFact)

            // Создаём запись в очереди
            val action = ScanActionEntity(
                sessionId = sessionId,
                assetId = assetId,
                materialId = materialId,
                quantity = quantityFact,
                timestamp = System.currentTimeMillis()
            )
            scanActionDao.addAction(action)
            Log.d(TAG, "processOfflineScan: Создаём запись в очереди: sessionId=$sessionId, assetId=$assetId materialId=$materialId, quantityFact=$quantityFact")
        }
    }

    fun getPendingActionsCountFlow(): Flow<Int> {
        return scanActionDao.getPendingCountFlow()
    }

    // Синхронизация с Сервером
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
                }
                response.failed.forEach { failed ->
                    scanActionDao.markAsFailed(failed.clientActionId, failed.reason)
                }

                // Обновляем hasPendingChanges у items (если все сканы для item — SYNCED)
                // TODO: реализовать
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
}