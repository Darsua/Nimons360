package com.nimons360.app.ui.livestream.viewer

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
class ViewerViewModel @Inject constructor(
    private val livestreamRepository: LivestreamRepository,
    private val familyRepository: FamilyRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val familyId: Int = checkNotNull(savedStateHandle["familyId"])

    private val _uiState = MutableStateFlow(ViewerUiState(familyId = familyId))
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()
    private val _familyMembers = MutableStateFlow<List<FamilyMember>>(emptyList())
    val familyMembers: StateFlow<List<FamilyMember>> = _familyMembers.asStateFlow()
    private val chatHistory = ArrayDeque<LivestreamChatItem>()

    init {
        loadFamilyMembers()
        fetchViewerToken()
    }

    private fun loadFamilyMembers() {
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

    private fun fetchViewerToken() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isFetchingToken = true,
                isConnecting = false,
                isReconnecting = false,
                isSubscribed = false,
                isStreamEnded = false,
                tokenPayload = null,
                infoMessage = "Requesting secure viewer token...",
                errorMessage = null,
            )

            livestreamRepository.fetchToken(familyId, LivestreamRole.Subscriber).fold(
                onSuccess = { payload ->
                    _uiState.value = _uiState.value.copy(
                        isFetchingToken = false,
                        tokenPayload = payload,
                        infoMessage = "Token received. Connecting to room...",
                    )
                },
                onFailure = { throwable ->
                    _uiState.value = _uiState.value.copy(
                        isFetchingToken = false,
                        tokenPayload = null,
                        errorMessage = toUserFriendlyTokenError(throwable.message),
                        infoMessage = null,
                    )
                },
            )
        }
    }

    fun onConnecting() {
        _uiState.value = _uiState.value.copy(
            isConnecting = true,
            isReconnecting = false,
            isSubscribed = false,
            isStreamEnded = false,
            infoMessage = "Connecting to livestream room...",
            errorMessage = null,
        )
    }

    fun onSubscribed() {
        _uiState.value = _uiState.value.copy(
            isConnecting = false,
            isReconnecting = false,
            isSubscribed = true,
            isStreamEnded = false,
            infoMessage = "Live stream connected",
            errorMessage = null,
        )
    }

    fun onReconnecting() {
        _uiState.value = _uiState.value.copy(
            isReconnecting = true,
            infoMessage = "Reconnecting...",
        )
    }

    fun onReconnected() {
        _uiState.value = _uiState.value.copy(
            isReconnecting = false,
            isConnecting = false,
            infoMessage = "Reconnected",
        )
    }

    fun onWaitingForStream() {
        _uiState.value = _uiState.value.copy(
            isReconnecting = false,
            isConnecting = false,
            isSubscribed = false,
            isStreamEnded = false,
            errorMessage = null,
            infoMessage = "Connected. Waiting for broadcaster to start...",
        )
    }

    fun onStreamEnded(message: String = "Broadcast ended") {
        _uiState.value = _uiState.value.copy(
            isConnecting = false,
            isReconnecting = false,
            isSubscribed = false,
            isStreamEnded = true,
            infoMessage = message,
        )
    }

    fun onConnectionError(message: String) {
        _uiState.value = _uiState.value.copy(
            isConnecting = false,
            isReconnecting = false,
            errorMessage = toUserFriendlyConnectionError(message),
            infoMessage = null,
        )
    }

    fun retry() {
        fetchViewerToken()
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
            message.contains("403") ||
                message.contains("not a member", ignoreCase = true) -> {
                "You are not a member of this family, so you cannot watch this livestream."
            }

            message.contains("401") ||
                message.contains("expired", ignoreCase = true) ||
                message.contains("invalid", ignoreCase = true) -> {
                "Your session has expired. Please sign in again."
            }

            message.contains("No internet", ignoreCase = true) -> {
                "No internet connection. Please check your network and try again."
            }

            else -> "Unable to prepare livestream access. Please try again."
        }
    }

    private fun toUserFriendlyConnectionError(raw: String?): String {
        val message = raw.orEmpty()

        return when {
            message.contains("unable to resolve host", ignoreCase = true) ||
                message.contains("no address associated with hostname", ignoreCase = true) ||
                message.contains("UnknownHostException", ignoreCase = true) -> {
                "Cannot reach the livestream server right now (DNS lookup failed). Please tap Retry."
            }

            message.contains("No internet", ignoreCase = true) -> {
                "No internet connection. Please check your network and try again."
            }

            else -> "Unable to connect to livestream. Please try again."
        }
    }
}
