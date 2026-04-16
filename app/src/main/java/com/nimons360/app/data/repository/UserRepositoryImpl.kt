package com.nimons360.app.data.repository

import com.nimons360.app.data.remote.api.Nimons360Api
import com.nimons360.app.data.remote.dto.UpdateNameRequest
import com.nimons360.app.data.remote.dto.UserResponse
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.safeApiCall
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepositoryImpl @Inject constructor(
    private val api: Nimons360Api
) : UserRepository {

    override suspend fun getMe(): Result<User> = safeApiCall {
        api.getMe().data.toDomain()
    }

    override suspend fun updateName(fullName: String): Result<User> = safeApiCall {
        api.updateMe(UpdateNameRequest(fullName)).data.toDomain()
    }
}

private fun UserResponse.toDomain() = User(
    id = id,
    nim = nim,
    email = email,
    fullName = fullName
)
