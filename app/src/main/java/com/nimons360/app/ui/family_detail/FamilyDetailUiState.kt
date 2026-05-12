package com.nimons360.app.ui.family_detail

import com.nimons360.app.domain.model.FamilyDetail

data class FamilyDetailUiState(
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val familyNameFallback: String = "",
    val family: FamilyDetail? = null,
    val currentUserId: Int? = null,
    val isLive: Boolean = false,
    val liveHostName: String? = null,
    val errorMessage: String? = null,
    val joinCodeError: String? = null,
    val deepLinkFamilyCode: String? = null,
    val openedFromDeepLink: Boolean = false,
)

sealed interface FamilyDetailEvent {
    data class ShowMessage(val message: String) : FamilyDetailEvent
    data class JoinFamilySuccess(val message: String) : FamilyDetailEvent
}
