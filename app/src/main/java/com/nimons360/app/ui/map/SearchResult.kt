package com.nimons360.app.ui.map

import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.domain.model.MemberPresence

sealed class SearchResult {
    data class Header(val label: String) : SearchResult()
    data class Member(val presence: MemberPresence) : SearchResult()
    data class Location(val entity: FavoriteLocationEntity) : SearchResult()
}
