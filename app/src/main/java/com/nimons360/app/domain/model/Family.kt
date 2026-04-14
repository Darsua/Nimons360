package com.nimons360.app.domain.model

data class MyFamily(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val familyCode: String,
    val memberCount: Int,
    val memberNames: List<String>
)

data class DiscoverFamily(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val memberCount: Int,
    val memberNames: List<String>
)
