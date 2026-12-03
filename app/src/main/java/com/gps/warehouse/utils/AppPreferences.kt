package com.gps.warehouse.utils

import android.content.Context
import androidx.core.content.edit

object AppPreferences {
    private const val PREFS_NAME = "app_ui_prefs"
    private const val KEY_DEFAULT_TAB = "default_tab_index"
    private const val KEY_ENVIRONMENT = "environment"
    private const val KEY_THEME_MODE = "theme_mode"

    /**
     * Получает индекс вкладки по умолчанию (3 = Настройки)
     */
    fun getDefaultTab(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_DEFAULT_TAB, 3)
    }

    /**
     * Сохраняет индекс выбранной вкладки
     */
    fun setDefaultTab(context: Context, index: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putInt(KEY_DEFAULT_TAB, index) }
    }

    /**
     * Сохраняет выбранную среду (TEST/PROD)
     */
    fun setEnvironment(context: Context, env: Constants.Environment) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putString(KEY_ENVIRONMENT, env.name) }
    }

    /**
     * Получает сохраненную среду (по умолчанию PROD)
     */
    fun getEnvironment(context: Context): Constants.Environment {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val envName = prefs.getString(KEY_ENVIRONMENT, Constants.Environment.PROD.name)
        return try {
            Constants.Environment.valueOf(envName ?: Constants.Environment.PROD.name)
        } catch (e: Exception) {
            Constants.Environment.PROD
        }
    }


    /**
     * Получает сохраненную тему (по умолчанию SYSTEM)
     */
    fun getThemeMode(context: Context): AppThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val modeName = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        return try {
            AppThemeMode.valueOf(modeName ?: AppThemeMode.SYSTEM.name)
        } catch (e: Exception) {
            AppThemeMode.SYSTEM
        }
    }

    /**
     * Сохраняет выбранную тему
     */
    fun setThemeMode(context: Context, mode: AppThemeMode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
    }
}

