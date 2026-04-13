package com.nimons360.app.data.repository

import com.nimons360.app.data.local.TokenManager
import com.nimons360.app.data.remote.api.Nimons360Api
import com.nimons360.app.data.remote.dto.LoginRequest
import com.nimons360.app.util.safeApiCall
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: Nimons360Api,
    private val tokenManager: TokenManager
) : AuthRepository {

    override suspend fun login(email: String, password: String): Result<Unit> =
        safeApiCall {
            val response = api.login(LoginRequest(email, password))
            tokenManager.saveToken(response.data.token)
        }
}
