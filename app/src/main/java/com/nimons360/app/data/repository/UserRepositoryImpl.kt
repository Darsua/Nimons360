package com.nimons360.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.nimons360.app.data.remote.api.Nimons360Api
import com.nimons360.app.data.remote.dto.UpdateNameRequest
import com.nimons360.app.data.remote.dto.UserResponse
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.safeApiCall
import com.nimons360.app.util.toVersionedAvatarUrl
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_PHOTO_BYTES = 500 * 1024

@Singleton
class UserRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: Nimons360Api,
) : UserRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    override suspend fun getMe(): Result<User> = safeApiCall {
        api.getMe().data.toDomain()
    }.alsoCurrentUser()

    override suspend fun updateName(fullName: String): Result<User> = safeApiCall {
        api.updateMe(UpdateNameRequest(fullName)).data.toDomain()
    }.alsoCurrentUser()

    override suspend fun uploadPhoto(uri: Uri): Result<User> = safeApiCall {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Cannot read image")
        val bytes = if (rawBytes.size <= MAX_PHOTO_BYTES) {
            rawBytes
        } else {
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                ?: error("Cannot decode image")
            val out = ByteArrayOutputStream()
            var quality = 85
            do {
                out.reset()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                quality -= 10
            } while (out.size() > MAX_PHOTO_BYTES && quality > 10)
            bitmap.recycle()
            out.toByteArray()
        }
        val requestBody = bytes.toRequestBody("image/jpeg".toMediaType())
        val part = MultipartBody.Part.createFormData("photo", "photo.jpg", requestBody)
        api.uploadPhoto(part).data.toDomain(cacheVersion = System.currentTimeMillis())
    }.alsoCurrentUser()

    override fun clearCurrentUser() {
        _currentUser.value = null
    }

    private fun Result<User>.alsoCurrentUser(): Result<User> = onSuccess {
        _currentUser.value = it
    }
}

private fun UserResponse.toDomain(cacheVersion: Any? = updatedAt) = User(
    id = id,
    nim = nim,
    email = email,
    fullName = fullName,
    profileImageUrl = profileImageUrl.toVersionedAvatarUrl(cacheVersion),
    updatedAt = updatedAt,
)
