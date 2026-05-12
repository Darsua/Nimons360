package com.nimons360.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.nimons360.app.R
import java.io.File
import kotlin.math.min

object QrShareHelper {

    // QR module color matches app primary (#003670)
    private val QR_DARK_COLOR = Color.rgb(0x00, 0x36, 0x70)
    private val ACCENT_COLOR = Color.rgb(0xFC, 0xE0, 0x29)  // secondary_container yellow
    private val PRIMARY_COLOR = Color.rgb(0x00, 0x36, 0x70) // primary navy

    fun loadAppLogoBitmap(context: Context): Bitmap? {
        val drawable = AppCompatResources.getDrawable(context, R.mipmap.ic_launcher_round)
            ?: return null
        val width = drawable.intrinsicWidth
        val height = drawable.intrinsicHeight
        val size = if (width > 0 && height > 0) min(width, height) else 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    /**
     * Encodes [content] as a QR bitmap (512×512) with H-level error correction.
     * If [overlayBitmap] is provided it is drawn as a circular logo at the center
     * (covers ≤24 % of the QR area, within H-level's 30 % recovery budget).
     */
    fun generateQrBitmap(content: String, overlayBitmap: Bitmap? = null): Bitmap {
        val size = 512
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H,
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)

        val qrBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                qrBitmap.setPixel(x, y, if (bitMatrix[x, y]) QR_DARK_COLOR else Color.WHITE)
            }
        }

        if (overlayBitmap == null) return qrBitmap

        val canvas = Canvas(qrBitmap)
        val center = size / 2f
        val iconRadius = size * 0.12f      // 24 % diameter
        val ringRadius = iconRadius + 10f

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(center, center, ringRadius, ringPaint)

        val iconDiameter = (iconRadius * 2).toInt()
        val scaled = Bitmap.createScaledBitmap(overlayBitmap, iconDiameter, iconDiameter, true)
        val clipPath = Path().apply {
            addCircle(center, center, iconRadius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(scaled, center - iconRadius, center - iconRadius, null)
        canvas.restore()
        scaled.recycle()

        return qrBitmap
    }

    /**
     * Composes a shareable invite card bitmap (800 x 960 px).
     *
     * Layout:
     *   0-400 px gradient header (yellow -> navy): family icon + name
     *   400-960 px white section: QR code + app footer
     */
    fun buildShareCard(
        familyName: String,
        iconBitmap: Bitmap?,
        qrBitmap: Bitmap,
    ): Bitmap {
        val w = 800
        val h = 960
        val headerH = 400f

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        // Gradient header
        val gradientPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, headerH,
                intArrayOf(ACCENT_COLOR, PRIMARY_COLOR),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), headerH, gradientPaint)

        // Family icon
        val iconSize = 140
        val iconCx = w / 2f
        val iconCy = 130f

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 220
        }
        canvas.drawCircle(iconCx, iconCy, iconSize / 2f + 10, ringPaint)

        if (iconBitmap != null) {
            val scaledIcon = Bitmap.createScaledBitmap(iconBitmap, iconSize, iconSize, true)
            val clipPath = Path().apply {
                addCircle(iconCx, iconCy, iconSize / 2f, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(scaledIcon, iconCx - iconSize / 2f, iconCy - iconSize / 2f, null)
            canvas.restore()
            scaledIcon.recycle()
        }

        // Family name
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(familyName, iconCx, iconCy + iconSize / 2f + 58f, namePaint)

        // "Scan to join" label
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 255, 255)
            textSize = 30f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Scan to join", iconCx, iconCy + iconSize / 2f + 102f, subtitlePaint)

        // White section
        canvas.drawRect(0f, headerH, w.toFloat(), h.toFloat(), Paint().apply { color = Color.WHITE })

        // QR code centered in white section
        val qrDisplaySize = 480
        val qrTop = headerH + ((h - headerH - qrDisplaySize) / 2f) - 20f
        val scaledQr = Bitmap.createScaledBitmap(qrBitmap, qrDisplaySize, qrDisplaySize, false)
        canvas.drawBitmap(scaledQr, (w - qrDisplaySize) / 2f, qrTop, null)
        scaledQr.recycle()

        // App footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0x5E, 0x62, 0x70)
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Nimons360 • Family Invite", iconCx, h - 24f, footerPaint)

        return result
    }

    /**
     * Saves [bitmap] to `cache/qr_shares/family_{familyId}_invite.png`
     * and returns a FileProvider URI safe to share via Intent.
     */
    fun saveToCacheAndGetUri(context: Context, bitmap: Bitmap, familyId: Int): Uri {
        val dir = File(context.cacheDir, "qr_shares").also { it.mkdirs() }
        val file = File(dir, "family_${familyId}_invite.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    }
}
