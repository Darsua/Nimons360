package com.nimons360.app.data.remote.dto

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SubscribeDeviceTokenRequest(
    val fcmToken: String
)

@JsonClass(generateAdapter = true)
data class SubscribeDeviceTokenResponse(
    val subscribed: Boolean
)

@JsonClass(generateAdapter = true)
data class UnsubscribeDeviceTokenResponse(
    val unsubscribed: Boolean
)

@JsonClass(generateAdapter = true)
data class SendFamilyNotificationRequest(
    val familyId: Int,
    val message: String
)

@JsonClass(generateAdapter = true)
data class SendFamilyNotificationResponse(
    val sent: Boolean
)

@JsonClass(generateAdapter = true)
data class SendGreetingRequest(
    val familyId: Int,
    val targetUserId: Int,
    val message: String
)

@JsonClass(generateAdapter = true)
data class SendGreetingResponse(
    val delivered: Boolean
)

