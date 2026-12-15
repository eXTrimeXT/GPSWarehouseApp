package com.gps.warehouse.data.remote.assets_dto

import com.google.gson.annotations.SerializedName

data class Departments(
    @SerializedName("department") val department: String?,
    @SerializedName("department_code") val departmentCode: String?,
    @SerializedName("name_group") val nameGroup: String?,
    @SerializedName("department_name") val departmentName: String?,
    @SerializedName("parent_department") val parentDepartment: String?,
)