package com.nimons360.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.domain.model.LiveBadge
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.LivePresenceManager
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
    private val familyRepository: FamilyRepository,
    private val livePresenceManager: LivePresenceManager,
) : ViewModel() {

    val currentUser: StateFlow<User?> = userRepository.currentUser

    private val _homeUiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val homeUiState: StateFlow<HomeUiState> = _homeUiState.asStateFlow()

    private var cachedMyFamilies: List<MyFamily> = emptyList()
    private var cachedDiscoverFamilies: List<DiscoverFamily> = emptyList()
    private var latestLiveBadges: Map<Int, LiveBadge> = emptyMap()

    init {
        observeLiveBadges()
        observeCurrentUser()
        livePresenceManager.start()
        loadData()
    }

    fun refresh() = loadData()

    private fun loadData() {
        viewModelScope.launch {
            _homeUiState.value = HomeUiState.Loading

            val userDeferred = async { userRepository.getMe() }
            val myFamiliesDeferred = async { familyRepository.getMyFamilies() }
            val discoverDeferred = async { familyRepository.discoverFamilies() }

            userDeferred.await()

            val myFamilies = myFamiliesDeferred.await().getOrElse { e ->
                _homeUiState.value = HomeUiState.Error(e.message ?: "Failed to load families")
                return@launch
            }
            val discoverFamilies = discoverDeferred.await().getOrElse { e ->
                _homeUiState.value = HomeUiState.Error(e.message ?: "Failed to load families")
                return@launch
            }

            cachedMyFamilies = myFamilies
            cachedDiscoverFamilies = discoverFamilies

            _homeUiState.value = HomeUiState.Success(
                myFamilies = applyLiveState(cachedMyFamilies),
                discoverFamilies = cachedDiscoverFamilies,
            )
        }
    }

    private fun observeLiveBadges() {
        viewModelScope.launch {
            livePresenceManager.liveFamilyBadges.collect { badges ->
                latestLiveBadges = badges

                if (_homeUiState.value is HomeUiState.Success) {
                    _homeUiState.value = HomeUiState.Success(
                        myFamilies = applyLiveState(cachedMyFamilies),
                        discoverFamilies = cachedDiscoverFamilies,
                    )
                }
            }
        }
    }

    private fun observeCurrentUser() {
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                user ?: return@collect
                cachedMyFamilies = cachedMyFamilies.map { family ->
                    family.copy(
                        memberAvatars = family.memberAvatars.map { avatar ->
                            if (avatar.id == user.id || avatar.email == user.email) {
                                avatar.copy(
                                    id = user.id,
                                    email = user.email,
                                    name = user.fullName,
                                    photoUrl = user.profileImageUrl,
                                )
                            } else {
                                avatar
                            }
                        }
                    )
                }

                val currentState = _homeUiState.value
                if (currentState is HomeUiState.Success) {
                    _homeUiState.value = currentState.copy(
                        myFamilies = applyLiveState(cachedMyFamilies)
                    )
                }
            }
        }
    }

    private fun applyLiveState(families: List<MyFamily>): List<MyFamily> {
        return families.map { family ->
            val badge = latestLiveBadges[family.id]
            family.copy(
                isLive = badge != null,
                liveHostName = badge?.broadcasterName,
            )
        }
    }
}
