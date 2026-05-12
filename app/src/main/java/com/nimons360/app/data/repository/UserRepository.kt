package com.nimons360.app.data.repository

import android.net.Uri
import com.nimons360.app.domain.model.User

interface UserRepository {
    suspend fun getMe(): Result<User>
    suspend fun updateName(fullName: String): Result<User>
    suspend fun uploadPhoto(uri: Uri): Result<User>
}
