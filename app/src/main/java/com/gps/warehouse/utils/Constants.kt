//package com.gps.warehouse.utils
//
//object Constants {
//    /**
//     * Обязательно отредактировать файл build.gradle.kts
//     */
//    // TEST
//    const val TAB_VISIBLE = true
//    const val BASE_URL_UPDATE = "http://10.168.143.7:8100/test"
//    const val BASE_URL_API = "http://gps-test.hmmr.ru/api/"
////    const val BASE_URL_API = "http://10.168.143.7:8083/api/"
//    const val ASSET_URL = "http://10.168.143.7:8800/api/"
//
//    // PROD
////    const val TAB_VISIBLE = true
////    const val BASE_URL_UPDATE = "http://10.168.143.7:8100/prod"
////    const val BASE_URL_API = "https://gps-rs.hmmr.ru/api/"
////    const val ASSET_URL = "http://10.168.130.86:8800/api/"
//
//
//    // https://git-new.hmmr.ru/timurmalyshev/android-gps-warehouse-app/-/jobs/1077/artifacts/download?file_type=archive
//}


package com.gps.warehouse.utils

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
                ASSET_URL = "http://10.168.143.7:8800/api/"
            }
            Environment.PROD -> {
                TAB_VISIBLE = true // Или false, если на проде не нужно
                BASE_URL_UPDATE = "http://10.168.143.7:8100/prod"
                BASE_URL_API = "https://gps-rs.hmmr.ru/api/"
                ASSET_URL = "http://10.168.130.86:8800/api/"
            }
        }
    }

    // Инициализируем значения при старте
    init {
        setEnvironment(currentEnvironment)
    }
}