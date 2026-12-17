package com.gps.warehouse.di

import android.content.Context
import androidx.room.Room
import com.gps.warehouse.data.local.assets_inventorization.database.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "inventory_database"
        )
            .fallbackToDestructiveMigration() // ← для разработки; в продакшене — миграции
            .build()
    }

//    @Provides
//    @Singleton
//    fun provideInventoryDao(db: AppDatabase): InventoryDao {
//        return db.inventoryDao()
//    }
}