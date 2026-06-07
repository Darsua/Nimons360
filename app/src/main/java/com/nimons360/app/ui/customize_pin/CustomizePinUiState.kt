package com.nimons360.app.ui.customize_pin

import com.nimons360.app.domain.model.User

data class CustomPinOptionUi(
    val id: String,
    val name: String,
    val filePath: String?,
    val isDefault: Boolean,
    val isDownloaded: Boolean,
    val isSelected: Boolean,
    val isDownloading: Boolean,
    val downloadProgress: Int?,
    val isEnabled: Boolean,
)

data class CustomizePinUiState(
    val user: User? = null,
    val selectedPinId: String = "avatar",
    val options: List<CustomPinOptionUi> = emptyList(),
)
