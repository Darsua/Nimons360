package com.nimons360.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.User
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val familyRepository: FamilyRepository
) : ViewModel() {

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _homeUiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val homeUiState: StateFlow<HomeUiState> = _homeUiState.asStateFlow()

    init {
        loadData()
    }

    fun refresh() = loadData()

    private fun loadData() {
        viewModelScope.launch {
            _homeUiState.value = HomeUiState.Loading

            val userDeferred = async { userRepository.getMe() }
            val myFamiliesDeferred = async { familyRepository.getMyFamilies() }
            val discoverDeferred = async { familyRepository.discoverFamilies() }

            userDeferred.await().onSuccess { _currentUser.value = it }

            val myFamilies = myFamiliesDeferred.await().getOrElse { e ->
                _homeUiState.value = HomeUiState.Error(e.message ?: "Failed to load families")
                return@launch
            }
            val discoverFamilies = discoverDeferred.await().getOrElse { e ->
                _homeUiState.value = HomeUiState.Error(e.message ?: "Failed to load families")
                return@launch
            }

            _homeUiState.value = HomeUiState.Success(myFamilies, discoverFamilies)
        }
    }
}
