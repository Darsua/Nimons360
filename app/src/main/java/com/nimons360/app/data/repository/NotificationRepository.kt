package com.nimons360.app.data.repository

import com.nimons360.app.data.remote.api.Nimons360Api
import com.nimons360.app.data.remote.dto.SendFamilyNotificationRequest
import com.nimons360.app.data.remote.dto.SendGreetingRequest
import com.nimons360.app.data.remote.dto.SubscribeDeviceTokenRequest
import javax.inject.Inject
import javax.inject.Singleton

interface NotificationRepository {
    suspend fun subscribeDeviceToken(fcmToken: String): Result<Boolean>
    suspend fun unsubscribeDeviceToken(): Result<Boolean>
    suspend fun sendFamilyNotification(familyId: Int, message: String): Result<Boolean>
    suspend fun sendGreetingToFamilyMember(familyId: Int, targetUserId: Int, message: String): Result<Boolean>
}

@Singleton
class NotificationRepositoryImpl @Inject constructor(
    private val api: Nimons360Api
) : NotificationRepository {

    override suspend fun subscribeDeviceToken(fcmToken: String): Result<Boolean> = runCatching {
        val response = api.subscribeDeviceToken(SubscribeDeviceTokenRequest(fcmToken))
        response.data.subscribed
    }

    override suspend fun unsubscribeDeviceToken(): Result<Boolean> = runCatching {
        val response = api.unsubscribeDeviceToken()
        response.data.unsubscribed
    }

    override suspend fun sendFamilyNotification(familyId: Int, message: String): Result<Boolean> = runCatching {
        val response = api.sendFamilyNotification(SendFamilyNotificationRequest(familyId, message))
        response.data.sent
    }

    override suspend fun sendGreetingToFamilyMember(familyId: Int, targetUserId: Int, message: String): Result<Boolean> = runCatching {
        val response = api.sendGreetingToFamilyMember(SendGreetingRequest(familyId, targetUserId, message))
        response.data.delivered
    }
}

