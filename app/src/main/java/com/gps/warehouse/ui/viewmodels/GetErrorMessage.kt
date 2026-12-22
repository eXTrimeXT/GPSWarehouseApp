package com.gps.warehouse.ui.viewmodels

import com.google.gson.Gson
import com.gps.warehouse.data.remote.assets_dto.ApiErrorResponseDto
import org.json.JSONException
import retrofit2.HttpException
import java.net.ConnectException
import java.net.UnknownHostException

// Вспомогательная функция парсинга ошибок
fun getErrorMessage(e: Exception): String? {
    if (e is HttpException) {
        val errorBody = e.response()?.errorBody()?.string()
        if (!errorBody.isNullOrEmpty()) {
            try {
                // Пытаемся распарсить JSON вида {"detail": "Текст ошибки"}
                val gson = Gson()
                val errorResponse = gson.fromJson(errorBody, ApiErrorResponseDto::class.java)
                return errorResponse.detail
            } catch (jsonEx: JSONException) {
                // Если структура JSON другая, возвращаем стандартное сообщение
            }
        }
        return e.message() // Например, "HTTP 403 Forbidden", если body пустой
    }
    if (e is ConnectException || e is UnknownHostException) {
        return "Нет подключения к сети!"
    }
    return e.message
}