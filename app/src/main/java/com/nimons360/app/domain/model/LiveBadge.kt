package com.nimons360.app.domain.model

data class LiveBadge(
    val familyId: Int,
    val broadcasterName: String? = null,
    val broadcasterIdentity: String? = null,
    val startedAtMs: Long? = null,
    val lastSeenAtMs: Long,
)
