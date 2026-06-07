package com.nimons360.app.ui.map

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.max

object MapPinRenderer {

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val NEUTRAL_ARROW_COLOR = 0xFF4B5563.toInt()
    private const val SHADOW_COLOR = 0x33000000
    private const val BORDER_DP = 2
    private const val CIRCLE_RADIUS_DP = 18
    private const val ARROW_HEIGHT_DP = 16
    private const val ARROW_HALF_WIDTH_DP = 5
    private const val SHADOW_BLUR_DP = 3
    private const val SHADOW_OFFSET_Y_DP = 1

    fun createDefaultSelfPin(
        resources: Resources,
        color: Int,
        arrowRotationDeg: Float,
        photo: Bitmap?,
    ): Bitmap = createDirectionalPin(resources, color, arrowRotationDeg) { canvas, paint, cx, cy, cr ->
        if (photo != null) {
            drawPhoto(canvas, photo, cx, cy, cr)
        } else {
            drawPerson(canvas, paint, cx, cy, cr)
        }
    }

    private fun createDirectionalPin(
        resources: Resources,
        color: Int,
        arrowRotationDeg: Float,
        drawInner: (Canvas, Paint, Float, Float, Float) -> Unit,
    ): Bitmap {
        val border = resources.dpToPx(BORDER_DP).toFloat()
        val cr = resources.dpToPx(CIRCLE_RADIUS_DP).toFloat()
        val ah = resources.dpToPx(ARROW_HEIGHT_DP).toFloat()
        val aw = resources.dpToPx(ARROW_HALF_WIDTH_DP).toFloat()
        
        val half = cr + border + ah + border
        val bitmap = Bitmap.createBitmap((half * 2).toInt(), (half * 2).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = half
        val cy = half

        paint.color = WHITE
        canvas.drawCircle(cx, cy, cr + border, paint)

        canvas.save()
        canvas.rotate(arrowRotationDeg, cx, cy)
        paint.color = WHITE
        canvas.drawPath(Path().apply {
            moveTo(cx, cy - cr - ah - border)
            lineTo(cx - aw - border, cy - cr - border)
            lineTo(cx + aw + border, cy - cr - border)
            close()
        }, paint)
        canvas.restore()

        paint.color = color
        canvas.drawCircle(cx, cy, cr, paint)

        canvas.save()
        canvas.rotate(arrowRotationDeg, cx, cy)
        canvas.drawPath(Path().apply {
            moveTo(cx, cy - cr - ah)
            lineTo(cx - aw, cy - cr - border)
            lineTo(cx + aw, cy - cr - border)
            close()
        }, paint)
        canvas.restore()

        drawInner(canvas, paint, cx, cy, cr)
        return bitmap
    }

    fun createCustomSelfPin(
        resources: Resources,
        artwork: Bitmap,
        arrowRotationDeg: Float,
    ): Bitmap {
        val cr = resources.dpToPx(CIRCLE_RADIUS_DP).toFloat()
        val ah = resources.dpToPx(ARROW_HEIGHT_DP).toFloat()
        val aw = resources.dpToPx(ARROW_HALF_WIDTH_DP).toFloat()
        val shadowBlur = resources.dpToPx(SHADOW_BLUR_DP).toFloat()
        val shadowOffsetY = resources.dpToPx(SHADOW_OFFSET_Y_DP).toFloat()

        val half = cr + ah + shadowBlur
        val size = (half * 2).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val cx = half
        val cy = half

        canvas.save()
        canvas.rotate(arrowRotationDeg, cx, cy)
        paint.color = NEUTRAL_ARROW_COLOR
        canvas.drawPath(Path().apply {
            moveTo(cx, cy - cr - ah)
            lineTo(cx - aw, cy - cr)
            lineTo(cx + aw, cy - cr)
            close()
        }, paint)
        canvas.restore()

        paint.color = SHADOW_COLOR
        paint.maskFilter = android.graphics.BlurMaskFilter(shadowBlur, android.graphics.BlurMaskFilter.Blur.NORMAL)
        canvas.drawCircle(cx, cy + shadowOffsetY, cr * 0.94f, paint)
        paint.maskFilter = null

        drawPhoto(canvas, artwork, cx, cy, cr)

        return bitmap
    }

    private fun drawPhoto(canvas: Canvas, photo: Bitmap, cx: Float, cy: Float, cr: Float) {
        val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val targetDiameter = cr * 2f
        val scale = max(targetDiameter / photo.width, targetDiameter / photo.height)
        
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(cx - photo.width * scale / 2f, cy - photo.height * scale / 2f)
        })
        
        canvas.drawCircle(cx, cy, cr, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
    }

    private fun drawPerson(canvas: Canvas, paint: Paint, cx: Float, cy: Float, cr: Float) {
        paint.color = WHITE
        canvas.drawCircle(cx, cy - cr * 0.22f, cr * 0.24f, paint)
        canvas.drawOval(
            cx - cr * 0.34f, cy + cr * 0.06f,
            cx + cr * 0.34f, cy + cr * 0.58f,
            paint,
        )
    }

    private fun Resources.dpToPx(dp: Int): Int = (dp * displayMetrics.density).toInt()
}