package com.nimons360.app.data.remote.api

import com.nimons360.app.data.remote.dto.ApiWrapper
import com.nimons360.app.data.remote.dto.CreateFamilyRequest
import com.nimons360.app.data.remote.dto.DiscoverFamilyDto
import com.nimons360.app.data.remote.dto.FamilyDetailDto
import com.nimons360.app.data.remote.dto.FamilyDto
import com.nimons360.app.data.remote.dto.JoinFamilyRequest
import com.nimons360.app.data.remote.dto.JoinFamilyResponse
import com.nimons360.app.data.remote.dto.LeaveFamilyRequest
import com.nimons360.app.data.remote.dto.LeaveFamilyResponse
import com.nimons360.app.data.remote.dto.LoginRequest
import com.nimons360.app.data.remote.dto.LoginResponse
import com.nimons360.app.data.remote.dto.MyFamilyDto
import com.nimons360.app.data.remote.dto.SendFamilyNotificationRequest
import com.nimons360.app.data.remote.dto.SendFamilyNotificationResponse
import com.nimons360.app.data.remote.dto.SendGreetingRequest
import com.nimons360.app.data.remote.dto.SendGreetingResponse
import com.nimons360.app.data.remote.dto.SubscribeDeviceTokenRequest
import com.nimons360.app.data.remote.dto.SubscribeDeviceTokenResponse
import com.nimons360.app.data.remote.dto.UnsubscribeDeviceTokenResponse
import com.nimons360.app.data.remote.dto.UpdateNameRequest
import com.nimons360.app.data.remote.dto.UserResponse
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

interface Nimons360Api {

    @POST("api/login")
    suspend fun login(@Body request: LoginRequest): ApiWrapper<LoginResponse>

    @GET("api/me")
    suspend fun getMe(): ApiWrapper<UserResponse>

    @PATCH("api/me")
    suspend fun updateMe(@Body request: UpdateNameRequest): ApiWrapper<UserResponse>

    @Multipart
    @POST("api/me/photo")
    suspend fun uploadPhoto(@Part photo: MultipartBody.Part): ApiWrapper<UserResponse>

    @GET("api/families")
    suspend fun getAllFamilies(): ApiWrapper<List<FamilyDto>>

    @GET("api/me/families")
    suspend fun getMyFamilies(): ApiWrapper<List<MyFamilyDto>>

    @GET("api/families/discover")
    suspend fun discoverFamilies(): ApiWrapper<List<DiscoverFamilyDto>>

    @GET("api/families/{familyId}")
    suspend fun getFamilyDetail(@Path("familyId") familyId: Int): ApiWrapper<FamilyDetailDto>

    @POST("api/families")
    suspend fun createFamily(@Body request: CreateFamilyRequest): ApiWrapper<FamilyDetailDto>

    @POST("api/families/join")
    suspend fun joinFamily(@Body request: JoinFamilyRequest): ApiWrapper<JoinFamilyResponse>

    @POST("api/families/leave")
    suspend fun leaveFamily(@Body request: LeaveFamilyRequest): ApiWrapper<LeaveFamilyResponse>

    @POST("api/notifications/subscribe")
    suspend fun subscribeDeviceToken(@Body request: SubscribeDeviceTokenRequest): ApiWrapper<SubscribeDeviceTokenResponse>

    @POST("api/notifications/unsubscribe")
    suspend fun unsubscribeDeviceToken(): ApiWrapper<UnsubscribeDeviceTokenResponse>

    @POST("api/notifications/send")
    suspend fun sendFamilyNotification(@Body request: SendFamilyNotificationRequest): ApiWrapper<SendFamilyNotificationResponse>

    @POST("api/notifications/greeting")
    suspend fun sendGreetingToFamilyMember(@Body request: SendGreetingRequest): ApiWrapper<SendGreetingResponse>
}
