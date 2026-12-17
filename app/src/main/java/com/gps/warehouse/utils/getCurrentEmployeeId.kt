package com.gps.warehouse.utils

import android.util.Base64
import android.util.Log
import org.json.JSONObject

fun getCurrentEmployeeId(token: String): String {
    return try {
        val parts = token.removePrefix("Bearer ").split(".")
        val payload = String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP))
        val json = JSONObject(payload)
        // из токена берем AD_Login: gw070***** и преобразуем в формат 1С
        json.optString("login").replace("gw07", "0000")
    } catch (e: Exception) {
        Log.e("InventoryRepo", "getCurrentEmployeeId error", e)
        ""
    }
}