package com.nimons360.app.domain.model

data class User(
    val id: Int,
    val nim: String,
    val email: String,
    val fullName: String,
    val profileImageUrl: String? = null,
    val updatedAt: String? = null,
)
