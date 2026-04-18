package com.nimons360.app.ui.livestream.broadcast

import com.nimons360.app.data.remote.dto.LivekitTokenResponse

data class BroadcastUiState(
    val familyId: Int? = null,
    val isFetchingToken: Boolean = false,
    val isConnecting: Boolean = false,
    val isBroadcasting: Boolean = false,
    val isConnectionPoor: Boolean = false,
    val isMicEnabled: Boolean = true,
    val isCameraEnabled: Boolean = true,
    val viewerCount: Int = 0,
    val tokenPayload: LivekitTokenResponse? = null,
    val infoMessage: String? = null,
    val errorMessage: String? = null,
)
