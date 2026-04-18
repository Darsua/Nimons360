package com.nimons360.app.data.repository

import com.nimons360.app.data.remote.api.LivekitTokenApi
import com.nimons360.app.data.remote.dto.LivekitTokenRequest
import com.nimons360.app.data.remote.dto.LivekitTokenResponse
import com.nimons360.app.util.safeApiCall
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LivestreamRepositoryImpl @Inject constructor(
    private val livekitTokenApi: LivekitTokenApi,
) : LivestreamRepository {

    override suspend fun fetchToken(
        familyId: Int,
        role: LivestreamRole,
    ): Result<LivekitTokenResponse> {
        if (familyId <= 0) {
            return Result.failure(IllegalArgumentException("familyId must be a positive integer"))
        }

        return safeApiCall {
            livekitTokenApi.fetchToken(
                LivekitTokenRequest(
                    familyId = familyId,
                    role = role.wireValue,
                ),
            )
        }
    }
}
