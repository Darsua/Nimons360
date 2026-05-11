package com.nimons360.app.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class FamilyDto(
    val id: Int,
    val name: String,
    @Json(name = "iconUrl") val iconUrl: String
)

@JsonClass(generateAdapter = true)
data class FamilyDetailDto(
    val id: Int,
    val name: String,
    @Json(name = "iconUrl") val iconUrl: String,
    @Json(name = "isMember") val isMember: Boolean,
    @Json(name = "familyCode") val familyCode: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val members: List<MemberDto>
)

@JsonClass(generateAdapter = true)
data class MemberDto(
    @Json(name = "fullName") val fullName: String,
    val email: String,
    val id: Int? = null,
    val joinedAt: String? = null,
    @Json(name = "profileImageUrl") val profileImageUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class MyFamilyDto(
    val id: Int,
    val name: String,
    @Json(name = "iconUrl") val iconUrl: String,
    @Json(name = "familyCode") val familyCode: String,
    val createdAt: String,
    val updatedAt: String,
    val members: List<MemberDto>
)

@JsonClass(generateAdapter = true)
data class DiscoverFamilyDto(
    val id: Int,
    val name: String,
    @Json(name = "iconUrl") val iconUrl: String,
    val createdAt: String,
    val members: List<MemberDto>
)

@JsonClass(generateAdapter = true)
data class CreateFamilyRequest(
    val name: String,
    @Json(name = "iconUrl") val iconUrl: String
)

@JsonClass(generateAdapter = true)
data class JoinFamilyRequest(
    @Json(name = "familyId") val familyId: Int,
    @Json(name = "familyCode") val familyCode: String
)

@JsonClass(generateAdapter = true)
data class LeaveFamilyRequest(
    @Json(name = "familyId") val familyId: Int
)

@JsonClass(generateAdapter = true)
data class JoinFamilyResponse(
    val joined: Boolean
)

@JsonClass(generateAdapter = true)
data class LeaveFamilyResponse(
    val left: Boolean
)
