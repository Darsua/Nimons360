package com.nimons360.app.util

import retrofit2.HttpException
import java.io.IOException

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
