package com.nimons360.app.util

import com.nimons360.app.data.local.TokenManager
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

class TokenExpiredInterceptor @Inject constructor(
    private val tokenManager: TokenManager,
    private val sessionManager: SessionManager
) : Interceptor {

    private companion object {
        const val EXPIRED_TOKEN_STATUS_CODE = 409 // dari spek
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        // Treat 409 as token-expired only when user is currently authenticated.
        if (response.code == EXPIRED_TOKEN_STATUS_CODE && tokenManager.hasToken()) {
            tokenManager.clearToken()
            sessionManager.onTokenExpired()
        }
        return response
    }
}
