package com.nimons360.app.util

import com.nimons360.app.data.local.TokenManager
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

class TokenExpiredInterceptor @Inject constructor(
    private val tokenManager: TokenManager,
    private val sessionManager: SessionManager
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        // Spec says server returns 401 for expired/unauthorized token :p
        if (response.code == 401) {
            tokenManager.clearToken()
            sessionManager.onTokenExpired()
        }
        return response
    }
}
