package com.nimons360.app.ui.families
data class UiFamily(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val isPinned: Boolean = false,
    val isMyFamily: Boolean = false
)
data class FamiliesUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val families: List<UiFamily> = emptyList(),
    val searchQuery: String = "",
    val filterMode: FilterMode = FilterMode.ALL
)
enum class FilterMode {
    ALL, MY_FAMILIES
}
