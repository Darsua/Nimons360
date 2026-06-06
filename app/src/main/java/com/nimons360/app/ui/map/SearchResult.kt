package com.nimons360.app.ui.map

import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity

data class SearchMember(
    val userId: Int,
    val fullName: String,
    val email: String,
    val profileImageUrl: String?,
)

sealed class SearchResult {
    data class Header(val label: String) : SearchResult()
    data class Member(val member: SearchMember) : SearchResult()
    data class Location(val entity: FavoriteLocationEntity) : SearchResult()
}
