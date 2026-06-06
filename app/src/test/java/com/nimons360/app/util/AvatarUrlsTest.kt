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
}
