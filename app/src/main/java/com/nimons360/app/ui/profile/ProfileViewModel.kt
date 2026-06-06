package com.nimons360.app.ui.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.local.TokenManager
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val tokenManager: TokenManager,
    private val preferencesManager: PreferencesManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _updateNameState = MutableStateFlow<UpdateNameState>(UpdateNameState.Idle)
    val updateNameState: StateFlow<UpdateNameState> = _updateNameState.asStateFlow()

    private val _photoUploadState = MutableStateFlow<PhotoUploadState>(PhotoUploadState.Idle)
    val photoUploadState: StateFlow<PhotoUploadState> = _photoUploadState.asStateFlow()

    val isLocationSharingEnabled: StateFlow<Boolean> = preferencesManager.isLocationSharingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _signedOut = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val signedOut: SharedFlow<Unit> = _signedOut.asSharedFlow()

    init {
        loadProfile()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.value = ProfileUiState.Loading
            _uiState.value = userRepository.getMe().fold(
                onSuccess = { ProfileUiState.Success(it) },
                onFailure = { ProfileUiState.Error(it.message ?: "Failed to load profile") }
            )
        }
    }

    fun updateName(fullName: String) {
        viewModelScope.launch {
            _updateNameState.value = UpdateNameState.Loading
            userRepository.updateName(fullName).fold(
                onSuccess = { user ->
                    _uiState.value = ProfileUiState.Success(user)
                    _updateNameState.value = UpdateNameState.Success
                },
                onFailure = {
                    _updateNameState.value = UpdateNameState.Error(it.message ?: "Update failed")
                }
            )
        }
    }

    fun uploadPhoto(uri: Uri) {
        viewModelScope.launch {
            _photoUploadState.value = PhotoUploadState.Loading
            userRepository.uploadPhoto(uri).fold(
                onSuccess = { user ->
                    _uiState.value = ProfileUiState.Success(user)
                    _photoUploadState.value = PhotoUploadState.Idle
                },
                onFailure = {
                    _photoUploadState.value = PhotoUploadState.Error(it.message ?: "Upload failed")
                }
            )
        }
    }

    fun resetPhotoUploadState() {
        _photoUploadState.value = PhotoUploadState.Idle
    }

    fun setLocationSharingEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setLocationSharingEnabled(enabled) }
    }

    fun resetUpdateNameState() {
        _updateNameState.value = UpdateNameState.Idle
    }

    fun signOut() {
        userRepository.clearCurrentUser()
        tokenManager.clearToken()
        _signedOut.tryEmit(Unit)
    }
}
