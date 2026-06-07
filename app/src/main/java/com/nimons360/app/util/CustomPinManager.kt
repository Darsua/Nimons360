package com.nimons360.app.util

import android.content.Context
import com.nimons360.app.domain.model.CustomPin
import com.nimons360.app.domain.model.CustomPinCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

sealed interface CustomPinDownloadState {
    data object Idle : CustomPinDownloadState

    data class Downloading(
        val pinId: String,
        val progress: Int?,
    ) : CustomPinDownloadState
}

sealed interface CustomPinDownloadEvent {
    data class Completed(val pinName: String) : CustomPinDownloadEvent
    data class Failed(val pinName: String) : CustomPinDownloadEvent
}

@Singleton
class CustomPinManager @Inject constructor(
    @ApplicationContext context: Context,
    private val preferencesManager: PreferencesManager,
) {
    private val pinsDirectory = File(context.filesDir, CUSTOM_PINS_DIRECTORY).also {
        it.mkdirs()
    }

    private val _downloadedPinIds = MutableStateFlow(scanDownloadedPinIds())
    val downloadedPinIds: StateFlow<Set<String>> = _downloadedPinIds.asStateFlow()

    private val _downloadState =
        MutableStateFlow<CustomPinDownloadState>(CustomPinDownloadState.Idle)
    val downloadState: StateFlow<CustomPinDownloadState> = _downloadState.asStateFlow()

    private val _events = MutableSharedFlow<CustomPinDownloadEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<CustomPinDownloadEvent> = _events.asSharedFlow()

    val selectedPinId: Flow<String> = combine(
        preferencesManager.selectedCustomPinId,
        downloadedPinIds,
    ) { selectedPinId, downloadedIds ->
        if (
            selectedPinId == CustomPinCatalog.DEFAULT_PIN_ID ||
            selectedPinId in downloadedIds
        ) {
            selectedPinId
        } else {
            CustomPinCatalog.DEFAULT_PIN_ID
        }
    }

    fun isDownloaded(pinId: String): Boolean = pinId in _downloadedPinIds.value

    fun downloadedFile(pinId: String): File? =
        CustomPinCatalog.find(pinId)
            ?.let(::destinationFile)
            ?.takeIf { it.isFile }

    fun destinationFile(pin: CustomPin): File =
        File(pinsDirectory, "${pin.id}.png")

    fun temporaryFile(pin: CustomPin): File =
        File(pinsDirectory, "${pin.id}.download")

    @Synchronized
    fun beginDownload(pin: CustomPin): Boolean {
        if (isDownloaded(pin.id) || _downloadState.value is CustomPinDownloadState.Downloading) {
            return false
        }
        _downloadState.value = CustomPinDownloadState.Downloading(pin.id, progress = null)
        return true
    }

    fun updateProgress(pinId: String, progress: Int?) {
        val active = _downloadState.value as? CustomPinDownloadState.Downloading ?: return
        if (active.pinId != pinId || active.progress == progress) return
        _downloadState.value = active.copy(progress = progress)
    }

    @Synchronized
    fun completeDownload(pin: CustomPin) {
        val active = _downloadState.value as? CustomPinDownloadState.Downloading
        if (active?.pinId != pin.id && pin.id in _downloadedPinIds.value) return

        _downloadedPinIds.value = _downloadedPinIds.value + pin.id
        if (active?.pinId != pin.id) return

        _downloadState.value = CustomPinDownloadState.Idle
        _events.tryEmit(CustomPinDownloadEvent.Completed(pin.displayName))
    }

    @Synchronized
    fun failDownload(pin: CustomPin) {
        val active = _downloadState.value as? CustomPinDownloadState.Downloading
        if (active?.pinId != pin.id) return

        _downloadState.value = CustomPinDownloadState.Idle
        _events.tryEmit(CustomPinDownloadEvent.Failed(pin.displayName))
    }

    suspend fun selectPin(pinId: String): Boolean {
        val canSelect =
            pinId == CustomPinCatalog.DEFAULT_PIN_ID || isDownloaded(pinId)
        if (!canSelect) return false

        preferencesManager.setSelectedCustomPinId(pinId)
        return true
    }

    private fun scanDownloadedPinIds(): Set<String> =
        CustomPinCatalog.downloadablePins
            .asSequence()
            .filter { destinationFile(it).isFile }
            .mapTo(mutableSetOf()) { it.id }

    private companion object {
        const val CUSTOM_PINS_DIRECTORY = "custom_pins"
    }
}
