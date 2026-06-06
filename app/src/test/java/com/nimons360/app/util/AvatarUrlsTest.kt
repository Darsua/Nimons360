package com.nimons360.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AvatarUrlsTest {

    @Test
    fun `relative avatar URL becomes absolute and versioned`() {
        assertEquals(
            "https://mad.labpro.hmif.dev/uploads/13522084.png?avatarVersion=42",
            "/uploads/13522084.png".toVersionedAvatarUrl(42),
        )
    }

    @Test
    fun `existing query parameters are preserved when version changes`() {
        assertEquals(
            "https://example.com/avatar.png?size=small&avatarVersion=new",
            "https://example.com/avatar.png?size=small&avatarVersion=old"
                .toVersionedAvatarUrl("new"),
        )
    }

    @Test
    fun `URL remains stable when no version is available`() {
        assertEquals(
            "https://example.com/avatar.png",
            "https://example.com/avatar.png".toVersionedAvatarUrl(),
        )
    }

    @Test
    fun `blank URL is treated as absent`() {
        assertNull("  ".toVersionedAvatarUrl(42))
    }

    @Test
    fun `avatar cache version stays stable within one minute`() {
        assertEquals(currentAvatarCacheVersion(60_000), currentAvatarCacheVersion(119_999))
    }

    @Test
    fun `avatar cache version changes at the next minute`() {
        assertEquals(
            currentAvatarCacheVersion(60_000) + 1,
            currentAvatarCacheVersion(120_000),
        )
    }
}
