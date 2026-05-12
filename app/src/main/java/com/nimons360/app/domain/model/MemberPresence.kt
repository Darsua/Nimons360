package com.nimons360.app.domain.model

data class MemberPresence(
    val userId: Int,
    val email: String,
    val fullName: String,
    val latitude: Double,
    val longitude: Double,
    val rotation: Float,
    val batteryLevel: Int,
    val isCharging: Boolean,
    val internetStatus: String,
    val lastSeenAtMs: Long,
    val isSelf: Boolean = false,
    val profileImageUrl: String? = null,
)
