package com.gps.warehouse

import android.app.Application
import com.gps.warehouse.utils.AppPreferences
import com.gps.warehouse.utils.Constants
import dagger.hilt.android.HiltAndroidApp


//@HiltAndroidApp
//class App : Application()

@HiltAndroidApp
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // ВАЖНО: применяем сохранённую среду ДО инициализации Hilt-модулей
        // (Retrofit/OkHttp/API создаются в NetworkModule через @Provides)
        val savedEnv = AppPreferences.getEnvironment(this)
        Constants.setEnvironment(savedEnv)
    }
}