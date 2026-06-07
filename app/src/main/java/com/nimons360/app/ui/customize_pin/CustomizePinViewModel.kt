package com.nimons360.app.ui.customize_pin

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.CustomPinCatalog
import com.nimons360.app.service.CustomPinDownloadService
import com.nimons360.app.util.CustomPinDownloadState
import com.nimons360.app.util.CustomPinManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class CustomizePinViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userRepository: UserRepository,
    private val customPinManager: CustomPinManager,
) : ViewModel() {

    val downloadEvents = customPinManager.events

    val uiState: StateFlow<CustomizePinUiState> = combine(
        userRepository.currentUser,
        customPinManager.selectedPinId,
        customPinManager.downloadedPinIds,
        customPinManager.downloadState,
    ) { user, selectedPinId, downloadedIds, downloadState ->
        val activeDownload = downloadState as? CustomPinDownloadState.Downloading
        val options = buildList {
            add(
                CustomPinOptionUi(
                    id = CustomPinCatalog.DEFAULT_PIN_ID,
                    name = "Avatar",
                    filePath = null,
                    isDefault = true,
                    isDownloaded = true,
                    isSelected = selectedPinId == CustomPinCatalog.DEFAULT_PIN_ID,
                    isDownloading = false,
                    downloadProgress = null,
                    isEnabled = true,
                ),
            )
            CustomPinCatalog.downloadablePins.forEach { pin ->
                val downloaded = pin.id in downloadedIds
                val isDownloading = activeDownload?.pinId == pin.id
                add(
                    CustomPinOptionUi(
                        id = pin.id,
                        name = pin.displayName,
                        filePath = customPinManager.downloadedFile(pin.id)?.absolutePath,
                        isDefault = false,
                        isDownloaded = downloaded,
                        isSelected = selectedPinId == pin.id,
                        isDownloading = isDownloading,
                        downloadProgress = activeDownload
                            ?.takeIf { it.pinId == pin.id }
                            ?.progress,
                        isEnabled = downloaded || activeDownload == null,
                    ),
                )
            }
        }
        CustomizePinUiState(
            user = user,
            selectedPinId = selectedPinId,
            options = options,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CustomizePinUiState(),
    )

    init {
        if (userRepository.currentUser.value == null) {
            viewModelScope.launch { userRepository.getMe() }
        }
    }

    fun onPinClicked(pinId: String) {
        if (
            pinId == CustomPinCatalog.DEFAULT_PIN_ID ||
            customPinManager.isDownloaded(pinId)
        ) {
            viewModelScope.launch { customPinManager.selectPin(pinId) }
            return
        }

        val activeDownload = customPinManager.downloadState.value
        if (activeDownload is CustomPinDownloadState.Downloading) return

        ContextCompat.startForegroundService(
            context,
            CustomPinDownloadService.createDownloadIntent(context, pinId),
        )
    }
}
