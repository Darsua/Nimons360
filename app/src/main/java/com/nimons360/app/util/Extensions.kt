package com.nimons360.app.util

import retrofit2.HttpException
import java.io.IOException
import kotlin.math.abs

private val AVATAR_COLORS = intArrayOf(
    0xFF1565C0.toInt(), // Blue 800
    0xFF2E7D32.toInt(), // Green 800
    0xFFC62828.toInt(), // Red 800
    0xFF6A1B9A.toInt(), // Purple 800
    0xFF00838F.toInt(), // Cyan 800
    0xFFE65100.toInt(), // Deep Orange 800
    0xFF283593.toInt(), // Indigo 800
    0xFF4527A0.toInt(), // Deep Purple 800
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
