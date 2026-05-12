package com.nimons360.app.ui.profile

import com.nimons360.app.domain.model.User

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    data class Success(val user: User) : ProfileUiState
    data class Error(val message: String) : ProfileUiState
}

sealed interface UpdateNameState {
    data object Idle : UpdateNameState
    data object Loading : UpdateNameState
    data object Success : UpdateNameState
    data class Error(val message: String) : UpdateNameState
}

sealed interface PhotoUploadState {
    data object Idle : PhotoUploadState
    data object Loading : PhotoUploadState
    data class Error(val message: String) : PhotoUploadState
}
