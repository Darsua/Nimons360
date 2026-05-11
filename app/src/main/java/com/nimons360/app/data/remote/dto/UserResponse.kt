package com.nimons360.app.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class UserResponse(
    val id: Int,
    val nim: String,
    val email: String,
    @Json(name = "fullName") val fullName: String,
    val createdAt: String,
    val updatedAt: String,
    @Json(name = "profileImageUrl") val profileImageUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class UpdateNameRequest(
    @Json(name = "fullName") val fullName: String
)
