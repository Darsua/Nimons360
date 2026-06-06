package com.nimons360.app.data.repository

import android.net.Uri
import com.nimons360.app.domain.model.User
import kotlinx.coroutines.flow.StateFlow

interface UserRepository {
    val currentUser: StateFlow<User?>

    suspend fun getMe(): Result<User>
    suspend fun updateName(fullName: String): Result<User>
    suspend fun uploadPhoto(uri: Uri): Result<User>
    fun clearCurrentUser()
}
