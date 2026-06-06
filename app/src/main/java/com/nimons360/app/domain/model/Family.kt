package com.nimons360.app.domain.model

data class MemberAvatar(
    val id: Int?,
    val email: String?,
    val name: String,
    val photoUrl: String?,
)

data class MyFamily(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val familyCode: String,
    val memberCount: Int,
    val memberAvatars: List<MemberAvatar>,
    val isLive: Boolean = false,
    val liveHostName: String? = null,
)

data class DiscoverFamily(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val memberCount: Int,
    val memberAvatars: List<MemberAvatar>,
)

data class FamilyDetail(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val isMember: Boolean,
    val familyCode: String?,
    val createdAt: String,
    val members: List<FamilyMember>,
    val isLive: Boolean = false,
    val liveHostName: String? = null,
)

data class FamilyMember(
    val id: Int?,
    val fullName: String,
    val email: String,
    val joinedAt: String?,
    val profileImageUrl: String? = null,
)

data class Family(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val isPinned: Boolean = false
)
