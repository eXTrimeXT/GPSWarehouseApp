package com.gps.warehouse

import android.app.Application
import com.gps.warehouse.utils.AppPreferences
import com.gps.warehouse.utils.Constants
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

//@HiltAndroidApp
//class App : Application()

@HiltAndroidApp
class App : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // ВАЖНО: применяем сохранённую среду ДО инициализации Hilt-модулей
        // (Retrofit/OkHttp/API создаются в NetworkModule через @Provides)
        val savedEnv = AppPreferences.getEnvironment(this)
        Constants.setEnvironment(savedEnv)
    }
}