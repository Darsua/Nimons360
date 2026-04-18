package com.nimons360.app.ui.livestream.viewer

import com.nimons360.app.data.remote.dto.LivekitTokenResponse

data class ViewerUiState(
    val familyId: Int? = null,
    val isFetchingToken: Boolean = false,
    val isConnecting: Boolean = false,
    val isReconnecting: Boolean = false,
    val isSubscribed: Boolean = false,
    val isStreamEnded: Boolean = false,
    val tokenPayload: LivekitTokenResponse? = null,
    val infoMessage: String? = null,
    val errorMessage: String? = null,
)
