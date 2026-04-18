package com.nimons360.app.data.remote.api

import com.nimons360.app.data.remote.dto.LivekitTokenRequest
import com.nimons360.app.data.remote.dto.LivekitTokenResponse
import retrofit2.http.Body
import retrofit2.http.POST

interface LivekitTokenApi {

    @POST("livekit/token")
    suspend fun fetchToken(@Body request: LivekitTokenRequest): LivekitTokenResponse
}
