package com.nimons360.app.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.messaging.FirebaseMessaging
import com.nimons360.app.data.repository.AuthRepository
import com.nimons360.app.data.repository.NotificationRepository
import com.nimons360.app.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val notificationRepository: NotificationRepository,
    private val preferencesManager: PreferencesManager,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    val emailError: StateFlow<String?> =
        savedStateHandle.getStateFlow(STATE_EMAIL_ERROR, null)
    val passwordError: StateFlow<String?> =
        savedStateHandle.getStateFlow(STATE_PASSWORD_ERROR, null)

    fun setInlineErrors(emailError: String? = null, passwordError: String? = null) {
        savedStateHandle[STATE_EMAIL_ERROR] = emailError
        savedStateHandle[STATE_PASSWORD_ERROR] = passwordError
    }

    fun clearInlineErrors() {
        setInlineErrors()
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = LoginUiState.Loading
            val result = authRepository.login(email, password)

            result.fold(
                onSuccess = {
                    _uiState.value = LoginUiState.Success
                    // Always ensure FCM token is registered on successful login if enabled
                    viewModelScope.launch {
                        try {
                            val isEnabled = preferencesManager.isNotificationsEnabled.first()
                            android.util.Log.d("FCM", "Login success, notification preference: $isEnabled")
                            if (isEnabled) {
                                val token = FirebaseMessaging.getInstance().token.await()
                                android.util.Log.d("FCM", "Registering token: $token")
                                notificationRepository.subscribeDeviceToken(token)
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("FCM", "Failed to register token on login", e)
                        }
                    }
                },
                onFailure = {
                    _uiState.value = LoginUiState.Error(it.message ?: "Login failed")
                }
            )
        }
    }

    fun resetError() {
        if (_uiState.value is LoginUiState.Error) {
            _uiState.value = LoginUiState.Idle
        }
    }

    private companion object {
        const val STATE_EMAIL_ERROR = "loginEmailError"
        const val STATE_PASSWORD_ERROR = "loginPasswordError"
    }
}
