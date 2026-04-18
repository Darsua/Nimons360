package com.nimons360.app.data.repository

import com.nimons360.app.data.remote.api.LivekitTokenApi
import com.nimons360.app.data.remote.dto.LivekitTokenRequest
import com.nimons360.app.data.remote.dto.LivekitTokenResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivestreamRepositoryImplTest {

    @Test
    fun fetchToken_returnsSuccessWhenApiSucceeds() = runBlocking {
        val fakeApi = object : LivekitTokenApi {
            override suspend fun fetchToken(request: LivekitTokenRequest): LivekitTokenResponse {
                return LivekitTokenResponse(
                    url = "wss://livekit.test",
                    token = "jwt-token",
                    room = "family-${request.familyId}",
                    identity = "user-10",
                    expiresAt = "2026-04-18T10:00:00Z",
                )
            }
        }

        val repository = LivestreamRepositoryImpl(fakeApi)
        val result = repository.fetchToken(42, LivestreamRole.Subscriber)

        assertTrue(result.isSuccess)
        assertEquals("family-42", result.getOrThrow().room)
        assertEquals("jwt-token", result.getOrThrow().token)
    }

    @Test
    fun fetchToken_returnsFailureForInvalidFamilyId() = runBlocking {
        var apiCalled = false
        val fakeApi = object : LivekitTokenApi {
            override suspend fun fetchToken(request: LivekitTokenRequest): LivekitTokenResponse {
                apiCalled = true
                return LivekitTokenResponse(
                    url = "wss://livekit.test",
                    token = "jwt-token",
                    room = "family-${request.familyId}",
                    identity = "user-10",
                    expiresAt = "2026-04-18T10:00:00Z",
                )
            }
        }

        val repository = LivestreamRepositoryImpl(fakeApi)
        val result = repository.fetchToken(0, LivestreamRole.Publisher)

        assertFalse(result.isSuccess)
        assertFalse(apiCalled)
    }
}
