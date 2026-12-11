package com.gps.warehouse.data.remote.gps_dto

import com.google.gson.annotations.SerializedName

// Ответ сервера (универсальный)
data class ApiSuccessResponse(
    @SerializedName("status") val status: String,
    @SerializedName("message") val message: String
)

// Запрос на авторизацию
data class LoginRequest(
    val login: String,
    val password: String
)

// Ответ авторизации
data class LoginResponse(
    val status: String,
    val msg: String,
    @SerializedName("data") val data: TokenData?
)

// Класс для хранения токена
data class TokenData(
    val token: String
)

// Запрос информации о пользователе
data class GetUserProfileRequest(
    val token: String
)

// Ответ с информацией о пользователе
data class UserProfileResponse(
    val id: String,
    val login: String,
    val section: String?,
    val department: String?,
    @SerializedName("last_time") val lastTime: String?,
    @SerializedName("last_ip") val lastIp: String?,
    @SerializedName("warehouse_permissions") val warehousePermissions: List<WarehousePermissionDto>?,
    @SerializedName("permission") val permissions: List<PermissionDto>?,
    @SerializedName("permission_departments") val permissionDepartments: List<PermissionDepartmentDto>?,
    @SerializedName("gps_permission") val gpsPermission: List<GpsPermissionDto>?, // <-- НОВОЕ
    @SerializedName("assets_is_admin") val assetsIsAdmin: Boolean? = false,
    @SerializedName("bm_list") val bmList: List<BmListDto>?,
    @SerializedName("assets") val assets: AssetsInfoDto? // <-- НОВОЕ
)

// Класс для элемента списка прав на склады
data class WarehousePermissionDto(
    @SerializedName("idwares") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("is_leader") val isLeader: String,
    @SerializedName("virtual") val isVirtual: String
)

data class PermissionDto(
    @SerializedName("name_group") val nameGroup: String,
    val read: Boolean,
    val write: Boolean
)

// НОВЫЙ КЛАСС: Информация о правах в модуле активов
data class AssetsInfoDto(
    val role: String?,
    val permissions: List<String>?,
    val types: List<PermissionDto>?,
    @SerializedName("assets_is_admin") val assetsIsAdmin: Boolean?
)

// НОВЫЙ КЛАСС: GPS права доступа (множество флагов)
data class GpsPermissionDto(
    val assets: String?,
    val calc: String?,
    val consumption: String?,
    val cost_add: String?,
    val cost_check: String?,
    val cost_head_cost_manager: String?,
    val cost_history: String?,
    val cost_leader: String?,
    val cost_main_leader: String?,
    val cost_senior_economist: String?,
    val cost_shop_supervisor: String?,
    val dmr_rules: String?,
    val email: String?,
    val get_models: String?,
    val get_mvz: String?,
    val groups: String?,
    val materials: String?,
    val nominate: String?,
    val pf_editbatch: String?,
    val pf_edityearplan: String?,
    val pf_full_rules: String?,
    val pf_readgraph: String?,
    val plan: String?,
    val qrcode_msk: String?,
    val qrcode_pda: String?,
    val qrcode_ps: String?,
    val stock: String?,
    val supply: String?,
    val users: String?,
    val warehouse: String?,
    val wh_accept_store: String?,
    val wh_edit_remains: String?,
    val wh_inv_change: String?,
    val wh_inv_read: String?,
    val wh_read_remains: String?,
    val wh_topology: String?,
    val uid: String?,
    @SerializedName("name_group") val nameGroup: String?
)

// ОБНОВЛЕННЫЙ КЛАСС: Меню (добавлены id_menu и hide_menu, убран id_menu2)
data class BmListDto(
    @SerializedName("id_menu") val idMenu: String?, // <-- НОВОЕ
    @SerializedName("id_menu1") val idMenu1: String,
    @SerializedName("main_level") val mainLevel: String,
    @SerializedName("name") val name: String,
    @SerializedName("icon") val icon: String,
    @SerializedName("name1") val name1: String,
    @SerializedName("icon1") val icon1: String,
    @SerializedName("name_rule") val nameRule: String,
    @SerializedName("link") val link: String,
    @SerializedName("hide_menu") val hideMenu: String? // <-- НОВОЕ
)

data class PermissionDepartmentDto(
    @SerializedName("department") val department: String?,
    @SerializedName("department_code") val departmentCode: String?,
    @SerializedName("name_group") val nameGroup: String?,
    val read: Boolean = false,
    val write: Boolean = false,
)