package com.nimons360.app.ui.create_family

data class CreateFamilyUiState(
    val familyName: String = "",
    val selectedIconUrl: String = "",
    val isSubmitting: Boolean = false,
    val nameError: String? = null,
    val formError: String? = null
) {
    val canSubmit: Boolean
        get() = familyName.trim().isNotEmpty() && selectedIconUrl.isNotBlank() && !isSubmitting
}

sealed interface CreateFamilyEvent {
    data class NavigateToFamilyDetail(val familyId: Int, val familyName: String) : CreateFamilyEvent
}
