package com.nimons360.app.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.local.db.dao.FavoriteLocationDao
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.BatteryInfoProvider
import com.nimons360.app.util.LivePresenceManager
import com.nimons360.app.util.LocationProvider
import com.nimons360.app.util.NetworkObserver
import com.nimons360.app.util.OrientationSensorManager
import com.nimons360.app.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MapViewModel @Inject constructor(
    private val livePresenceManager: LivePresenceManager,
    private val locationProvider: LocationProvider,
    private val orientationSensorManager: OrientationSensorManager,
    private val batteryInfoProvider: BatteryInfoProvider,
    private val networkObserver: NetworkObserver,
    private val userRepository: UserRepository,
    private val favoriteLocationDao: FavoriteLocationDao,
    private val familyRepository: FamilyRepository,
    private val preferencesManager: PreferencesManager,
) : ViewModel() {

    val currentLocation = locationProvider.location
    val compassHeading = orientationSensorManager.heading

    val gpsBannerState: StateFlow<GpsBannerState> = combine(
        locationProvider.isGpsEnabled,
        locationProvider.location,
    ) { enabled, location ->
        when {
            enabled -> GpsBannerState.Hidden
            location == null -> GpsBannerState.OffNoLocation
            else -> GpsBannerState.OffHasLocation
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GpsBannerState.Hidden)

    val favoriteLocations: StateFlow<List<FavoriteLocationEntity>> = favoriteLocationDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isLocationSharingEnabled: StateFlow<Boolean> = preferencesManager.isLocationSharingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _currentUser = MutableStateFlow<User?>(null)

    val selfPresence: StateFlow<MemberPresence?> = combine(
        _currentUser,
        locationProvider.location,
        orientationSensorManager.heading,
    ) { user, location, heading ->
        if (user == null || location == null) null
        else MemberPresence(
            userId = user.id,
            email = user.email,
            fullName = user.fullName,
            latitude = location.latitude,
            longitude = location.longitude,
            rotation = heading,
            batteryLevel = batteryInfoProvider.getLevel(),
            isCharging = batteryInfoProvider.isCharging(),
            internetStatus = if (networkObserver.getNetworkType() == "wifi") "wifi" else "mobile",
            lastSeenAtMs = System.currentTimeMillis(),
            profileImageUrl = user.profileImageUrl,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _myFamilies = MutableStateFlow<List<MyFamily>>(emptyList())
    val myFamilies: StateFlow<List<MyFamily>> = _myFamilies.asStateFlow()

    private val _selectedFamilyId = MutableStateFlow<Int?>(null)
    val selectedFamilyId: StateFlow<Int?> = _selectedFamilyId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _uiState = MutableStateFlow<MapUiState>(MapUiState.Loading)
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    val visiblePresences: StateFlow<Map<Int, MemberPresence>> = combine(
        livePresenceManager.memberPresences,
        _selectedFamilyId,
        _myFamilies,
    ) { presences, selectedId, families ->
        val withLocation = presences.filter { (_, p) -> p.latitude != 0.0 || p.longitude != 0.0 }
        if (selectedId == null) withLocation
        else {
            val family = families.find { it.id == selectedId }
            if (family == null) withLocation
            else withLocation.filter { (_, p) -> family.memberAvatars.any { it.name == p.fullName } }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val searchResults: StateFlow<List<SearchResult>> = combine(
        visiblePresences,
        favoriteLocations,
        _searchQuery,
    ) { presences, locations, query ->
        if (query.isBlank()) return@combine emptyList()
        val matchedMembers = presences.values.filter { p ->
            p.fullName.contains(query, ignoreCase = true) || p.email.contains(query, ignoreCase = true)
        }
        val matchedLocations = locations.filter { l ->
            l.name.contains(query, ignoreCase = true)
        }
        buildList {
            if (matchedMembers.isNotEmpty()) {
                add(SearchResult.Header("Members"))
                matchedMembers.forEach { add(SearchResult.Member(it)) }
            }
            if (matchedLocations.isNotEmpty()) {
                add(SearchResult.Header("Saved Locations"))
                matchedLocations.forEach { add(SearchResult.Location(it)) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        livePresenceManager.start()
        loadMyFamilies()
        loadCurrentUser()
    }

    private fun loadMyFamilies() {
        viewModelScope.launch {
            familyRepository.getMyFamilies().onSuccess { _myFamilies.value = it }
        }
    }

    private fun loadCurrentUser() {
        viewModelScope.launch {
            userRepository.getMe().onSuccess { _currentUser.value = it }
        }
    }

    fun onPermissionGranted() {
        locationProvider.startUpdates()
        _uiState.value = MapUiState.Ready
    }

    fun onPermissionDenied() {
        _uiState.value = MapUiState.PermissionDenied
    }

    fun selectFamily(familyId: Int?) {
        _selectedFamilyId.value = familyId
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun saveFavoriteLocation(name: String, lat: Double, lng: Double) {
        viewModelScope.launch {
            favoriteLocationDao.insert(
                FavoriteLocationEntity(name = name, latitude = lat, longitude = lng)
            )
        }
    }

    fun deleteFavoriteLocation(entity: FavoriteLocationEntity) {
        viewModelScope.launch {
            favoriteLocationDao.delete(entity)
        }
    }

    fun setSelectedPresence(presence: MemberPresence?) {
        _selectedPresence.value = presence
    }

    private val _selectedPresence = MutableStateFlow<MemberPresence?>(null)
    val selectedPresence: StateFlow<MemberPresence?> = _selectedPresence.asStateFlow()

    private val _isPlacementMode = MutableStateFlow(false)
    val isPlacementMode: StateFlow<Boolean> = _isPlacementMode.asStateFlow()

    fun setPlacementMode(active: Boolean) {
        _isPlacementMode.value = active
    }

    private val _selectedFavoriteLocation = MutableStateFlow<FavoriteLocationEntity?>(null)
    val selectedFavoriteLocation: StateFlow<FavoriteLocationEntity?> = _selectedFavoriteLocation.asStateFlow()

    fun setSelectedFavoriteLocation(entity: FavoriteLocationEntity?) {
        _selectedFavoriteLocation.value = entity
    }
}
