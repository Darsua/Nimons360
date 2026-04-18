package com.nimons360.app.ui.families

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.local.db.dao.PinnedFamilyDao
import com.nimons360.app.data.local.db.entity.PinnedFamilyEntity
import com.nimons360.app.data.repository.FamilyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FamiliesViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val pinnedFamilyDao: PinnedFamilyDao
) : ViewModel() {

    private val _viewState = MutableStateFlow(FamiliesUiState())
    val viewState: StateFlow<FamiliesUiState> = _viewState.asStateFlow()

    init {
        fetchFamilies()
    }

    fun fetchFamilies() {
        _viewState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val allFamiliesResult = repository.getAllFamilies()
            val myFamiliesResult = repository.getMyFamilies()

            if (allFamiliesResult.isSuccess && myFamiliesResult.isSuccess) {
                val allFam = allFamiliesResult.getOrNull() ?: emptyList()
                val myFam = myFamiliesResult.getOrNull() ?: emptyList()
                
                val myFamIds = myFam.map { it.id }.toSet()
                
                val baseUiFamilies = allFam.map { family ->
                    UiFamily(
                        id = family.id,
                        name = family.name,
                        iconUrl = family.iconUrl,
                        isMyFamily = myFamIds.contains(family.id)
                    )
                }

                pinnedFamilyDao.getAllPinnedIds().collect { pinnedIds ->
                    val pinnedSet = pinnedIds.toSet()
                    val resultList = baseUiFamilies.map { uiFam ->
                        uiFam.copy(isPinned = pinnedSet.contains(uiFam.id))
                    }
                    _viewState.update { it.copy(isLoading = false, families = resultList) }
                }
            } else {
                _viewState.update { 
                    it.copy(
                        isLoading = false, 
                        error = "Failed to load families"
                    ) 
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _viewState.update { it.copy(searchQuery = query) }
    }

    fun onFilterModeChanged(mode: FilterMode) {
        _viewState.update { it.copy(filterMode = mode) }
    }

    fun togglePin(familyId: Int, isCurrentlyPinned: Boolean) {
        viewModelScope.launch {
            if (isCurrentlyPinned) {
                pinnedFamilyDao.unpin(PinnedFamilyEntity(familyId))
            } else {
                pinnedFamilyDao.pin(PinnedFamilyEntity(familyId))
            }
        }
    }
}