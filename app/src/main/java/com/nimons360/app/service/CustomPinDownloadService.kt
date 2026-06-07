package com.nimons360.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.nimons360.app.R
import com.nimons360.app.domain.model.CustomPin
import com.nimons360.app.domain.model.CustomPinCatalog
import com.nimons360.app.util.CustomPinManager
import dagger.hilt.android.AndroidEntryPoint
import java.io.BufferedOutputStream
import javax.inject.Inject
import javax.inject.Named
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

@AndroidEntryPoint
class CustomPinDownloadService : Service() {

    @Inject lateinit var customPinManager: CustomPinManager
    @Inject @Named("publicDownloadClient") lateinit var downloadClient: OkHttpClient

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    @Volatile private var activeCall: Call? = null
    @Volatile private var activePin: CustomPin? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val pin = intent
            ?.getStringExtra(EXTRA_PIN_ID)
            ?.let(CustomPinCatalog::find)
            ?: run {
                stopSelf(startId)
                return START_NOT_STICKY
            }

        if (customPinManager.isDownloaded(pin.id)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (downloadJob?.isActive == true) {
            return START_NOT_STICKY
        }
        if (!customPinManager.beginDownload(pin)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        activePin = pin

        try {
            ensureNotificationChannel()
            startAsForeground(pin)
        } catch (_: RuntimeException) {
            activePin = null
            customPinManager.failDownload(pin)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        downloadJob = serviceScope.launch {
            downloadPin(pin)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        activeCall?.cancel()
        activeCall = null
        activePin?.let { pin ->
            if (customPinManager.destinationFile(pin).isFile) {
                customPinManager.completeDownload(pin)
            } else {
                customPinManager.temporaryFile(pin).delete()
                customPinManager.failDownload(pin)
            }
        }
        activePin = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground(pin: CustomPin) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildProgressNotification(pin, progress = null),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private suspend fun downloadPin(pin: CustomPin) {
        val temporaryFile = customPinManager.temporaryFile(pin)
        val destinationFile = customPinManager.destinationFile(pin)

        try {
            temporaryFile.delete()
            val request = Request.Builder().url(pin.url).get().build()
            val call = downloadClient.newCall(request)
            activeCall = call
            currentCoroutineContext().ensureActive()
            call.execute().use { response ->
                check(response.isSuccessful) { "Download failed with HTTP ${response.code}" }
                check(response.request.url.isHttps) { "Download redirected to an insecure URL" }
                val body = checkNotNull(response.body) { "Empty download response" }
                val contentLength = body.contentLength()
                check(contentLength <= MAX_PIN_BYTES || contentLength < 0) {
                    "Pin file is too large"
                }

                body.byteStream().use { input ->
                    BufferedOutputStream(temporaryFile.outputStream()).use { output ->
                        val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                        var downloadedBytes = 0L
                        var lastProgress = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            downloadedBytes += read
                            check(downloadedBytes <= MAX_PIN_BYTES) { "Pin file is too large" }
                            output.write(buffer, 0, read)

                            val progress = if (contentLength > 0) {
                                ((downloadedBytes * 100L) / contentLength)
                                    .toInt()
                                    .coerceIn(0, 100)
                            } else {
                                null
                            }
                            if (progress != null && progress >= lastProgress + PROGRESS_STEP) {
                                lastProgress = progress
                                publishProgress(pin, progress)
                            }
                        }
                    }
                }
            }

            validateDownloadedImage(temporaryFile)
            if (destinationFile.exists()) destinationFile.delete()
            check(temporaryFile.renameTo(destinationFile)) { "Unable to store downloaded pin" }

            customPinManager.completeDownload(pin)
            publishFinishedNotification(
                title = getString(R.string.custom_pin_download_complete_title),
                text = getString(R.string.custom_pin_download_complete_text, pin.displayName),
            )
        } catch (_: Exception) {
            temporaryFile.delete()
            customPinManager.failDownload(pin)
            publishFinishedNotification(
                title = getString(R.string.custom_pin_download_failed_title),
                text = getString(R.string.custom_pin_download_failed_text, pin.displayName),
            )
        } finally {
            activeCall = null
            activePin = null
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    private fun validateDownloadedImage(file: java.io.File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        check(
            bounds.outWidth in 1..MAX_PIN_DIMENSION &&
                bounds.outHeight in 1..MAX_PIN_DIMENSION &&
                bounds.outMimeType == "image/png"
        ) {
            "Invalid pin image"
        }
    }

    private fun publishProgress(pin: CustomPin, progress: Int?) {
        customPinManager.updateProgress(pin.id, progress)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildProgressNotification(pin, progress))
    }

    private fun buildProgressNotification(
        pin: CustomPin,
        progress: Int?,
    ): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(getString(R.string.custom_pin_downloading_title, pin.displayName))
            .setContentText(
                progress?.let {
                    getString(R.string.custom_pin_downloading_progress, it)
                } ?: getString(R.string.custom_pin_downloading)
            )
            .setProgress(100, progress ?: 0, progress == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun publishFinishedNotification(title: String, text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher_round)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build(),
        )
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.custom_pin_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.custom_pin_notification_channel_description)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
    }

    companion object {
        private const val CHANNEL_ID = "nimons360.custom_pin_download"
        private const val NOTIFICATION_ID = 36043
        private const val EXTRA_PIN_ID = "pin_id"
        private const val DOWNLOAD_BUFFER_BYTES = 8 * 1024
        private const val MAX_PIN_BYTES = 5L * 1024L * 1024L
        private const val MAX_PIN_DIMENSION = 2048
        private const val PROGRESS_STEP = 2

        fun createDownloadIntent(context: Context, pinId: String): Intent =
            Intent(context, CustomPinDownloadService::class.java)
                .putExtra(EXTRA_PIN_ID, pinId)
    }
}
