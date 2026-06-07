package com.nimons360.app.ui.families

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.local.db.dao.PinnedFamilyDao
import com.nimons360.app.data.local.db.entity.PinnedFamilyEntity
import com.nimons360.app.data.repository.FamilyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class FamiliesViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val pinnedFamilyDao: PinnedFamilyDao,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val isLoading = MutableStateFlow(true)
    private val isRefreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val baseFamilies = MutableStateFlow<List<UiFamily>>(emptyList())
    private val searchQuery = MutableStateFlow(
        savedStateHandle[STATE_SEARCH_QUERY] ?: ""
    )
    private val filterMode = MutableStateFlow(
        savedStateHandle.get<String>(STATE_FILTER_MODE)
            ?.let { stored -> runCatching { FilterMode.valueOf(stored) }.getOrNull() }
            ?: if (
                savedStateHandle.get<String>("initialFilter")
                    .equals("my_families", ignoreCase = true)
            ) {
                FilterMode.MY_FAMILIES
            } else {
                FilterMode.ALL
            }
    )

    private val filtersFlow = combine(searchQuery, filterMode) { query, filter ->
        Pair(query, filter)
    }

    private val statusFlow = combine(isLoading, isRefreshing, error) { load, ref, err ->
        Triple(load, ref, err)
    }

    val viewState: StateFlow<FamiliesUiState> = combine(
        statusFlow,
        baseFamilies,
        filtersFlow,
        pinnedFamilyDao.getAllPinnedIds()
    ) { status, families, filters, pinnedIds ->
        val (loading, refreshing, err) = status
        val (query, filter) = filters
        val pinnedSet = pinnedIds.toSet()
        val mappedList = families.map { it.copy(isPinned = pinnedSet.contains(it.id)) }

        val filteredList = mappedList.filter {
            val matchesSearch = it.name.contains(query, ignoreCase = true)
            val matchesTab = if (filter == FilterMode.MY_FAMILIES) it.isMyFamily else true
            matchesSearch && matchesTab
        }

        FamiliesUiState(
            isLoading = loading,
            isRefreshing = refreshing,
            error = err,
            filteredFamiliesCount = filteredList.size,
            pinnedFamilies = filteredList.filter { it.isPinned },
            otherFamilies = filteredList.filterNot { it.isPinned },
            searchQuery = query,
            filterMode = filter
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FamiliesUiState()
    )

    init {
        fetchFamilies()
    }

    fun fetchFamilies(isRefresh: Boolean = false) {
        if (isRefresh) isRefreshing.value = true else isLoading.value = true
        error.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val allFamiliesResult = repository.getAllFamilies()
            val myFamiliesResult = repository.getMyFamilies()

            if (allFamiliesResult.isSuccess && myFamiliesResult.isSuccess) {
                val allFam = allFamiliesResult.getOrNull() ?: emptyList()
                val myFam = myFamiliesResult.getOrNull() ?: emptyList()
                
                val myFamIds = myFam.map { it.id }.toSet()
                
                baseFamilies.value = allFam.map { family ->
                    UiFamily(
                        id = family.id,
                        name = family.name,
                        iconUrl = family.iconUrl,
                        isMyFamily = myFamIds.contains(family.id)
                    )
                }
                isLoading.value = false
                isRefreshing.value = false
            } else {
                isLoading.value = false
                isRefreshing.value = false
                error.value = "Failed to load families"
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        savedStateHandle[STATE_SEARCH_QUERY] = query
        searchQuery.value = query
    }

    fun onFilterModeChanged(mode: FilterMode) {
        savedStateHandle[STATE_FILTER_MODE] = mode.name
        filterMode.value = mode
    }

    fun togglePin(familyId: Int, isCurrentlyPinned: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (isCurrentlyPinned) {
                pinnedFamilyDao.unpin(PinnedFamilyEntity(familyId))
            } else {
                pinnedFamilyDao.pin(PinnedFamilyEntity(familyId))
            }
        }
    }

    private companion object {
        const val STATE_SEARCH_QUERY = "familiesSearchQuery"
        const val STATE_FILTER_MODE = "familiesFilterMode"
    }
}
