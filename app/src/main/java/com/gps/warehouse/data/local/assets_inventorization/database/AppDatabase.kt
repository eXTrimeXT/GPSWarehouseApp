package com.gps.warehouse.data.local.assets_inventorization.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.gps.warehouse.data.local.assets_inventorization.dao.AssetDao
import com.gps.warehouse.data.local.assets_inventorization.dao.InventorySessionDao
import com.gps.warehouse.data.local.assets_inventorization.dao.ScanActionDao
import com.gps.warehouse.data.local.assets_inventorization.entity.AssetEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.InventorySessionEntity
import com.gps.warehouse.data.local.assets_inventorization.entity.ScanActionEntity

@Database(
    entities = [
        InventorySessionEntity::class,
        AssetEntity::class,
        ScanActionEntity::class
    ],
    version = 10,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): InventorySessionDao
    abstract fun assetDao(): AssetDao
    abstract fun scanActionDao(): ScanActionDao
}