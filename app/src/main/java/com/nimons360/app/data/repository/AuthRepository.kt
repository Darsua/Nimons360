package com.nimons360.app.data.repository

interface AuthRepository {
    suspend fun login(email: String, password: String): Result<Unit>
}
