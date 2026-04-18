package com.nimons360.app.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LivekitTokenRequest(
    @Json(name = "familyId") val familyId: Int,
    val role: String,
)

@JsonClass(generateAdapter = true)
data class LivekitTokenResponse(
    val url: String,
    val token: String,
    val room: String,
    val identity: String,
    @Json(name = "expiresAt") val expiresAt: String,
)
