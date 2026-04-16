package com.nimons360.app.util

import retrofit2.HttpException
import java.io.IOException
import kotlin.math.abs

private val AVATAR_COLORS = intArrayOf(
    0xFF003670.toInt(), // Primary Navy
    0xFF004D99.toInt(), // Electric Blue
    0xFF2F5D96.toInt(), // Muted Denim
    0xFF315A3D.toInt(), // Evergreen
    0xFF7A531A.toInt(), // Warm Amber
    0xFF6A3D34.toInt(), // Clay
    0xFF5A4968.toInt(), // Dusty Plum
    0xFF3F6470.toInt(), // Slate Teal
)

/** deterministic avatar background colour derived from the string's hash. */
fun String.toAvatarColor(): Int = AVATAR_COLORS[abs(hashCode()) % AVATAR_COLORS.size]

/**
 * Wraps a suspend API call in a Result, translating HTTP and network errors into
 * human-readable messages parsed from the server's error body where possible.
 */
suspend fun <T> safeApiCall(call: suspend () -> T): Result<T> = try {
    Result.success(call())
} catch (e: HttpException) {
    val message = e.parseErrorMessage()
    Result.failure(Exception(message))
} catch (e: IOException) {
    Result.failure(Exception("No internet connection. Please check your network."))
} catch (e: Exception) {
    Result.failure(Exception("An unexpected error occurred. Please try again."))
}

private fun HttpException.parseErrorMessage(): String {
    return try {
        val body = response()?.errorBody()?.string()
        if (!body.isNullOrBlank()) {
            // Extract "message" field from JSON without pulling in Moshi here
            Regex(""""message"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1)
                ?: "Error ${code()}"
        } else {
            "Error ${code()}"
        }
    } catch (_: Exception) {
        "Error ${code()}"
    }
}
