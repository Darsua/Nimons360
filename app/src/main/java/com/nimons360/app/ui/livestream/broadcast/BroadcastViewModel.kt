package com.nimons360.app.ui.livestream.broadcast

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.data.repository.LivestreamRepository
import com.nimons360.app.data.repository.LivestreamRole
import com.nimons360.app.domain.model.FamilyMember
import com.nimons360.app.ui.livestream.interaction.LivestreamChatItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BroadcastViewModel @Inject constructor(
    private val livestreamRepository: LivestreamRepository,
    private val familyRepository: FamilyRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val familyId: Int = checkNotNull(savedStateHandle["familyId"])

    private val _uiState = MutableStateFlow(BroadcastUiState(familyId = familyId))
    val uiState: StateFlow<BroadcastUiState> = _uiState.asStateFlow()
    private val _familyMembers = MutableStateFlow<List<FamilyMember>>(emptyList())
    val familyMembers: StateFlow<List<FamilyMember>> = _familyMembers.asStateFlow()
    private val chatHistory = ArrayDeque<LivestreamChatItem>()

    init {
        viewModelScope.launch {
            familyRepository.getFamilyDetail(familyId).onSuccess {
                _familyMembers.value = it.members
            }
        }
    }

    fun profileImageUrlFor(identity: String, displayName: String): String? {
        val normalizedIdentity = normalizeIdentity(identity)
        return _familyMembers.value.firstOrNull { member ->
            member.id?.toString() == normalizedIdentity ||
                member.email.equals(normalizedIdentity, ignoreCase = true) ||
                member.fullName.equals(displayName, ignoreCase = true)
        }?.profileImageUrl
    }

    fun refreshChatProfileImages(): List<LivestreamChatItem> {
        val refreshed = chatHistory.map { item ->
            if (item.type == com.nimons360.app.ui.livestream.interaction.LivestreamChatItemType.Comment) {
                item.copy(
                    profileImageUrl = profileImageUrlFor(item.senderIdentity, item.senderName)
                        ?: item.profileImageUrl
                )
            } else {
                item
            }
        }
        chatHistory.clear()
        chatHistory.addAll(refreshed)
        return refreshed
    }

    fun startBroadcast() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isFetchingToken = true,
                isConnecting = false,
                isBroadcasting = false,
                isConnectionPoor = false,
                tokenPayload = null,
                infoMessage = "Requesting broadcaster token...",
                errorMessage = null,
                viewerCount = 0,
                isCameraEnabled = true,
            )

            livestreamRepository.fetchToken(familyId, LivestreamRole.Publisher).fold(
                onSuccess = { payload ->
                    _uiState.value = _uiState.value.copy(
                        isFetchingToken = false,
                        isConnecting = true,
                        tokenPayload = payload,
                        infoMessage = "Token received. Starting broadcast...",
                        errorMessage = null,
                    )
                },
                onFailure = { throwable ->
                    _uiState.value = _uiState.value.copy(
                        isFetchingToken = false,
                        isConnecting = false,
                        tokenPayload = null,
                        errorMessage = toUserFriendlyTokenError(throwable.message),
                        infoMessage = null,
                    )
                },
            )
        }
    }

    fun onBroadcastConnected() {
        _uiState.value = _uiState.value.copy(
            isConnecting = false,
            isBroadcasting = true,
            isConnectionPoor = false,
            infoMessage = "You are live",
            errorMessage = null,
        )
    }

    fun onBroadcastStopped(message: String = "Broadcast ended") {
        _uiState.value = _uiState.value.copy(
            isFetchingToken = false,
            isConnecting = false,
            isBroadcasting = false,
            isConnectionPoor = false,
            tokenPayload = null,
            infoMessage = message,
            errorMessage = null,
            viewerCount = 0,
            isCameraEnabled = true,
        )
    }

    fun onError(message: String) {
        _uiState.value = _uiState.value.copy(
            isFetchingToken = false,
            isConnecting = false,
            isBroadcasting = false,
            isConnectionPoor = false,
            errorMessage = toUserFriendlyConnectionError(message),
            infoMessage = null,
            tokenPayload = null,
            isCameraEnabled = true,
        )
    }

    fun setMicEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isMicEnabled = enabled)
    }

    fun setCameraEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isCameraEnabled = enabled)
    }

    fun setViewerCount(count: Int) {
        _uiState.value = _uiState.value.copy(viewerCount = count.coerceAtLeast(0))
    }

    fun setConnectionPoor(isPoor: Boolean) {
        _uiState.value = _uiState.value.copy(isConnectionPoor = isPoor)
    }

    fun retry() {
        startBroadcast()
    }

    fun appendChatItem(item: LivestreamChatItem, maxItems: Int): List<LivestreamChatItem> {
        if (chatHistory.size >= maxItems) {
            chatHistory.removeFirst()
        }
        chatHistory.addLast(item)
        return chatHistory.toList()
    }

    fun getChatItems(): List<LivestreamChatItem> = chatHistory.toList()

    fun clearChatItems() {
        chatHistory.clear()
    }

    private fun normalizeIdentity(identity: String): String {
        val trimmed = identity.trim()
        return if (trimmed.startsWith("Identity(value=") && trimmed.endsWith(")")) {
            trimmed.removePrefix("Identity(value=").removeSuffix(")").trim()
        } else {
            trimmed
        }
    }

    private fun toUserFriendlyTokenError(raw: String?): String {
        val message = raw.orEmpty()

        return when {
            message.contains("409") ||
                message.contains("already broadcasting", ignoreCase = true) ||
                message.contains("already live", ignoreCase = true) -> {
                "Someone in this family is already broadcasting. Please wait for them to finish."
            }

            message.contains("403") ||
                message.contains("not a member", ignoreCase = true) -> {
                "You are not a member of this family, so you cannot broadcast here."
            }

            message.contains("401") ||
                message.contains("expired", ignoreCase = true) ||
                message.contains("invalid", ignoreCase = true) -> {
                "Your session has expired. Please sign in again."
            }

            message.contains("No internet", ignoreCase = true) -> {
                "No internet connection. Please check your network and try again."
            }

            else -> "Unable to prepare broadcast access. Please try again."
        }
    }

    private fun toUserFriendlyConnectionError(raw: String?): String {
        val message = raw.orEmpty()

        return when {
            message.contains("unable to resolve host", ignoreCase = true) ||
                message.contains("no address associated with hostname", ignoreCase = true) ||
                message.contains("UnknownHostException", ignoreCase = true) -> {
                "Cannot reach the livestream server right now (DNS lookup failed). Please retry."
            }

            message.contains("No internet", ignoreCase = true) -> {
                "No internet connection. Please check your network and try again."
            }

            else -> "Unable to start livestream. Please try again."
        }
    }
}
