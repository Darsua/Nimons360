package com.nimons360.app.data.repository

import com.nimons360.app.domain.model.User

interface UserRepository {
    suspend fun getMe(): Result<User>
    suspend fun updateName(fullName: String): Result<User>
}
