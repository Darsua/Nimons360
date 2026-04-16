package com.nimons360.app.ui.create_family

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.util.Constants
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
class CreateFamilyViewModel @Inject constructor(
    private val familyRepository: FamilyRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CreateFamilyUiState(selectedIconUrl = Constants.FAMILY_ICON_URLS.first())
    )
    val uiState: StateFlow<CreateFamilyUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<CreateFamilyEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<CreateFamilyEvent> = _events.asSharedFlow()

    val iconOptions: List<String> = Constants.FAMILY_ICON_URLS

    fun onFamilyNameChanged(value: String) {
        val trimmed = if (value.length > 40) value.take(40) else value
        _uiState.value = _uiState.value.copy(
            familyName = trimmed,
            nameError = null,
            formError = null
        )
    }

    fun onIconSelected(iconUrl: String) {
        _uiState.value = _uiState.value.copy(
            selectedIconUrl = iconUrl,
            formError = null
        )
    }

    fun createFamily() {
        val state = _uiState.value
        val normalizedName = state.familyName.trim()

        if (normalizedName.isBlank()) {
            _uiState.value = state.copy(
                nameError = "Family name is required",
                formError = null
            )
            return
        }

        if (state.selectedIconUrl.isBlank()) {
            _uiState.value = state.copy(formError = "Please choose a family icon")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSubmitting = true,
                nameError = null,
                formError = null
            )

            familyRepository.createFamily(
                name = normalizedName,
                iconUrl = _uiState.value.selectedIconUrl
            ).fold(
                onSuccess = { family ->
                    _uiState.value = _uiState.value.copy(isSubmitting = false)
                    _events.emit(
                        CreateFamilyEvent.NavigateToFamilyDetail(
                            familyId = family.id,
                            familyName = family.name
                        )
                    )
                },
                onFailure = { throwable ->
                    _uiState.value = _uiState.value.copy(
                        isSubmitting = false,
                        formError = throwable.message?.takeUnless {
                            it.contains("regex", ignoreCase = true) ||
                                it.contains("pattern", ignoreCase = true)
                        } ?: "Unable to create family. Please try again."
                    )
                }
            )
        }
    }
}
