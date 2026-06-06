package com.nimons360.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import com.bumptech.glide.Glide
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

/** Deterministic avatar background colour derived from the string's hash. */
fun String.toAvatarColor(): Int = AVATAR_COLORS[abs(hashCode()) % AVATAR_COLORS.size]

/**
 * Creates a circular bitmap with the first initial of [name] centered on a color derived from the
 * name's hash. Used as a placeholder/fallback wherever profile photos are shown.
 */
fun Context.makeAvatarDrawable(name: String, sizePx: Int): BitmapDrawable {
    val safeSizePx = sizePx.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(safeSizePx, safeSizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val half = safeSizePx / 2f

    paint.color = name.toAvatarColor()
    canvas.drawCircle(half, half, half, paint)

    paint.color = Color.WHITE
    paint.textSize = safeSizePx * 0.42f
    paint.textAlign = Paint.Align.CENTER
    val initial = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val textY = half - (paint.descent() + paint.ascent()) / 2f
    canvas.drawText(initial, half, textY, paint)

    return BitmapDrawable(resources, bitmap)
}

/**
 * Loads [photoUrl] into this [ImageView] as a circular image. Falls back to an initials avatar
 * derived from [name] if the URL is null/blank or the load fails.
 */
fun ImageView.loadAvatar(name: String, photoUrl: String?) {
    val sizePx = layoutParams?.width?.takeIf { it > 0 }
        ?: (40 * resources.displayMetrics.density).toInt()
    val fallback = context.makeAvatarDrawable(name, sizePx)
    if (!photoUrl.isNullOrBlank()) {
        Glide.with(context)
            .load(photoUrl)
            .circleCrop()
            .placeholder(fallback)
            .error(fallback)
            .into(this)
    } else {
        Glide.with(context).clear(this)
        setImageDrawable(fallback)
    }
}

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
