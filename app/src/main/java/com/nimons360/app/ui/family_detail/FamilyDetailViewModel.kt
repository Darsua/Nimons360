package com.nimons360.app.ui.family_detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.FamilyDetail
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.LivePresenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FamilyDetailViewModel @Inject constructor(
    private val familyRepository: FamilyRepository,
    private val userRepository: UserRepository,
    private val livePresenceManager: LivePresenceManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val familyId: Int = checkNotNull(savedStateHandle["familyId"])
    private val familyNameFallback: String = savedStateHandle["familyName"] ?: "Family"

    private val _uiState = MutableStateFlow(FamilyDetailUiState(familyNameFallback = familyNameFallback))
    val uiState: StateFlow<FamilyDetailUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<FamilyDetailEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<FamilyDetailEvent> = _events.asSharedFlow()

    init {
        observeLiveState()
        observeCurrentUser()
        livePresenceManager.start()
        loadFamilyDetail()
    }

    private fun observeLiveState() {
        viewModelScope.launch {
            livePresenceManager.liveFamilyBadges.collect { badges ->
                val liveBadge = badges[familyId]
                _uiState.value = _uiState.value.copy(
                    isLive = liveBadge != null,
                    liveHostName = liveBadge?.broadcasterName,
                )
            }
        }
    }

    fun loadFamilyDetail() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

            val familyResult = familyRepository.getFamilyDetail(familyId)
            val currentUser = userRepository.getMe().getOrNull()

            familyResult.fold(
                onSuccess = { family ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isSubmitting = false,
                        family = family.withCurrentUser(currentUser),
                        currentUserId = currentUser?.id,
                        errorMessage = null
                    )
                },
                onFailure = { throwable ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isSubmitting = false,
                        errorMessage = throwable.message ?: "Failed to load family detail"
                    )
                }
            )
        }
    }

    private fun observeCurrentUser() {
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                user ?: return@collect
                _uiState.value = _uiState.value.copy(
                    family = _uiState.value.family?.withCurrentUser(user),
                    currentUserId = user.id,
                )
            }
        }
    }

    private fun FamilyDetail.withCurrentUser(user: User?): FamilyDetail {
        if (user == null) return this
        return copy(
            members = members.map { member ->
                if (member.id == user.id || member.email == user.email) {
                    member.copy(
                        id = user.id,
                        fullName = user.fullName,
                        email = user.email,
                        profileImageUrl = user.profileImageUrl,
                    )
                } else {
                    member
                }
            }
        )
    }

    fun joinFamily(code: String) {
        val normalized = code.trim().uppercase()
        if (!SIX_LETTER_CODE.matches(normalized)) {
            _uiState.value = _uiState.value.copy(joinCodeError = "Use exactly 6 letters (A-Z)")
            return
        }
        if (_uiState.value.isSubmitting) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, joinCodeError = null)
            familyRepository.joinFamily(familyId, normalized).fold(
                onSuccess = { joined ->
                    if (joined) {
                        _events.emit(FamilyDetailEvent.JoinFamilySuccess("Joined family successfully"))
                        loadFamilyDetail()
                    } else {
                        _uiState.value = _uiState.value.copy(isSubmitting = false)
                        _uiState.value = _uiState.value.copy(joinCodeError = "Unable to join this family")
                    }
                },
                onFailure = { throwable ->
                    _uiState.value = _uiState.value.copy(isSubmitting = false)
                    _uiState.value = _uiState.value.copy(
                        joinCodeError = mapJoinCodeErrorMessage(throwable.message)
                    )
                }
            )
        }
    }

    fun clearJoinCodeError() {
        if (_uiState.value.joinCodeError != null) {
            _uiState.value = _uiState.value.copy(joinCodeError = null)
        }
    }

    fun leaveFamily() {
        if (_uiState.value.isSubmitting) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true)
            familyRepository.leaveFamily(familyId).fold(
                onSuccess = { left ->
                    if (left) {
                        _events.emit(FamilyDetailEvent.ShowMessage("You left this family"))
                        loadFamilyDetail()
                    } else {
                        _uiState.value = _uiState.value.copy(isSubmitting = false)
                        _events.emit(FamilyDetailEvent.ShowMessage("Unable to leave family"))
                    }
                },
                onFailure = { throwable ->
                    _uiState.value = _uiState.value.copy(isSubmitting = false)
                    _events.emit(
                        FamilyDetailEvent.ShowMessage(
                            throwable.message ?: "Unable to leave family"
                        )
                    )
                }
            )
        }
    }

    private fun mapJoinCodeErrorMessage(rawMessage: String?): String {
        val message = rawMessage.orEmpty()
        return when {
            message.contains("regex", ignoreCase = true) -> "Invalid code. Use 6 letters (A-Z)."
            message.contains("pattern", ignoreCase = true) -> "Invalid code. Use 6 letters (A-Z)."
            message.contains("format", ignoreCase = true) -> "Invalid code. Use 6 letters (A-Z)."
            message.contains("not found", ignoreCase = true) -> "Family code not found. Check and try again."
            message.contains("invalid", ignoreCase = true) -> "Invalid family code. Please try again."
            else -> "Invalid family code. Please try again."
        }
    }

    private companion object {
        val SIX_LETTER_CODE = Regex("^[A-Z]{6}$")
    }
}
