package com.nimons360.app.ui.families
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable

@Immutable
data class UiFamily(
    val id: Int,
    val name: String,
    val iconUrl: String,
    val isPinned: Boolean = false,
    val isMyFamily: Boolean = false
)

@Stable
data class FamiliesUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    var filteredFamiliesCount: Int = 0,
    val pinnedFamilies: List<UiFamily> = emptyList(),
    val otherFamilies: List<UiFamily> = emptyList(),
    val searchQuery: String = "",
    val filterMode: FilterMode = FilterMode.ALL
)

enum class FilterMode {
    ALL, MY_FAMILIES
}
