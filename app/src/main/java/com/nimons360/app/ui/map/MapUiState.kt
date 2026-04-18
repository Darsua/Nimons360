package com.nimons360.app.ui.map

sealed class MapUiState {
    object Loading : MapUiState()
    object PermissionDenied : MapUiState()
    object Ready : MapUiState()
    data class Error(val message: String) : MapUiState()
}
