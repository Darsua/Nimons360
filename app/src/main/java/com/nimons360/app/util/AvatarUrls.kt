package com.nimons360.app.util

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val AVATAR_VERSION_QUERY = "avatarVersion"
private const val AVATAR_REFRESH_WINDOW_MS = 60_000L

fun currentAvatarCacheVersion(nowMs: Long = System.currentTimeMillis()): Long =
    nowMs / AVATAR_REFRESH_WINDOW_MS

/**
 * Profile photos are overwritten at a stable server path. Adding a content revision prevents
 * Glide and Coil from continuing to serve the previous bitmap for that path.
 */
fun String?.toVersionedAvatarUrl(version: Any? = null): String? {
    val rawUrl = this?.takeIf { it.isNotBlank() } ?: return null
    val absoluteUrl = if (rawUrl.startsWith("/")) {
        "${Constants.BASE_URL.trimEnd('/')}$rawUrl"
    } else {
        rawUrl
    }
    val cacheVersion = version?.toString()?.takeIf { it.isNotBlank() } ?: return absoluteUrl

    return absoluteUrl.toHttpUrlOrNull()
        ?.newBuilder()
        ?.setQueryParameter(AVATAR_VERSION_QUERY, cacheVersion)
        ?.build()
        ?.toString()
        ?: absoluteUrl
}
