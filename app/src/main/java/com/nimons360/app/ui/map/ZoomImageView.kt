package com.nimons360.app.ui.map

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.Matrix
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.abs

class ZoomImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private val displayMatrix = Matrix()
    private var currentScale = MIN_SCALE
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val targetScale = (currentScale * detector.scaleFactor)
                    .coerceIn(MIN_SCALE, MAX_SCALE)
                val scaleFactor = targetScale / currentScale
                displayMatrix.postScale(
                    scaleFactor,
                    scaleFactor,
                    detector.focusX,
                    detector.focusY,
                )
                currentScale = targetScale
                constrainTranslation()
                imageMatrix = displayMatrix
                return true
            }
        },
    )

    init {
        scaleType = ScaleType.MATRIX
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        resetZoom()
    }

    fun resetZoom() {
        post {
            val image = drawable ?: return@post
            if (width == 0 || height == 0 || image.intrinsicWidth <= 0 || image.intrinsicHeight <= 0) {
                return@post
            }

            val drawableBounds = RectF(
                0f,
                0f,
                image.intrinsicWidth.toFloat(),
                image.intrinsicHeight.toFloat(),
            )
            val viewBounds = RectF(
                paddingLeft.toFloat(),
                paddingTop.toFloat(),
                (width - paddingRight).toFloat(),
                (height - paddingBottom).toFloat(),
            )
            displayMatrix.reset()
            displayMatrix.setRectToRect(drawableBounds, viewBounds, Matrix.ScaleToFit.CENTER)
            currentScale = MIN_SCALE
            imageMatrix = displayMatrix
        }
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        resetZoom()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                parent?.requestDisallowInterceptTouchEvent(isZoomed())
            }

            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress && isZoomed()) {
                    val deltaX = event.x - lastTouchX
                    val deltaY = event.y - lastTouchY
                    displayMatrix.postTranslate(deltaX, deltaY)
                    constrainTranslation()
                    imageMatrix = displayMatrix
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                lastTouchX = event.x
                lastTouchY = event.y
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }

        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun constrainTranslation() {
        val image = drawable ?: return
        val imageBounds = RectF(
            0f,
            0f,
            image.intrinsicWidth.toFloat(),
            image.intrinsicHeight.toFloat(),
        )
        displayMatrix.mapRect(imageBounds)

        val viewportLeft = paddingLeft.toFloat()
        val viewportTop = paddingTop.toFloat()
        val viewportRight = (width - paddingRight).toFloat()
        val viewportBottom = (height - paddingBottom).toFloat()
        val viewportWidth = viewportRight - viewportLeft
        val viewportHeight = viewportBottom - viewportTop

        val correctionX = when {
            imageBounds.width() <= viewportWidth ->
                viewportLeft + viewportWidth / 2f - imageBounds.centerX()
            imageBounds.left > viewportLeft -> viewportLeft - imageBounds.left
            imageBounds.right < viewportRight -> viewportRight - imageBounds.right
            else -> 0f
        }
        val correctionY = when {
            imageBounds.height() <= viewportHeight ->
                viewportTop + viewportHeight / 2f - imageBounds.centerY()
            imageBounds.top > viewportTop -> viewportTop - imageBounds.top
            imageBounds.bottom < viewportBottom -> viewportBottom - imageBounds.bottom
            else -> 0f
        }

        if (abs(correctionX) > 0f || abs(correctionY) > 0f) {
            displayMatrix.postTranslate(correctionX, correctionY)
        }
    }

    private fun isZoomed(): Boolean = currentScale > MIN_SCALE + SCALE_EPSILON

    private companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 5f
        const val SCALE_EPSILON = 0.01f
    }
}
