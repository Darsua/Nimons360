package com.nimons360.app.data.repository

import com.nimons360.app.data.remote.dto.LivekitTokenResponse

enum class LivestreamRole(val wireValue: String) {
    Publisher("publisher"),
    Subscriber("subscriber"),
}

interface LivestreamRepository {
    suspend fun fetchToken(familyId: Int, role: LivestreamRole): Result<LivekitTokenResponse>
}
