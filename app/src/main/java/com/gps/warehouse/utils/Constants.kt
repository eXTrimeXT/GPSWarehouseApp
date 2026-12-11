package com.gps.warehouse.utils

import androidx.compose.ui.platform.LocalContext

object Constants {
    // Текущая активная среда (по умолчанию TEST)
    var currentEnvironment: Environment = Environment.TEST

    // Изменяемые переменные (больше не const val)
    var TAB_VISIBLE: Boolean = true
    var BASE_URL_UPDATE: String = ""
    var BASE_URL_API: String = ""
    var ASSET_URL: String = ""

    enum class Environment {
        TEST, PROD
    }

    /**
     * Применяет настройки выбранной среды.
     * Вызывайте эту функцию при смене окружения.
     */
    fun setEnvironment(env: Environment) {
        currentEnvironment = env
        when (env) {
            Environment.TEST -> {
                TAB_VISIBLE = true
                BASE_URL_UPDATE = "http://10.168.143.7:8100/test"
                BASE_URL_API = "http://gps-test.hmmr.ru/api/"
//                BASE_URL_API = "http://10.168.143.7:8083/api/"
                ASSET_URL = "http://10.168.143.7:8800/api/"
            }
            Environment.PROD -> {
                TAB_VISIBLE = true // Или false, если на проде не нужно
                BASE_URL_UPDATE = "http://10.168.143.7:8100/test"
                BASE_URL_API = "https://gps-rs.hmmr.ru/api/"
                ASSET_URL = "http://10.168.130.86:8800/api/"
            }
        }
    }

    // Инициализируем значения при старте
    init {
        setEnvironment(currentEnvironment)
    }

    // Чисто для отображения на экране авторизации (/ui/login/LoginScreen.kt)
    const val BASE_URL_API_TEST = "http://gps-test.hmmr.ru/api/"
    const val BASE_URL_API_PROD = "https://gps-rs.hmmr.ru/api/"
}