package com.nimons360.app.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LoginResponse(
    val token: String,
    val expiresAt: String,
    val user: UserDto
)

@JsonClass(generateAdapter = true)
data class UserDto(
    val id: Int,
    val nim: String,
    val email: String,
    @Json(name = "fullName") val fullName: String,
    @Json(name = "profileImageUrl") val profileImageUrl: String? = null,
)
