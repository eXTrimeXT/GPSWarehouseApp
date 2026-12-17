package com.gps.warehouse.workers.assets_inventorization

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gps.warehouse.data.local.LocalStorage
import com.gps.warehouse.data.repository.InventoryRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class InventorySyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: InventoryRepository,
    private val localStorage: LocalStorage
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val token = localStorage.getToken()
            if (token.isNullOrEmpty()) {
                // Если токена нет, смысла синхронизировать нет, но и ошибкой это считать нельзя
                return Result.success()
            }

            repository.syncPendingActions(token)
            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            // Возвращаем Retry, чтобы WorkManager попробовал снова позже (экспоненциальная задержка)
            Result.retry()
        }
    }
}